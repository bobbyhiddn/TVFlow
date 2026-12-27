// Home dashboard: a full household board for the TV.
// Tabs: Today, Rivers, Week, Calendar, Briefing, Faith, Photos, Trivia,
// Home, Fleet, Music, plus a hidden Finance screen (see README).
// Data comes from data.json; update_dashboard.py refreshes the live parts.
// Edit the CONFIG constants in update_dashboard.py for your place, rivers,
// and feeds. Seed data in data.json is example only.
app({name: 'Home Dashboard'});

// Keep the screen awake where the browser allows it. A kiosk browser or
// the TV screensaver setting is the reliable fix.
try {
  const keepAwake = () => navigator.wakeLock && navigator.wakeLock.request('screen').catch(() => {});
  keepAwake();
  document.addEventListener('visibilitychange', () => { if (!document.hidden) keepAwake(); });
} catch (e) {}

// Ambient rotation: only the real TV steers, never the phone or its preview.
// Any redraw (phone steer, banner, data refresh) resets the clock, so a
// person interacting holds the screen still.
const IS_TV = location.pathname === '/tv' && window === window.top;
let rotTimer = null;
function rotate(c, name) {
  if (!IS_TV) return;
  clearTimeout(rotTimer);
  const hour = new Date().getHours();
  document.documentElement.classList.toggle('night', hour >= 22 || hour < 6);
  if (hour >= 23 || hour < 5) {
    if (name !== 'Today') rotTimer = setTimeout(() => c.go('Today'), 5000);
    return;
  }
  if (name === 'Photos') {  // screensaver: plates advance, menu stays put
    const n = (c.data.slides || []).length || 1;
    rotTimer = setTimeout(() => c.move({slide: ((c.view.slide || 0) + 1) % n}), 20000);
    return;
  }
  // Any tab holds five minutes, then Photos takes over as screensaver.
  // Interaction redraws reset the clock. Briefing and Trivia are exempt.
  if (name === 'Briefing' || name === 'Trivia') return;
  rotTimer = setTimeout(() => c.go('Photos'), 5 * 60 * 1000);
}
const rowsOr = (list, empty) => (list && list.length ? list : [empty]);

screen('Today', c => {
  rotate(c, 'Today');
  const news = c.data.news || [];
  const tick = news.length ? news[Math.floor(Date.now() / 30000) % news.length] : null;
  const alerts = c.data.alerts || [];
  const now = new Date();
  return [
    h('div', {className: 'todayclock'},
      h('h1', {}, now.toLocaleTimeString([], {hour: 'numeric', minute: '2-digit'})),
      h('p', {}, c.data.headline),
      h('p', {className: 'verse'}, `“${c.data.verse.text}” - ${c.data.verse.ref}`)),

    alerts.length ? h('p', {className: 'alert'}, alerts.map(a => a.event).join(' · ')) : null,
    h('div', {className: 'grid top'},
      ...c.data.tiles.map(t => tile(t.value, t.label)),
      join(),
    ),
    card('Coming up', table(['When', 'What'], c.data.coming.map(j => [j.when, j.what]))),
    tick ? h('p', {className: 'ticker'}, `${tick.source}: ${tick.title}`) : null,
    h('p', {className: 'verse'}, c.data.updated),
  ];
}, {join: true});

screen('Rivers', c => {
  rotate(c, 'Rivers');
  return [
    h('h1', {}, 'Rivers'),
    card('', table(
      ['River', 'Flow', 'Gauge', 'Reading', 'Wading'],
      rowsOr(c.data.rivers, {name: 'No readings yet', flow: '', gauge: '', when: '', wade: ''})
        .map(r => [r.name, r.flow, r.gauge, r.when, r.wade]),
    )),
    card('Generation schedule - wadeable when units are off', table(
      ['Dam', 'Schedule'],
      rowsOr(c.data.genschedule, {dam: 'No schedule yet', schedule: ''})
        .map(g => [g.dam, g.schedule]),
    )),
    h('p', {className: 'verse'}, 'Generation schedules change without notice. Check live numbers before wading. Water takes hours to reach downstream gauges.'),
    h('p', {className: 'verse'}, c.data.updated),
  ];
});

