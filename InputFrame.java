import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/**
 * GUI（Swing）版の入力画面。
 *
 * - 空き時間・予算: 数字フィールド（キーボード直接入力）＋フォーカス時に電卓風テンキー（{@link NumericKeypad}）。
 * - カテゴリ・雰囲気・利用形態: 選択肢を常時カード表示し 1 タップで選択（{@link CardSelector}）。
 *
 * 通信部（SpotClient）・入力条件（UserCondition）は CUI と共通。
 *
 * 実行例:
 *   java InputFrame
 *   java InputFrame 90 "カフェ" 2000 "こだわらない" "一人" [host] [port]
 */
public class InputFrame extends JFrame {

    private final NumericField freeTimeField = new NumericField(10, 4);
    private final NumericField budgetField = new NumericField(10, 7);
    private final CardSelector categorySelector = new CardSelector(Choices.CATEGORIES, 3);
    private final CardSelector atmosphereSelector = new CardSelector(Choices.ATMOSPHERES, 3);
    private final CardSelector companionSelector = new CardSelector(Choices.COMPANIONS, 2);
    private final NumericKeypad keypad = new NumericKeypad();
    private final ResultView resultView = new ResultView();
    private final SharePanel sharePanel;
    private final javax.swing.JSplitPane split;
    private final SpotClient client;

    public InputFrame(SpotClient client) {
        super("西早稲田おすすめスポット提案");
        this.client = client;
        this.sharePanel = new SharePanel(client);
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        freeTimeField.setValue(90);
        budgetField.setValue(1000);

        // 数値フィールドに電卓風テンキーを接続（フォーカス時にフォーム内へ表示）
        keypad.attach(freeTimeField);
        keypad.attach(budgetField);

        // 左: 検索フォーム＋検索結果 ／ 右: 共有機能（対応サーバ接続時のみ有効化される）
        JPanel left = new JPanel(new BorderLayout(0, 8));
        left.add(new JScrollPane(buildForm()), BorderLayout.NORTH);
        left.add(resultView, BorderLayout.CENTER);

        split = new javax.swing.JSplitPane(
                javax.swing.JSplitPane.HORIZONTAL_SPLIT, left, sharePanel);
        split.setResizeWeight(0.65);  // 窓を広げた分は主に左（検索側）へ
        split.setDividerSize(8);

        setLayout(new BorderLayout(8, 8));
        add(split, BorderLayout.CENTER);

        setMinimumSize(new Dimension(800, 640));
        pack();
        setLocationRelativeTo(null);
    }

    private JPanel buildForm() {
        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        form.setBackground(Color.WHITE);

        form.add(section("空き時間（分・" + Choices.FREE_TIME_STEP + "分単位）", leftAligned(freeTimeField)));
        form.add(section("予算（円）", leftAligned(budgetField)));
        form.add(keypad);  // 空き時間・予算にフォーカスすると表示される電卓風テンキー
        form.add(section("目的・カテゴリ", categorySelector));
        form.add(section("雰囲気", atmosphereSelector));
        form.add(section("利用形態", companionSelector));

        JButton searchButton = new JButton("検索");
        searchButton.setFont(searchButton.getFont().deriveFont(Font.BOLD, 15f));
        searchButton.setFocusPainted(false);
        searchButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        searchButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        searchButton.addActionListener(e -> onSearch());

        form.add(Box.createVerticalStrut(10));
        form.add(searchButton);
        return form;
    }

