import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Web UI（web/ 配下の HTML/CSS/JS）と 本番サーバ（SpotServer）をつなぐ薄いブリッジ。
 *
 * 役割は 3 つだけ:
 *   1. 静的ファイル配信 — web/index.html などを http://localhost:8090/ で返す。
 *   2. API の中継       — ブラウザからの HTTP を受け、中で {@link SpotClient} を呼んで
 *                          SpotServer と「Java の TCP ソケット」で 1 行 JSON をやり取りし、
 *                          その応答をそのままブラウザへ返す。ロジックは一切持たない。
 *   3. ウォッチの中継   — 常時接続の watch は Server-Sent Events でブラウザへ橋渡しする。
 *
 * 依存は JDK 標準のみ（com.sun.net.httpserver）。外部ライブラリ・追加インストール不要。
 *
 * 実行例（frontend ディレクトリで）:
 *   javac -encoding UTF-8 *.java
 *   java WebBridgeServer                 … Web=8090, Spot=localhost:8080
 *   java WebBridgeServer 8090 localhost 8080
 * その後ブラウザで http://localhost:8090 を開く。
 */
public final class WebBridgeServer {

    private static final int DEFAULT_WEB_PORT = 8090;
    private static final Path WEB_ROOT = Paths.get("web").toAbsolutePath().normalize();

    private WebBridgeServer() {
    }

    public static void main(String[] args) throws IOException {
        int webPort = DEFAULT_WEB_PORT;
        String spotHost = SpotClient.DEFAULT_HOST;
        int spotPort = SpotClient.DEFAULT_PORT;
        if (args.length >= 1) {
            webPort = Integer.parseInt(args[0]);
        }
        if (args.length >= 2) {
            spotHost = args[1];
        }
        if (args.length >= 3) {
            spotPort = Integer.parseInt(args[2]);
        }

        if (!Files.isDirectory(WEB_ROOT)) {
            System.err.println("web/ ディレクトリが見つかりません: " + WEB_ROOT);
            System.err.println("frontend ディレクトリ（web/ がある場所）で実行してください。");
            System.exit(1);
        }

        final SpotClient client = new SpotClient(spotHost, spotPort);

        HttpServer server = HttpServer.create(new InetSocketAddress(webPort), 0);
        server.createContext("/", WebBridgeServer::handleStatic);
        server.createContext("/api/recommend", ex -> handleRecommend(ex, client));
        server.createContext("/api/action", ex -> handleAction(ex, client));
        server.createContext("/api/watch", ex -> handleWatch(ex, client));
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();

        System.out.println("WebBridgeServer started.");
        System.out.println("  UI          : http://localhost:" + webPort);
        System.out.println("  SpotServer  : " + spotHost + ":" + spotPort);
        System.out.println("ブラウザで上記 UI を開いてください（終了は Ctrl+C）。");
    }

    // ================= 静的ファイル配信 =================

    private static void handleStatic(HttpExchange ex) throws IOException {
        try {
            if (!"GET".equals(ex.getRequestMethod())) {
                sendText(ex, 405, "GET のみ対応しています。");
                return;
            }
            String path = ex.getRequestURI().getPath();
            String relative = ("/".equals(path)) ? "index.html" : path.substring(1);
            Path target = WEB_ROOT.resolve(relative).normalize();
            // web/ の外へ出るパス（../ など）は拒否
            if (!target.startsWith(WEB_ROOT) || !Files.isRegularFile(target)) {
                sendText(ex, 404, "見つかりません: " + path);
                return;
            }
            byte[] body = Files.readAllBytes(target);
            ex.getResponseHeaders().add("Content-Type", contentType(target));
            ex.sendResponseHeaders(200, body.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(body);
            }
        } catch (IOException e) {
            safeError(ex, "ファイルの配信に失敗しました: " + e.getMessage());
        }
    }

    private static String contentType(Path p) {
        String n = p.getFileName().toString().toLowerCase();
        if (n.endsWith(".html")) {
            return "text/html; charset=utf-8";
        }
        if (n.endsWith(".css")) {
            return "text/css; charset=utf-8";
        }
        if (n.endsWith(".js")) {
            return "application/javascript; charset=utf-8";
        }
        if (n.endsWith(".svg")) {
            return "image/svg+xml";
        }
        return "application/octet-stream";
    }

    // ================= 検索の中継 =================

