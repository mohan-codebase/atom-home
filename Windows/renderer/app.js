'use strict';
// Screen for Atom Control on Windows. It only shows state from the main process and sends small action messages.

const $ = id => document.getElementById(id);
const send = action => window.atom.send(action);
let S = null;            // latest state snapshot
let dragLevel = null;    // speed under the pointer while dragging the slider
let sheetKind = null;    // 'settings' | 'devices' | 'connect' | null

const ICONS = {
  wifi: '<path d="M2.5 9a14 14 0 0 1 19 0"/><path d="M5.5 12.5a9.5 9.5 0 0 1 13 0"/><path d="M8.7 15.8a5 5 0 0 1 6.6 0"/><circle cx="12" cy="19" r=".9" fill="currentColor"/>',
  check: '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
  sync: '<path d="M20 11a8 8 0 0 0-14.3-4.6L4 8"/><path d="M4 3.5V8h4.5"/><path d="M4 13a8 8 0 0 0 14.3 4.6L20 16"/><path d="M20 20.5V16h-4.5"/>',
  bulb: '<path d="M9 18h6M10 21h4"/><path d="M12 3a6 6 0 0 0-3.6 10.8c.7.6 1.1 1.4 1.1 2.2h5c0-.8.4-1.6 1.1-2.2A6 6 0 0 0 12 3z"/>',
  bulbOn: '<path d="M9 18h6M10 21h4"/><path d="M12 3a6 6 0 0 0-3.6 10.8c.7.6 1.1 1.4 1.1 2.2h5c0-.8.4-1.6 1.1-2.2A6 6 0 0 0 12 3z" fill="currentColor"/>',
  power: '<path d="M12 3v8"/><path d="M6.3 6.8a8 8 0 1 0 11.4 0"/>',
  spinner: '<path d="M12 3a9 9 0 1 0 9 9" />',
  pc: '<rect x="3" y="4" width="18" height="12" rx="2"/><path d="M8 20h8M12 16v4"/>',
  phone: '<rect x="7" y="3" width="10" height="18" rx="2"/><path d="M11 18h2"/>',
};
const svg = name => `<svg viewBox="0 0 24 24" aria-hidden="true">${ICONS[name]}</svg>`;
const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

// MARK: Fan artwork (same drawing as the other apps, designed at 310 and scaled)

const fanCanvas = $('fan');
const ctx = fanCanvas.getContext('2d');
const RATES = [240, 420, 660, 960, 1320, 1680];
let phase = 0, velocity = 0, glow = 0.85, lastFrame = performance.now();
const reduceMotion = matchMedia('(prefers-reduced-motion: reduce)');
(function setupCanvas() {
  const ratio = window.devicePixelRatio || 1;
  fanCanvas.width = 250 * ratio; fanCanvas.height = 250 * ratio;
})();

function bladePath() {
  const p = new Path2D();
  p.moveTo(-9, -10);
  p.bezierCurveTo(-15, -40, -34, -102, -23, -114);
  p.quadraticCurveTo(-4, -123, 11, -116);
  p.bezierCurveTo(23, -84, 8, -44, 13, -22);
  p.quadraticCurveTo(20, 0, -9, -10);
  return p;
}
const BLADE = bladePath();

