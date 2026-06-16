import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.util.Enumeration;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;

/**
 * GUI の日本語表示を保証するためのフォントユーティリティ。
 *
 * Swing の既定論理フォント（Dialog / Monospaced など）が日本語グリフを持つ物理フォントに
 * 対応づいていない環境（日本語フォント未導入の Linux / WSL など）では文字が「□（豆腐）」になる。
 * そこで日本語表示可能なフォントを探索し、
 *  - {@link #applyJapaneseFont()} で Swing 全体（UIManager 既定）に適用する
 *  - 個別にフォントを設定したいコンポーネントは {@link #getFont(float)} を使う
 * ことで、ハードコードした論理フォントによる文字化けを防ぐ。
 *
 * 探索順は「JVM が認識済みのフォント → 既知のフォントファイル（Windows / Linux）」。
 * これにより、CJK フォントが入っている一般的な環境でも、未導入の WSL でも日本語を表示できる。
 */
public final class FontUtil {

    private FontUtil() {
    }

    private static final char TEST_CHAR = 'あ';
    private static final float DEFAULT_SIZE = 14f;

    /** 解決した日本語フォント（素のサイズ）。一度だけ探索してキャッシュする。 */
    private static Font cachedFont;
    private static boolean resolved;

    /**
     * 直接読み込むフォントファイルの候補。
     * 上から順に試し、最初に日本語表示できたものを採用する。
     * WSL（/mnt/c の Windows フォント）と一般的な Linux のパスを含む。
     */
    private static final String[] FONT_FILES = {
        "/mnt/c/Windows/Fonts/YuGothR.ttc",     // Yu Gothic（Windows）
        "/mnt/c/Windows/Fonts/meiryo.ttc",      // Meiryo（Windows）
        "/mnt/c/Windows/Fonts/msgothic.ttc",    // MS Gothic（Windows）
        "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
        "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc",
        "/usr/share/fonts/truetype/ipafont-gothic/ipag.ttf",
        "/usr/share/fonts/truetype/vlgothic/VL-Gothic-Regular.ttf"
    };

    /**
     * 日本語表示可能なフォントを指定サイズで返す。
     * 個別コンポーネントのフォント設定に使う（{@code new Font("Monospaced", ...)} の代わり）。
     * 見つからない場合は論理 SansSerif にフォールバックする。
     */
    public static synchronized Font getFont(float size) {
        if (!resolved) {
            cachedFont = resolveJapaneseFont();
            resolved = true;
        }
        if (cachedFont == null) {
            return new Font(Font.SANS_SERIF, Font.PLAIN, Math.round(size));
        }
        return cachedFont.deriveFont(size);
    }

    /**
     * 日本語表示可能なフォントを探し、Swing 全体に適用する。
     * GUI の構築（フレーム生成）より前に呼ぶこと。
     */
    public static void applyJapaneseFont() {
        Font font = getFont(DEFAULT_SIZE);
        if (cachedFont == null) {
            System.err.println(
                    "警告: 日本語表示可能なフォントが見つかりませんでした。"
                    + "日本語フォント（例: Noto Sans CJK JP）の導入を検討してください。");
            return;
        }
        FontUIResource resource = new FontUIResource(font);
        Enumeration<Object> keys = UIManager.getDefaults().keys();
        while (keys.hasMoreElements()) {
            Object key = keys.nextElement();
            if (UIManager.get(key) instanceof FontUIResource) {
                UIManager.put(key, resource);
            }
        }
    }

    /** 日本語表示可能なフォントを 1 つ返す。見つからなければ null。 */
    private static Font resolveJapaneseFont() {
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();

        // 1) JVM がすでに認識しているフォントから日本語表示可能なものを探す
        for (Font f : ge.getAllFonts()) {
            if (f.canDisplay(TEST_CHAR)) {
                return f;
            }
        }

        // 2) 既知のフォントファイルを直接読み込む（システム未導入でも動くように）
        for (String path : FONT_FILES) {
            File file = new File(path);
            if (!file.isFile()) {
                continue;
            }
            try {
                for (Font f : Font.createFonts(file)) {  // TTC（フォントコレクション）対応
                    if (f.canDisplay(TEST_CHAR)) {
                        ge.registerFont(f);
                        return f;
                    }
                }
            } catch (Exception e) {
                // 読み込めない候補は飛ばして次へ
            }
        }
        return null;
    }
}