screen('Week', c => {
  rotate(c, 'Week');
  return [
    h('h1', {}, `${c.data.place || 'Home'}, the week ahead`),
    card('', table(
      ['Day', 'Sky', 'High', 'Low', 'Rain'],
      c.data.forecast.map(d => [d.day, d.cond, d.hi, d.lo, d.rain]),
    )),
    h('p', {className: 'verse'}, c.data.sunmoon || ''),
    h('p', {className: 'verse'}, c.data.updated),
  ];
});

screen('Calendar', c => {
  rotate(c, 'Calendar');
  return [
    h('h1', {}, 'Calendar'),
    card('Next seven days', table(
      ['When', 'What'],
      rowsOr(c.data.calendar, {when: '-', what: 'Nothing on the calendar this week'})
        .map(e => [e.when, e.what]),
    )),
    card('Countdowns', table(
      ['Days', 'What'],
      rowsOr(c.data.countdowns, {days: '-', what: 'No countdowns set'})
        .map(e => [String(e.days), e.what]),
    )),
    h('p', {className: 'verse'}, c.data.updated),
  ];
});

screen('Briefing', c => {
  rotate(c, 'Briefing');
  const b = c.data.briefing || {};
  const mkAudio = src => {
    const a = h('audio', {controls: true, preload: 'none', src, className: 'brief-audio'});
    a.addEventListener('play', () => {
      const f = document.querySelector('.ytwrap iframe');
      if (f) f.contentWindow.postMessage(JSON.stringify({event: 'command', func: 'pauseVideo', args: []}), '*');
      document.querySelectorAll('.brief-audio').forEach(o => { if (o !== a) o.pause(); });
    });
    return a;
  };
  return [
    h('h1', {}, 'Briefing'),
    grid(
      card('Top stories of the week', [
        list(rowsOr(b.stories, 'No stories yet. Fill data.briefing.stories.')),
        b.link ? h('div', {className: 'brief-link'}, [
          b.qr ? h('img', {src: b.qr, className: 'brief-qr'}) : null,
          h('p', {}, `Scan for the full post: ${b.link}`),
        ]) : null,
      ]),
      card('Voice roundup', [
        ...(b.audio || []).flatMap(a => [
          h('p', {className: 'bigverse'}, a.title),
          mkAudio(a.src),
        ]),
        h('p', {}, 'Controller: arrows to the play button, Select to play or pause.'),
        b.cadence ? h('p', {}, b.cadence) : null,
      ]),
    ),
    card('Headlines - scan any code to open the story', h('div', {},
      rowsOr(c.data.news, {source: '-', title: 'No headlines yet'}).map((n, i) =>
        h('div', {className: 'headline-row'}, [
          h('img', {src: `/app/photos/headline-${i}.png`, className: 'headline-qr'}),
          h('div', {}, [h('b', {}, n.source + (n.paywall ? ` - ${n.paywall}` : '')), h('p', {}, n.title)]),
        ])))),
    h('p', {className: 'verse'}, c.data.updated),
  ];
});

screen('Faith', c => {
  rotate(c, 'Faith');
  const f = c.data.faith || {};
  return [
    h('h1', {}, 'Faith'),
    card('Verse of the day', h('p', {className: 'bigverse'}, `“${c.data.verse.text}”`), h('p', {}, c.data.verse.ref)),
    card('Daily Bible studies - scan to open', h('div', {}, [
      ['Tabletalk daily devotional', 'Ligonier Ministries, Reformed', '/app/photos/study-0.png'],
      ['Solid Joys daily devotional', 'Desiring God, John Piper', '/app/photos/study-1.png'],
      ['Monergism library', 'Reformed theology resources', '/app/photos/study-2.png'],
    ].map(([title, sub, img]) => h('div', {className: 'headline-row'}, [
      h('img', {src: img, className: 'headline-qr'}),
      h('div', {}, [h('b', {}, title), h('p', {}, sub)]),
    ])))),
    card('Reading', list(rowsOr(f.reading, 'Reading plan not set yet.'))),
    h('p', {className: 'verse'}, f.church || 'Your church'),
  ];
});

