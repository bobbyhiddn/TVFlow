'use strict';
const STEP = .6, MINI = window !== window.top;  // One press of Scroll moves this much of the screen.
const still = new URLSearchParams(location.search).get('still');
let now = null, facts = null;

function draw() {
  const s = SCREENS.find(x => x.name === now.screen) || SCREENS[0], c = {data: facts, view: now.view, go: name => send({screen: name}), move: change => send({view: {...now.view, ...change}}), act};
  $('name').textContent = document.title = APP.name;
  $('nav').replaceChildren(...SCREENS.map(x => h('button', {onclick: () => c.go(x.name), ...(x === s ? {'aria-current': 'page'} : {})}, x.name)));
  const at = [...document.querySelectorAll('main button')].indexOf(document.activeElement);  // Keep the TV remote's place.
  try { $('main').replaceChildren(...[s.draw(c)].flat(9).filter(Boolean)); }
  catch (e) { console.error(e); document.documentElement.dataset.mistake = e.message; $('main').replaceChildren(card(`${s.name} has a mistake in it`, h('pre', {}, e.stack || e.message))); }
  if (at >= 0) (document.querySelectorAll('main button')[at] || document.body).focus({preventScroll: true});
  const qr = $('qr'), scan = !!qr;
  if (qr && now.join) { const canvas = h('canvas', {'aria-label': 'Code to connect a phone'}); qr.replaceChildren(canvas); drawQR(canvas, now.join); }
  const home = SCREENS.find(x => x.join);
  $('hint').textContent = home ? `Connect a phone: see ${home.name}` : ''; $('hint').hidden = scan || now.phone || !home;
  $('note').textContent = now.note; $('note').hidden = !now.note;
}
function place(jump) {
  // The position is shared, so a page that opens late still lines up with the others.
  const step = innerHeight * STEP, most = Math.max(0, document.documentElement.scrollHeight - innerHeight), last = Math.ceil(most / step);
  if (now.scroll > last && !MINI) send({scroll_to: last}).catch(() => {});
  scrollTo({top: Math.min(most, now.scroll * step), behavior: jump ? 'instant' : 'smooth'});
}
document.addEventListener('keydown', e => {  // The TV's own remote: arrows move, OK opens, Back goes out.
  if (!now) return;
  const all = [...document.querySelectorAll('main button:not(:disabled)')], i = SCREENS.findIndex(x => x.name === now.screen), at = all.indexOf(document.activeElement);
  if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
    const to = all[at + (e.key === 'ArrowDown' ? 1 : -1)]; e.preventDefault();
    if (to) { to.focus(); to.scrollIntoView({block: 'nearest', behavior: 'smooth'}); } else send({scroll: e.key === 'ArrowDown' ? 1 : -1}).catch(() => {});
  }
  if (e.key === 'ArrowRight' && SCREENS[i + 1]) send({screen: SCREENS[i + 1].name}).catch(() => {});
  if (e.key === 'ArrowLeft' && SCREENS[i - 1]) send({screen: SCREENS[i - 1].name}).catch(() => {});
  if ((e.key === 'Escape' || e.key === 'Backspace') && Object.keys(now.view).length) { e.preventDefault(); send({view: {}}).catch(() => {}); }
});

if (still !== null) {  // One screen, drawn once, for `tvflow shots`. It loads in step, so the page is only "ready" once it is drawn.
  const get = path => { const r = new XMLHttpRequest(); r.open('GET', path, false); r.send(); return JSON.parse(r.responseText); };
  facts = get('/api/data'); now = {...get('/api/live?from=tv'), screen: still, view: JSON.parse(new URLSearchParams(location.search).get('view') || '{}'), note: '', phone: true, join: 'https://example.com/pictures-never-hold-the-real-code'};
  draw(); document.documentElement.dataset.height = document.documentElement.scrollHeight;
} else {
  follow('tv', {show(live, data, moved) {
    const before = now; facts = data; now = live;
    if (moved || !before || before.phone !== live.phone) draw();
    if (!before || before.screen !== live.screen) place(true); else if (before.scroll !== live.scroll) place(false);
  }});
}
