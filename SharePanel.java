import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionListener;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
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
 * 検索結果からスポットを選ぶと、下段の 2 列に
 * 「基本情報＋今の状況」（左）と「みんなのコメント」（右）を表示し、
 * ボタンで本番サーバ（SpotServer）へ "type" 付きメッセージを送る。
 *
 * - 通信は {@link SpotClient} に委譲する（検索と同じ 1 リクエスト 1 接続）。
 * - MockSpotServer など共有機能の無いサーバに接続しているときは、
 *   検索結果に spotId が付かないためこのパネルは無効になり、さらに
 *   InputFrame 側がパネルごと非表示にして従来の1カラム画面に戻す
 *   （＝従来のモック開発フローを壊さない）。
 */
public class SharePanel extends JPanel {

    private final SpotClient client;
    private final JTextField nameField = new JTextField("匿名", 6);
    private final JComboBox<String> spotBox = new JComboBox<>();
    private final JTextArea detailArea = new JTextArea(10, 14);   // 基本情報＋今の状況
    private final JTextArea commentArea = new JTextArea(10, 14);  // みんなのコメント
    private final List<SpotResult> spots = new ArrayList<>();     // spotBox と同じ並び
    private final List<JButton> buttons = new ArrayList<>();
    private boolean updatingBox = false;  // setResults 中の選択イベントを無視するため

