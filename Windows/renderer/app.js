'use strict';
// Screen for Atom Control on Windows. It only shows state from the main process and sends small action messages.
// Same screens as the iPhone, Mac and Android apps: speed ring, Power, speed and timer cards, Settings,
// a Connecting page on a fresh open and a full-screen page when the fan can't be reached.

const $ = id => document.getElementById(id);
const send = action => window.atom.send(action);
let S = null;              // latest state snapshot
let dragLevel = null;      // speed under the pointer while dragging the ring
let card = null;           // 'speed' | 'timer' | 'devices' | 'connect' | null
let cardDrag = null;       // stop under the pointer while dragging a card's track
let settingsOpen = false;
let timerChoice = 0;       // the fan doesn't report its timer, so this is what this PC last asked for
// The small panel opened from the tray icon loads this same page with ?view=tray: the dial, Power in its foot,
// a Light button and three links. No pages, cards or Settings there; those open in the main window.
const TRAY = new URLSearchParams(location.search).get('view') === 'tray';
const ACCENTS = [['gold', 'Gold'], ['rose', 'Rose'], ['sage', 'Sage'], ['lavender', 'Lavender'], ['silver', 'Silver']];

// Custom accent: one picked colour becomes the four tones (base, highlight, shade, text).
// Same steps as CustomAccent in src/Theme.swift and customTones() in the Android MainActivity.
const STARTER = '#4FB6A8';
const parseHex = h => { const m = /^#?([0-9a-f]{6})$/i.exec(h || ''); if (!m) return null; const v = parseInt(m[1], 16); return [(v >> 16) & 255, (v >> 8) & 255, v & 255]; };
const mixRGB = (a, b, t) => a.map((x, i) => Math.round(x + (b[i] - x) * t));
const luminance = c => { const l = c.map(v => { v /= 255; return v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4; }); return 0.2126 * l[0] + 0.7152 * l[1] + 0.0722 * l[2]; };
const contrast = (a, b) => { const x = luminance(a), y = luminance(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); };
function customTones(hex, dark) {
  const W = [255, 255, 255], K = [0, 0, 0], INK = [23, 25, 29], PAPER = [241, 236, 228];
  let base = parseHex(hex) || parseHex(STARTER);
  for (let i = 0; i < 20 && contrast(base, INK) < 4.5; i++) base = mixRGB(base, W, 0.12);   // keep dark glyphs on it readable
  if (dark) return [base, mixRGB(base, W, 0.5), mixRGB(base, K, 0.25), base];
  let text = mixRGB(base, K, 0.35);
  for (let i = 0; i < 20 && contrast(text, PAPER) < 4.5; i++) text = mixRGB(text, K, 0.12);
  return [mixRGB(base, K, 0.06), mixRGB(base, W, 0.4), mixRGB(base, K, 0.2), text];
}
const rgbCSS = c => `rgb(${c.join(', ')})`;
const isDark = () => matchMedia('(prefers-color-scheme: dark)').matches;
/** Sets the custom tones on body (or clears them when hex is null). The tones depend on light or dark, so this runs on every render. */
function applyCustomAccent(hex) {
  const names = ['--gold', '--gold-hi', '--gold-lo', '--gold-text'];
  if (!hex) { for (const n of names) document.body.style.removeProperty(n); return; }
  customTones(hex, isDark()).forEach((c, i) => document.body.style.setProperty(names[i], rgbCSS(c)));
}
if (TRAY) { document.body.classList.add('tray'); $('dial').appendChild($('power')); }

const ICONS = {
  bulb: '<path d="M9 18h6M10 21h4"/><path d="M12 3a6 6 0 0 0-3.6 10.8c.7.6 1.1 1.4 1.1 2.2h5c0-.8.4-1.6 1.1-2.2A6 6 0 0 0 12 3z"/>',
  sun: '<circle cx="12" cy="12" r="3.5"/><path d="M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6 7 7M17 17l1.4 1.4M5.6 18.4 7 17M17 7l1.4-1.4"/>',
  moon: '<path d="M20 14.5A8 8 0 0 1 9.5 4 8 8 0 1 0 20 14.5z"/>',
  timer: '<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 2M9.5 2.5h5"/>',
  go: '<path d="M9 5l7 7-7 7"/>',
  power: '<path d="M12 3v8"/><path d="M6.3 6.8a8 8 0 1 0 11.4 0"/>',
  wifi: '<path d="M2.5 9a14 14 0 0 1 19 0"/><path d="M5.5 12.5a9.5 9.5 0 0 1 13 0"/><path d="M8.7 15.8a5 5 0 0 1 6.6 0"/><circle cx="12" cy="19" r=".6"/>',
  wifiOff: '<path d="M3 3l18 18"/><path d="M2.5 9a14 14 0 0 1 4.7-3M10.5 5.1A14 14 0 0 1 21.500 9"/><path d="M5.5 12.5a9.500 9.500 0 0 1 3.600-2.200M13.800 10.100a9.500 9.500 0 0 1 4.700 2.400"/><path d="M8.700 15.800a5 5 0 0 1 4.400-1.200"/><circle cx="12" cy="19" r=".6"/>',
  alert: '<path d="M12 4 2.500 20h19L12 4z"/><path d="M12 10v4.500M12 17.300v.2"/>',
  refresh: '<path d="M20 11a8 8 0 0 0-14.300-4.600L4 8"/><path d="M4 3.500V8h4.500"/><path d="M4 13a8 8 0 0 0 14.300 4.600L20 16"/><path d="M20 20.500V16h-4.500"/>',
  shield: '<path d="M12 3l7 3v5.500c0 4.300-2.900 7.700-7 9.500-4.100-1.800-7-5.200-7-9.500V6l7-3z"/><path d="M9 12l2.200 2.200L15.200 10"/>',
  pc: '<rect x="3" y="4" width="18" height="12" rx="2"/><path d="M8 20h8M12 16v4"/>',
  phone: '<rect x="7" y="3" width="10" height="18" rx="2"/><path d="M11 18h2"/>',
  link: '<circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3a14 14 0 0 1 0 18M12 3a14 14 0 0 0 0 18"/>',
};
const svg = name => `<svg viewBox="0 0 24 24" aria-hidden="true">${ICONS[name]}</svg>`;
const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const speedName = n => n === 0 ? 'Off' : n === 6 ? 'Boost' : `Speed ${n}`;
const speedHint = n => n === 0 ? 'The fan is off. Choose a speed to turn it on.'
  : n <= 2 ? 'Gentle breeze, quiet for sleeping' : n <= 4 ? 'Steady airflow for everyday comfort'
  : n === 5 ? 'Strong airflow' : 'Full power, for the quickest cool-down';
const TIMER_SHORT = ['Off', '1h', '2h', '3h', '6h'];
const TIMER_NAMES = ['Off', '1 hour', '2 hours', '3 hours', '6 hours'];

// MARK: What to show, worked out from the snapshot (same rules as the other apps)

function view() {
  const fan = S.fan, state = fan && fan.state, live = !!S.live;
  // The fan's state as shown: its live report, or (while it is reachable) its last known one, dimmed until it reports.
  const known = live || (fan && fan.online) ? state : null;
  const level = known && known.power ? known.speed : 0;
  const running = !!(fan && fan.online && known && known.power);
  let problem = 'none';
  if (!fan) problem = S.starting ? 'none' : 'searching';
  else if (!fan.online) problem = 'offline';
  else if (!fan.supported && fan.series) problem = 'unsupported';
  return {
    fan, state, live, known, level, running, problem,
    confirmed: live || !!S.starting,
    pendingSpeed: S.pending && S.pending.kind === 'speed' ? S.pending.value : 0,
    powerShown: S.pending && S.pending.kind === 'power' ? !!S.pending.value : !!(known && known.power),
    lightOn: S.pending && S.pending.kind === 'light' ? !!S.pending.value : live && !!(state && state.light),
    sleepOn: S.pending && S.pending.kind === 'sleep' ? !!S.pending.value : live && !!(state && state.sleep),
    boost: running && known.speed === 6,
    title: !fan ? 'Atom Control' : fan.manual ? `Fan at ${fan.ip}` : 'Renesa Elite',
    connecting: !!S.freshOpen && !live,
  };
}

// MARK: Fan mark: three flat blades in the accent colour, spinning at the reported speed

const RATES = [240, 420, 660, 960, 1320, 1680];
const reduceMotion = matchMedia('(prefers-reduced-motion: reduce)');
let phase = 0, velocity = 0, idlePhase = 0, lastFrame = performance.now();
let paint = { accent: '#D4B27A', hub: '#0C0E11' };
const BLADE = (() => {
  const p = new Path2D();
  p.moveTo(-9, -10);
  p.bezierCurveTo(-15, -40, -34, -102, -23, -114);
  p.quadraticCurveTo(-4, -123, 11, -116);
  p.bezierCurveTo(23, -84, 8, -44, 13, -22);
  p.quadraticCurveTo(20, 0, -9, -10);
  return p;
})();

function drawMark(canvas, angle, colour) {
  if (!canvas || canvas.offsetParent === null) return;
  const size = canvas.clientWidth, ratio = window.devicePixelRatio || 1;
  if (canvas.width !== Math.round(size * ratio)) { canvas.width = canvas.height = Math.round(size * ratio); }
  const c = canvas.getContext('2d'), k = size / 2 / 125;
  c.setTransform(ratio, 0, 0, ratio, 0, 0);
  c.clearRect(0, 0, size, size);
  c.save(); c.translate(size / 2, size / 2); c.scale(k, k); c.rotate(angle * Math.PI / 180);
  c.fillStyle = colour;
  for (let i = 0; i < 3; i++) { c.fill(BLADE); c.rotate(Math.PI * 2 / 3); }
  c.restore();
  c.beginPath(); c.arc(size / 2, size / 2, Math.max(size * 0.085, 3), 0, Math.PI * 2);
  c.fillStyle = paint.hub; c.fill(); c.lineWidth = Math.max(size * 0.02, 1); c.strokeStyle = colour; c.stroke();
}

function frame(now) {
  const elapsed = Math.min(Math.max((now - lastFrame) / 1000, 0), 1 / 15);
  lastFrame = now;
  if (S) {
    const v = view();
    const pace = Math.min(Math.max(Number(S.settings.animationPace) || 1, 0.5), 1.5);
    if (!reduceMotion.matches) {
      const shownSpeed = cardDrag != null && card === 'speed' ? cardDrag : dragLevel != null ? dragLevel : (v.known ? v.known.speed : 1);
      const spinning = v.running || dragLevel != null || (cardDrag != null && card === 'speed');
      const target = spinning ? RATES[Math.min(Math.max(shownSpeed, 1), 6) - 1] * pace : 0;
      velocity += (target - velocity) * (1 - Math.exp(-elapsed / (spinning ? 0.45 : 0.9)));
      if (Math.abs(velocity) < 0.05 && !spinning) velocity = 0;
      phase = (phase + velocity * elapsed) % 360;
      idlePhase = (idlePhase + RATES[0] * elapsed) % 360;
    }
    drawMark($('fan'), phase, paint.accent);
    drawMark($('cardFan'), phase, paint.accent);
    drawMark($('problemFan'), idlePhase, paint.gold);
    drawMark($('connectingFan'), idlePhase, paint.gold);
  }
  requestAnimationFrame(frame);
}
requestAnimationFrame(frame);

// MARK: Speed ring: six stops (1 to 5, then Boost) on an arc open at the bottom. Drag or click; sent when you let go.

const R = 150, C = 160, START = 135, STEP = 54;
const polar = (deg, r = R) => [C + r * Math.cos(deg * Math.PI / 180), C + r * Math.sin(deg * Math.PI / 180)];
const stopAngle = n => START + (n - 1) * STEP;
function arc(from, to) {
  const [x0, y0] = polar(from), [x1, y1] = polar(to);
  return `M${x0.toFixed(2)} ${y0.toFixed(2)}A${R} ${R} 0 ${to - from > 180 ? 1 : 0} 1 ${x1.toFixed(2)} ${y1.toFixed(2)}`;
}
$('track').setAttribute('d', arc(START, START + 270));
$('dots').innerHTML = [1, 2, 3, 4, 5, 6].map(n => {
  const [x, y] = polar(stopAngle(n));
  return `<circle class="stop-dot" data-stop="${n}" cx="${x.toFixed(2)}" cy="${y.toFixed(2)}" r="2.6"/>`;
}).join('');

$('knob').style.display = 'none'; $('ghost').style.display = 'none';   // nothing to show until the first snapshot
const dial = $('dial');
function stopAt(e) {
  const box = dial.getBoundingClientRect(), k = 320 / box.width;
  const dx = (e.clientX - box.left) * k - C, dy = (e.clientY - box.top) * k - C;
  let a = (Math.atan2(dy, dx) * 180 / Math.PI - START + 720) % 360;
  if (a > 270) a = a > 315 ? 0 : 270;
  return { stop: Math.round(a / STEP) + 1, onRing: Math.abs(Math.hypot(dx, dy) - R) < 36 };
}
function sendSpeed(level) {
  const v = view();
  if (!(v.live && v.known && v.known.power && v.known.speed === level)) send({ type: 'speed', value: level });
}
dial.addEventListener('pointerdown', e => {
  if (!S || !S.ready || e.target.closest('button')) return;
  const hit = stopAt(e);
  if (!hit.onRing) return;
  dial.setPointerCapture(e.pointerId);
  dragLevel = hit.stop; render();
});
dial.addEventListener('pointermove', e => {
  if (dragLevel == null) return;
  const next = stopAt(e).stop;
  if (next !== dragLevel) { dragLevel = next; render(); }
});
function endDial(cancel) {
  if (dragLevel == null) return;
  const chosen = dragLevel; dragLevel = null;
  if (!cancel) sendSpeed(chosen);
  render();
}
dial.addEventListener('pointerup', () => endDial(false));
dial.addEventListener('pointercancel', () => endDial(true));

// MARK: Main screen

function render() {
  if (!S) return;
  const v = view();
  const accent = S.settings.accent === 'custom' || ACCENTS.some(([a]) => a === S.settings.accent) ? S.settings.accent : 'gold';
  if (document.body.dataset.accent !== accent) document.body.dataset.accent = accent;
  applyCustomAccent(accent === 'custom' ? (parseHex(S.settings.customAccent) ? S.settings.customAccent : STARTER) : null);
  const css = getComputedStyle(document.body);
  document.body.classList.toggle('boost', v.boost);
  document.body.classList.toggle('off', !v.running);
  paint = { accent: css.getPropertyValue('--accent').trim(), gold: css.getPropertyValue('--gold').trim(), hub: css.getPropertyValue('--hub').trim() };

  $('title').textContent = v.title;
  const shown = dragLevel != null ? dragLevel : v.level;
  const word = !v.fan ? '' : dragLevel != null ? (shown === 6 ? 'Boost' : String(shown))
    : !v.known ? '—' : !v.known.power ? 'Off' : v.known.speed === 6 ? 'Boost' : String(v.known.speed);
  $('glyph').textContent = word;
  $('glyph').classList.toggle('word', word.length > 1);
  $('glyphLabel').textContent = !v.fan ? '' : word.length > 1 || word === '—' ? (v.known || dragLevel != null ? '' : 'Unknown') : 'SPEED';
  dial.classList.toggle('dim', !v.confirmed && dragLevel == null);
  dial.classList.toggle('disabled', !S.ready);
  dial.setAttribute('aria-valuenow', String(Math.max(shown, 1)));
  dial.setAttribute('aria-valuetext', v.known || dragLevel != null ? speedName(shown) : 'Unknown');

  $('fill').setAttribute('d', shown > 1 ? arc(START, stopAngle(shown)) : '');
  const knob = $('knob');
  knob.style.display = shown > 0 ? '' : 'none';
  if (shown > 0) { const [x, y] = polar(stopAngle(shown)); knob.setAttribute('cx', x); knob.setAttribute('cy', y); }
  const ghost = $('ghost'), waiting = v.pendingSpeed > 0 && v.pendingSpeed !== shown;
  ghost.style.display = waiting ? '' : 'none';
  if (waiting) { const [x, y] = polar(stopAngle(v.pendingSpeed)); ghost.setAttribute('cx', x); ghost.setAttribute('cy', y); }
  for (const d of document.querySelectorAll('.stop-dot')) d.classList.toggle('in', Number(d.dataset.stop) < shown);

  $('dot').classList.toggle('on', !!(v.fan && v.fan.online));
  $('connText').textContent = S.starting && !v.live ? 'Connecting…' : S.connectionSummary;
  let note = S.message;
  if (!S.starting && v.fan && v.fan.online && v.state && !v.live && v.fan.lastReport) {
    const what = !v.state.power ? 'off' : v.state.speed === 6 ? 'on Boost' : `on speed ${v.state.speed}`;
    note = `Last known: ${what}, ${v.fan.lastReport}. It updates as soon as the fan reports.`;
  }
  $('note').hidden = !note; $('note').textContent = note || '';

  const power = $('power');
  power.classList.toggle('on', v.powerShown);
  power.disabled = !S.ready;
  power.setAttribute('aria-pressed', String(v.powerShown));

  if (v.known && !v.known.power) timerChoice = 0;
  if (TRAY) { renderTray(v); return; }
  renderPages(v);
  if (settingsOpen) renderSettings(v);
  if (card) renderCard(v);
}

// MARK: Connecting and problem pages

function renderPages(v) {
  $('connecting').hidden = !v.connecting;
  $('connectingText').textContent = v.fan ? `to ${v.title}` : 'Looking for your fan on this Wi-Fi';
  const show = v.problem !== 'none' && !v.connecting;
  $('problem').hidden = !show;
  if (!show) return;
  const fan = v.fan, kind = v.problem;
  $('problemName').textContent = fan ? v.title : 'Atom Control';
  $('problemFan').hidden = kind !== 'searching';
  const icon = $('problemIcon');
  icon.hidden = kind === 'searching';
  icon.className = `badge-icon ${kind === 'unsupported' ? 'warn' : ''}`;
  const iconHTML = kind === 'offline' ? svg('wifiOff') : svg('alert');
  if (icon.dataset.html !== iconHTML) { icon.innerHTML = iconHTML; icon.dataset.html = iconHTML; }
  const busy = S.reconnecting;
  const copy = {
    searching: ['Looking for your fan', S.message || 'It usually appears within a few seconds. If it doesn’t, check these:'],
    offline: [busy ? 'Reconnecting…' : 'Fan is offline', `Last seen ${fan ? fan.lastSeen : ''}. Atom Control reconnects by itself when the fan is back.`],
    unsupported: ['This fan isn’t supported', `Atom Control works with Renesa Elite series S1, S2 and S3. This fan is series ${fan && fan.series ? fan.series : '?'}.`],
  }[kind];
  $('problemTitle').textContent = copy[0];
  $('problemText').textContent = copy[1];
  const tips = kind === 'unsupported' ? [] : [
    ['power', 'Fan switched on at the wall'], ['wifi', 'This PC on the same Wi-Fi as the fan'],
    kind === 'searching' ? ['shield', 'Windows Firewall allows Atom Control on private networks'] : ['refresh', 'Router not restarting'],
  ];
  const tipsHTML = tips.map(([i, t]) => `<div class="tip">${svg(i)}<span>${esc(t)}</span></div>`).join('');
  if ($('tips').dataset.html !== tipsHTML) { $('tips').innerHTML = tipsHTML; $('tips').dataset.html = tipsHTML; }
  const primary = $('problemPrimary'), second = $('problemSecond');
  primary.hidden = kind === 'unsupported';
  primary.textContent = kind === 'searching' ? 'Connect by IP address' : busy ? 'Reconnecting…' : 'Try again';
  primary.disabled = kind === 'offline' && busy;
  second.hidden = kind === 'searching' || (kind === 'unsupported' && S.fans.length < 2);
  second.textContent = kind === 'offline' ? 'Connect by IP address' : 'Choose another fan';
}
$('problemPrimary').onclick = () => { if (view().problem === 'searching') openCard('connect'); else send({ type: 'connect' }); };
$('problemSecond').onclick = () => openCard(view().problem === 'offline' ? 'connect' : 'devices');
$('problemSettings').onclick = () => openSettings();

// MARK: Settings

const row = (icon, label, tail, attrs = '') => `<div class="row" ${attrs}>${svg(icon)}<span class="label">${label}</span>${tail}</div>`;
const toggle = (id, label, on, enabled = true) =>
  `<button type="button" class="toggle" id="${id}" role="switch" aria-label="${esc(label)}" aria-checked="${!!on}" ${enabled ? '' : 'disabled'}></button>`;
const group = (title, body, note) =>
  `<p class="group-title">${esc(title)}</p><div class="group">${body}</div>${note ? `<p class="group-note">${esc(note)}</p>` : ''}`;
const segmented = (name, options, current) => `<div class="segmented" data-name="${name}">` +
  options.map(([value, label]) => `<button type="button" data-value="${value}" class="${String(value) === String(current) ? 'on' : ''}">${label}</button>`).join('') + '</div>';

function settingsHTML(v) {
  const set = S.settings, ready = S.ready;
  const brightness = Number(set.lightBrightness) || 100;
  const pace = Number(set.animationPace) || 1;
  return group('Fan',
      row('bulb', 'Light', toggle('lightToggle', 'Light', v.lightOn, ready)) +
      `<div class="row ${v.lightOn && ready ? '' : 'dim'}">${svg('sun')}<span class="label">Brightness<span class="sub">Used when the light is on</span></span><span class="value" id="brightnessValue">${brightness}%</span></div>` +
      `<div class="range-row"><input type="range" id="brightness" min="10" max="100" step="10" value="${brightness}" aria-label="Light brightness" ${v.lightOn && ready ? '' : 'disabled'}></div>` +
      row('moon', 'Sleep mode', toggle('sleepToggle', 'Sleep mode', v.sleepOn, ready)) +
      `<button type="button" class="row" id="timerRow" ${ready ? '' : 'disabled'}>${svg('timer')}<span class="label">Timer</span><span class="value">${TIMER_NAMES[timerChoice]}</span>${svg('go').replace('<svg', '<svg class="go"')}</button>`,
      'The fan reports its state only when something changes. Light and sleep show its report; brightness and the timer are sent but not confirmed.') +
    group('Appearance',
      `<div class="block"><span>Theme</span>${segmented('appearance', [['system', 'Automatic'], ['light', 'Light'], ['dark', 'Dark']], set.appearance || 'system')}</div>` +
      `<div class="block"><span>Accent</span><div class="swatches" data-name="accent">` +
        ACCENTS.map(([value, label]) => `<button type="button" class="swatch ${value === (set.accent || 'gold') ? 'on' : ''}" data-value="${value}" aria-label="${label}" aria-pressed="${value === (set.accent || 'gold')}"></button>`).join('') +
        customSwatchHTML(set) +
      '</div></div>' +
      `<div class="block"><span>Fan animation speed</span><input type="range" id="pace" min="0.5" max="1.5" step="0.1" value="${pace}" aria-label="Animation pace"></div>`,
      'Automatic follows your Windows light or dark setting. Animation is visual only and doesn’t change motor speed.') +
    group('Connection',
      row('pc', 'Share this PC’s name', toggle('shareName', 'Share this PC’s name', set.shareDeviceName !== false)) +
      `<button type="button" class="row" id="connectRow">${svg('link')}<span class="label">Connect by IP address</span>${svg('go').replace('<svg', '<svg class="go"')}</button>`,
      'Other Atom Control devices see your PC’s name only on the Wi-Fi where your fan is.') +
    group('About',
      `<div class="about"><img src="icon.png" alt=""><div><b>Atom Control</b><small>Version ${esc(S.version)} for Windows</small></div></div>` +
      `<div class="kv"><span>Developer</span><span>Mohanavenkatesh A</span></div>` +
      `<div class="kv"><span>Support</span><button type="button" class="linkish" id="support">Email support</button></div>` +
      `<div class="kv"><span>Supported fans</span><span>Renesa Elite · S1, S2, S3</span></div>`,
      'No account, cloud service or analytics. Atom Control talks only to fans and other Atom Control apps on your local Wi-Fi. ' +
      'Independent app, not affiliated with or endorsed by Atomberg. © 2026 Mohanavenkatesh A.');
}

/** The sixth dot: your own colour. With none picked yet, or once it is chosen, a click opens the colour picker;
 *  otherwise a click chooses the colour picked before. The hidden colour input sits under the dot so the picker opens there. */
function customSwatchHTML(set) {
  const hex = parseHex(set.customAccent) ? set.customAccent : '', chosen = set.accent === 'custom';
  return `<button type="button" class="swatch custom ${chosen ? 'on' : ''} ${hex ? '' : 'empty'}" id="customSwatch" data-color="${esc(hex)}" data-dark="${isDark()}" ` +
    `aria-label="${hex ? 'Custom colour' : 'Pick a custom colour'}" aria-pressed="${chosen}"></button>` +
    `<input type="color" id="customColor" class="color-input" value="${esc((hex || STARTER).toLowerCase())}" tabindex="-1" aria-hidden="true">`;
}

function renderSettings(v, fresh) {
  const body = $('settingsBody');
  const active = document.activeElement;
  if (!fresh && active && body.contains(active) && active.tagName === 'INPUT') return;   // don't rebuild under a drag
  const html = settingsHTML(v);
  if (body.dataset.html === html) { if (fresh) body.scrollTop = 0; return; }   // reopened: start at the top again
  const scroll = body.scrollTop;
  body.innerHTML = html; body.dataset.html = html;
  body.scrollTop = fresh ? 0 : scroll;
  const on = (id, event, fn) => { const el = $(id); if (el) el.addEventListener(event, fn); };
  on('lightToggle', 'click', () => send({ type: 'light' }));
  on('sleepToggle', 'click', e => send({ type: 'sleep', value: e.currentTarget.getAttribute('aria-checked') !== 'true' }));
  on('brightness', 'input', e => { $('brightnessValue').textContent = `${e.target.value}%`; });
  on('brightness', 'change', e => { send({ type: 'brightness', value: Number(e.target.value) }); e.target.blur(); });
  on('timerRow', 'click', () => openCard('timer'));
  on('connectRow', 'click', () => openCard('connect'));
  on('shareName', 'click', e => send({ type: 'setting', key: 'shareDeviceName', value: e.currentTarget.getAttribute('aria-checked') !== 'true' }));
  on('pace', 'change', e => { send({ type: 'setting', key: 'animationPace', value: Number(e.target.value) }); e.target.blur(); });
  on('support', 'click', () => send({ type: 'support' }));
  for (const g of body.querySelectorAll('.segmented, .swatches')) {
    g.addEventListener('click', e => { const b = e.target.closest('button'); if (b && b.dataset.value) send({ type: 'setting', key: g.dataset.name, value: b.dataset.value }); });
  }
  const swatch = $('customSwatch');
  if (swatch && swatch.dataset.color) {
    const t = customTones(swatch.dataset.color, isDark());
    swatch.style.setProperty('--swatch-fill', `linear-gradient(135deg, ${rgbCSS(t[1])}, ${rgbCSS(t[0])}, ${rgbCSS(t[2])})`);
  }
  on('customSwatch', 'click', () => {
    if (S.settings.accent !== 'custom' && parseHex(S.settings.customAccent)) send({ type: 'setting', key: 'accent', value: 'custom' });
    else $('customColor').click();
  });
  on('customColor', 'input', e => {   // preview while picking
    applyCustomAccent(e.target.value);
    paint.accent = getComputedStyle(document.body).getPropertyValue('--accent').trim();
  });
  on('customColor', 'change', e => {
    const hex = e.target.value.toUpperCase();
    S.settings = { ...S.settings, customAccent: hex, accent: 'custom' };   // show it now; the saved copy follows
    send({ type: 'setting', key: 'customAccent', value: hex });
    send({ type: 'setting', key: 'accent', value: 'custom' });
    e.target.blur();
  });
  on('customColor', 'blur', () => render());   // picker closed: drop an unsaved preview
}
function openSettings() { settingsOpen = true; $('settings').hidden = false; renderSettings(view(), true); }
function closeSettings() { settingsOpen = false; $('settings').hidden = true; }
$('settingsBack').onclick = closeSettings;
$('openSettings').onclick = openSettings;

// MARK: Cards: speed, timer, devices and connect

const INSET = 22;
function stopsHTML(count, labels, chosen, enabled) {
  const pos = i => `calc(${INSET}px + (100% - ${2 * INSET}px) * ${i / (count - 1)})`;
  return { html: `<div class="stops ${enabled ? '' : 'disabled'}" id="stops" tabindex="0" role="slider" aria-valuemin="0" aria-valuemax="${count - 1}">` +
      labels.map(() => '<i></i>').join('') + '<b id="stopKnob"></b></div>' +
      `<div class="stop-labels" id="stopLabels">${labels.map((l, i) => `<span class="${i === chosen ? 'on' : ''}">${esc(l)}</span>`).join('')}</div>`, pos };
}
/** Positions are set from script (the page's security policy allows no inline styles). */
function placeStops(count, chosen, hidden) {
  const pos = i => `calc(${INSET}px + (100% - ${2 * INSET}px) * ${i / (count - 1)})`;
  document.querySelectorAll('#stops i').forEach((el, i) => { el.style.left = pos(i); });
  document.querySelectorAll('#stopLabels span').forEach((el, i) => { el.style.left = pos(i); el.classList.toggle('on', i === chosen); });
  const knob = $('stopKnob');
  if (knob) { knob.style.left = pos(Math.max(chosen, 0)); knob.style.display = hidden ? 'none' : ''; }
}
function wireStops(count, enabled, pick) {
  const el = $('stops');
  if (!el) return;
  const at = e => {
    const box = el.getBoundingClientRect();
    const f = (e.clientX - box.left - INSET) / (box.width - 2 * INSET);
    return Math.min(count - 1, Math.max(0, Math.round(f * (count - 1))));
  };
  el.addEventListener('pointerdown', e => { if (!enabled()) return; el.setPointerCapture(e.pointerId); el.classList.add('dragging'); cardDrag = at(e) ; renderCard(view()); });
  el.addEventListener('pointermove', e => { if (cardDrag == null) return; const n = at(e); if (n !== cardDrag) { cardDrag = n; renderCard(view()); } });
  const end = cancel => { if (cardDrag == null) return; const n = cardDrag; cardDrag = null; el.classList.remove('dragging'); if (!cancel) pick(n); renderCard(view()); };
  el.addEventListener('pointerup', () => end(false));
  el.addEventListener('pointercancel', () => end(true));
}

function fanRows(v) {
  const fan = v.fan, st = v.known;
  if (!fan) return '<div class="kv"><span>Connection</span><span>Searching</span></div>';
  const kv = (k, val) => `<div class="kv"><span>${esc(k)}</span><span>${esc(val)}</span></div>`;
  return kv('Connection', fan.online ? (fan.manual ? 'Manual' : fan.relayed ? 'Through another device' : 'Connected') : `Offline · seen ${fan.lastSeen}`) +
    kv('Last fan report', fan.lastReport || 'None yet') +
    kv('Power', st ? (st.power ? 'On' : 'Off') : '—') + kv('Speed', st ? (st.speed === 6 ? 'Boost' : `${st.speed} of 5`) : '—') +
    kv('Light', st ? (st.light ? 'On' : 'Off') : '—') + kv('Sleep mode', st ? (st.sleep ? 'On' : 'Off') : '—') +
    kv('Model', fan.series ? `Renesa Elite ${fan.series}` : 'Unknown') + kv('IP address', fan.ip);
}

function cardShell(v) {
  if (card === 'speed') {
    return '<div class="grab"></div><div class="card-head"><canvas id="cardFan" class="card-fan"></canvas>' +
      '<div><div class="kicker">Fan speed</div><div class="card-name" id="cardName"></div><div class="card-hint" id="cardHint"></div></div></div>' +
      stopsHTML(6, ['1', '2', '3', '4', '5', 'Boost'], -1, S.ready).html +
      '<button type="button" class="wide primary" id="cardDone">Done</button>';
  }
  if (card === 'timer') {
    return `<div class="grab"></div><div class="card-head"><div class="card-icon">${svg('timer')}</div>` +
      '<div><div class="kicker">Turn off after</div><div class="card-name" id="cardName"></div><div class="card-hint" id="cardHint"></div></div></div>' +
      stopsHTML(5, TIMER_SHORT, timerChoice, S.ready).html +
      '<button type="button" class="wide primary" id="cardDone">Done</button>';
  }
  if (card === 'devices') {
    return '<div class="grab"></div><div class="card-title" id="cardName"></div><div class="group" id="deviceRows"></div>' +
      '<p class="group-note" id="deviceNote"></p><p class="group-title">Fan</p><div class="group" id="fanRows"></div>' +
      '<div class="two"><button type="button" class="wide" id="cardSync">Sync</button><button type="button" class="wide primary" id="cardDone">Done</button></div>';
  }
  return `<div class="grab"></div><div class="card-title">Connect by IP address</div>` +
    `<input class="field" type="text" id="manualIP" inputmode="decimal" placeholder="e.g. 192.168.1.50" value="${esc(S.settings.manualIP || '')}" aria-label="Fan IP address">` +
    '<p class="group-note" id="connectNote"></p>' +
    '<div class="two"><button type="button" class="wide" id="cardDone">Cancel</button><button type="button" class="wide primary" id="manualConnect">Connect</button></div>';
}

function renderCard(v) {
  const el = $('card');
  if (el.dataset.kind !== card) {
    el.dataset.kind = card; el.innerHTML = cardShell(v);
    $('cardDone').onclick = closeCard;
    if (card === 'speed') wireStops(6, () => S.ready, n => sendSpeed(n + 1));
    if (card === 'timer') wireStops(5, () => S.ready, n => { timerChoice = n; send({ type: 'timer', value: n }); });
    if (card === 'devices') $('cardSync').onclick = () => send({ type: 'sync' });
    if (card === 'connect') {
      const go = () => { const ip = $('manualIP').value; send({ type: 'manual', value: ip }); connectTried = true; };
      $('manualConnect').onclick = go;
      $('manualIP').addEventListener('keydown', e => { if (e.key === 'Enter') go(); });
      setTimeout(() => $('manualIP') && $('manualIP').focus(), 50);
    }
  }
  if (card === 'speed') {
    const waiting = v.pendingSpeed > 0 && v.pendingSpeed !== v.level;
    const target = cardDrag != null ? cardDrag + 1 : waiting ? v.pendingSpeed : v.level;
    $('cardName').textContent = speedName(target); $('cardHint').textContent = speedHint(target);
    placeStops(6, target - 1, target === 0);
  } else if (card === 'timer') {
    const target = cardDrag != null ? cardDrag : timerChoice;
    $('cardName').textContent = target === 0 ? 'No timer' : TIMER_NAMES[target];
    $('cardHint').textContent = target === 0 ? 'The fan keeps running until you turn it off.' : 'The fan doesn’t report its timer, so this shows what this PC last asked for.';
    placeStops(5, target, false);
  } else if (card === 'devices') {
    $('cardName').textContent = v.title;
    const me = `<div class="kv"><span class="who">${svg('pc')}${esc(S.deviceName)}</span><span>This PC</span></div>`;
    const others = S.peers.map(p => `<div class="kv"><span class="who">${svg(p.platform === 'Mac' || p.platform === 'Windows' ? 'pc' : 'phone')}${esc(p.name)}</span><span>${esc(p.platform)}</span></div>`).join('');
    const rows = me + others;
    if ($('deviceRows').dataset.html !== rows) { $('deviceRows').innerHTML = rows; $('deviceRows').dataset.html = rows; }
    $('deviceNote').textContent = S.presenceError || 'Atom Control apps on this Wi-Fi that are open and using this fan. The Atomberg Home app and the remote can’t be seen.';
    const fr = fanRows(v);
    if ($('fanRows').dataset.html !== fr) { $('fanRows').innerHTML = fr; $('fanRows').dataset.html = fr; }
    $('cardSync').textContent = S.syncing ? 'Syncing…' : 'Sync'; $('cardSync').disabled = S.syncing;
  } else {
    $('connectNote').textContent = (connectTried && S.message) || 'Your router’s app, or Atom Control on another device, shows the fan’s IP address.';
  }
}
let connectTried = false;
function openCard(kind) { card = kind; cardDrag = null; connectTried = false; $('card').dataset.kind = ''; $('scrim').hidden = false; renderCard(view()); }
function closeCard() { card = null; cardDrag = null; $('scrim').hidden = true; $('card').dataset.kind = ''; $('card').innerHTML = ''; }
function closeAll() { closeCard(); closeSettings(); }
$('scrim').addEventListener('pointerdown', e => { if (e.target === $('scrim')) closeCard(); });
$('openSpeed').onclick = () => openCard('speed');
$('title').onclick = () => openCard('devices');
$('conn').onclick = () => openCard('devices');
$('power').onclick = () => send({ type: 'power' });

// MARK: Keyboard: Space is Power, 1 to 6 set the speed, the arrows step it, L is the light, Escape closes

document.addEventListener('keydown', e => {
  if (!S) return;
  if (e.key === 'Escape') { if (card) closeCard(); else if (settingsOpen) closeSettings(); return; }
  const t = e.target;
  if (card || settingsOpen || e.ctrlKey || e.altKey || e.metaKey || (t && (t.tagName === 'INPUT' || t.tagName === 'BUTTON'))) return;
  const v = view();
  if (!S.ready || v.problem !== 'none' || v.connecting) return;
  if (e.key === ' ') { send({ type: 'power' }); e.preventDefault(); }
  else if (e.key === 'l' || e.key === 'L') send({ type: 'light' });
  else if (/^[1-6]$/.test(e.key)) sendSpeed(Number(e.key));
  else if ((e.key === 'ArrowUp' || e.key === 'ArrowRight') && v.level < 6) { sendSpeed(Math.max(v.pendingSpeed, v.level) + 1 > 6 ? 6 : Math.max(v.pendingSpeed, v.level) + 1); e.preventDefault(); }
  else if ((e.key === 'ArrowDown' || e.key === 'ArrowLeft') && v.level > 1) { sendSpeed((v.pendingSpeed || v.level) - 1 < 1 ? 1 : (v.pendingSpeed || v.level) - 1); e.preventDefault(); }
});

// MARK: Tray panel

function renderTray(v) {
  const fan = v.fan;
  $('trayDot').className = `dot ${fan && fan.online && fan.supported ? 'on' : fan ? 'bad' : ''}`;
  $('trayStatus').textContent = !fan ? 'Looking for your fan' : !fan.online ? 'Offline' : !fan.supported ? 'Not supported'
    : v.live ? S.connectionSummary : 'Connected · last known';
  const light = $('trayLight');
  light.classList.toggle('on', v.lightOn);
  light.disabled = !S.ready;
  light.setAttribute('aria-pressed', String(v.lightOn));
}
if (TRAY) {
  $('trayLight').onclick = () => send({ type: 'light' });
  $('trayOpen').onclick = () => send({ type: 'open' });
  $('traySettings').onclick = () => send({ type: 'open', settings: true });
  $('trayQuit').onclick = () => send({ type: 'quit' });
}
window.atom.onCommand(command => { if (command === 'settings' && !TRAY) { closeCard(); openSettings(); } });

window.atom.onState(state => {
  const wasWaiting = card === 'connect' && !(S && S.fan && S.fan.online);
  S = state;
  if (wasWaiting && S.fan && S.fan.online && !S.fan.manual) closeCard();   // found it: back to the controls
  render();
});
matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => render());
window.atom.ready();