function drawFan(now) {
  const elapsed = Math.min(Math.max((now - lastFrame) / 1000, 0), 1 / 15);
  lastFrame = now;
  const state = S && S.fan && S.fan.state;
  const running = !!(S && S.fan && S.fan.online && state && state.power);
  const speed = state ? Math.min(Math.max(state.speed, 1), 6) : 1;
  const light = !!(state && state.light);
  const pace = Math.min(Math.max(Number(S && S.settings.animationPace) || 1, 0.5), 1.5);
  if (!reduceMotion.matches) {
    const target = running ? RATES[speed - 1] * pace : 0;
    velocity += (target - velocity) * (1 - Math.exp(-elapsed / (running ? 0.45 : 0.9)));
    if (Math.abs(velocity) < 0.05 && !running) velocity = 0;
    phase = (phase + velocity * elapsed) % 360;
  }
  glow += ((light ? 1.12 : 0.85) - glow) * (1 - Math.exp(-elapsed / 0.4));

  const ratio = fanCanvas.width / 250, k = 250 / 310;
  const css = getComputedStyle(document.documentElement);
  const gold = css.getPropertyValue('--gold').trim() || '#D9B87D';
  const dark = matchMedia('(prefers-color-scheme: dark)').matches;
  ctx.setTransform(ratio, 0, 0, ratio, 0, 0);
  ctx.clearRect(0, 0, 250, 250);
  ctx.save();
  ctx.translate(125, 125);

  // Warm glow, brighter when the light is on.
  const glowAlpha = light ? 0.32 : 0.09;
  const radius = 150 * k * glow;
  const g = ctx.createRadialGradient(0, 0, 5 * k, 0, 0, radius);
  g.addColorStop(0, `rgba(217,184,125,${glowAlpha})`); g.addColorStop(1, 'rgba(217,184,125,0)');
  ctx.fillStyle = g; ctx.beginPath(); ctx.arc(0, 0, radius, 0, Math.PI * 2); ctx.fill();

  ctx.scale(k, k);
  for (let ring = 0; ring < 4; ring++) {
    const r = 88 + ring * 19;
    ctx.strokeStyle = dark ? 'rgba(255,255,255,.06)' : 'rgba(23,23,26,.06)'; ctx.lineWidth = 1;
    ctx.beginPath(); ctx.arc(0, 0, r, 0, Math.PI * 2); ctx.stroke();
    if (running) {
      const start = (phase * 0.3 + ring * 80) * Math.PI / 180;
      ctx.strokeStyle = `rgba(217,184,125,${0.12 - ring * 0.02})`; ctx.lineCap = 'round';
      ctx.beginPath(); ctx.arc(0, 0, r, start, start + 52 * Math.PI / 180); ctx.stroke();
    }
  }
  ctx.rotate(phase * Math.PI / 180);
  for (let i = 0; i < 3; i++) {
    const grad = ctx.createLinearGradient(-30, -80, 24, -50);
    grad.addColorStop(0, '#52361F'); grad.addColorStop(0.5, gold); grad.addColorStop(1, '#875C33');
    ctx.fillStyle = grad; ctx.fill(BLADE);
    ctx.strokeStyle = 'rgba(217,184,125,.4)'; ctx.lineWidth = 0.5; ctx.stroke(BLADE);
    ctx.rotate(Math.PI * 2 / 3);
  }
  ctx.restore();

  // Hub
  ctx.save(); ctx.translate(125, 125);
  const hubR = 21.5 * k;
  ctx.shadowColor = 'rgba(0,0,0,.5)'; ctx.shadowBlur = 8 * k; ctx.shadowOffsetY = 3 * k;
  const hub = ctx.createLinearGradient(-hubR, -hubR, hubR, hubR);
  hub.addColorStop(0, '#3D3D3D'); hub.addColorStop(1, '#171717');
  ctx.fillStyle = hub; ctx.beginPath(); ctx.arc(0, 0, hubR, 0, Math.PI * 2); ctx.fill();
  ctx.shadowColor = 'transparent';
  ctx.strokeStyle = 'rgba(217,184,125,.6)'; ctx.lineWidth = 1; ctx.stroke();
  ctx.fillStyle = gold; ctx.beginPath(); ctx.arc(0, 0, 3 * k, 0, Math.PI * 2); ctx.fill();
  ctx.restore();
  fanCanvas.setAttribute('aria-label', running ? `Fan running at speed ${speed}` : 'Renesa Elite fan');
  requestAnimationFrame(drawFan);
}
requestAnimationFrame(drawFan);

// MARK: Speed slider: drag up or down (or click) to pick 1–5 or Boost; sent when you let go.

const slider = $('slider');
$('bands').innerHTML = [6, 5, 4, 3, 2, 1].map(n => `<div class="band" data-step="${n}">${n === 6 ? 'B' : n}</div>`).join('');

