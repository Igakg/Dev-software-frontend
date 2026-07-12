import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.ActionListener;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;

/**
 * 共有機能（投票・コメント・混雑報告・「今から行く」）の操作パネル。
 * 検索結果からスポットを選び、本番サーバ（SpotServer）へ "type" 付きメッセージを送る。
 *
 * - 通信は {@link SpotClient} に委譲する（検索と同じ 1 リクエスト 1 接続）。
 * - MockSpotServer など共有機能の無いサーバに接続しているときは、
 *   検索結果に spotId が付かないため、このパネルは自動で無効のままになる
 *   （＝従来のモック開発フローを壊さない）。
 */
public class SharePanel extends JPanel {

    private final SpotClient client;
    private final JTextField nameField = new JTextField("匿名", 6);
    private final JComboBox<String> spotBox = new JComboBox<>();
    private final JTextArea infoArea = new JTextArea(10, 18);
    private final List<String> spotIds = new ArrayList<>();   // spotBox と同じ並び
    private final List<JButton> buttons = new ArrayList<>();

    public SharePanel(SpotClient client) {
        this.client = client;
        setLayout(new BorderLayout(0, 6));
        setBorder(BorderFactory.createTitledBorder("みんなと共有"));

        // 上段: 名前・スポット選択・操作ボタン（右カラム向けの縦積み）
        JPanel top = new JPanel();
        top.setLayout(new javax.swing.BoxLayout(top, javax.swing.BoxLayout.Y_AXIS));

        JPanel nameRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        nameRow.add(new JLabel("名前:"));
        nameRow.add(nameField);
        top.add(nameRow);

        JPanel spotRow = new JPanel(new BorderLayout(6, 0));
        spotRow.setBorder(BorderFactory.createEmptyBorder(0, 6, 4, 6));
        spotRow.add(new JLabel("スポット:"), BorderLayout.WEST);
        spotRow.add(spotBox, BorderLayout.CENTER);
        top.add(spotRow);

        JPanel actions = new JPanel(new java.awt.GridLayout(3, 2, 6, 4));
        actions.setBorder(BorderFactory.createEmptyBorder(0, 6, 4, 6));
        actions.add(button("投票", e -> onFeedback()));
        actions.add(button("コメント", e -> onComment()));
        actions.add(button("混雑報告", e -> onCongestion()));
        actions.add(button("今から行く", e -> onGoing()));
        actions.add(button("行くのをやめる", e -> onGoingCancel()));
        actions.add(button("最新の情報", e -> onRefresh()));
        top.add(actions);
        add(top, BorderLayout.NORTH);

        // 下段: 選択中スポットの最新の共有情報（残りの高さ全部を使う）
        infoArea.setEditable(false);
        infoArea.setLineWrap(true);
        infoArea.setWrapStyleWord(true);
        infoArea.setFont(FontUtil.getFont(12f));
        add(new JScrollPane(infoArea), BorderLayout.CENTER);

        // 右カラムとしての推奨幅（超過分は分割バーの左＝検索側に渡す）
        setPreferredSize(new java.awt.Dimension(330, 480));

        setResults(List.of());  // 検索前は無効
    }

    private JButton button(String text, ActionListener listener) {
        JButton b = new JButton(text);
        b.setFocusPainted(false);
        b.addActionListener(listener);
        buttons.add(b);
        return b;
    }

    /** 検索結果を受け取り、スポット選択肢を入れ替える。spotId の無い結果（モック等）なら無効化。 */
    public void setResults(List<SpotResult> results) {
        spotBox.removeAllItems();
        spotIds.clear();
        for (SpotResult r : results) {
            if (r.hasSharedInfo()) {
                spotIds.add(r.getSpotId());
                spotBox.addItem(r.getRank() + "位 " + r.getName());
            }
        }
        boolean enabled = !spotIds.isEmpty();
        spotBox.setEnabled(enabled);
        for (JButton b : buttons) {
            b.setEnabled(enabled);
        }
        infoArea.setText(enabled
                ? "スポットを選んでボタンを押すと、感想や混雑をみんなと共有できます。"
                : "検索すると使えるようになります（共有機能付きサーバ SpotServer 接続時のみ）。");
    }

    // ---------- 各ボタンの処理 ----------

