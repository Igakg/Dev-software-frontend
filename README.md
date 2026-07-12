# フロントエンド（クライアント側）実装 — 作業ディレクトリ

西早稲田おすすめスポット提案アプリの **クライアント側（2人目担当）** の実装。
UI（CUI / GUI）と通信部（SpotClient）を分離し、同じ通信部・入力条件を両 UI で使い回す。
動作確認用に簡易モックサーバを同梱。

> ## 共有機能拡張（`share-features` ブランチ・サーバ担当からの提案パッチ）
>
> 本番サーバ（SpotServer）が対応した共有機能（**投票・コメント・混雑報告・「今から行く」**）を、
> このフロントエンドの画面からも使えるようにする拡張。`main` は無変更で温存してある。
>
> **変更内容**（元の設計を崩さないよう、通信は従来どおり「1リクエスト1接続」のまま）:
>
> | ファイル | 変更 |
> |---|---|
> | `SharePanel.java` | **新規**。画面下部の「みんなと共有」パネル（名前欄・スポット選択・操作ボタン6つ） |
> | `SpotClient.java` | `"type"` 付きメッセージを送るメソッドを追加（sendFeedback / sendComment / reportCongestion / declareGoing / cancelGoing / fetchSpotInfo） |
> | `SpotResult.java` | サーバが検索結果に付けてくる共有情報（spotId・投票集計・コメント・混雑・行く人数）を受け取り、表示に追記 |
> | `InputFrame.java` | SharePanel を画面下部に組み込み（4行の変更のみ） |
>
> **後方互換**: MockSpotServer など共有機能の無いサーバに接続した場合、検索結果に
> `spotId` が付かないことを合図に**右パネルごと自動で隠れ、従来どおりの1カラム画面になる**
> （結果一覧も従来の詳細表示のまま）。ConsoleUI・MockSpotServer は無変更。
>
> **動かし方**: サーバ側リポジトリ（Sphooo-jpn/Dev-software-server の `v6` ブランチ）の
> `SpotServer` を起動して、いつもどおり `java InputFrame` で接続するだけ。
> 検索すると下部の「みんなと共有」が有効になる。プロトコルの仕様（送受信 JSON の全型）は
> サーバ側 README の表を参照。

## クラス構成

| ファイル | 役割 |
|---|---|
| `UserCondition.java` | ユーザー入力条件（5項目）＋送信 JSON 生成 |
| `SpotResult.java` | 受信結果 1 件＋表示整形 |
| `JsonUtil.java` | 依存ライブラリ不要の JSON 生成・解析（共通部） |
| `SpotClient.java` | ソケット通信（送受信のみ・UI 非依存） |
| `Choices.java` | 入力選択肢の定数（一元管理） |
| `ConsoleUI.java` | CUI（ターミナル）版 UI・`main` |
| `InputFrame.java` / `ResultView.java` | GUI（Swing）版 UI・`main` は InputFrame |
| `NumericField.java` | 数字のみ入力できるテキストフィールド（GUI 部品） |
| `NumericKeypad.java` | 空き時間・予算用の電卓風テンキー（GUI 部品） |
| `CardSelector.java` | 選択肢を 1 タップで選ぶカードグリッド（GUI 部品） |
| `FontUtil.java` | GUI の日本語フォント適用（文字化け対策） |
| `MockSpotServer.java` | 動作確認用の簡易サーバ（本番では別担当のサーバに置換） |

## 入力 5 項目

| キー | 内容 | 型 | 制約 |
|---|---|---|---|
| `freeTime` | 空き時間（分） | int | 正・10分単位 |
| `category` | 目的・カテゴリ | String | カフェ／食事／勉強・作業／散歩／買い物／娯楽（カラオケ・ゲーム等） |
| `budget` | 予算（円） | int | 0 以上 |
| `atmosphere` | 雰囲気 | String | 静か／にぎやか／こだわらない |
| `companion` | 利用形態 | String | 一人／友達と |

