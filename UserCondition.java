import java.util.LinkedHashMap;
import java.util.Map;

/**
 * ユーザーの入力条件（5項目）を表すデータクラス。
 * UI（CUI / GUI）に依存せず、送信用の JSON 整形（toJson）を担う。
 */
public class UserCondition {

    private final int freeTime;       // 空き時間（分）
    private final String category;    // 目的・カテゴリ
    private final int budget;         // 予算（円）
    private final String atmosphere;  // 雰囲気
    private final String companion;   // 利用形態（一人／友達と）

    public UserCondition(int freeTime, String category, int budget,
                         String atmosphere, String companion) {
        this.freeTime = freeTime;
        this.category = category;
        this.budget = budget;
        this.atmosphere = atmosphere;
        this.companion = companion;
    }

    public int getFreeTime() {
        return freeTime;
    }

    public String getCategory() {
        return category;
    }

    public int getBudget() {
        return budget;
    }

    public String getAtmosphere() {
        return atmosphere;
    }

    public String getCompanion() {
        return companion;
    }

    /** 送信用の Map 表現。 */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("freeTime", freeTime);
        m.put("category", category);
        m.put("budget", budget);
        m.put("atmosphere", atmosphere);
        m.put("companion", companion);
        return m;
    }

    /** サーバへ送信する 1 行の JSON 文字列を返す。 */
    public String toJson() {
        return JsonUtil.toJson(toMap());
    }

    @Override
    public String toString() {
        return toJson();
    }
}
