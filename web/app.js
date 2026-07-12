"use strict";

/* =========================================================
   西早稲田 空きコマスポット — 画面ロジック
   通信はすべて WebBridgeServer 経由（ブリッジが Java のソケットで SpotServer と通信）。
   ========================================================= */

// サーバ（Choices.java）と一致させる選択肢
const CATEGORIES  = ["カフェ", "食事", "勉強・作業", "散歩", "買い物", "娯楽（カラオケ・ゲーム等）"];
const ATMOSPHERES = ["静か", "にぎやか", "こだわらない"];
const COMPANIONS  = ["一人", "友達と"];

// 混雑ステータス（server: empty / normal / crowded / unknown）
const CONGESTION = {
  empty:   { label: "空いています", cls: "is-vacant" },
  normal:  { label: "普通です",     cls: "is-normal" },
  crowded: { label: "混んでいます", cls: "is-crowded" },
  unknown: { label: "情報なし",     cls: "is-unknown" },
};

const $ = (sel, root = document) => root.querySelector(sel);

let lastFreeTime = 90; // 直近の検索で使った空き時間（時間バーの基準）

// ---------- 起動 ----------
document.addEventListener("DOMContentLoaded", () => {
  buildChips("category", CATEGORIES, "勉強・作業");
  buildChips("atmosphere", ATMOSPHERES, "こだわらない");
  buildChips("companion", COMPANIONS, "一人");
  updateFreebar();

  $("#freeTime").addEventListener("input", updateFreebar);
  $("#search-form").addEventListener("submit", onSearch);
});

// ---------- チップ（単一選択） ----------
function buildChips(groupId, values, initial) {
  const group = document.getElementById(groupId);
  values.forEach((v) => {
    const b = document.createElement("button");
    b.type = "button";
    b.className = "chip";
    b.textContent = v;
    b.dataset.value = v;
    b.setAttribute("aria-pressed", String(v === initial));
    b.addEventListener("click", () => {
      group.querySelectorAll(".chip").forEach((c) => c.setAttribute("aria-pressed", "false"));
      b.setAttribute("aria-pressed", "true");
    });
    group.appendChild(b);
  });
}

function selectedChip(groupId) {
  const el = document.querySelector(`#${groupId} .chip[aria-pressed="true"]`);
  return el ? el.dataset.value : null;
}

// ---------- 空きコマ時間バー ----------
function updateFreebar() {
  const v = Math.max(0, parseInt($("#freeTime").value, 10) || 0);
  // 30〜180分を 0.35〜1.0 倍にマップして視覚的な長さに
  const scale = Math.min(1, Math.max(0.28, v / 180));
  $("#freebar .freebar__fill").style.transform = `scaleX(${scale})`;
}

// ---------- 検索 ----------
async function onSearch(e) {
  e.preventDefault();
  const freeTime = parseInt($("#freeTime").value, 10);
  const budget = parseInt($("#budget").value, 10);
  if (!freeTime || freeTime <= 0 || freeTime % 10 !== 0) {
    return toast("空き時間は 10 分単位の正の整数で入力してください。", true);
  }
  if (isNaN(budget) || budget < 0) {
    return toast("予算は 0 以上の整数で入力してください。", true);
  }

  const payload = {
    freeTime,
    category: selectedChip("category"),
    budget,
    atmosphere: selectedChip("atmosphere"),
    companion: selectedChip("companion"),
  };

  const btn = $(".search-btn");
  btn.disabled = true;
  $("#results-hint").textContent = "探しています…";
  try {
    const data = await postJson("/api/recommend", payload);
    lastFreeTime = freeTime;
    renderResults(data.results || []);
  } catch (err) {
    $("#results-hint").textContent = "";
    renderEmpty(err.message);
    toast(err.message, true);
  } finally {
    btn.disabled = false;
  }
}

// ---------- 結果描画 ----------
function renderResults(results) {
  const list = $("#result-list");
  list.innerHTML = "";
  if (!results.length) {
    $("#results-hint").textContent = "";
    renderEmpty("条件に合うスポットが見つかりませんでした。空き時間や予算を広げてみてください。");
    return;
  }
  $("#results-hint").textContent = `空きコマ ${lastFreeTime} 分に収まる ${results.length} 件`;
  results.forEach((r) => list.appendChild(renderCard(r)));
}