const atSlide = c => Math.max(0, c.view.slide || 0);
screen('Photos', c => {
  rotate(c, 'Photos');
  const slides = c.data.slides || [{title: 'Family photos', points: ['Photos land here once curated.']}];
  const s = slides[Math.min(atSlide(c), slides.length - 1)];
  return [
    h('div', {className: 'slide'},
      h('h1', {}, s.title),
      s.image ? h('img', {src: `/app/${s.image}`, alt: s.title}) : null,
      s.points ? list(s.points) : null),
    h('div', {className: 'slide-nav'},
      h('button', {className: 'slide-arrow', onclick: () => c.move({slide: (atSlide(c) - 1 + slides.length) % slides.length})}, '\u25C0'),
      h('span', {}, `${atSlide(c) + 1} of ${slides.length}`),
      h('button', {className: 'slide-arrow', onclick: () => c.move({slide: (atSlide(c) + 1) % slides.length})}, '\u25B6')),
  ];
}, {
  phone: c => {
    const i = atSlide(c), n = (c.data.slides || []).length;
    return [
      stepper(`${i + 1} of ${n}`, i > 0 && (() => c.move({slide: i - 1})), i < n - 1 && (() => c.move({slide: i + 1}))),
      card('Caption', h('p', {}, ((c.data.slides || [])[i] || {}).notes || 'No caption.')),
      rows((c.data.slides || []).map((s, k) => ({name: s.title, label: k === i ? 'Showing' : String(k + 1), k})), s => c.move({slide: s.k})),
    ];
  },
});