    private static void handleRecommend(HttpExchange ex, SpotClient client) throws IOException {
        if (!"POST".equals(ex.getRequestMethod())) {
            sendJson(ex, 405, errorJson("POST のみ対応しています。"));
            return;
        }
        String body = readBody(ex);
        try {
            Map<String, Object> m = JsonUtil.parseObject(body);
            // ブラウザから来た条件を UserCondition に通してから JSON 化し、ソケット送信する
            UserCondition condition = new UserCondition(
                    JsonUtil.getInt(m, "freeTime"),
                    JsonUtil.getString(m, "category"),
                    JsonUtil.getInt(m, "budget"),
                    JsonUtil.getString(m, "atmosphere"),
                    JsonUtil.getString(m, "companion"));
            String response = client.request(condition.toJson());
            sendJson(ex, 200, response);
        } catch (IOException e) {
            sendJson(ex, 502, errorJson("サーバに接続できませんでした。SpotServer を起動しているか確認してください。（"
                    + e.getMessage() + "）"));
        } catch (RuntimeException e) {
            sendJson(ex, 400, errorJson("入力が不正です: " + e.getMessage()));
        }
    }

    // ================= 各アクション（混雑報告・投票・コメント・今から行く）の中継 =================

    private static void handleAction(HttpExchange ex, SpotClient client) throws IOException {
        if (!"POST".equals(ex.getRequestMethod())) {
            sendJson(ex, 405, errorJson("POST のみ対応しています。"));
            return;
        }
        String body = readBody(ex);
        try {
            // ブラウザから来た type 付きメッセージを 1 行 JSON に正規化して中継する
            Map<String, Object> msg = JsonUtil.parseObject(body);
            String response = client.request(JsonUtil.toJson(msg));
            sendJson(ex, 200, response);
        } catch (IOException e) {
            sendJson(ex, 502, errorJson("サーバに接続できませんでした。（" + e.getMessage() + "）"));
        } catch (RuntimeException e) {
            sendJson(ex, 400, errorJson("リクエストが不正です: " + e.getMessage()));
        }
    }

    // ================= watch（今の状況を共有する）の SSE 中継 =================

    private static void handleWatch(HttpExchange ex, SpotClient client) throws IOException {
        if (!"GET".equals(ex.getRequestMethod())) {
            sendJson(ex, 405, errorJson("GET のみ対応しています。"));
            return;
        }
        String spotId = queryParam(ex, "spotId");
        if (spotId == null || spotId.isEmpty()) {
            sendJson(ex, 400, errorJson("spotId が必要です。"));
            return;
        }

        // 常時接続はヘッダ送出前に開く（失敗したら通常の HTTP エラーで返せる）
        SpotClient.WatchConnection watch;
        try {
            watch = client.openWatch(spotId);
        } catch (IOException e) {
            sendJson(ex, 502, errorJson("サーバに接続できませんでした。（" + e.getMessage() + "）"));
            return;
        }

        ex.getResponseHeaders().add("Content-Type", "text/event-stream; charset=utf-8");
        ex.getResponseHeaders().add("Cache-Control", "no-cache");
        ex.getResponseHeaders().add("Connection", "keep-alive");
        ex.sendResponseHeaders(200, 0); // 0 = チャンク送信（ストリーム）

        try (SpotClient.WatchConnection w = watch;
             OutputStream os = ex.getResponseBody()) {
            String line;
            // サーバからの各行（最初は watching 確認、以降は congestionUpdate プッシュ）を SSE で流す
            while ((line = w.nextLine()) != null) {
                os.write(("data: " + line + "\n\n").getBytes(StandardCharsets.UTF_8));
                os.flush();
            }
        } catch (IOException e) {
            // ブラウザ切断 or サーバ切断。watch は try-with-resources で閉じられる。
        } finally {
            ex.close();
        }
    }

    // ================= 補助 =================

    private static String queryParam(HttpExchange ex, String key) {
        String query = ex.getRequestURI().getRawQuery();
        if (query == null) {
            return null;
        }
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String k = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
            if (k.equals(key)) {
                return URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static String readBody(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String errorJson(String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", false);
        m.put("error", message);
        return JsonUtil.toJson(m);
    }

    private static void sendJson(HttpExchange ex, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, body.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(body);
        }
    }

    private static void sendText(HttpExchange ex, int status, String text) throws IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "text/plain; charset=utf-8");
        ex.sendResponseHeaders(status, body.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(body);
        }
    }

    private static void safeError(HttpExchange ex, String message) {
        try {
            sendText(ex, 500, message);
        } catch (IOException ignored) {
            // 応答済みなどで送れない場合は諦める
        }
    }
}