function renderEmpty(message) {
  const list = $("#result-list");
  list.innerHTML = "";
  const div = document.createElement("div");
  div.className = "empty";
  div.textContent = message || "結果がありません。";
  list.appendChild(div);
}

function renderCard(r) {
  const tpl = $("#card-tpl").content.cloneNode(true);
  const card = $(".card", tpl);
  card.dataset.spotId = r.spotId || "";
  card.dataset.spotName = r.name || "";

  $(".card__rank", card).textContent = r.rank;
  $(".card__name", card).textContent = r.name;
  $(".score-num", card).textContent = r.score;

  // 時間バー
  const need = Number(r.requiredTime) || 0;
  const free = lastFreeTime || need || 1;
  const needPct = Math.min(100, Math.round((need / free) * 100));
  const left = Math.max(0, free - need);
  const timebar = $(".timebar", card);
  $(".timebar__need", timebar).style.width = needPct + "%";
  $(".timebar__label", timebar).textContent = `必要 ${need}分`;
  $(".timebar__leftlabel", timebar).textContent = left > 0 ? `余り ${left}分` : "ぴったり";
  if (need > free) timebar.classList.add("is-over");

  // 事実
  $(".f-category", card).textContent = r.category || "-";
  $(".f-time", card).textContent = `${need}分（往復＋滞在）`;
  $(".f-budget", card).textContent = Number(r.budget) > 0 ? `〜${r.budget}円` : "無料";
  $(".f-atmo", card).textContent = r.atmosphere || "-";
  $(".card__reason", card).textContent = r.reason || "";

  // 現状サマリ
  updateCongestionPill(card, r.congestion);
  updateGoingPill(card, r.going);
  updateVotesPill(card, r.feedback);

  // プルダウン
  const select = $(".do__select", card);
  const panel = $(".do__panel", card);
  select.addEventListener("change", () => openFeature(card, select.value, panel, r));

  return card;
}

// ---------- 現状サマリの pill ----------
function updateCongestionPill(card, congestion) {
  const pill = $(".pill--congestion", card);
  const key = (congestion && congestion.status) || "unknown";
  const info = CONGESTION[key] || CONGESTION.unknown;
  pill.className = "pill pill--congestion " + info.cls;
  let text = "混雑：" + info.label;
  if (congestion && typeof congestion.minutesAgo === "number") {
    text += `（${congestion.minutesAgo}分前）`;
  }
  pill.textContent = text;
  pill.hidden = false;
}

function updateGoingPill(card, going) {
  const pill = $(".pill--going", card);
  const count = going && going.count ? going.count : 0;
  if (count > 0) {
    pill.textContent = `今から向かう人 ${count}人`;
    pill.hidden = false;
  } else {
    pill.hidden = true;
  }
}

function updateVotesPill(card, feedback) {
  const pill = $(".pill--votes", card);
  if (!feedback) { pill.hidden = true; return; }
  const g = feedback.good || 0, e = feedback.empty || 0, c = feedback.crowded || 0;
  if (g + e + c === 0) { pill.hidden = true; return; }
  pill.textContent = `感想 良${g}・空${e}・混${c}`;
  pill.hidden = false;
}

// ---------- プルダウンで選んだ機能のパネル ----------
function openFeature(card, value, panel, r) {
  // 別機能へ切り替えるときは既存のウォッチを止める
  stopWatch(card);
  panel.innerHTML = "";
  if (!value) { panel.hidden = true; return; }

  if (value === "congestion")   buildCongestion(card, panel);
  else if (value === "share")   buildShare(card, panel);
  else if (value === "feedback") buildFeedback(card, panel);
  else if (value === "voice")   buildVoice(card, panel, r);

  panel.hidden = false;
}

