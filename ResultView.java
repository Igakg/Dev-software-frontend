import java.awt.BorderLayout;
import java.util.List;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/**
 * GUI の結果表示部。受信した SpotResult のリストを整形して表示する。
 * 表示ロジックは SpotResult#toDisplayString に委譲し、CUI と内容を揃える。
 */
public class ResultView extends JPanel {

    private final JTextArea area = new JTextArea(12, 42);

    public ResultView() {
        setLayout(new BorderLayout());
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(FontUtil.getFont(13f));  // 日本語対応フォント（Monospaced は豆腐になるため使わない）
        add(new JScrollPane(area), BorderLayout.CENTER);
    }

    /** 結果を表示する。空の場合はその旨を表示する。 */
    public void show(List<SpotResult> results) {
        StringBuilder sb = new StringBuilder();
        if (results.isEmpty()) {
            sb.append("条件に合うスポットが見つかりませんでした。");
        } else if (results.get(0).hasSharedInfo()) {
            // 共有機能付きサーバ: 一覧は順位・場所名・点数だけの簡潔表示
            // （カテゴリなどの詳細とコメントは右の「みんなと共有」で見る）
            sb.append("=== おすすめランキング ===\n\n");
            for (SpotResult r : results) {
                sb.append(r.toListString()).append('\n');
            }
            sb.append("\n詳しい情報は右の「みんなと共有」でスポットを選ぶと表示されます。");
        } else {
            // 共有機能の無いサーバ（モック等）: 詳細の見場所が他に無いため従来表示
            sb.append("=== おすすめランキング ===\n\n");
            for (SpotResult r : results) {
                sb.append(r.toDisplayString()).append("\n\n");
            }
        }
        area.setText(sb.toString());
        area.setCaretPosition(0);
    }
}
