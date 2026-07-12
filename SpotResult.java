import java.util.LinkedHashMap;
import java.util.List;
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

    // ---- 本番サーバ（SpotServer）が追加で返す共有情報 ----
    // MockSpotServer など共有機能の無いサーバでは付かないため null / 空のままとなり、
    // その場合は従来どおりの表示に自動で戻る（後方互換）。
    private String spotId;                       // スポットID（投票などの宛先に使う）
    private Map<String, Object> feedback;        // 投票集計 {"good":n,"empty":n,"crowded":n}
    private List<Map<String, Object>> comments;  // コメント [{"user":…,"text":…}]（最新数件・古い順）
    private Map<String, Object> congestion;      // 混雑 {"status":…[,"minutesAgo","user"]}
    private Map<String, Object> going;           // 今から行く {"count":n,"users":[…]}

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

    public String getSpotId() {
        return spotId;
    }

    /** 共有情報付きの結果か。共有機能のある本番サーバに接続したときだけ true になる。 */
    public boolean hasSharedInfo() {
        return spotId != null;
    }

    /** 受信 JSON の 1 要素（Map）から SpotResult を復元する。 */
    @SuppressWarnings("unchecked")
    public static SpotResult fromMap(Map<String, Object> m) {
        SpotResult r = new SpotResult(
                JsonUtil.getInt(m, "rank"),
                JsonUtil.getString(m, "name"),
                JsonUtil.getInt(m, "score"),
                JsonUtil.getString(m, "category"),
                JsonUtil.getInt(m, "requiredTime"),
                JsonUtil.getInt(m, "budget"),
                JsonUtil.getString(m, "atmosphere"),
                JsonUtil.getString(m, "reason"));
        // 本番サーバの追加項目。無いサーバ（モック等）なら null のまま＝従来どおり動く。
        r.spotId = JsonUtil.getString(m, "spotId");
        if (m.get("feedback") instanceof Map) {
            r.feedback = (Map<String, Object>) m.get("feedback");
        }
        if (m.get("comments") instanceof List) {
            r.comments = (List<Map<String, Object>>) m.get("comments");
        }
        if (m.get("congestion") instanceof Map) {
            r.congestion = (Map<String, Object>) m.get("congestion");
        }
        if (m.get("going") instanceof Map) {
            r.going = (Map<String, Object>) m.get("going");
        }
        return r;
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

    /** GUI の結果一覧用の簡潔な 1 行（順位・場所名・点数のみ。詳細は共有パネル側で見る）。 */
    public String toListString() {
        return String.format("%d位  %s（%d点）", rank, name, score);
    }

    /** CUI / GUI 共通の表示用文字列。 */
    public String toDisplayString() {
        String base = String.format(
                "%d位  %s（%d点）%n"
                + "    カテゴリ:%s / 必要時間:%d分 / 予算:%d円 / 雰囲気:%s%n"
                + "    おすすめ理由:%s",
                rank, name, score, category, requiredTime, budget, atmosphere, reason);
        if (!hasSharedInfo()) {
            return base;  // 共有情報を返さないサーバ（モック等）では従来表示のまま
        }
        StringBuilder sb = new StringBuilder(base);
        sb.append(String.format("%n    みんなの声:%s / 混雑:%s / 今から行く:%s",
                feedbackText(feedback), congestionText(congestion), goingText(going)));
        if (comments != null) {
            for (Map<String, Object> c : comments) {
                sb.append(String.format("%n    コメント:「%s」（%sさん）",
                        JsonUtil.getString(c, "text"), JsonUtil.getString(c, "user")));
            }
        }
        return sb.toString();
    }

    // ---------- 共有情報の表示整形（SharePanel からも共通利用する） ----------

    /** 投票集計 {"good":n,"empty":n,"crowded":n} → 「行ってよかった3・空いていた1・混んでいた0」。 */
    public static String feedbackText(Map<String, Object> feedback) {
        if (feedback == null) {
            return "－";
        }
        return "行ってよかった" + JsonUtil.getInt(feedback, "good")
                + "・空いていた" + JsonUtil.getInt(feedback, "empty")
                + "・混んでいた" + JsonUtil.getInt(feedback, "crowded");
    }

    /** 混雑 {"status":…} → 「混んでいる（10分前・花子さん）」。報告が無ければ「情報なし」。 */
    public static String congestionText(Map<String, Object> congestion) {
        if (congestion == null) {
            return "－";
        }
        String status = JsonUtil.getString(congestion, "status");
        String label = switch (status == null ? "unknown" : status) {
            case "empty" -> "空いている";
            case "normal" -> "ふつう";
            case "crowded" -> "混んでいる";
            default -> "情報なし";
        };
        if (congestion.containsKey("minutesAgo")) {
            label += "（" + JsonUtil.getInt(congestion, "minutesAgo") + "分前・"
                    + JsonUtil.getString(congestion, "user") + "さん）";
        }
        return label;
    }

    /** 今から行く {"count":n,"users":[…]} → 「2人（花子、次郎さん）」。0人なら「なし」。 */
    public static String goingText(Map<String, Object> going) {
        if (going == null) {
            return "－";
        }
        int count = JsonUtil.getInt(going, "count");
        if (count == 0) {
            return "なし";
        }
        StringBuilder names = new StringBuilder();
        if (going.get("users") instanceof List<?> users) {
            for (Object u : users) {
                if (names.length() > 0) {
                    names.append("、");
                }
                names.append(u);
            }
        }
        return count + "人" + (names.length() == 0 ? "" : "（" + names + "さん）");
    }
}