// 混雑を報告する
function buildCongestion(card, panel) {
  const block = blockEl("いま、どのくらい混んでる？");
  const row = rowEl();
  [["empty", "空いている", "act--vacant"],
   ["normal", "普通", "act--normal"],
   ["crowded", "混んでいる", "act--crowded"]].forEach(([status, label, cls]) => {
    row.appendChild(actionBtn(label, cls, async (btn) => {
      const res = await sendAction({ type: "congestion", spotId: card.dataset.spotId,
        status, user: getUserName() });
      updateCongestionPill(card, res.congestion);
      toast(`「${label}」で報告しました。`);
    }));
  });
  block.appendChild(row);
  panel.appendChild(block);
}

// 今の状況を共有する（ウォッチ ＋ 今から行く）
function buildShare(card, panel) {
  // この場所を見守る（ウォッチ）
  const watchBlock = blockEl("この場所を見守る");
  const watchNote = noteEl("見守ると、だれかが混雑を報告するたびに通知が届きます。");
  const watchBtn = actionBtn("見守りを始める", "act--enji", null);
  watchBtn.addEventListener("click", () => {
    if (card._watchEs) stopWatch(card, watchBtn);
    else startWatch(card, watchBtn);
  });
  watchBlock.append(rowEl(watchBtn), watchNote);

  // 行き先の共有（今から行く）
  const goBlock = blockEl("行き先を共有する");
  const goNote = noteEl("「今から行く」と、向かっている人数がみんなに共有されます（30分で自動解除）。");
  const goRow = rowEl();
  goRow.appendChild(actionBtn("今から行く", "act--enji", async () => {
    const res = await sendAction({ type: "going", spotId: card.dataset.spotId, user: getUserName() });
    updateGoingPill(card, res.going);
    toast(res.message || "「今から行く」を共有しました。");
  }));
  goRow.appendChild(actionBtn("やっぱりやめる", "act--ghost", async () => {
    const res = await sendAction({ type: "goingCancel", user: getUserName() });
    updateGoingPill(card, { count: 0 });
    toast(res.message || "「今から行く」を取り消しました。");
  }));
  goBlock.append(goRow, goNote);

  panel.append(watchBlock, goBlock);
}

function startWatch(card, btn) {
  const spotId = card.dataset.spotId;
  const es = new EventSource(`/api/watch?spotId=${encodeURIComponent(spotId)}`);
  card._watchEs = es;
  btn.textContent = "見守りを停止";
  btn.setAttribute("aria-pressed", "true");

  es.onmessage = (ev) => {
    let msg;
    try { msg = JSON.parse(ev.data); } catch { return; }
    if (msg.type === "congestionUpdate") {
      updateCongestionPill(card, { status: msg.status, minutesAgo: 0 });
      toast(`${msg.name}：${(CONGESTION[msg.status] || CONGESTION.unknown).label}（${msg.user || "匿名"}さんの報告）`);
    } else if (msg.congestion) {
      updateCongestionPill(card, msg.congestion); // 見守り開始時の現在値
    } else if (msg.ok === false) {
      toast(msg.error || "見守りを開始できませんでした。", true);
      stopWatch(card, btn);
    }
  };
  es.onerror = () => {
    // 接続が切れたら停止表示に戻す
    stopWatch(card, btn);
  };
  toast("見守りを始めました。");
}

function stopWatch(card, btn) {
  if (card._watchEs) {
    card._watchEs.close();
    card._watchEs = null;
  }
  if (btn) {
    btn.textContent = "見守りを始める";
    btn.setAttribute("aria-pressed", "false");
  }
}

// 行ってみた感想を投票
function buildFeedback(card, panel) {
  const block = blockEl("行ってみて、どうだった？");
  const row = rowEl();
  [["good", "行ってよかった", "act--enji"],
   ["empty", "空いていた", "act--vacant"],
   ["crowded", "混んでいた", "act--crowded"]].forEach(([kind, label, cls]) => {
    row.appendChild(actionBtn(label, cls, async () => {
      const res = await sendAction({ type: "feedback", spotId: card.dataset.spotId, kind });
      updateVotesPill(card, res.feedback);
      toast(`「${label}」に投票しました。`);
    }));
  });
  block.appendChild(row);
  panel.appendChild(block);
}

