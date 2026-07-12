import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通信部。UI（CUI / GUI）に依存しない。
 * UserCondition を JSON 1 行で送信し、結果 JSON 1 行を受信して
 * SpotResult のリストに変換して返す。
 *
 * 1 リクエストごとに接続を開いて閉じる（指導書の Jabber 例にならったソケット通信）。
 */
public class SpotClient {

    public static final String DEFAULT_HOST = "localhost";
    public static final int DEFAULT_PORT = 8080;

    private final String host;
    private final int port;

    public SpotClient() {
        this(DEFAULT_HOST, DEFAULT_PORT);
    }

    public SpotClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * 条件をサーバへ送信し、ランキング結果を受信する。
     *
     * @throws IOException 接続・送受信に失敗した場合
     */
    public List<SpotResult> recommend(UserCondition condition) throws IOException {
        return parseResults(request(condition.toJson()));
    }

    /**
     * 任意の 1 行 JSON リクエストを送信し、応答 1 行をそのまま返す（1 接続 1 往復）。
     * 検索（recommend）だけでなく、混雑報告・投票・コメント・「今から行く」などの
     * type 付きメッセージも、この 1 本のソケット通信で送受信する。
     * Web UI 側からのリクエストは、ブリッジ（WebBridgeServer）がこのメソッド経由で中継する。
     *
     * @throws IOException 接続・送受信に失敗した場合
     */
    public String request(String requestJson) throws IOException {
        try (Socket socket = new Socket(host, port)) {
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter out = new PrintWriter(
                    new BufferedWriter(
                            new OutputStreamWriter(socket.getOutputStream(),
                                    StandardCharsets.UTF_8)), true);

            out.println(requestJson);      // 送信（1 行）
            String line = in.readLine();   // 受信（1 行）
            if (line == null) {
                throw new IOException("サーバから応答がありませんでした。");
            }
            return line;
        }
    }

    /**
     * 混雑ウォッチ（常時接続）を開始する。サーバは接続を閉じず、誰かが混雑を報告するたびに
     * 1 行ずつプッシュ送信してくる。呼び出し側は {@link WatchConnection#nextLine()} で
     * プッシュを受け取り、不要になったら {@link WatchConnection#close()} で切断する。
     *
     * @throws IOException 接続に失敗した場合
     */
    public WatchConnection openWatch(String spotId) throws IOException {
        Map<String, Object> req = new java.util.LinkedHashMap<>();
        req.put("type", "watch");
        req.put("spotId", spotId);

        Socket socket = new Socket(host, port);
        try {
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter out = new PrintWriter(
                    new BufferedWriter(
                            new OutputStreamWriter(socket.getOutputStream(),
                                    StandardCharsets.UTF_8)), true);
            out.println(JsonUtil.toJson(req));
            return new WatchConnection(socket, in);
        } catch (IOException e) {
            socket.close();
            throw e;
        }
    }

    /**
     * 混雑ウォッチの常時接続。1 本のソケットを保持し、サーバからのプッシュを 1 行ずつ読み出す。
     * SSE ブリッジ（WebBridgeServer）がこの上で readLine ループを回す。
     */
    public static final class WatchConnection implements AutoCloseable {
        private final Socket socket;
        private final BufferedReader in;

        private WatchConnection(Socket socket, BufferedReader in) {
            this.socket = socket;
            this.in = in;
        }

        /** サーバからの次の 1 行を返す（ブロッキング）。切断されたら null。 */
        public String nextLine() throws IOException {
            return in.readLine();
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }

    // ---------- 共有機能（本番サーバ SpotServer の "type" 付きメッセージ） ----------
    // どれも検索と同じ「1 リクエストごとに接続を開いて閉じる」方式で送れる
    // （送る JSON の中身が違うだけ）。共有機能の無いサーバ（MockSpotServer 等）へ
    // 送った場合は "ok" の無い応答が返るため、呼び出し側は isOk で成否を判定する。

    /** 感想を投票する。kind は "good"（行ってよかった）/ "empty"（空いていた）/ "crowded"（混んでいた）。 */
    public Map<String, Object> sendFeedback(String spotId, String kind) throws IOException {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "feedback");
        msg.put("spotId", spotId);
        msg.put("kind", kind);
        return requestOnce(msg);
    }

    /** コメントを投稿する（200 文字以内。user が空なら「匿名」扱い）。 */
    public Map<String, Object> sendComment(String spotId, String user, String text) throws IOException {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "comment");
        msg.put("spotId", spotId);
        msg.put("user", user);
        msg.put("text", text);
        return requestOnce(msg);
    }

    /** 混雑状況を報告する。status は "empty"（空いている）/ "normal"（ふつう）/ "crowded"（混んでいる）。 */
    public Map<String, Object> reportCongestion(String spotId, String status, String user) throws IOException {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "congestion");
        msg.put("spotId", spotId);
        msg.put("status", status);
        msg.put("user", user);
        return requestOnce(msg);
    }

    /** 「今から行く」を宣言する（サーバ側で 30 分後に自動解除・1 人 1 か所）。名前は必須。 */
    public Map<String, Object> declareGoing(String spotId, String user) throws IOException {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "going");
        msg.put("spotId", spotId);
        msg.put("user", user);
        return requestOnce(msg);
    }

    /** 自分の「今から行く」を取り消す。 */
    public Map<String, Object> cancelGoing(String user) throws IOException {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "goingCancel");
        msg.put("user", user);
        return requestOnce(msg);
    }

    /** スポットの共有情報（投票集計・コメント全件・混雑・行く人数）をまとめて取得する。 */
    public Map<String, Object> fetchSpotInfo(String spotId) throws IOException {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("type", "spotInfo");
        msg.put("spotId", spotId);
        return requestOnce(msg);
    }

    /** 応答が成功（ok:true）かどうか。 */
    public static boolean isOk(Map<String, Object> response) {
        return Boolean.TRUE.equals(response.get("ok"));
    }

    /** JSON 1 行を送り、応答 1 行を Map にして返す（recommend と同じ接続の使い方）。 */
    private Map<String, Object> requestOnce(Map<String, Object> message) throws IOException {
        try (Socket socket = new Socket(host, port)) {
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter out = new PrintWriter(
                    new BufferedWriter(
                            new OutputStreamWriter(socket.getOutputStream(),
                                    StandardCharsets.UTF_8)), true);

            out.println(JsonUtil.toJson(message));  // 送信（1 行）
            String line = in.readLine();             // 受信（1 行）
            if (line == null) {
                throw new IOException("サーバから応答がありませんでした。");
            }
            return JsonUtil.parseObject(line);
        }
    }

    /** 受信した結果 JSON を SpotResult のリストへ変換する。 */
    @SuppressWarnings("unchecked")
    private List<SpotResult> parseResults(String json) {
        Map<String, Object> root = JsonUtil.parseObject(json);
        Object results = root.get("results");
        List<SpotResult> list = new ArrayList<>();
        if (results instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Map) {
                    list.add(SpotResult.fromMap((Map<String, Object>) item));
                }
            }
        }
        return list;
    }
}