    /** ラベル（上）＋本体（下）の 1 区画を作る。縦方向には伸ばさない。 */
    private JComponent section(String labelText, JComponent body) {
        JPanel panel = new JPanel(new BorderLayout(0, 4));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(6, 0, 6, 0));
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel label = new JLabel(labelText);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 13f));
        panel.add(label, BorderLayout.NORTH);
        panel.add(body, BorderLayout.CENTER);

        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, panel.getPreferredSize().height));
        return panel;
    }

    /** 本体を左寄せで配置し、横いっぱいに引き伸ばさないためのラッパ。 */
    private JComponent leftAligned(JComponent comp) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        panel.setOpaque(false);
        panel.add(comp);
        return panel;
    }

    private void onSearch() {
        Integer freeTime = freeTimeField.getValue();
        if (freeTime == null || freeTime <= 0 || freeTime % Choices.FREE_TIME_STEP != 0) {
            JOptionPane.showMessageDialog(this,
                    "空き時間は " + Choices.FREE_TIME_STEP + " 分単位の正の整数で入力してください。",
                    "入力エラー", JOptionPane.WARNING_MESSAGE);
            return;
        }
        Integer budget = budgetField.getValue();
        if (budget == null || budget < 0) {
            JOptionPane.showMessageDialog(this,
                    "予算は 0 以上の整数で入力してください。",
                    "入力エラー", JOptionPane.WARNING_MESSAGE);
            return;
        }

        UserCondition condition = new UserCondition(
                freeTime,
                categorySelector.getSelected(),
                budget,
                atmosphereSelector.getSelected(),
                companionSelector.getSelected());
        try {
            List<SpotResult> results = client.recommend(condition);
            resultView.show(results);
            sharePanel.setResults(results);  // 共有機能のスポット選択肢を更新
            if (!results.isEmpty()) {
                // 共有機能の無いサーバ（モック等）なら右パネルを隠し、従来の1カラム画面に戻す
                updateShareVisibility(results.get(0).hasSharedInfo());
            }
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this,
                    "サーバに接続できませんでした。\n"
                    + "サーバ（SpotServer または MockSpotServer）を起動しているか確認してください。\n\n"
                    + ex.getMessage(),
                    "通信エラー", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** 右の共有パネルの表示・非表示を切り替える（接続先サーバの対応で自動判定）。 */
    private void updateShareVisibility(boolean shared) {
        if (sharePanel.isVisible() == shared) {
            return;
        }
        sharePanel.setVisible(shared);
        split.setDividerSize(shared ? 8 : 0);
        if (shared) {
            split.resetToPreferredSizes();
        }
    }

    /** 指定された条件をフォームに反映し、そのまま検索を実行する（コマンドライン起動用）。 */
    public void applyCondition(UserCondition condition) {
        freeTimeField.setValue(condition.getFreeTime());
        budgetField.setValue(condition.getBudget());
        categorySelector.setSelected(condition.getCategory());
        atmosphereSelector.setSelected(condition.getAtmosphere());
        companionSelector.setSelected(condition.getCompanion());
        onSearch();
    }

    public static void main(String[] args) {
        String host = SpotClient.DEFAULT_HOST;
        int port = SpotClient.DEFAULT_PORT;
        UserCondition preset = null;

        if (args.length == 5 || args.length == 7) {
            preset = parseCondition(args);
            if (args.length == 7) {
                host = args[5];
                port = Integer.parseInt(args[6]);
            }
        } else if (args.length != 0) {
            printUsageAndExit();
        }

        FontUtil.applyJapaneseFont();  // 日本語フォントを Swing 全体に適用（文字化け対策）
        SpotClient client = new SpotClient(host, port);
        final UserCondition presetCondition = preset;
        SwingUtilities.invokeLater(() -> {
            InputFrame frame = new InputFrame(client);
            frame.setVisible(true);
            if (presetCondition != null) {
                frame.applyCondition(presetCondition);  // 引数指定時は自動で検索まで実行
            }
        });
    }

    /** コマンドライン引数（5項目）を検証して UserCondition を組み立てる。 */
    private static UserCondition parseCondition(String[] args) {
        int freeTime = parseFreeTime(args[0]);
        String category = requireChoice("カテゴリ", args[1], Choices.CATEGORIES);
        int budget = parseBudget(args[2]);
        String atmosphere = requireChoice("雰囲気", args[3], Choices.ATMOSPHERES);
        String companion = requireChoice("利用形態", args[4], Choices.COMPANIONS);
        return new UserCondition(freeTime, category, budget, atmosphere, companion);
    }

    private static int parseFreeTime(String s) {
        int v;
        try {
            v = Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return errorExit("空き時間は整数で指定してください: " + s);
        }
        if (v <= 0 || v % Choices.FREE_TIME_STEP != 0) {
            return errorExit("空き時間は " + Choices.FREE_TIME_STEP
                    + " 分単位の正の整数で指定してください: " + s);
        }
        return v;
    }

    private static int parseBudget(String s) {
        int v;
        try {
            v = Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return errorExit("予算は整数で指定してください: " + s);
        }
        if (v < 0) {
            return errorExit("予算は 0 以上で指定してください: " + s);
        }
        return v;
    }

    private static String requireChoice(String label, String value, String[] options) {
        if (Arrays.asList(options).contains(value)) {
            return value;
        }
        System.err.println(label + " は次のいずれかで指定してください: " + String.join(" / ", options));
        System.err.println("指定された値: " + value);
        System.exit(1);
        return null;  // 到達しない
    }

    private static int errorExit(String message) {
        System.err.println(message);
        System.exit(1);
        return -1;  // 到達しない
    }

    private static void printUsageAndExit() {
        System.err.println("使い方:");
        System.err.println("  java InputFrame");
        System.err.println("  java InputFrame <空き時間> <カテゴリ> <予算> <雰囲気> <利用形態> [host] [port]");
        System.err.println("例:");
        System.err.println("  java InputFrame 90 \"カフェ\" 2000 \"こだわらない\" \"一人\"");
        System.exit(1);
    }
}