const TRIVIA = [{"c": "Bible", "q": "Who built the ark?", "a": "Noah"}, {"c": "Bible", "q": "How many days did God take to create the world, resting on the seventh?", "a": "Six days of work, rest on the seventh"}, {"c": "Bible", "q": "Who led Israel out of Egypt?", "a": "Moses"}, {"c": "Bible", "q": "What is the first book of the Bible?", "a": "Genesis"}, {"c": "Bible", "q": "Who was swallowed by a great fish?", "a": "Jonah"}, {"c": "Bible", "q": "How many disciples did Jesus choose?", "a": "Twelve"}, {"c": "Bible", "q": "Who killed Goliath?", "a": "David"}, {"c": "Bible", "q": "What city walls fell after Israel marched around them?", "a": "Jericho"}, {"c": "Bible", "q": "Who interpreted Pharaoh's dreams in Egypt?", "a": "Joseph"}, {"c": "Bible", "q": "What is the last book of the Bible?", "a": "Revelation"}, {"c": "History", "q": "In what year did the United States declare independence?", "a": "1776"}, {"c": "History", "q": "Who was the first President of the United States?", "a": "George Washington"}, {"c": "History", "q": "What ancient civilization built the pyramids of Giza?", "a": "The Egyptians"}, {"c": "History", "q": "In what year did World War II end?", "a": "1945"}, {"c": "History", "q": "Who wrote the Declaration of Independence, primarily?", "a": "Thomas Jefferson"}, {"c": "History", "q": "What ship carried the Pilgrims to America in 1620?", "a": "The Mayflower"}, {"c": "History", "q": "Which wall fell in 1989, reuniting a divided city?", "a": "The Berlin Wall"}, {"c": "History", "q": "Who was President during the Civil War?", "a": "Abraham Lincoln"}, {"c": "Science", "q": "What planet is closest to the Sun?", "a": "Mercury"}, {"c": "Science", "q": "What gas do plants absorb from the air?", "a": "Carbon dioxide"}, {"c": "Science", "q": "How many legs does a spider have?", "a": "Eight"}, {"c": "Science", "q": "What is H2O commonly called?", "a": "Water"}, {"c": "Science", "q": "What force keeps us on the ground?", "a": "Gravity"}, {"c": "Science", "q": "What organ pumps blood through the body?", "a": "The heart"}, {"c": "Science", "q": "At what temperature Fahrenheit does water freeze?", "a": "32 degrees"}, {"c": "Science", "q": "What is the largest planet in our solar system?", "a": "Jupiter"}, {"c": "Geography", "q": "What is the capital of Tennessee?", "a": "Nashville"}, {"c": "Geography", "q": "What is the longest river in the United States?", "a": "The Missouri River"}, {"c": "Geography", "q": "Which ocean borders California?", "a": "The Pacific"}, {"c": "Geography", "q": "What is the capital of France?", "a": "Paris"}, {"c": "Geography", "q": "Which state is known as the Volunteer State?", "a": "Tennessee"}, {"c": "Geography", "q": "What is the largest desert in the world?", "a": "The Sahara (hot desert); Antarctica is largest overall"}, {"c": "Geography", "q": "Mount Everest sits on which continent?", "a": "Asia"}, {"c": "Geography", "q": "What river flows through Egypt?", "a": "The Nile"}, {"c": "Sports", "q": "How many players from one baseball team are on the field at once?", "a": "Nine"}, {"c": "Sports", "q": "In football, how many points is a touchdown worth?", "a": "Six"}, {"c": "Sports", "q": "What sport uses a shuttlecock?", "a": "Badminton"}, {"c": "Sports", "q": "How often are the Summer Olympics held?", "a": "Every four years"}, {"c": "Sports", "q": "In golf, one stroke under par is called what?", "a": "A birdie"}, {"c": "Sports", "q": "What color flag signals the winner in auto racing?", "a": "Checkered"}, {"c": "Music", "q": "How many strings does a standard guitar have?", "a": "Six"}, {"c": "Music", "q": "Who composed the Ninth Symphony with Ode to Joy?", "a": "Beethoven"}, {"c": "Music", "q": "What instrument has 88 keys?", "a": "The piano"}, {"c": "Music", "q": "Which band recorded Hey Jude?", "a": "The Beatles"}, {"c": "Music", "q": "How many notes are in a musical octave scale, counting both ends?", "a": "Eight"}, {"c": "Music", "q": "What does a conductor wave to lead an orchestra?", "a": "A baton"}, {"c": "Fishing", "q": "What does a fly fisherman cast, the line or the fly?", "a": "The line; the fly rides along"}, {"c": "Fishing", "q": "What is the cold-water tailwater below a dam often famous for?", "a": "Trout fishing"}, {"c": "Fishing", "q": "What insect stage do trout rise to during a hatch?", "a": "The adult (dun) mayfly"}, {"c": "Fishing", "q": "What is the name for a young trout just hatched?", "a": "A fry (alevin before that)"}, {"c": "General", "q": "How many sides does a hexagon have?", "a": "Six"}, {"c": "General", "q": "What color do you get mixing blue and yellow paint?", "a": "Green"}, {"c": "General", "q": "How many minutes are in two and a half hours?", "a": "150"}, {"c": "General", "q": "What is the main ingredient in guacamole?", "a": "Avocado"}, {"c": "General", "q": "Which month has 28 days in a common year?", "a": "February"}, {"c": "General", "q": "What do bees collect from flowers to make honey?", "a": "Nectar"}];
screen('Trivia', c => {
  rotate(c, 'Trivia');
  const teams = c.data.teams || [{name: 'Player 1', score: 0}, {name: 'Player 2', score: 0}];
  const cats = ['All', ...new Set(TRIVIA.map(x => x.c))];
  const cat = c.view.cat || 'All';
  let pool = TRIVIA.map((x, i) => ({...x, i})).filter(x => cat === 'All' || x.c === cat);
  const seed = c.view.seed || 1;
  pool = pool.map(x => ({x, k: Math.sin(seed * 9973 + x.i * 7919) * 10000 % 1})).sort((a, b) => a.k - b.k).map(o => o.x);
  const qi = ((c.view.q || 0) % pool.length + pool.length) % pool.length;
  const cur = pool[qi];
  const revealed = !!c.view.reveal;
  const btn = (label, fn, cls) => { const b = h('button', {className: 'trivia-btn ' + (cls || '')}, label); b.onclick = fn; return b; };
  const next = () => c.move({q: qi + 1, reveal: false});
  return [
    h('div', {className: 'ytpills trivia-cats'}, cats.map(k =>
      btn(k, () => c.move({cat: k, q: 0, reveal: false, seed: Math.floor(Math.random() * 100000)}), k === cat ? 'on' : ''))),
    h('p', {className: 'verse'}, `${cur.c} - question ${qi + 1} of ${pool.length}`),
    h('h1', {className: 'trivia-q'}, cur.q),
    revealed
      ? h('p', {className: 'trivia-a'}, cur.a)
      : h('div', {className: 'trivia-controls'}, btn('Reveal answer', () => c.move({reveal: true}))),
    revealed ? h('div', {className: 'trivia-controls'},
      teams.map((t, i) => btn(`Point to ${t.name}`, () => { c.act('score', {team: i, by: 1}); next(); })),
      btn('Nobody got it', next)) : null,
    h('div', {className: 'trivia-grid'}, teams.map((t, i) =>
      h('section', {className: 'card score'},
        h('h2', {}, t.name), h('b', {}, String(t.score)),
        h('div', {className: 'trivia-controls'},
          btn('-', () => c.act('score', {team: i, by: -1})),
          btn('+', () => c.act('score', {team: i, by: 1})))))),
    h('div', {className: 'trivia-controls'},
      teams.length < 6 ? btn('Add participant', () => c.act('add_team', {})) : null,
      teams.length > 1 ? btn('Remove last', () => c.act('remove_team', {})) : null,
      btn('Skip question', next),
      btn('Reset game', () => { c.act('reset', {}); c.move({q: 0, reveal: false, seed: Math.floor(Math.random() * 100000)}); })),
  ];
}, {
  phone: c => [
    (c.data.teams || []).map((t, i) =>
      counter(t.name, t.score, () => c.act('score', {team: i, by: -1}), () => c.act('score', {team: i, by: 1}))),
    (c.data.teams || []).length < 6 ? button('Add participant', () => c.act('add_team', {})) : null,
    (c.data.teams || []).length > 1 ? button('Remove last participant', () => c.act('remove_team', {})) : null,
    button('New game', () => c.act('reset', {})),
  ],
});