function levelAt(clientY) {
  const box = slider.getBoundingClientRect();
  const fraction = 1 - Math.min(Math.max((clientY - box.top) / box.height, 0), 1);
  return Math.min(6, Math.max(1, Math.ceil(fraction * 6)));
}
function shownLevel() {
  if (dragLevel != null) return dragLevel;
  if (S && S.pending && S.pending.kind === 'speed') return S.pending.value;
  const state = S && S.fan && S.fan.state;
  return state && state.power ? state.speed : 0;
}
function sendSpeed(level) {
  const state = S && S.fan && S.fan.state;
  if (!(state && state.power && state.speed === level)) send({ type: 'speed', value: level });
}
slider.addEventListener('pointerdown', e => {
  if (!S || !S.ready) return;
  slider.setPointerCapture(e.pointerId); slider.classList.add('dragging');
  dragLevel = levelAt(e.clientY); render();
});
slider.addEventListener('pointermove', e => {
  if (dragLevel == null) return;
  const next = levelAt(e.clientY);
  if (next !== dragLevel) { dragLevel = next; render(); }
});
function endDrag(e, cancel) {
  if (dragLevel == null) return;
  const chosen = cancel ? null : levelAt(e.clientY);
  dragLevel = null; slider.classList.remove('dragging');
  if (chosen) sendSpeed(chosen);
  render();
}
slider.addEventListener('pointerup', e => endDrag(e, false));
slider.addEventListener('pointercancel', e => endDrag(e, true));
slider.addEventListener('keydown', e => {
  if (!S || !S.ready) return;
  const current = Math.max(shownLevel(), 1);
  if ((e.key === 'ArrowUp' || e.key === 'ArrowRight') && current < 6) { sendSpeed(current + 1); e.preventDefault(); }
  if ((e.key === 'ArrowDown' || e.key === 'ArrowLeft') && current > 1) { sendSpeed(current - 1); e.preventDefault(); }
});

// MARK: Pills

function pill(button, { icon, title, detail, style = '', busy = false, disabled = false }) {
  const html = `<span class="icon">${busy ? svg('spinner').replace('<svg', '<svg class="spin"') : svg(icon)}</span>` +
               `<span class="text"><span class="title">${esc(title)}</span><span class="detail">${esc(detail)}</span></span>`;
  if (button.dataset.html !== html) { button.innerHTML = html; button.dataset.html = html; }
  button.className = `pill ${style}`.trim();
  button.disabled = disabled || busy;
  button.setAttribute('aria-label', `${title}, ${detail}`);
}

$('linkPill').onclick = () => {
  if (!S) return;
  if (!S.fan) openSheet('connect');
  else if (!S.fan.online || S.reconnecting) send({ type: 'connect' });
  else send({ type: 'sync' });
};
$('syncPill').onclick = () => send({ type: 'sync' });
$('lightPill').onclick = () => send({ type: 'light' });
$('powerPill').onclick = () => { const st = S && S.fan && S.fan.state; send({ type: 'power', value: !(st && st.power) }); };
$('summary').onclick = () => openSheet(S && S.fan ? 'devices' : 'connect');
$('openSettings').onclick = () => openSheet('settings');
$('fanPicker').onchange = e => send({ type: 'select', value: e.target.value });

// MARK: Main screen

