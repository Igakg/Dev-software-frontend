import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
        try (Socket socket = new Socket(host, port)) {
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter out = new PrintWriter(
                    new BufferedWriter(
                            new OutputStreamWriter(socket.getOutputStream(),
                                    StandardCharsets.UTF_8)), true);

            out.println(condition.toJson());  // 送信（1 行）
            String line = in.readLine();       // 受信（1 行）
            if (line == null) {
                throw new IOException("サーバから応答がありませんでした。");
            }
            return parseResults(line);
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
