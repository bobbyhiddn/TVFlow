'use strict';
// Shared by the TV and the phone: the list of screens, small building blocks, and the live connection.
const SCREENS = [], APP = {name: 'TVFlow'};
const $ = id => document.getElementById(id);
const pause = ms => new Promise(r => setTimeout(r, ms));

// screen('Name', c => [what the TV shows], {phone: c => [extra controls on the phone]})
// c holds: data, view, move({change the view}), go('Screen name'), act('action', {what it needs})
function screen(name, draw, more = {}) { SCREENS.push({name, draw, ...more}); }
function app(settings) { Object.assign(APP, settings); }

function h(tag, props, ...kids) {
  const e = document.createElement(tag);
  for (const [k, v] of Object.entries(props || {})) {
    if (k === 'style') Object.assign(e.style, v);
    else if (k in e) e[k] = v; else e.setAttribute(k, v);
  }
  e.append(...kids.flat(9).filter(k => k !== null && k !== undefined && k !== false));
  return e;
}
const card = (title, ...kids) => h('section', {className: 'card'}, title && h('h2', {}, title), ...kids);
const grid = (...kids) => h('div', {className: 'grid'}, ...kids);
const tile = (value, label) => h('div', {className: 'card tile'}, h('b', {}, value), h('span', {}, label));
const list = items => h('ul', {}, items.map(i => h('li', {}, i)));
const checks = items => h('ul', {className: 'checks'}, items.map(i => h('li', {className: i.done ? 'done' : ''}, h('i', {'aria-label': i.done ? 'Done' : 'To do'}), i.text)));
const table = (heads, rows) => h('table', {}, h('thead', {}, h('tr', {}, heads.map(x => h('th', {}, x)))), h('tbody', {}, rows.map(r => h('tr', {}, r.map(x => h('td', {}, x))))));
// items: [{name, value, label}]. Give open(name) to make each row a button.
function bars(items, open) {
  const top = Math.max(1, ...items.map(i => i.value));
  return h('div', {className: 'bars'}, items.map(i => h(open ? 'button' : 'div', {className: 'bar', ...(open ? {onclick: () => open(i.name)} : {})},
    h('span', {}, i.name), h('span', {className: 'track'}, h('i', {style: {width: Math.max(0, i.value) / top * 100 + '%'}})), h('b', {}, i.label ?? String(i.value)))));
}
// Goes on the screen where people should be able to connect a phone.
const join = () => h('section', {className: 'card join'}, h('h2', {}, 'Use your phone as the remote'), h('div', {id: 'qr'}), h('p', {}, 'Scan this on the home Wi-Fi.'));

// Phone controls. docs/PHONE.md says when to use each one.
// options: ['Week', 'Month'] or [{name, value, label}]
const choose = (options, current, pick) => h('div', {className: 'choose', role: 'group'}, options.map(o => { const v = o.value ?? o; return h('button', {onclick: () => pick(v), 'aria-pressed': String(v === current)}, o.label ?? o); }));
const rows = (items, open) => items.map(i => h('button', {className: 'line', onclick: () => open(i)}, h('span', {}, i.name), h('b', {}, i.label ?? i.value ?? '›')));
const stepper = (label, back, next) => h('div', {className: 'stepper'}, h('button', {onclick: back || null, disabled: !back, 'aria-label': 'Back'}, '‹'), h('b', {}, label), h('button', {onclick: next || null, disabled: !next, 'aria-label': 'Next'}, '›'));
const counter = (label, value, less, more) => h('div', {className: 'counter'}, h('span', {}, label), h('button', {onclick: less, 'aria-label': `Less ${label}`}, '−'), h('b', {}, String(value)), h('button', {onclick: more, 'aria-label': `More ${label}`}, '+'));
const slider = (label, value, min, max, set) => h('label', {className: 'slider'}, h('span', {}, `${label}: ${value}`), h('input', {type: 'range', min, max, value, onchange: e => set(+e.target.value)}));
const button = (label, press) => h('button', {onclick: press}, label);
const back = (label, press) => h('button', {className: 'backout', onclick: press}, `‹ ${label}`);

async function call(path, body) {
  const r = await fetch(path, body && {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(body)});
  if (!r.ok) throw Object.assign(new Error((await r.json().catch(() => ({}))).error || r.statusText), {status: r.status});
  return r.json();
}
const send = body => call('/api/live', body);
const act = (name, args) => call('/api/do', {name, args});  // Changes the app's data. See actions.py in a template.

// Each request waits at the server until something changes, so every screen moves at once.
async function follow(who, {show, trouble}) {
  let version = null, build = null, seen = null, data = null;
  for (;;) {
    try {
      const live = await call(`/api/live?from=${who}` + (version === null ? '' : `&after=${version}`));
      if (build !== null && live.build !== build) {  // The page files changed. Make sure the server is up before reloading.
        await pause(300); await fetch(location.href); return location.reload();
      }
      build = live.build;
      if (live.data !== seen) { data = await call('/api/data'); seen = live.data; }
      show(live, data, live.version !== version);
      version = live.version;
    } catch (e) {
      console.log('TVFlow is retrying:', e.message);
      if (trouble) trouble(e);
      if (e.status === 401) return;
      await pause(2000);
    }
  }
}
