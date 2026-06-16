import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 動作確認用の簡易モックサーバ（フロントエンド検証用）。
 * 本番のサーバ・推薦ロジックは別担当が実装するため、ここでは
 * 内蔵のダミースポットに対して簡易スコアリングを行い、上位 3 件を返す。
 * 通信フォーマット（送受信 JSON）が本番と一致していることを確認できる。
 *
 * 実行例: java MockSpotServer [port]
 */
public class MockSpotServer {

    public static final int DEFAULT_PORT = 8080;

    private static final List<Spot> SPOTS = createSpots();

    public static void main(String[] args) throws IOException {
        int port = DEFAULT_PORT;
        if (args.length >= 1) {
            port = Integer.parseInt(args[0]);
        }
        try (ServerSocket server = new ServerSocket(port)) {
            System.out.println("MockSpotServer started on port " + port);
            while (true) {
                Socket socket = server.accept();
                handle(socket);
            }
        }
    }

    /** 1 接続を処理する（1 行受信 → 1 行送信）。 */
    private static void handle(Socket socket) {
        try (Socket s = socket) {
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter out = new PrintWriter(
                    new BufferedWriter(
                            new OutputStreamWriter(s.getOutputStream(),
                                    StandardCharsets.UTF_8)), true);
            String line = in.readLine();
            if (line == null) {
                return;
            }
            System.out.println("受信: " + line);
            Map<String, Object> req = JsonUtil.parseObject(line);
            String response = buildResponse(req);
            System.out.println("送信: " + response);
            out.println(response);
        } catch (IOException e) {
            System.out.println("通信エラー: " + e.getMessage());
        } catch (RuntimeException e) {
            System.out.println("リクエスト処理エラー: " + e.getMessage());
        }
    }

    /** 条件に対して簡易スコアリングを行い、上位 3 件の結果 JSON を組み立てる。 */
    private static String buildResponse(Map<String, Object> req) {
        int freeTime = JsonUtil.getInt(req, "freeTime");
        String category = JsonUtil.getString(req, "category");
        int budget = JsonUtil.getInt(req, "budget");
        String atmosphere = JsonUtil.getString(req, "atmosphere");

        List<Map<String, Object>> scored = new ArrayList<>();
        for (Spot sp : SPOTS) {
            // 足切り: 往復移動 + 推奨滞在 が空き時間を超えるものは除外
            if (sp.requiredTime() > freeTime) {
                continue;
            }
            int score = sp.score(category, freeTime, budget, atmosphere);
            scored.add(sp.toResultMap(score));
        }
        scored.sort((a, b) -> ((Integer) b.get("score")) - ((Integer) a.get("score")));

        List<Map<String, Object>> top = new ArrayList<>();
        for (int i = 0; i < scored.size() && i < 3; i++) {
            Map<String, Object> m = scored.get(i);
            m.put("rank", i + 1);
            top.add(m);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("results", top);
        return JsonUtil.toJson(root);
    }

    private static List<Spot> createSpots() {
        List<Spot> list = new ArrayList<>();
        list.add(new Spot("戸山公園", "散歩", 5, 30, 0, "静か", "短時間で気分転換できる"));
        list.add(new Spot("カフェ・ド・早稲田", "カフェ", 8, 40, 600, "静か", "落ち着いて作業できる"));
        list.add(new Spot("学生ラーメン横丁", "食事", 6, 30, 800, "にぎやか", "がっつり食べたいときに"));
        list.add(new Spot("中央図書館", "勉強・作業", 10, 60, 0, "静か", "集中して勉強できる"));
        list.add(new Spot("カラオケ西早稲田店", "娯楽（カラオケ・ゲーム等）", 7, 60, 500, "にぎやか", "友達と盛り上がれる"));
        list.add(new Spot("早稲田商店街", "買い物", 9, 40, 1000, "にぎやか", "ちょっとした買い物に便利"));
        return list;
    }

    /**
     * モック専用の内蔵スポット表現。
     * 本番では別担当の Spot / Recommender クラスに置き換わる。
     */
    private static final class Spot {
        final String name;
        final String category;
        final int oneWay;       // 片道移動時間（分）
        final int stay;         // 推奨滞在時間（分）
        final int minBudget;    // 最低予算（円）
        final String atmosphere;
        final String reason;

        Spot(String name, String category, int oneWay, int stay,
             int minBudget, String atmosphere, String reason) {
            this.name = name;
            this.category = category;
            this.oneWay = oneWay;
            this.stay = stay;
            this.minBudget = minBudget;
            this.atmosphere = atmosphere;
            this.reason = reason;
        }

        int requiredTime() {
            return oneWay * 2 + stay;
        }

        /** 配点案（logic.txt）に準じた簡易スコア。 */
        int score(String reqCategory, int freeTime, int reqBudget, String reqAtmosphere) {
            int score = 0;
            // 目的・カテゴリ一致（最大 35）
            if (category.equals(reqCategory)) {
                score += 35;
            }
            // 時間条件（余裕時間, 最大 25）
            int margin = freeTime - requiredTime();
            if (margin >= 30) {
                score += 25;
            } else if (margin >= 15) {
                score += 20;
            } else if (margin >= 5) {
                score += 12;
            } else {
                score += 5;
            }
            // 予算条件（最大 15）
            if (minBudget <= reqBudget / 2) {
                score += 15;
            } else if (minBudget <= reqBudget) {
                score += 10;
            } else {
                score += 3;
            }
            // 雰囲気一致（最大 15、「こだわらない」は指定なし扱い 8 点）
            if ("こだわらない".equals(reqAtmosphere)) {
                score += 8;
            } else if (atmosphere.equals(reqAtmosphere)) {
                score += 15;
            }
            // 移動時間の短さ（最大 5）
            if (oneWay <= 15) {
                score += 5;
            } else if (oneWay <= 30) {
                score += 4;
            } else {
                score += 2;
            }
            return score;
        }

        Map<String, Object> toResultMap(int score) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("rank", 0);
            m.put("name", name);
            m.put("score", score);
            m.put("category", category);
            m.put("requiredTime", requiredTime());
            m.put("budget", minBudget);
            m.put("atmosphere", atmosphere);
            m.put("reason", reason);
            return m;
        }
    }
}