    public SharePanel(SpotClient client) {
        this.client = client;
        setLayout(new BorderLayout(0, 6));
        setBorder(BorderFactory.createTitledBorder("みんなと共有"));

        // 上段: 名前・スポット選択・操作ボタン（右カラム向けの縦積み）
        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JPanel nameRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        nameRow.add(new JLabel("名前:"));
        nameRow.add(nameField);
        top.add(nameRow);

        JPanel spotRow = new JPanel(new BorderLayout(6, 0));
        spotRow.setBorder(BorderFactory.createEmptyBorder(0, 6, 4, 6));
        spotRow.add(new JLabel("スポット:"), BorderLayout.WEST);
        spotRow.add(spotBox, BorderLayout.CENTER);
        top.add(spotRow);
        // スポットを切り替えたら下段の表示も切り替える
        spotBox.addActionListener(e -> {
            if (!updatingBox && spotBox.isEnabled()) {
                refreshDetail(null);
            }
        });

        JPanel actions = new JPanel(new GridLayout(3, 2, 6, 4));
        actions.setBorder(BorderFactory.createEmptyBorder(0, 6, 4, 6));
        actions.add(button("投票", e -> onFeedback()));
        actions.add(button("コメント", e -> onComment()));
        actions.add(button("混雑報告", e -> onCongestion()));
        actions.add(button("今から行く", e -> onGoing()));
        actions.add(button("行くのをやめる", e -> onGoingCancel()));
        actions.add(button("最新の情報", e -> onRefresh()));
        top.add(actions);
        add(top, BorderLayout.NORTH);

        // 下段: 左=基本情報＋今の状況 / 右=みんなのコメント（残りの高さ全部を使う）
        JPanel info = new JPanel(new GridLayout(1, 2, 6, 0));
        info.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 6));
        info.add(captioned("基本情報", detailArea));
        info.add(captioned("みんなのコメント", commentArea));
        add(info, BorderLayout.CENTER);

        // 右カラムとしての推奨幅（超過分は分割バーの左＝検索側に渡す）
        setPreferredSize(new Dimension(380, 480));

        setResults(List.of());  // 検索前は無効
    }

    /** 見出しラベル付きのスクロールするテキスト表示を作る。 */
    private JPanel captioned(String title, JTextArea area) {
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(FontUtil.getFont(12f));
        JLabel label = new JLabel(title);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 12f));
        JPanel panel = new JPanel(new BorderLayout(0, 2));
        panel.add(label, BorderLayout.NORTH);
        panel.add(new JScrollPane(area), BorderLayout.CENTER);
        return panel;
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
        updatingBox = true;
        spotBox.removeAllItems();
        spots.clear();
        for (SpotResult r : results) {
            if (r.hasSharedInfo()) {
                spots.add(r);
                spotBox.addItem(r.getRank() + "位 " + r.getName());
            }
        }
        updatingBox = false;
        boolean enabled = !spots.isEmpty();
        spotBox.setEnabled(enabled);
        for (JButton b : buttons) {
            b.setEnabled(enabled);
        }
        if (enabled) {
            refreshDetail(null);  // 1位の情報をすぐ表示
        } else {
            detailArea.setText("検索すると使えるようになります"
                    + "（共有機能付きサーバ SpotServer 接続時のみ）。");
            commentArea.setText("");
        }
    }

    // ---------- 各ボタンの処理 ----------

    private void onFeedback() {
        SpotResult spot = selectedSpot();
        if (spot == null) {
            return;
        }
        String[] labels = {"行ってよかった", "空いていた", "混んでいた"};
        String[] kinds = {"good", "empty", "crowded"};
        int i = JOptionPane.showOptionDialog(this, "このスポットの感想を選んでください。", "投票",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, labels, labels[0]);
        if (i < 0) {
            return;
        }
        send(() -> client.sendFeedback(spot.getSpotId(), kinds[i]));
    }

    private void onComment() {
        SpotResult spot = selectedSpot();
        if (spot == null) {
            return;
        }
        String text = JOptionPane.showInputDialog(this,
                "コメント（200文字以内）:", "コメント投稿", JOptionPane.PLAIN_MESSAGE);
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        send(() -> client.sendComment(spot.getSpotId(), userName(), text.trim()));
    }

    private void onCongestion() {
        SpotResult spot = selectedSpot();
        if (spot == null) {
            return;
        }
        String[] labels = {"空いている", "ふつう", "混んでいる"};
        String[] statuses = {"empty", "normal", "crowded"};
        int i = JOptionPane.showOptionDialog(this, "今の混雑状況を選んでください。", "混雑報告",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, labels, labels[0]);
        if (i < 0) {
            return;
        }
        send(() -> client.reportCongestion(spot.getSpotId(), statuses[i], userName()));
    }

    private void onGoing() {
        SpotResult spot = selectedSpot();
        if (spot == null) {
            return;
        }
        send(() -> client.declareGoing(spot.getSpotId(), userName()));
    }

    private void onGoingCancel() {
        send(() -> client.cancelGoing(userName()));
    }

    private void onRefresh() {
        refreshDetail(null);
    }

    // ---------- 共通処理 ----------

    private String userName() {
        return nameField.getText().trim();
    }

    private SpotResult selectedSpot() {
        int i = spotBox.getSelectedIndex();
        return (i >= 0 && i < spots.size()) ? spots.get(i) : null;
    }

    /** 通信 1 回分（IOException を投げられるようにした Supplier）。 */
    private interface Request {
        Map<String, Object> call() throws IOException;
    }

    /**
     * 通信を実行し、成功なら最新状態を取り直して下段の 2 列を書き換える。
     * 失敗（ok:false）ならサーバが返した理由を、接続エラーならダイアログを表示する。
     */
    private void send(Request request) {
        try {
            Map<String, Object> res = request.call();
            if (!SpotClient.isOk(res)) {
                String error = JsonUtil.getString(res, "error");
                refreshDetail("できませんでした: "
                        + (error == null ? "接続先サーバが共有機能に対応していません。" : error));
                return;
            }
            String message = JsonUtil.getString(res, "message");
            refreshDetail(message == null ? "送信しました。" : message);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this,
                    "サーバに接続できませんでした。\n" + ex.getMessage(),
                    "通信エラー", JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * 選択中スポットの最新の共有情報をサーバから取得し、
     * 左列（基本情報＋今の状況）と右列（みんなのコメント）を書き換える。
     * message があれば左列の先頭に 1 行で表示する（操作結果の通知用）。
     */
    @SuppressWarnings("unchecked")
    private void refreshDetail(String message) {
        SpotResult spot = selectedSpot();
        if (spot == null) {
            return;
        }
        StringBuilder left = new StringBuilder();
        if (message != null) {
            left.append("▶ ").append(message).append("\n\n");
        }
        left.append(spot.getRank()).append("位 ").append(spot.getName()).append('\n')
                .append("カテゴリ: ").append(spot.getCategory()).append('\n')
                .append("必要時間: ").append(spot.getRequiredTime()).append("分\n")
                .append("予算: ").append(spot.getBudget()).append("円\n")
                .append("雰囲気: ").append(spot.getAtmosphere()).append('\n')
                .append("おすすめ理由: ").append(spot.getReason()).append('\n');
        StringBuilder right = new StringBuilder();
        try {
            Map<String, Object> info = client.fetchSpotInfo(spot.getSpotId());
            if (SpotClient.isOk(info)) {
                left.append('\n')
                        .append("みんなの声: ")
                        .append(SpotResult.feedbackText((Map<String, Object>) info.get("feedback")))
                        .append('\n')
                        .append("混雑: ")
                        .append(SpotResult.congestionText((Map<String, Object>) info.get("congestion")))
                        .append('\n')
                        .append("今から行く: ")
                        .append(SpotResult.goingText((Map<String, Object>) info.get("going")))
                        .append('\n');
                if (info.get("comments") instanceof List<?> comments && !comments.isEmpty()) {
                    for (Object o : comments) {
                        if (o instanceof Map<?, ?> c) {
                            right.append("「").append(c.get("text"))
                                    .append("」（").append(c.get("user")).append("さん）\n\n");
                        }
                    }
                } else {
                    right.append("（まだコメントはありません）");
                }
            }
        } catch (IOException ex) {
            right.append("（サーバに接続できませんでした）");
        }
        detailArea.setText(left.toString());
        detailArea.setCaretPosition(0);
        commentArea.setText(right.toString());
        commentArea.setCaretPosition(0);
    }
}