screen('Home', c => {
  rotate(c, 'Home');
  const home = c.data.home || {};
  const tile = (big, label, sub) => `<div class="fleet-tile"><div class="home-big">${big}</div><div class="fleet-name">${label}</div><div class="fleet-status">${sub}</div></div>`;
  return [
    h('h1', {}, 'Home'),
    h('div', {className: 'home-tiles', innerHTML:
      (home.tiles && home.tiles.length
        ? home.tiles.map(t => tile(t.big, t.label, t.sub)).join('')
        : tile('11', 'Lights', '2 on · 4 off · 5 unresponsive') +
          tile('6', 'Smart plugs', 'all unresponsive at last check') +
          tile('10', 'Other devices', 'Echo devices and more') +
          tile('16', 'Responsive', 'of 27 devices at last check'))}),
    h('p', {className: 'verse'}, home.note || ''),
    h('p', {className: 'verse'}, c.data.updated),
  ];
});

screen('Fleet', c => {
  rotate(c, 'Fleet');
  const fh = c.data.fleethealth || [];
  const pct = (a,b) => b ? Math.round(a/b*100) : 0;
  const bar = (p,color) => `<svg width="100%" height="10" style="display:block;margin-top:6px"><rect width="100%" height="10" rx="5" fill="rgba(255,255,255,.14)"/><rect width="${Math.min(100,p)}%" height="10" rx="5" fill="${color}"/></svg>`;
  const rows = fh.map(x => x.error
    ? `<tr><td>${x.name}</td><td colspan="5" class="fleet-dim">${x.error}</td></tr>`
    : `<tr><td><strong>${x.name}</strong><div class="fleet-dim">${x.cores} cores · up ${x.up_days}d</div></td>
       <td>${x.load.toFixed(2)}<div class="fleet-dim">of ${x.cores} cores</div>${bar(x.load/x.cores*100,'#a7c957')}</td>
       <td>${pct(x.mem_used,x.mem_total)}%<div class="fleet-dim">${(x.mem_used/1024).toFixed(1)} / ${(x.mem_total/1024).toFixed(0)} GB</div>${bar(pct(x.mem_used,x.mem_total),'#6a9cc6')}</td>
       <td>${pct(x.disk_used,x.disk_total)}%<div class="fleet-dim">${x.disk_used} / ${x.disk_total} GB</div>${bar(pct(x.disk_used,x.disk_total),'#e0a458')}</td></tr>`).join('');
  return [
    h('h1', {}, 'Host health'),
    card('', h('div', {innerHTML:
      `<table class="fleet-table"><tr><th>Host</th><th>Load</th><th>Memory</th><th>Disk</th></tr>${rows}</table>`})),
    h('p', {className: 'verse'}, `Collected hourly   ·   ${c.data.updated}`),
  ];
});