// みんなの声に参加する（コメント）
function buildVoice(card, panel, r) {
  const block = blockEl("みんなの声");

  const form = document.createElement("form");
  form.className = "cmt-form";
  const input = document.createElement("input");
  input.className = "cmt-input";
  input.type = "text";
  input.maxLength = 200;
  input.placeholder = "コメントを書く…（200字まで）";
  const submit = actionBtn("投稿", "act--enji", null);
  submit.type = "submit";
  form.append(input, submit);

  const listEl = document.createElement("ul");
  listEl.className = "cmt-list";
  renderComments(listEl, r.comments || []);

  form.addEventListener("submit", async (e) => {
    e.preventDefault();
    const text = input.value.trim();
    if (!text) return toast("コメントを入力してください。", true);
    await sendAction({ type: "comment", spotId: card.dataset.spotId,
      user: getUserName(), text });
    // サーバはコメント本文を返さないので、投稿分を手元で追記する
    r.comments = (r.comments || []).concat([{ user: getUserName(), text }]);
    renderComments(listEl, r.comments);
    input.value = "";
    toast("コメントを投稿しました。");
  });

  block.append(form, listEl);
  panel.appendChild(block);
}

function renderComments(listEl, comments) {
  listEl.innerHTML = "";
  if (!comments.length) {
    const p = document.createElement("p");
    p.className = "cmt-empty";
    p.textContent = "まだコメントはありません。最初の一言をどうぞ。";
    listEl.appendChild(p);
    return;
  }
  comments.forEach((c) => {
    const li = document.createElement("li");
    const who = document.createElement("span");
    who.className = "who";
    who.textContent = c.user || "匿名";
    li.appendChild(who);
    li.appendChild(document.createTextNode(c.text || ""));
    listEl.appendChild(li);
  });
}

// ---------- 小さな UI 部品 ----------
function blockEl(title) {
  const b = document.createElement("div");
  b.className = "do-block";
  const h = document.createElement("p");
  h.className = "do-block__title";
  h.textContent = title;
  b.appendChild(h);
  return b;
}

function rowEl(...children) {
  const r = document.createElement("div");
  r.className = "do-block__row";
  children.forEach((c) => r.appendChild(c));
  return r;
}

function noteEl(text) {
  const p = document.createElement("p");
  p.className = "act-note";
  p.textContent = text;
  return p;
}

function actionBtn(label, cls, onClick) {
  const b = document.createElement("button");
  b.type = "button";
  b.className = "act " + (cls || "");
  b.textContent = label;
  if (onClick) {
    b.addEventListener("click", async () => {
      b.disabled = true;
      try { await onClick(b); }
      catch (err) { toast(err.message, true); }
      finally { b.disabled = false; }
    });
  }
  return b;
}

// ---------- 通信 ----------
async function sendAction(message) {
  const res = await postJson("/api/action", message);
  if (res.ok === false) throw new Error(res.error || "処理に失敗しました。");
  return res;
}

async function postJson(url, payload) {
  const resp = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
  let data;
  try { data = await resp.json(); }
  catch { throw new Error("サーバからの応答を読み取れませんでした。"); }
  if (!resp.ok && data.ok !== false) {
    throw new Error(data.error || `通信に失敗しました（${resp.status}）。`);
  }
  return data;
}

// ---------- 名前（going / comment / congestion 用） ----------
function getUserName() {
  let name = localStorage.getItem("spotUser");
  if (!name) {
    name = (window.prompt("共有に使うニックネームを入力してください（あとで変わりません）", "") || "").trim();
    if (!name) name = "ゲスト";
    localStorage.setItem("spotUser", name);
  }
  return name;
}

// ---------- トースト ----------
let toastTimer = null;
function toast(message, isError = false) {
  const el = $("#toast");
  el.textContent = message;
  el.classList.toggle("is-error", isError);
  el.hidden = false;
  // 表示アニメーションのため次フレームで class 付与
  requestAnimationFrame(() => el.classList.add("is-show"));
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    el.classList.remove("is-show");
    setTimeout(() => { el.hidden = true; }, 250);
  }, 3200);
}
