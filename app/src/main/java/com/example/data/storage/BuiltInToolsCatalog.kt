package com.example.data.storage

data class BuiltInToolSpec(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val tags: String,
    val accentColorIndex: Int,
    val iconKey: String,
    val isPinned: Boolean,
    val htmlContent: String
)

object BuiltInToolsCatalog {

    fun blankStarterHtml(title: String): String = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$title</title>
  <style>
    :root { --bg: #f7f7f5; --card: #ffffff; --ink: #141518; --muted: #64748b; --accent: #2d5bff; --line: #e5e5df; }
    @media (prefers-color-scheme: dark) {
      :root { --bg: #0f1115; --card: #181b21; --ink: #f3f4f6; --muted: #9ba3b4; --accent: #6b8aff; --line: #2c313d; }
    }
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body { font-family: system-ui, -apple-system, sans-serif; background: var(--bg); color: var(--ink); min-height: 100vh; display: grid; place-items: center; padding: 24px; }
    .card { width: 100%; max-width: 420px; background: var(--card); border: 1px solid var(--line); border-radius: 20px; padding: 28px; text-align: center; }
    h1 { font-size: 22px; margin-bottom: 10px; }
    p { font-size: 14px; color: var(--muted); line-height: 1.6; margin-bottom: 20px; }
    button { background: var(--accent); color: #fff; border: none; border-radius: 12px; padding: 12px 22px; font-size: 15px; font-weight: 600; cursor: pointer; }
    .count { margin-top: 16px; font-family: ui-monospace, monospace; font-size: 13px; color: var(--muted); }
  </style>
</head>
<body>
  <div class="card">
    <h1>$title</h1>
    <p>这是运行在微盒独立沙盒中的本地 HTML 小工具，支持独立 localStorage 持久化存储。</p>
    <button id="btn">点我计数</button>
    <div class="count" id="out"></div>
  </div>
  <script>
    let count = Number(localStorage.getItem('demo_count') || 0);
    const out = document.getElementById('out');
    function render() { out.textContent = '已点击 ' + count + ' 次（本地已保存）'; }
    document.getElementById('btn').addEventListener('click', () => {
      count += 1;
      localStorage.setItem('demo_count', String(count));
      console.log('Counter updated:', count);
      render();
    });
    render();
  </script>
</body>
</html>
""".trimIndent()

    val tools: List<BuiltInToolSpec> by lazy {
        listOf(
            BuiltInToolSpec(
                id = "builtin_pomodoro",
                title = "番茄专注钟",
                description = "极简专注倒计时，支持自定义时长与本地专注次数统计",
                category = "效率",
                tags = "计时,专注,离线",
                accentColorIndex = 3,
                iconKey = "timer",
                isPinned = true,
                htmlContent = POMODORO_HTML
            ),
            BuiltInToolSpec(
                id = "builtin_json",
                title = "JSON 工作台",
                description = "离线格式化、压缩、键值统计与语法定位，一键复制结果",
                category = "开发",
                tags = "JSON,格式化,开发者",
                accentColorIndex = 0,
                iconKey = "code",
                isPinned = true,
                htmlContent = JSON_WORKBENCH_HTML
            ),
            BuiltInToolSpec(
                id = "builtin_calc",
                title = "草稿计算与换算",
                description = "多行表达式实时运算 + 长度/重量/温度/存储单位互转",
                category = "计算",
                tags = "计算器,换算,单位",
                accentColorIndex = 1,
                iconKey = "calc",
                isPinned = false,
                htmlContent = SMART_CALC_HTML
            ),
            BuiltInToolSpec(
                id = "builtin_sketch",
                title = "随手涂鸦白板",
                description = "触控响应 HTML5 画板，支持调色、橡皮擦、撤销与导出",
                category = "创意",
                tags = "画板,白板,Canvas",
                accentColorIndex = 5,
                iconKey = "brush",
                isPinned = false,
                htmlContent = SKETCH_PAD_HTML
            )
        )
    }

    private val POMODORO_HTML = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width,initial-scale=1.0,user-scalable=no" />
<title>番茄专注钟</title>
<style>
  :root { --bg:#f7f7f5; --card:#ffffff; --ink:#141518; --muted:#64748b; --line:#e5e5df; --accent:#e04f3e; --accent-soft:#feeae6; --track:#ecece6; }
  @media (prefers-color-scheme: dark) {
    :root { --bg:#0f1115; --card:#181b21; --ink:#f3f4f6; --muted:#9ba3b4; --line:#2c313d; --accent:#f87171; --accent-soft:#3d1d1c; --track:#262b36; }
  }
  * { box-sizing:border-box; margin:0; padding:0; -webkit-tap-highlight-color:transparent; }
  body { font-family:system-ui,-apple-system,sans-serif; background:var(--bg); color:var(--ink); min-height:100vh; display:flex; flex-direction:column; align-items:center; justify-content:center; padding:24px 18px; }
  .shell { width:100%; max-width:400px; background:var(--card); border:1px solid var(--line); border-radius:28px; padding:28px 22px; display:flex; flex-direction:column; align-items:center; gap:22px; }
  .tabs { display:grid; grid-template-columns:1fr 1fr 1fr; gap:6px; width:100%; background:var(--bg); padding:5px; border-radius:14px; }
  .tab { border:none; background:transparent; color:var(--muted); padding:9px 6px; border-radius:10px; font-size:13px; font-weight:600; cursor:pointer; transition:all .2s; }
  .tab.active { background:var(--card); color:var(--ink); box-shadow:0 1px 4px rgba(0,0,0,.08); }
  .ring-wrap { position:relative; width:236px; height:236px; display:grid; place-items:center; }
  svg { transform:rotate(-90deg); width:236px; height:236px; }
  .time-text { position:absolute; text-align:center; }
  .clock { font-size:48px; font-weight:700; font-variant-numeric:tabular-nums; letter-spacing:-1px; }
  .status { font-size:13px; color:var(--muted); margin-top:4px; }
  .controls { display:flex; gap:12px; width:100%; }
  .btn { flex:1; border:none; border-radius:16px; padding:14px; font-size:15px; font-weight:600; cursor:pointer; transition:transform .12s; }
  .btn:active { transform:scale(.97); }
  .btn-primary { background:var(--accent); color:#fff; }
  .btn-ghost { background:var(--bg); color:var(--ink); border:1px solid var(--line); }
  .stats { width:100%; display:flex; justify-content:space-between; align-items:center; padding-top:14px; border-top:1px solid var(--line); font-size:13px; color:var(--muted); }
  .pill { background:var(--accent-soft); color:var(--accent); padding:4px 10px; border-radius:999px; font-weight:700; }
</style>
</head>
<body>
<div class="shell">
  <div class="tabs">
    <button class="tab active" data-mode="focus" data-min="25">专注 25m</button>
    <button class="tab" data-mode="short" data-min="5">短休 5m</button>
    <button class="tab" data-mode="long" data-min="15">长休 15m</button>
  </div>
  <div class="ring-wrap">
    <svg viewBox="0 0 220 220">
      <circle cx="110" cy="110" r="96" fill="none" stroke="var(--track)" stroke-width="10" />
      <circle id="progress" cx="110" cy="110" r="96" fill="none" stroke="var(--accent)" stroke-width="10" stroke-linecap="round" stroke-dasharray="603.19" stroke-dashoffset="0" />
    </svg>
    <div class="time-text">
      <div class="clock" id="clock">25:00</div>
      <div class="status" id="status">准备开始专注</div>
    </div>
  </div>
  <div class="controls">
    <button class="btn btn-primary" id="toggleBtn">开始专注</button>
    <button class="btn btn-ghost" id="resetBtn">重置</button>
  </div>
  <div class="stats">
    <span>今日已完成番茄</span>
    <span class="pill" id="countBadge">0 次</span>
  </div>
</div>
<script>
  const CIRC = 2 * Math.PI * 96;
  const todayKey = 'pomo_done_' + new Date().toISOString().slice(0, 10);
  let totalSec = 25 * 60, remainSec = totalSec, mode = 'focus', timer = null;
  const clockEl = document.getElementById('clock');
  const statusEl = document.getElementById('status');
  const progressEl = document.getElementById('progress');
  const toggleBtn = document.getElementById('toggleBtn');
  const countBadge = document.getElementById('countBadge');

  function playChime() {
    try {
      const ctx = new (window.AudioContext || window.webkitAudioContext)();
      [523.25, 659.25, 783.99].forEach((freq, i) => {
        const osc = ctx.createOscillator(), g = ctx.createGain();
        osc.type = 'sine'; osc.frequency.value = freq;
        g.gain.setValueAtTime(0.14, ctx.currentTime + i * 0.14);
        g.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + i * 0.14 + 0.45);
        osc.connect(g); g.connect(ctx.destination);
        osc.start(ctx.currentTime + i * 0.14); osc.stop(ctx.currentTime + i * 0.14 + 0.5);
      });
    } catch (e) { console.warn('Audio chime skipped:', e); }
  }

  function render() {
    const m = String(Math.floor(remainSec / 60)).padStart(2, '0');
    const s = String(remainSec % 60).padStart(2, '0');
    clockEl.textContent = m + ':' + s;
    const ratio = totalSec > 0 ? (totalSec - remainSec) / totalSec : 0;
    progressEl.style.strokeDashoffset = String(CIRC * ratio);
    countBadge.textContent = (Number(localStorage.getItem(todayKey) || 0)) + ' 次';
  }

  function stopTimer() {
    if (timer) { clearInterval(timer); timer = null; }
    toggleBtn.textContent = remainSec === totalSec ? '开始专注' : '继续';
  }

  toggleBtn.addEventListener('click', () => {
    if (timer) {
      stopTimer();
      statusEl.textContent = '已暂停';
      console.log('[Pomodoro] Paused at', clockEl.textContent);
      return;
    }
    statusEl.textContent = mode === 'focus' ? '保持专注中…' : '放松休息中…';
    toggleBtn.textContent = '暂停';
    console.log('[Pomodoro] Started mode:', mode);
    timer = setInterval(() => {
      remainSec--;
      if (remainSec <= 0) {
        remainSec = 0;
        stopTimer();
        playChime();
        if (mode === 'focus') {
          const next = Number(localStorage.getItem(todayKey) || 0) + 1;
          localStorage.setItem(todayKey, String(next));
          statusEl.textContent = '太棒了！完成一次专注';
          console.log('[Pomodoro] Completed focus session #' + next);
        } else {
          statusEl.textContent = '休息结束，准备出发';
        }
      }
      render();
    }, 1000);
  });

  document.getElementById('resetBtn').addEventListener('click', () => {
    stopTimer();
    remainSec = totalSec;
    statusEl.textContent = '准备开始专注';
    render();
  });

  document.querySelectorAll('.tab').forEach(tab => {
    tab.addEventListener('click', () => {
      document.querySelectorAll('.tab').forEach(t => t.classList.remove('active'));
      tab.classList.add('active');
      stopTimer();
      mode = tab.dataset.mode;
      totalSec = Number(tab.dataset.min) * 60;
      remainSec = totalSec;
      statusEl.textContent = mode === 'focus' ? '准备开始专注' : '准备开始休息';
      render();
    });
  });
  render();
</script>
</body>
</html>
""".trimIndent()

    private val JSON_WORKBENCH_HTML = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width,initial-scale=1.0" />
<title>JSON 工作台</title>
<style>
  :root { --bg:#f7f7f5; --card:#ffffff; --ink:#141518; --muted:#64748b; --line:#e5e5df; --accent:#2d5bff; --ok:#129a63; --err:#dc2626; }
  @media (prefers-color-scheme: dark) {
    :root { --bg:#0f1115; --card:#181b21; --ink:#f3f4f6; --muted:#9ba3b4; --line:#2c313d; --accent:#6b8aff; --ok:#34d399; --err:#f87171; }
  }
  * { box-sizing:border-box; margin:0; padding:0; }
  body { font-family:system-ui,-apple-system,sans-serif; background:var(--bg); color:var(--ink); min-height:100vh; padding:16px; display:flex; flex-direction:column; gap:12px; }
  header { display:flex; justify-content:space-between; align-items:center; }
  h1 { font-size:18px; font-weight:700; }
  .badge { font-size:12px; font-weight:600; padding:4px 10px; border-radius:999px; border:1px solid var(--line); background:var(--card); }
  .badge.ok { color:var(--ok); border-color:var(--ok); }
  .badge.err { color:var(--err); border-color:var(--err); }
  .toolbar { display:flex; flex-wrap:wrap; gap:8px; }
  button { border:1px solid var(--line); background:var(--card); color:var(--ink); padding:9px 13px; border-radius:12px; font-size:13px; font-weight:600; cursor:pointer; }
  button.primary { background:var(--accent); color:#fff; border-color:transparent; }
  textarea { width:100%; flex:1; min-height:260px; background:var(--card); color:var(--ink); border:1px solid var(--line); border-radius:16px; padding:14px; font-family:ui-monospace,SFMono-Regular,Menlo,monospace; font-size:13px; line-height:1.55; resize:vertical; outline:none; }
  textarea:focus { border-color:var(--accent); }
  .meta { font-size:12px; color:var(--muted); display:flex; justify-content:space-between; flex-wrap:wrap; gap:8px; }
</style>
</head>
<body>
  <header>
    <h1>JSON 工作台</h1>
    <span class="badge" id="statusBadge">等待输入</span>
  </header>
  <div class="toolbar">
    <button class="primary" id="formatBtn">格式化</button>
    <button id="minifyBtn">压缩</button>
    <button id="sortBtn">按键排序</button>
    <button id="copyBtn">复制</button>
    <button id="sampleBtn">示例</button>
    <button id="clearBtn">清空</button>
  </div>
  <textarea id="input" spellcheck="false" placeholder='粘贴或输入 JSON，例如 {"tool":"PocketBox","offline":true}'></textarea>
  <div class="meta">
    <span id="statsText">0 字符 · 0 行</span>
    <span id="detailText">纯本地解析，不上传网络</span>
  </div>
<script>
  const input = document.getElementById('input');
  const badge = document.getElementById('statusBadge');
  const statsText = document.getElementById('statsText');
  const detailText = document.getElementById('detailText');
  const KEY = 'json_workbench_draft';

  function sortDeep(v) {
    if (Array.isArray(v)) return v.map(sortDeep);
    if (v && typeof v === 'object') {
      return Object.keys(v).sort().reduce((acc, k) => { acc[k] = sortDeep(v[k]); return acc; }, {});
    }
    return v;
  }

  function countKeys(v) {
    if (!v || typeof v !== 'object') return 0;
    if (Array.isArray(v)) return v.reduce((s, x) => s + countKeys(x), 0);
    return Object.keys(v).length + Object.values(v).reduce((s, x) => s + countKeys(x), 0);
  }

  function validate(silent) {
    const raw = input.value;
    localStorage.setItem(KEY, raw);
    const lines = raw ? raw.split('\n').length : 0;
    statsText.textContent = raw.length + ' 字符 · ' + lines + ' 行';
    if (!raw.trim()) {
      badge.className = 'badge'; badge.textContent = '空内容';
      detailText.textContent = '纯本地解析，不上传网络';
      return null;
    }
    try {
      const parsed = JSON.parse(raw);
      badge.className = 'badge ok'; badge.textContent = 'JSON 有效';
      const type = Array.isArray(parsed) ? '数组(' + parsed.length + ' 项)' : typeof parsed;
      detailText.textContent = '根节点: ' + type + ' · 总键数: ' + countKeys(parsed);
      return parsed;
    } catch (e) {
      badge.className = 'badge err'; badge.textContent = '语法错误';
      detailText.textContent = e.message;
      if (!silent) console.error('[JSON]', e.message);
      return null;
    }
  }

  document.getElementById('formatBtn').onclick = () => {
    const p = validate(false);
    if (p !== null) { input.value = JSON.stringify(p, null, 2); validate(true); console.log('Formatted JSON'); }
  };
  document.getElementById('minifyBtn').onclick = () => {
    const p = validate(false);
    if (p !== null) { input.value = JSON.stringify(p); validate(true); }
  };
  document.getElementById('sortBtn').onclick = () => {
    const p = validate(false);
    if (p !== null) { input.value = JSON.stringify(sortDeep(p), null, 2); validate(true); }
  };
  document.getElementById('copyBtn').onclick = async () => {
    try {
      await navigator.clipboard.writeText(input.value);
      detailText.textContent = '已复制到剪贴板';
    } catch {
      input.select(); document.execCommand('copy');
      detailText.textContent = '已复制';
    }
  };
  document.getElementById('sampleBtn').onclick = () => {
    input.value = JSON.stringify({
      app: "微盒 PocketBox",
      version: 1.0,
      sandbox: { originIsolated: true, localStorage: "independent" },
      tags: ["HTML", "ZIP", "Offline"]
    }, null, 2);
    validate(true);
  };
  document.getElementById('clearBtn').onclick = () => { input.value = ''; validate(true); };
  input.addEventListener('input', () => validate(true));

  const saved = localStorage.getItem(KEY);
  if (saved) input.value = saved; else document.getElementById('sampleBtn').click();
  validate(true);
</script>
</body>
</html>
""".trimIndent()

    private val SMART_CALC_HTML = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width,initial-scale=1.0" />
<title>草稿计算与换算</title>
<style>
  :root { --bg:#f7f7f5; --card:#ffffff; --ink:#141518; --muted:#64748b; --line:#e5e5df; --accent:#0f7f53; --soft:#e4f7ef; }
  @media (prefers-color-scheme: dark) {
    :root { --bg:#0f1115; --card:#181b21; --ink:#f3f4f6; --muted:#9ba3b4; --line:#2c313d; --accent:#34d399; --soft:#14382b; }
  }
  * { box-sizing:border-box; margin:0; padding:0; }
  body { font-family:system-ui,-apple-system,sans-serif; background:var(--bg); color:var(--ink); padding:16px; display:flex; flex-direction:column; gap:14px; }
  .card { background:var(--card); border:1px solid var(--line); border-radius:20px; padding:16px; display:flex; flex-direction:column; gap:12px; }
  h2 { font-size:15px; font-weight:700; display:flex; justify-content:space-between; align-items:center; }
  .tag { font-size:11px; background:var(--soft); color:var(--accent); padding:3px 9px; border-radius:999px; }
  textarea { width:100%; min-height:140px; border:1px solid var(--line); background:var(--bg); color:var(--ink); border-radius:12px; padding:12px; font-family:ui-monospace,monospace; font-size:14px; line-height:1.7; outline:none; }
  .results { display:flex; flex-direction:column; gap:6px; }
  .row { display:flex; justify-content:space-between; font-family:ui-monospace,monospace; font-size:13px; padding:6px 10px; border-radius:10px; background:var(--bg); }
  .val { color:var(--accent); font-weight:700; }
  .grid { display:grid; grid-template-columns:1fr 1fr; gap:10px; }
  input, select { width:100%; padding:10px 12px; border-radius:12px; border:1px solid var(--line); background:var(--bg); color:var(--ink); font-size:14px; outline:none; }
  .out-box { background:var(--soft); color:var(--accent); padding:12px 14px; border-radius:12px; font-family:ui-monospace,monospace; font-size:15px; font-weight:700; text-align:center; }
</style>
</head>
<body>
  <div class="card">
    <h2>多行草稿计算板 <span class="tag">实时求和</span></h2>
    <textarea id="pad" spellcheck="false" placeholder="每行输入算式，例如：&#10;午餐 38 + 12&#10;咖啡 24 * 2&#10;(199 - 30) * 0.85"></textarea>
    <div class="results" id="calcOut"></div>
  </div>
  <div class="card">
    <h2>快捷单位换算 <span class="tag">常用</span></h2>
    <select id="cat">
      <option value="len">长度 (m / km / cm / inch / ft)</option>
      <option value="mass">重量 (kg / g / lb / oz)</option>
      <option value="data">存储 (MB / GB / KB / TB)</option>
      <option value="temp">温度 (°C / °F / K)</option>
    </select>
    <div class="grid">
      <input type="number" id="num" value="100" step="any" />
      <select id="fromUnit"></select>
    </div>
    <div class="out-box" id="convOut">—</div>
  </div>
<script>
  const pad = document.getElementById('pad');
  const calcOut = document.getElementById('calcOut');
  const PAD_KEY = 'smart_calc_pad_v1';

  function evalLine(expr) {
    const cleaned = expr.replace(/[^0-9+\-*/().%\s]/g, '').trim();
    if (!cleaned || !/[0-9]/.test(cleaned)) return null;
    try {
      const fn = new Function('"use strict"; return (' + cleaned + ');');
      const res = fn();
      return (typeof res === 'number' && Number.isFinite(res)) ? res : null;
    } catch { return null; }
  }

  function updateCalc() {
    localStorage.setItem(PAD_KEY, pad.value);
    const lines = pad.value.split('\n');
    let sum = 0, html = '';
    lines.forEach((line) => {
      const r = evalLine(line);
      if (r !== null) {
        sum += r;
        const label = line.trim().slice(0, 22);
        html += '<div class="row"><span>' + label.replace(/</g,'&lt;') + '</span><span class="val">= ' + Number(r.toFixed(4)) + '</span></div>';
      }
    });
    if (html) html += '<div class="row"><strong>合计</strong><strong class="val">' + Number(sum.toFixed(4)) + '</strong></div>';
    calcOut.innerHTML = html || '<div class="row"><span>输入算式立即查看结果</span><span class="val">0</span></div>';
  }

  const UNITS = {
    len: { m:1, km:1000, cm:0.01, inch:0.0254, ft:0.3048 },
    mass: { kg:1, g:0.001, lb:0.453592, oz:0.0283495 },
    data: { MB:1, GB:1024, KB:1/1024, TB:1024*1024 },
    temp: { '°C':'C', '°F':'F', 'K':'K' }
  };
  const cat = document.getElementById('cat');
  const fromUnit = document.getElementById('fromUnit');
  const num = document.getElementById('num');
  const convOut = document.getElementById('convOut');

  function populateUnits() {
    const u = Object.keys(UNITS[cat.value]);
    fromUnit.innerHTML = u.map(k => '<option value="' + k + '">' + k + '</option>').join('');
    updateConv();
  }
  function updateConv() {
    const v = parseFloat(num.value);
    if (Number.isNaN(v)) { convOut.textContent = '请输入有效数值'; return; }
    const c = cat.value, f = fromUnit.value;
    if (c === 'temp') {
      const celsius = f === '°C' ? v : f === '°F' ? (v - 32) * 5 / 9 : v - 273.15;
      convOut.textContent = celsius.toFixed(2) + ' °C  |  ' + (celsius * 9 / 5 + 32).toFixed(2) + ' °F  |  ' + (celsius + 273.15).toFixed(2) + ' K';
      return;
    }
    const base = v * UNITS[c][f];
    convOut.textContent = Object.entries(UNITS[c])
      .filter(([k]) => k !== f)
      .map(([k, factor]) => Number((base / factor).toFixed(4)) + ' ' + k)
      .join('  ·  ');
  }

  pad.value = localStorage.getItem(PAD_KEY) || '午餐 38 + 12\n咖啡 24 * 2\n折扣 (199 - 30) * 0.85';
  pad.addEventListener('input', updateCalc);
  cat.addEventListener('change', populateUnits);
  fromUnit.addEventListener('change', updateConv);
  num.addEventListener('input', updateConv);
  updateCalc(); populateUnits();
</script>
</body>
</html>
""".trimIndent()

    private val SKETCH_PAD_HTML = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no" />
<title>随手涂鸦白板</title>
<style>
  :root { --bg:#f7f7f5; --card:#ffffff; --ink:#141518; --line:#e5e5df; --accent:#2d5bff; }
  @media (prefers-color-scheme: dark) {
    :root { --bg:#0f1115; --card:#181b21; --ink:#f3f4f6; --line:#2c313d; --accent:#6b8aff; }
  }
  * { box-sizing:border-box; margin:0; padding:0; user-select:none; -webkit-user-select:none; }
  body { font-family:system-ui,-apple-system,sans-serif; background:var(--bg); color:var(--ink); height:100vh; display:flex; flex-direction:column; overflow:hidden; }
  .bar { display:flex; align-items:center; justify-content:space-between; gap:8px; padding:10px 14px; background:var(--card); border-bottom:1px solid var(--line); flex-wrap:wrap; }
  .colors { display:flex; gap:8px; align-items:center; }
  .dot { width:24px; height:24px; border-radius:999px; border:2px solid transparent; cursor:pointer; }
  .dot.active { border-color:var(--ink); transform:scale(1.15); }
  .actions { display:flex; gap:6px; align-items:center; }
  button { border:1px solid var(--line); background:var(--bg); color:var(--ink); padding:6px 11px; border-radius:10px; font-size:12px; font-weight:600; cursor:pointer; }
  button.active { background:var(--accent); color:#fff; border-color:transparent; }
  .stage { flex:1; position:relative; background:#ffffff; touch-action:none; }
  canvas { display:block; width:100%; height:100%; }
</style>
</head>
<body>
  <div class="bar">
    <div class="colors" id="palette"></div>
    <div class="actions">
      <input type="range" id="sizeRange" min="2" max="22" value="5" style="width:76px" />
      <button id="eraserBtn">橡皮</button>
      <button id="undoBtn">撤销</button>
      <button id="clearBtn">清空</button>
    </div>
  </div>
  <div class="stage"><canvas id="canvas"></canvas></div>
<script>
  const canvas = document.getElementById('canvas');
  const ctx = canvas.getContext('2d');
  const paletteColors = ['#141518', '#2d5bff', '#e04f3e', '#0f7f53', '#d97706', '#7c3aed'];
  let color = paletteColors[0], size = 5, erasing = false, drawing = false;
  const strokes = [];
  let current = null;

  function resize() {
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const rect = canvas.parentElement.getBoundingClientRect();
    canvas.width = rect.width * dpr;
    canvas.height = rect.height * dpr;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    redraw();
  }

  function redraw() {
    ctx.fillStyle = '#ffffff';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    strokes.forEach(s => {
      if (!s.pts.length) return;
      ctx.beginPath();
      ctx.lineCap = 'round'; ctx.lineJoin = 'round';
      ctx.strokeStyle = s.erasing ? '#ffffff' : s.color;
      ctx.lineWidth = s.size;
      ctx.moveTo(s.pts[0].x, s.pts[0].y);
      for (let i = 1; i < s.pts.length; i++) ctx.lineTo(s.pts[i].x, s.pts[i].y);
      ctx.stroke();
    });
  }

  function pos(e) {
    const r = canvas.getBoundingClientRect();
    return { x: e.clientX - r.left, y: e.clientY - r.top };
  }

  canvas.addEventListener('pointerdown', e => {
    drawing = true; canvas.setPointerCapture(e.pointerId);
    current = { color, size: erasing ? size * 2.4 : size, erasing, pts: [pos(e)] };
    strokes.push(current);
    redraw();
  });
  canvas.addEventListener('pointermove', e => {
    if (!drawing || !current) return;
    current.pts.push(pos(e));
    redraw();
  });
  const endDraw = () => { drawing = false; current = null; };
  canvas.addEventListener('pointerup', endDraw);
  canvas.addEventListener('pointercancel', endDraw);

  const pal = document.getElementById('palette');
  paletteColors.forEach((c, idx) => {
    const d = document.createElement('button');
    d.className = 'dot' + (idx === 0 ? ' active' : '');
    d.style.background = c;
    d.onclick = () => {
      erasing = false; document.getElementById('eraserBtn').classList.remove('active');
      color = c;
      pal.querySelectorAll('.dot').forEach(x => x.classList.remove('active'));
      d.classList.add('active');
    };
    pal.appendChild(d);
  });

  document.getElementById('sizeRange').oninput = e => { size = Number(e.target.value); };
  document.getElementById('eraserBtn').onclick = e => {
    erasing = !erasing; e.target.classList.toggle('active', erasing);
  };
  document.getElementById('undoBtn').onclick = () => { strokes.pop(); redraw(); };
  document.getElementById('clearBtn').onclick = () => { strokes.length = 0; redraw(); console.log('[Sketch] Canvas cleared'); };

  window.addEventListener('resize', resize);
  resize();
</script>
</body>
</html>
""".trimIndent()
}