let ytNode = null, ytId = null, ytDataId = null;
function restoreMusic() {
  if (!IS_TV || ytNode) return;
  try {
    const v = JSON.parse(localStorage.getItem('ytVideo') || 'null');
    if (!v || !v.id) return;
    const music = SCREENS.find(x => x.name === 'Music');
    if (music) music.draw({data: {video: v}, view: {}, go() {}, move() {}, act() {}});
  } catch (e) {}
}
setTimeout(restoreMusic, 1500);
const hideFinance = () => document.querySelectorAll('nav button').forEach(b => {
  if (b.textContent === 'Finance') b.style.display = 'none';
});
new MutationObserver(hideFinance).observe(document.body, {childList: true, subtree: true});
hideFinance();
// Dock the player as a corner inset whenever another screen is showing,
// so browsing the menu never stops the music.
setInterval(() => {
  if (!IS_TV || !ytNode) return;
  const cur = document.querySelector('nav button[aria-current]');
  const onMusic = cur && cur.textContent === 'Music';
  ytNode.classList.toggle('mini', !onMusic);
}, 500);
const STATIONS = [
  {id: 'CLeZyIID9Bo', title: 'Chill Lofi Mix', art: '/app/photos/station-0.jpg'},
  {id: 'n61ULEU7CO0', title: 'Best of lofi hip hop 2021', art: '/app/photos/station-1.jpg'},
  {id: 'CFGLoQIhmow', title: 'lofi hip hop mix, Part 1', art: '/app/photos/station-2.jpg'},
  {id: '8b3fqIBrNW0', title: 'lofi hip hop mix, Part 2', art: '/app/photos/station-3.jpg'},
  {id: 'i43tkaTXtwI', title: 'Best of lofi hip hop 2022', art: '/app/photos/station-4.jpg'},
  {id: '-FlxM_0S2lA', title: 'Best of lofi 2018', art: '/app/photos/station-5.jpg'},
  {id: 'zW5wpJY1rgQ', title: 'Night Drive lofi mix', art: '/app/photos/station-6.jpg'},
  {id: 'Xf3-4A-uEc8', title: 'Deep Focus Lofi Mix', art: '/app/photos/station-7.jpg'},
];
const CATS = [
  {name: 'Lofi', stations: STATIONS},
  {name: 'Praise', stations: [
    {id: 'WlfGXwLl4IQ', title: 'Top Praise and Worship - King of Kings', art: '/app/photos/praise-0.jpg'},
    {id: 'Av7hluNN7Ro', title: 'Top Christian Songs - I Surrender', art: '/app/photos/praise-1.jpg'},
    {id: 'zlsrLf2Vn0U', title: 'Worship Songs - Goodness of God', art: '/app/photos/praise-2.jpg'},
    {id: 'GLm0M-d1bRU', title: 'Powerful Worship Songs Collection', art: '/app/photos/praise-3.jpg'},
    {id: 'in3dj6d6a_E', title: 'I Speak Jesus - Best Worship Songs', art: '/app/photos/praise-4.jpg'},
    {id: 'ZxpVe3EuQ1w', title: 'Top Praise and Worship Playlist', art: '/app/photos/praise-5.jpg'},
  ]},
  {name: 'Classical Lofi', stations: [
    {id: 'staQKJfxwYc', title: 'Classical lofi for mental clarity', art: '/app/photos/classical-0.jpg'},
    {id: '1vbGZySVHcc', title: 'Classical lofi for minds that need silence', art: '/app/photos/classical-1.jpg'},
    {id: 'cYPJaHT5f3E', title: 'Peaceful Day, calm piano', art: '/app/photos/classical-2.jpg'},
    {id: 'ag7mdF9qEns', title: "Classical music but it's lofi IX", art: '/app/photos/classical-3.jpg'},
  ]},
];
let ytCat = 0;
function switchCat(i) {
  ytCat = i;
  const st = CATS[i].stations[0];
  const keep = ytNode ? ytNode.className : 'ytwrap';
  buildPlayer(st, st.art);
  ytNode.className = keep;
}
function switchStation(dir) {
  const list = CATS[ytCat].stations;
  let i = list.findIndex(x => x.id === ytId);
  i = ((i < 0 ? 0 : i) + dir + list.length) % list.length;
  const st = list[i];
  const keep = ytNode ? ytNode.className : 'ytwrap';
  buildPlayer(st, st.art);
  ytNode.className = keep;
}
function buildPlayer(v, art) {
  if (ytNode) ytNode.remove();
  ytId = v.id;
  try { localStorage.setItem('ytVideo', JSON.stringify({id: v.id, title: v.title})); } catch (e) {}
  ytNode = document.createElement('div');
  ytNode.className = 'ytwrap';
  const f = document.createElement('iframe');
  f.src = 'https://www.youtube-nocookie.com/embed/' + v.id +
    '?autoplay=1&rel=0&playsinline=1&enablejsapi=1&origin=' + encodeURIComponent(location.origin);
  f.className = 'ytframe';
  f.allow = 'autoplay; encrypted-media; fullscreen';
  f.allowFullscreen = true;
  f.referrerPolicy = 'strict-origin-when-cross-origin';
  const img = document.createElement('img');
  img.className = 'ytart'; img.src = art || '/app/photos/music-art.jpg';
  img.onerror = () => { img.style.display = 'none'; };
  const hide = document.createElement('button');
  hide.className = 'ythide'; hide.textContent = '\u00d7';
  const showBtn = document.createElement('button');
  showBtn.className = 'ytshow'; showBtn.textContent = 'Music'; showBtn.hidden = true;
  hide.onclick = () => { ytNode.classList.add('hidden'); showBtn.hidden = false; };
  showBtn.onclick = () => { ytNode.classList.remove('hidden'); showBtn.hidden = true; };
  const prev = document.createElement('button');
  prev.className = 'ytprev'; prev.textContent = '\u25C0';
  prev.onclick = () => switchStation(-1);
  const next = document.createElement('button');
  next.className = 'ytnext'; next.textContent = '\u25B6';
  next.onclick = () => switchStation(1);
  const pause = document.createElement('button');
  pause.className = 'ytpause'; pause.textContent = '\u275A\u275A';
  let paused = false;
  pause.onclick = () => {
    paused = !paused;
    f.contentWindow.postMessage(JSON.stringify({event: 'command', func: paused ? 'pauseVideo' : 'playVideo', args: []}), '*');
    pause.textContent = paused ? '\u25B6' : '\u275A\u275A';
  };
  const label = document.createElement('div');
  label.className = 'ytlabel'; label.textContent = v.title || '';
  const pills = document.createElement('div');
  pills.className = 'ytpills';
  CATS.forEach((cat, i) => {
    const p = document.createElement('button');
    p.className = 'ytpill' + (i === ytCat ? ' on' : '');
    p.textContent = cat.name;
    p.onclick = () => switchCat(i);
    pills.appendChild(p);
  });
  img.style.pointerEvents = 'auto';
  img.onclick = label.onclick = () => {
    const btn = [...document.querySelectorAll('nav button')].find(b => b.textContent === 'Music');
    if (btn) btn.click();
  };
  label.style.pointerEvents = 'auto';
  ytNode.append(f, img, hide, prev, next, pause, label, pills);
  document.body.appendChild(showBtn);
  document.body.appendChild(ytNode);
}
screen('Music', c => {
  clearTimeout(rotTimer);
  if (ytNode) ytNode.classList.remove('hidden');
  if (ytNode) ytNode.classList.remove('hidden');
  const v = c.data.video || {};
  if (!v.id) { ytNode = null; ytId = null; return [h('h1', {}, 'Music'),
    card('YouTube', h('p', {className: 'bigverse'}, 'Nothing queued. Set data.video to a YouTube video id and title, or pick a station.'))]; }
  if (!ytNode || v.id !== ytDataId) {  // only a fresh data.video rebuilds; station flips survive tab swaps
    ytDataId = v.id;
    const st = CATS.flatMap(c => c.stations).find(x => x.id === v.id);
    if (st) ytCat = CATS.findIndex(c => c.stations.includes(st));
    buildPlayer(v, st ? st.art : null);
  }
  return [
    h('h1', {}, v.title || 'Music'),
    h('div', {className: 'ytspacer'}),
    h('p', {className: 'verse'}, 'Use the inset controls for stations, or stop from the phone.'),
  ];
}, {
  phone: c => [
    card('Music', h('p', {}, (c.data.video || {}).title || 'Nothing queued')),
    button('Stop music', () => c.act('stop_video', {})),
    back(c),
  ],
});

