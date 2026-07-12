import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JPanel;
import javax.swing.JToggleButton;

/**
 * 選択肢をカード（ボタン）のグリッドで常時表示し、1 タップで 1 つを選ぶ単一選択コンポーネント。
 * 選択中のカードは枠線と背景色でハイライトする。
 * ドロップダウン（JComboBox）の置き換えとして用いる。
 */
public class CardSelector extends JPanel {

    private static final Color SELECTED_BORDER = new Color(0x3F51B5);
    private static final Color SELECTED_BG = new Color(0xE8EAF6);
    private static final Color NORMAL_BORDER = new Color(0xCFCFCF);
    private static final Color HOVER_BG = new Color(0xF5F5F5);

    private final String[] options;
    private final List<JToggleButton> buttons = new ArrayList<>();
    private final ButtonGroup group = new ButtonGroup();

    /**
     * @param options 選択肢（表示テキスト兼、選択値）
     * @param columns 列数
     */
    public CardSelector(String[] options, int columns) {
        this.options = options.clone();
        setLayout(new GridLayout(0, columns, 6, 4));
        setOpaque(false);

        // ラベルが長く2行に折り返す選択肢（例: 娯楽）を含むグループだけ2行分の高さにする
        boolean twoLines = false;
        for (String option : this.options) {
            if (option.length() >= 9) {
                twoLines = true;
                break;
            }
        }
        for (String option : this.options) {
            JToggleButton button = createCard(option, twoLines);
            group.add(button);
            buttons.add(button);
            add(button);
        }
        if (!buttons.isEmpty()) {
            buttons.get(0).setSelected(true);
        }
        restyle();
    }

    private JToggleButton createCard(String option, boolean twoLines) {
        // 長いラベルでも折り返せるよう HTML 中央寄せにする
        JToggleButton button = new JToggleButton("<html><center>" + option + "</center></html>");
        button.setFocusPainted(false);
        button.setContentAreaFilled(true);
        button.setOpaque(true);
        // 高さは文字の1.5倍程度に詰める（折り返すラベルがあるグループは2行分）
        button.setPreferredSize(new Dimension(120, twoLines ? 42 : 28));
        button.addItemListener(e -> restyle());
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (!button.isSelected()) {
                    button.setBackground(HOVER_BG);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (!button.isSelected()) {
                    button.setBackground(Color.WHITE);
                }
            }
        });
        return button;
    }

    private void restyle() {
        for (JToggleButton button : buttons) {
            if (button.isSelected()) {
                button.setBackground(SELECTED_BG);
                button.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(SELECTED_BORDER, 2),
                        BorderFactory.createEmptyBorder(1, 9, 1, 9)));
            } else {
                button.setBackground(Color.WHITE);
                button.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(NORMAL_BORDER, 1),
                        BorderFactory.createEmptyBorder(2, 10, 2, 10)));
            }
        }
    }

    /** 選択中の値を返す。未選択なら null。 */
    public String getSelected() {
        for (int i = 0; i < buttons.size(); i++) {
            if (buttons.get(i).isSelected()) {
                return options[i];
            }
        }
        return null;
    }

    /** 指定した値を選択状態にする。一致する選択肢が無ければ何もしない。 */
    public void setSelected(String option) {
        for (int i = 0; i < options.length; i++) {
            if (options[i].equals(option)) {
                buttons.get(i).setSelected(true);
                break;
            }
        }
        restyle();
    }
}