function render() {
  if (!S) return;
  const fan = S.fan, state = fan && fan.state;
  $('dot').classList.toggle('on', !!(fan && fan.online));
  $('summaryText').textContent = S.connectionSummary;

  const picker = $('fanPicker');
  picker.hidden = S.fans.length < 2;
  if (!picker.hidden) {
    const html = S.fans.map(f => `<option value="${esc(f.id)}">${esc(f.label)}</option>`).join('');
    if (picker.dataset.html !== html) { picker.innerHTML = html; picker.dataset.html = html; }
    if (fan) picker.value = fan.id;
  }

  const level = shownLevel();
  const headline = state || dragLevel != null ? (level === 0 ? 'Off' : level === 6 ? 'Boost' : `Speed ${level}`) : '';
  $('headline').textContent = headline;
  $('headline').hidden = !headline;
  const line = S.statusLine;
  $('statusLine').hidden = !line; $('statusLine').textContent = line || '';
  $('lines').hidden = !!line || !state;
  $('doing').textContent = state ? (state.power ? (state.sleep ? 'Sleep mode' : '') : 'Fan off') : '';
  $('changed').textContent = (fan && fan.changed) || '';
  $('message').hidden = !S.message; $('message').textContent = S.message || '';

  slider.classList.toggle('off', !S.ready);
  slider.setAttribute('aria-valuenow', String(Math.max(level, 1)));
  slider.setAttribute('aria-valuetext', headline || 'Unknown');
  $('sliderFill').style.height = `${(level / 6) * 100}%`;
  for (const band of document.querySelectorAll('.band')) {
    const step = Number(band.dataset.step);
    band.classList.toggle('filled', step <= level);
    band.classList.toggle('current', step === level);
  }

  const linked = fan && fan.online && !S.reconnecting;
  if (linked) pill($('linkPill'), { icon: 'check', title: 'Connected', detail: 'Ready', style: 'success' });
  else pill($('linkPill'), { icon: 'wifi', title: S.reconnecting ? 'Connecting' : 'Connect', detail: fan ? 'Fan offline' : 'Find your fan',
                             style: 'gold', busy: S.reconnecting });
  pill($('syncPill'), { icon: 'sync', title: S.syncing ? 'Syncing' : 'Sync',
                        detail: S.syncing ? 'Asking devices' : S.needsSync ? 'Devices differ' : 'Up to date',
                        style: S.needsSync ? 'outline' : '', busy: S.syncing });
  const lightOn = !!(state && state.light), powerOn = !!(state && state.power);
  const brightness = Number(S.settings.lightBrightness) || 100;
  pill($('lightPill'), { icon: lightOn ? 'bulbOn' : 'bulb', title: 'Light', detail: lightOn ? `On · ${brightness}%` : 'Off',
                         style: lightOn ? 'gold' : '', disabled: !S.ready });
  pill($('powerPill'), { icon: 'power', title: 'Power', detail: powerOn ? 'On' : 'Off', style: powerOn ? 'gold' : '', disabled: !S.ready });

  if (sheetKind) renderSheet();
}

// MARK: Sheets (Settings, connected devices, connect)

function openSheet(kind) { sheetKind = kind; $('sheet').hidden = false; renderSheet(true); $('sheetDone').focus({ focusVisible: false }); }
function closeSheet() { sheetKind = null; $('sheet').hidden = true; }
$('sheetDone').onclick = closeSheet;
document.addEventListener('keydown', e => { if (e.key === 'Escape' && sheetKind) closeSheet(); });

const section = (title, body, note) =>
  `<p class="section-title">${esc(title)}</p><div class="card">${body}</div>${note ? `<p class="note">${esc(note)}</p>` : ''}`;
const row = (key, value, extra = '') => `<div class="row"><span>${esc(key)}</span><span class="value ${extra}">${esc(value)}</span></div>`;

function fanStatus() {
  const fan = S.fan, st = fan && fan.state;
  if (!fan) return section('Fan', row('Connection', 'Searching'));
  return section('Fan', [
    row('Connection', fan.online ? (fan.manual ? 'Manual' : fan.relayed ? 'Through another device' : 'Connected') : `Offline · seen ${fan.lastSeen}`),
    row('Last fan report', fan.lastReport || 'None yet'),
    row('Power', st ? (st.power ? 'On' : 'Off') : '—'),
    row('Speed', st ? (st.speed === 6 ? 'Boost' : `${st.speed} of 5`) : '—'),
    row('Light', st ? (st.light ? 'On' : 'Off') : '—'),
    row('Sleep mode', st ? (st.sleep ? 'On' : 'Off') : '—'),
    row('Model', fan.series ? `Renesa Elite ${fan.series}` : 'Unknown'),
    row('IP address', fan.ip),
    row('Device', fan.manual ? 'Manual' : `…${fan.id.slice(-4).toUpperCase()}`),
  ].join(''));
}