screen('Finance', c => {
  rotate(c, 'Finance');
  if (ytNode) { ytNode.classList.add('hidden');
    const sb = document.querySelector('.ytshow'); if (sb) sb.hidden = false; }
  const fin = c.data.finance || {};
  const bar = b => {
    const pct = Math.min(100, Math.round(100 * b.value / b.line));
    const over = b.value > b.line;
    return h('div', {className: 'finbar'},
      h('div', {className: 'finbar-head'},
        h('span', {}, b.label),
        h('span', {className: over ? 'fin-over' : 'fin-under'},
          `$${b.value.toLocaleString(undefined, {minimumFractionDigits: 2})} / $${b.line.toLocaleString()}`)),
      h('div', {className: 'finbar-track', innerHTML:
        `<div class="finbar-fill${over ? ' over' : ''}" style="width:${pct}%"></div>`}),
      h('p', {className: 'finbar-note'}, over
        ? `$${(b.value - b.line).toFixed(2)} over the line`
        : `$${(b.line - b.value).toFixed(2)} of headroom`));
  };
  const donut = parts => {
    const total = parts.reduce((a, p) => a + p.value, 0) || 1;
    const colors = ['#a7c957', '#e0a458', '#6a9cc6', '#c66a8a', '#8a7fc6'];
    let acc = 0;
    const segs = parts.map((p, i) => {
      const frac = p.value / total;
      const dash = `${(frac * 251.3).toFixed(1)} 251.3`;
      const off = (62.8 - acc * 251.3).toFixed(1);
      acc += frac;
      return `<circle cx="60" cy="60" r="40" fill="none" stroke="${colors[i % colors.length]}" stroke-width="22" stroke-dasharray="${dash}" stroke-dashoffset="${off}"/>`;
    }).join('');
    const legend = parts.map((p, i) =>
      `<div class="fin-legend"><span><span class="fin-dot" style="background:${colors[i % colors.length]}"></span>${p.label}</span><strong>$${p.value.toLocaleString(undefined, {minimumFractionDigits: 2})}</strong></div>`).join('');
    return h('div', {className: 'fin-donut'},
      h('div', {innerHTML: `<svg viewBox="0 0 120 120" width="150" height="150">${segs}<text x="60" y="57" text-anchor="middle" fill="#f2e8d8" font-size="11" font-weight="700">$${total.toLocaleString(undefined, {minimumFractionDigits: 2})}</text><text x="60" y="72" text-anchor="middle" fill="#b8a88f" font-size="8">cash</text></svg>`}),
      h('div', {innerHTML: legend}));
  };
  const history = rows => {
    const max = Math.max(1, ...rows.flatMap(r => [r.a || 0, r.b || 0]));
    const bw = 46, gap = 26, H = 125;
    let x = 30, bars = '', labels = '';
    rows.forEach(r => {
      const ah = Math.round(H * (r.a || 0) / max), zh = Math.round(H * (r.b || 0) / max);
      bars += `<rect x="${x}" y="${H - ah}" width="${bw}" height="${ah}" rx="5" fill="#a7c957"/>`;
      bars += `<rect x="${x + bw + 6}" y="${H - zh}" width="${bw}" height="${zh}" rx="5" fill="#e07a3f"/>`;
      labels += `<text x="${x + bw}" y="${H + 22}" text-anchor="middle" fill="#b8a88f" font-size="15">${r.month}</text>`;
      x += bw * 2 + gap + 6;
    });
    return h('div', {innerHTML: `<svg viewBox="0 0 ${x + 10} ${H + 34}" width="100%">${bars}${labels}</svg><div class="fin-hist-legend"><span><svg width="16" height="16" style="vertical-align:-2px;margin-right:8px"><rect width="16" height="16" rx="3" fill="#a7c957"/></svg>${(fin.seriesLabels || ['Series A', 'Series B'])[0]}</span><span><svg width="16" height="16" style="vertical-align:-2px;margin-right:8px"><rect width="16" height="16" rx="3" fill="#e07a3f"/></svg>${(fin.seriesLabels || ['Series A', 'Series B'])[1]}</span></div>`});
  };
  return [
    h('h1', {}, 'Finance'),
    grid(
      card('Spend vs lines', ...(fin.bars || []).map(bar)),
      card('Cash by account', donut(fin.cash || [])),
    ),
    grid(
      card('Spend history by month', history(fin.history || [])),
      card('Accounts', h('div', {className: 'fin-accounts', innerHTML:
        rowsOr(fin.accounts, {name: 'Not pushed', balance: ''})
          .map(a => `<div class="fin-legend"><span>${a.name}</span><strong>${a.balance}</strong></div>`).join('')})),
    ),
    h('p', {className: 'verse'}, (fin.notes || []).join(' ') + (fin.updated ? ` Updated ${fin.updated}.` : '')),
  ];
});

