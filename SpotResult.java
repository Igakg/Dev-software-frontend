import java.util.LinkedHashMap;
import java.util.Map;

/**
 * サーバから受信したランキング 1 件分の結果を表すデータクラス。
 * 受信 JSON からの復元（fromMap）と、表示用整形（toDisplayString）を提供する。
 * CUI・GUI で共通利用する。
 */
public class SpotResult {

    private final int rank;
    private final String name;
    private final int score;
    private final String category;
    private final int requiredTime;   // 必要時間（往復移動＋滞在, 分）
    private final int budget;         // 目安予算（円）
    private final String atmosphere;
    private final String reason;      // おすすめ理由

    public SpotResult(int rank, String name, int score, String category,
                      int requiredTime, int budget, String atmosphere, String reason) {
        this.rank = rank;
        this.name = name;
        this.score = score;
        this.category = category;
        this.requiredTime = requiredTime;
        this.budget = budget;
        this.atmosphere = atmosphere;
        this.reason = reason;
    }

    public int getRank() {
        return rank;
    }

    public String getName() {
        return name;
    }

    public int getScore() {
        return score;
    }

    public String getCategory() {
        return category;
    }

    public int getRequiredTime() {
        return requiredTime;
    }

    public int getBudget() {
        return budget;
    }

    public String getAtmosphere() {
        return atmosphere;
    }

    public String getReason() {
        return reason;
    }

    /** 受信 JSON の 1 要素（Map）から SpotResult を復元する。 */
    public static SpotResult fromMap(Map<String, Object> m) {
        return new SpotResult(
                JsonUtil.getInt(m, "rank"),
                JsonUtil.getString(m, "name"),
                JsonUtil.getInt(m, "score"),
                JsonUtil.getString(m, "category"),
                JsonUtil.getInt(m, "requiredTime"),
                JsonUtil.getInt(m, "budget"),
                JsonUtil.getString(m, "atmosphere"),
                JsonUtil.getString(m, "reason"));
    }

    /** 送信用（モックサーバ側）の Map 表現。 */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("rank", rank);
        m.put("name", name);
        m.put("score", score);
        m.put("category", category);
        m.put("requiredTime", requiredTime);
        m.put("budget", budget);
        m.put("atmosphere", atmosphere);
        m.put("reason", reason);
        return m;
    }

    /** CUI / GUI 共通の表示用文字列。 */
    public String toDisplayString() {
        return String.format(
                "%d位  %s（%d点）%n"
                + "    カテゴリ:%s / 必要時間:%d分 / 予算:%d円 / 雰囲気:%s%n"
                + "    おすすめ理由:%s",
                rank, name, score, category, requiredTime, budget, atmosphere, reason);
    }
}