function devicesSection() {
  const me = `<div class="row"><span class="check">${svg('pc')}${esc(S.deviceName)}</span><span class="value">This PC</span></div>`;
  const others = S.peers.map(p => `<div class="row"><span class="check">${svg(p.platform === 'Mac' || p.platform === 'Windows' ? 'pc' : 'phone')}${esc(p.name)}</span><span class="value">${esc(p.platform)}</span></div>`).join('');
  return section(`Connected devices · ${S.peers.length + 1}`, me + others,
    S.presenceError || 'Counts Atom Control apps on this Wi-Fi that are open and using this fan. The Atomberg Home app and the remote can’t be seen by the fan’s local protocol.');
}

function settingsBody() {
  const st = S.fan && S.fan.state, set = S.settings, ready = S.ready;
  const brightness = Number(set.brightness ?? set.lightBrightness) || 100;
  const theme = set.appearance || 'system';
  const pace = Number(set.animationPace) || 1;
  const segmented = (name, options, current) => `<div class="segmented" data-name="${name}">` +
    options.map(([value, label]) => `<button type="button" data-value="${value}" class="${String(value) === String(current) ? 'on' : ''}">${label}</button>`).join('') + '</div>';
  return fanStatus() + devicesSection() +
    section('Sleep, light & timer',
      `<div class="row"><span>Sleep mode</span><button type="button" class="toggle" id="sleepToggle" role="switch" aria-label="Sleep mode" aria-checked="${!!(st && st.sleep)}" ${ready ? '' : 'disabled'}></button></div>` +
      `<div class="row stack"><span>Light brightness</span><div class="range-row"><input type="range" id="brightness" min="10" max="100" step="10" value="${brightness}" aria-label="Light brightness" ${ready ? '' : 'disabled'}><span id="brightnessValue">${brightness}%</span></div></div>` +
      `<div class="row stack"><span>Turn off after</span><div class="range-row">${segmented('timer', [[0, 'Off'], [1, '1h'], [2, '2h'], [3, '3h'], [4, '6h']], window.timerChoice || 0)}<button type="button" class="button quiet" id="setTimer" ${ready ? '' : 'disabled'}>Set</button></div></div>`,
      'Sleep mode is confirmed by the fan. Brightness and timer are sent to the fan but not confirmed by it.') +
    section('Connection',
      `<div class="row"><input type="text" id="manualIP" placeholder="Fan IP address, e.g. 192.168.1.50" value="${esc(set.manualIP || '')}" aria-label="Fan IP address"><button type="button" class="button" id="manualConnect">Connect</button></div>` +
      `<div class="row"><span>Share this PC’s name</span><button type="button" class="toggle" id="shareName" role="switch" aria-label="Share this PC’s name" aria-checked="${set.shareDeviceName !== false}"></button></div>`,
      'Use this if your fan isn’t found automatically. Your router shows its IP address. Other Atom Control devices see your name only on the Wi-Fi where your fan is.') +
    section('Appearance',
      `<div class="row stack"><span>Theme</span>${segmented('appearance', [['system', 'Automatic'], ['light', 'Light'], ['dark', 'Dark']], theme)}</div>` +
      `<div class="row stack"><span>Animation pace</span><div class="range-row"><input type="range" id="pace" min="0.5" max="1.5" step="0.1" value="${pace}" aria-label="Animation pace"><span id="paceValue">${pace.toFixed(1)}×</span></div></div>`,
      'Automatic follows your Windows light or dark setting. Animation is visual only and doesn’t change motor speed.') +
    section('About',
      `<div class="about"><img src="icon.png" alt=""><div><b>Atom Control</b><div class="muted">Version ${esc(S.version)} for Windows</div></div></div>` +
      row('Developer', 'Mohanavenkatesh A') +
      `<div class="row"><span>Support</span><button type="button" class="link" id="support">mohanavenkatesh.a@icloud.com</button></div>` +
      `<div class="row stack"><span>Supported fans</span><span class="muted">Atomberg Renesa Elite · S1, S2, S3</span></div>`) +
    section('Privacy', '<p style="padding:10px 0">No account, cloud service or analytics. Atom Control talks only to fans and other Atom Control apps on your local Wi-Fi, and stores nothing but your settings on this device.</p>',
      'Independent app. Not affiliated with or endorsed by Atomberg. Atomberg and Renesa are trademarks of their respective owners. © 2026 Mohanavenkatesh A. All rights reserved.');
}