## 通信フォーマット（JSON・各 1 行）

送信（クライアント → サーバ）:

```json
{"freeTime":90,"category":"カフェ","budget":1000,"atmosphere":"静か","companion":"一人"}
```

受信（サーバ → クライアント）:

```json
{"results":[{"rank":1,"name":"…","score":90,"category":"…","requiredTime":56,"budget":600,"atmosphere":"静か","reason":"…"}]}
```

文字コードは送受信とも UTF-8。`readLine()` ベースのため改行を含まない 1 行で送る。

## ビルドと実行

```bash
# コンパイル
javac -encoding UTF-8 *.java
```

> **注意:** `MockSpotServer`（サーバ）は接続を待ち受け続けるため、起動したターミナルは
> そのまま占有され、続けて 2-a〜2-c のコマンドは打てない。次のどちらかの方法をとる。

### 方法A: サーバとクライアントを別ターミナルで動かす（最も簡単）

```bash
# ターミナル1: サーバを起動（このターミナルは占有されたままでよい）
java MockSpotServer          # ポート 8080（引数で変更可: java MockSpotServer 8099）

# ターミナル2: クライアントを実行
# 2-a) CUI
java ConsoleUI               # 既定 localhost:8080（java ConsoleUI <host> <port> で変更可）
# 2-b) GUI（空フォームで手入力）
java InputFrame
# 2-c) GUI（条件指定で自動検索）
java InputFrame 90 "カフェ" 2000 "こだわらない" "一人"
```

### 方法B: 同じターミナルでサーバをバックグラウンド実行する

```bash
# サーバを「&」でバックグラウンド起動（ログはファイルへ逃がし、プロンプトをすぐ戻す）
java MockSpotServer > mock.log 2>&1 &

# 同じターミナルでクライアントを実行できる
java ConsoleUI
java InputFrame 90 "カフェ" 2000 "こだわらない" "一人"

# サーバのログを見たいとき（終了は Ctrl+C。サーバ自体は止まらない）
tail -f mock.log

# サーバを止める（jobs で番号確認 → kill。PID 指定でも可）
jobs
kill %1
```

- `&` を付けないと、サーバを Ctrl+C で止めるまでそのターミナルは使えない。
- `> mock.log 2>&1` を省くと、サーバの受信/送信ログが端末に混ざって表示される（動作はする）。
- 引数（2-c）: `<空き時間> <カテゴリ> <予算> <雰囲気> <利用形態> [host] [port]`
  - カテゴリ / 雰囲気 / 利用形態 は `Choices.java` の選択肢から指定。
  - 空き時間は 10 分単位の正の整数、予算は 0 以上。
  - host / port を変える場合は末尾に付与: `java InputFrame 90 "カフェ" 1000 "静か" "一人" localhost 8099`

本番ではサーバ担当（3人目）の `SpotServer` を起動すれば、`MockSpotServer` の代わりに
同じプロトコルで接続できる。

## GUI の操作

- **空き時間・予算**: 入力欄を選択（フォーカス）すると、すぐ下に電卓風テンキー（7〜9 / 4〜6 / 1〜3 / 0 / 00 / ←）がフォーム内に現れ、タップで入力できる（2 つの数値欄で共用）。キーボードからの直接入力も併用可。数字以外は入力できない。数値以外へフォーカスを移すとテンキーは隠れる。
- **カテゴリ・雰囲気・利用形態**: 選択肢を常時カード表示し、1 タップで選択（選択中は枠線と背景でハイライト）。
- 「検索」を押すと、現在の入力でサーバへ問い合わせ、結果を下部に表示する。入力が不正なときはダイアログで知らせる。

## 備考

- `JsonUtil` はサーバ／推薦ロジック担当も流用できる共通部（外部 jar 不要）。
- 選択肢の値はデータ作成担当（1人目）の表記に合わせて `Choices.java` を調整する。
