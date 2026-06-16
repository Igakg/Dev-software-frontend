import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.text.BadLocationException;

/**
 * 数値フィールド用の電卓風テンキー（フォーム内に埋め込むインライン方式）。
 *
 * 独立ウィンドウ（ポップアップ）にすると環境によっては表示されないことがあるため、
 * 通常の子コンポーネント（JPanel）として配置する。
 * 接続した数値フィールドにフォーカスが当たると表示され、数値以外へ移ると隠れる。
 * ボタンはフォーカスを受け取らない設定なので、押してもフィールドのフォーカスは外れず、
 * キーボードからの直接入力も併用できる。
 */
public class NumericKeypad extends JPanel {

    private JTextField target;

    public NumericKeypad() {
        setLayout(new GridLayout(0, 3, 4, 4));
        setOpaque(false);
        setAlignmentX(Component.LEFT_ALIGNMENT);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xBDBDBD)),
                BorderFactory.createEmptyBorder(6, 6, 6, 6)));

        String[] keys = {"7", "8", "9", "4", "5", "6", "1", "2", "3", "0", "00", "←"};
        for (String key : keys) {
            JButton button = new JButton(key);
            button.setFocusable(false);  // フィールドのフォーカスを奪わない
            button.setFont(button.getFont().deriveFont(Font.BOLD, 16f));
            button.setPreferredSize(new Dimension(56, 44));
            button.addActionListener(e -> onKey(key));
            add(button);
        }
        setVisible(false);  // 数値フィールドにフォーカスが当たるまで非表示
    }

    /** BoxLayout 内で縦に引き伸ばされないようにする。 */
    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    /** 数値フィールドにテンキーを接続する。 */
    public void attach(JTextField field) {
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                target = field;
                setKeypadVisible(true);
            }

            @Override
            public void focusLost(FocusEvent e) {
                // 別の数値フィールドへ移った場合は、そちらの focusGained が再表示する
                if (!(e.getOppositeComponent() instanceof NumericField)) {
                    setKeypadVisible(false);
                }
            }
        });
    }

    private void setKeypadVisible(boolean visible) {
        if (isVisible() == visible) {
            return;
        }
        setVisible(visible);
        Container parent = getParent();
        if (parent != null) {
            parent.revalidate();
            parent.repaint();
        }
    }

    private void onKey(String key) {
        if (target == null) {
            return;
        }
        if ("←".equals(key)) {
            int caret = target.getCaretPosition();
            if (caret > 0) {
                try {
                    target.getDocument().remove(caret - 1, 1);
                } catch (BadLocationException ignored) {
                    // 何もしない
                }
            }
        } else {
            target.replaceSelection(key);  // 数字フィルタを通って挿入される
        }
    }
}