    private void onFeedback() {
        String spotId = selectedSpotId();
        if (spotId == null) {
            return;
        }
        String[] labels = {"行ってよかった", "空いていた", "混んでいた"};
        String[] kinds = {"good", "empty", "crowded"};
        int i = JOptionPane.showOptionDialog(this, "このスポットの感想を選んでください。", "投票",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, labels, labels[0]);
        if (i < 0) {
            return;
        }
        send(() -> client.sendFeedback(spotId, kinds[i]));
    }

    private void onComment() {
        String spotId = selectedSpotId();
        if (spotId == null) {
            return;
        }
        String text = JOptionPane.showInputDialog(this,
                "コメント（200文字以内）:", "コメント投稿", JOptionPane.PLAIN_MESSAGE);
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        send(() -> client.sendComment(spotId, userName(), text.trim()));
    }

    private void onCongestion() {
        String spotId = selectedSpotId();
        if (spotId == null) {
            return;
        }
        String[] labels = {"空いている", "ふつう", "混んでいる"};
        String[] statuses = {"empty", "normal", "crowded"};
        int i = JOptionPane.showOptionDialog(this, "今の混雑状況を選んでください。", "混雑報告",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, labels, labels[0]);
        if (i < 0) {
            return;
        }
        send(() -> client.reportCongestion(spotId, statuses[i], userName()));
    }

    private void onGoing() {
        String spotId = selectedSpotId();
        if (spotId == null) {
            return;
        }
        send(() -> client.declareGoing(spotId, userName()));
    }

    private void onGoingCancel() {
        send(() -> client.cancelGoing(userName()));
    }

    private void onRefresh() {
        String spotId = selectedSpotId();
        if (spotId == null) {
            return;
        }
        send(() -> client.fetchSpotInfo(spotId));
    }

    // ---------- 共通処理 ----------

    private String userName() {
        return nameField.getText().trim();
    }

    private String selectedSpotId() {
        int i = spotBox.getSelectedIndex();
        return (i >= 0 && i < spotIds.size()) ? spotIds.get(i) : null;
    }

    /** 通信 1 回分（IOException を投げられるようにした Supplier）。 */
    private interface Request {
        Map<String, Object> call() throws IOException;
    }

    /**
     * 通信を実行し、成功なら選択中スポットの最新の共有情報を下段に表示する。
     * 失敗（ok:false）ならサーバが返した理由を、接続エラーならダイアログを表示する。
     */
    private void send(Request request) {
        try {
            Map<String, Object> res = request.call();
            if (!SpotClient.isOk(res)) {
                String error = JsonUtil.getString(res, "error");
                infoArea.setText("できませんでした: "
                        + (error == null ? "接続先サーバが共有機能に対応していません。" : error));
                return;
            }
            StringBuilder sb = new StringBuilder();
            String message = JsonUtil.getString(res, "message");
            if (message != null) {
                sb.append(message).append('\n');
            }
            String spotId = selectedSpotId();
            if (spotId != null) {
                Map<String, Object> info = client.fetchSpotInfo(spotId);  // 最新状態を取り直して表示
                if (SpotClient.isOk(info)) {
                    sb.append(infoText(info));
                }
            }
            infoArea.setText(sb.toString());
            infoArea.setCaretPosition(0);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this,
                    "サーバに接続できませんでした。\n" + ex.getMessage(),
                    "通信エラー", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** spotInfo 応答を表示用文字列にする（整形は SpotResult の共通メソッドを利用）。 */
    @SuppressWarnings("unchecked")
    private static String infoText(Map<String, Object> info) {
        StringBuilder sb = new StringBuilder();
        sb.append("【").append(JsonUtil.getString(info, "name")).append("】\n");
        sb.append("みんなの声: ")
                .append(SpotResult.feedbackText((Map<String, Object>) info.get("feedback")))
                .append(" / 混雑: ")
                .append(SpotResult.congestionText((Map<String, Object>) info.get("congestion")))
                .append(" / 今から行く: ")
                .append(SpotResult.goingText((Map<String, Object>) info.get("going")))
                .append('\n');
        if (info.get("comments") instanceof List<?> comments && !comments.isEmpty()) {
            sb.append("コメント:\n");
            for (Object o : comments) {
                if (o instanceof Map<?, ?> c) {
                    sb.append("  「").append(c.get("text"))
                            .append("」（").append(c.get("user")).append("さん）\n");
                }
            }
        }
        return sb.toString();
    }
}
