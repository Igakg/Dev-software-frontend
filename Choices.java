/**
 * 入力項目の選択肢を一元管理する定数クラス。
 * CUI・GUI から共通で参照する。値の追加・変更はここだけを編集すればよい。
 * （データ作成担当の表記に最終的に合わせる）
 */
public final class Choices {

    private Choices() {
    }

    /** 目的・カテゴリ（6種） */
    public static final String[] CATEGORIES = {
        "カフェ",
        "食事",
        "勉強・作業",
        "散歩",
        "買い物",
        "娯楽（カラオケ・ゲーム等）"
    };

    /** 雰囲気（3種） */
    public static final String[] ATMOSPHERES = {
        "静か",
        "にぎやか",
        "こだわらない"
    };

    /** 利用形態（2種） */
    public static final String[] COMPANIONS = {
        "一人",
        "友達と"
    };

    /** 空き時間の入力単位（分） */
    public static final int FREE_TIME_STEP = 10;
}
