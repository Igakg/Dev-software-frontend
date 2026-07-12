# Web 版クライアント（ブラウザ UI）

ブラウザで動く UI（HTML/CSS/JavaScript）と、本番サーバ `SpotServer` を
**Java のソケット通信**でつなぐ構成。ブラウザの JavaScript は生の TCP を開けないため、
薄い橋渡し役 `WebBridgeServer`（Java・JDK 標準のみ）を経由する。

```
ブラウザ (web/index.html, style.css, app.js)
   │  HTTP / SSE
   ▼
WebBridgeServer.java  ── SpotClient（java.net.Socket）──▶ SpotServer (port 8080)
```

ブリッジがやることは 3 つだけ：静的ファイル配信／API 中継（中で `SpotClient` を呼ぶ）／
watch の SSE 中継。ロジックは一切持たない。

## 起動手順

**① サーバ（別担当の Dev-software-server）を起動**
```bash
cd ../Dev-software-server
javac -encoding UTF-8 *.java
java SpotServer
```
※ 混雑報告・投票・コメント・今の状況の共有は本番 `SpotServer` の機能。
`MockSpotServer` は検索のみ対応で、これらの機能は動かない。

**② ブリッジ＋ UI を起動（このディレクトリの 1 つ上、frontend 直下で）**
```bash
cd ../Dev-software-frontend       # web/ がある場所
javac -encoding UTF-8 *.java
java WebBridgeServer               # Web=8090 / Spot=localhost:8080
```
接続先を変えるとき：`java WebBridgeServer <Webポート> <Spotホスト> <Spotポート>`

**③ ブラウザで開く**
```
http://localhost:8090
```

## 使い方

1. 左で条件（空き時間・予算・目的・雰囲気・だれと）を選び「この条件で探す」。
2. 右に上位 3 件が出る。各カードの時間バーで「必要時間」と「空きコマの余り」が見える。
3. カードの「この場所で ▾」から機能を選ぶ：
   - **混雑を報告する** … 空いている／普通／混んでいる
   - **今の状況を共有する** … 見守り（誰かの報告がリアルタイムで届く）／今から行く
   - **行ってみた感想を投票** … 行ってよかった／空いていた／混んでいた
   - **みんなの声に参加する** … コメントの投稿・閲覧

共有・投票・コメントには表示名を使う（初回にニックネームを一度だけ入力）。