function connectBody() {
  const set = S.settings;
  return section('Automatic',
    ['Fan powered on at the wall switch', 'This PC on the same Wi-Fi as the fan', 'Windows Firewall allows Atom Control on private networks']
      .map(t => `<div class="row"><span class="check">${svg('check')}${esc(t)}</span></div>`).join(''),
    S.fan ? S.connectionSummary : 'Atom Control is looking for your fan now. It usually appears within a few seconds.') +
    section('Or enter the fan’s IP address',
      `<div class="row"><input type="text" id="manualIP" placeholder="e.g. 192.168.1.50" value="${esc(set.manualIP || '')}" aria-label="Fan IP address"><button type="button" class="button" id="manualConnect">Connect</button></div>`,
      S.message || 'Your router’s app or Atom Control on another device shows the fan’s IP address.');
}

function renderSheet(fresh) {
  const titles = { settings: 'Settings', devices: 'Connected devices', connect: 'Connect to your fan' };
  $('sheetTitle').textContent = titles[sheetKind];
  const body = $('sheetBody');
  // Don't rebuild while the user is typing or dragging inside the sheet; refresh the moment they stop.
  const active = document.activeElement;
  if (!fresh && active && body.contains(active) && (active.tagName === 'INPUT')) return;
  const scroll = body.scrollTop;
  body.innerHTML = sheetKind === 'settings' ? settingsBody() : sheetKind === 'devices' ? devicesSection() + fanStatus() : connectBody();
  body.scrollTop = fresh ? 0 : scroll;
  wireSheet();
}

function wireSheet() {
  const on = (id, event, fn) => { const el = $(id); if (el) el.addEventListener(event, fn); };
  on('sleepToggle', 'click', e => send({ type: 'sleep', value: e.currentTarget.getAttribute('aria-checked') !== 'true' }));
  on('brightness', 'input', e => { $('brightnessValue').textContent = `${e.target.value}%`; });
  on('brightness', 'change', e => { send({ type: 'brightness', value: Number(e.target.value) }); e.target.blur(); });
  on('setTimer', 'click', () => send({ type: 'timer', value: window.timerChoice || 0 }));
  on('manualConnect', 'click', () => { const ip = $('manualIP').value; $('manualIP').blur(); send({ type: 'manual', value: ip }); });
  on('manualIP', 'keydown', e => { if (e.key === 'Enter') $('manualConnect').click(); });
  on('shareName', 'click', e => send({ type: 'setting', key: 'shareDeviceName', value: e.currentTarget.getAttribute('aria-checked') !== 'true' }));
  on('pace', 'input', e => { $('paceValue').textContent = `${Number(e.target.value).toFixed(1)}×`; });
  on('pace', 'change', e => { send({ type: 'setting', key: 'animationPace', value: Number(e.target.value) }); e.target.blur(); });
  on('support', 'click', () => send({ type: 'support' }));
  for (const group of document.querySelectorAll('#sheetBody .segmented')) {
    group.addEventListener('click', e => {
      const button = e.target.closest('button'); if (!button) return;
      if (group.dataset.name === 'timer') { window.timerChoice = Number(button.dataset.value); renderSheet(); }
      else send({ type: 'setting', key: 'appearance', value: button.dataset.value });
    });
  }
}

window.atom.onState(state => {
  const wasConnecting = sheetKind === 'connect' && !(S && S.fan && S.fan.online);
  S = state;
  if (wasConnecting && S.fan && S.fan.online && !S.fan.manual) closeSheet();   // found it: back to the controls
  render();
});
window.atom.ready();
