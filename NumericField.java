import javax.swing.JTextField;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;

/**
 * 数字だけを入力できるテキストフィールド。
 * キーボードからの直接入力に加え、{@link NumericKeypad} からの入力先にもなる。
 * 入力できる桁数の上限を指定できる。
 */
public class NumericField extends JTextField {

    public NumericField(int columns, int maxDigits) {
        super(columns);
        setHorizontalAlignment(RIGHT);
        ((AbstractDocument) getDocument()).setDocumentFilter(new DigitFilter(maxDigits));
    }

    /** 整数値を設定する。 */
    public void setValue(int value) {
        setText(Integer.toString(value));
    }

    /** 現在の値を返す。空または数値でない場合は null。 */
    public Integer getValue() {
        String text = getText().trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 数字以外を弾き、桁数上限を超える入力を抑制するフィルタ。 */
    private static final class DigitFilter extends DocumentFilter {
        private final int maxDigits;

        DigitFilter(int maxDigits) {
            this.maxDigits = maxDigits;
        }

        @Override
        public void insertString(FilterBypass fb, int offset, String text, AttributeSet attr)
                throws BadLocationException {
            replace(fb, offset, 0, text, attr);
        }

        @Override
        public void replace(FilterBypass fb, int offset, int length, String text, AttributeSet attr)
                throws BadLocationException {
            if (text == null) {
                return;
            }
            StringBuilder digits = new StringBuilder();
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c >= '0' && c <= '9') {
                    digits.append(c);
                }
            }
            int remaining = maxDigits - (fb.getDocument().getLength() - length);
            if (remaining <= 0) {
                return;
            }
            if (digits.length() > remaining) {
                digits.setLength(remaining);
            }
            fb.replace(offset, length, digits.toString(), attr);
        }
    }
}
