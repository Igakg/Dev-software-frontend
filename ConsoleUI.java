import java.io.IOException;
import java.util.List;
import java.util.Scanner;

/**
 * ターミナル（CUI）版の UI。
 * 標準入力で 5 項目を収集し、SpotClient 経由で結果を取得して表示する。
 * 通信部（SpotClient）と入力条件（UserCondition）は GUI と共通。
 *
 * 実行例: java ConsoleUI [host] [port]
 */
public class ConsoleUI {

    private final Scanner scanner = new Scanner(System.in);

    public static void main(String[] args) {
        String host = SpotClient.DEFAULT_HOST;
        int port = SpotClient.DEFAULT_PORT;
        if (args.length >= 1) {
            host = args[0];
        }
        if (args.length >= 2) {
            port = Integer.parseInt(args[1]);
        }
        new ConsoleUI().run(host, port);
    }

    private void run(String host, int port) {
        System.out.println("=== 西早稲田おすすめスポット提案（CUI） ===");
        UserCondition condition = inputCondition();
        SpotClient client = new SpotClient(host, port);
        try {
            List<SpotResult> results = client.recommend(condition);
            printResults(results);
        } catch (IOException e) {
            System.out.println();
            System.out.println("サーバに接続できませんでした: " + e.getMessage());
            System.out.println("（MockSpotServer を起動しているか確認してください）");
        }
    }

    private UserCondition inputCondition() {
        int freeTime = readFreeTime();
        String category = readChoice("目的・カテゴリ", Choices.CATEGORIES);
        int budget = readBudget();
        String atmosphere = readChoice("雰囲気", Choices.ATMOSPHERES);
        String companion = readChoice("利用形態", Choices.COMPANIONS);
        return new UserCondition(freeTime, category, budget, atmosphere, companion);
    }

    private int readFreeTime() {
        while (true) {
            System.out.print("空き時間（分・" + Choices.FREE_TIME_STEP + "分単位）: ");
            String s = scanner.nextLine().trim();
            try {
                int v = Integer.parseInt(s);
                if (v > 0 && v % Choices.FREE_TIME_STEP == 0) {
                    return v;
                }
            } catch (NumberFormatException ignored) {
                // 下のメッセージで再入力を促す
            }
            System.out.println("→ " + Choices.FREE_TIME_STEP + "分単位の正の整数で入力してください。");
        }
    }

    private int readBudget() {
        while (true) {
            System.out.print("予算（円）: ");
            String s = scanner.nextLine().trim();
            try {
                int v = Integer.parseInt(s);
                if (v >= 0) {
                    return v;
                }
            } catch (NumberFormatException ignored) {
                // 下のメッセージで再入力を促す
            }
            System.out.println("→ 0 以上の整数で入力してください。");
        }
    }

    private String readChoice(String label, String[] options) {
        while (true) {
            System.out.println(label + "を選んでください:");
            for (int i = 0; i < options.length; i++) {
                System.out.printf("  %d) %s%n", i + 1, options[i]);
            }
            System.out.print("番号: ");
            String s = scanner.nextLine().trim();
            try {
                int idx = Integer.parseInt(s);
                if (idx >= 1 && idx <= options.length) {
                    return options[idx - 1];
                }
            } catch (NumberFormatException ignored) {
                // 下のメッセージで再入力を促す
            }
            System.out.println("→ 1〜" + options.length + " の番号で入力してください。");
        }
    }

    private void printResults(List<SpotResult> results) {
        System.out.println();
        if (results.isEmpty()) {
            System.out.println("条件に合うスポットが見つかりませんでした。");
            return;
        }
        System.out.println("=== おすすめランキング ===");
        for (SpotResult r : results) {
            System.out.println(r.toDisplayString());
            System.out.println();
        }
    }
}
