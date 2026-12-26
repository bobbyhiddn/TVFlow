'use strict';
let now = null, facts = null;
const lost = e => { $('status').textContent = e.status ? e.message : 'That didn’t reach the TV. Check that this phone is on the home Wi-Fi.'; }, tell = body => send(body).catch(lost);
function draw() {
  const s = SCREENS.find(x => x.name === now.screen) || SCREENS[0], c = {data: facts, view: now.view, go: name => tell({screen: name}), move: change => { now.view = {...now.view, ...change}; tell({view: now.view}); draw(); }, act: (name, args) => act(name, args).catch(lost)};
  $('name').textContent = document.title = APP.name;
  $('screens').replaceChildren(...SCREENS.map(x => h('button', {onclick: () => { now = {...now, screen: x.name, view: {}}; draw(); tell({screen: x.name}); }, ...(x === s ? {'aria-current': 'page'} : {})}, x.name)));
  $('controls').replaceChildren(...[s.phone ? s.phone(c) : []].flat(9).filter(Boolean));
}
const step = n => { const to = SCREENS[SCREENS.findIndex(x => x.name === now.screen) + n]; if (to) tell({screen: to.name}); };
$('up').onclick = () => tell({scroll: -1}); $('down').onclick = () => tell({scroll: 1});
$('back').onclick = () => now && step(-1); $('next').onclick = () => now && step(1);
// The preview is the TV page itself at full size, shrunk to the width of the phone.
new ResizeObserver(([e]) => { $('mini').firstChild.style.transform = `scale(${e.contentRect.width / 1920})`; }).observe($('mini'));
follow('phone', {
  show(live, data, moved) { facts = data; now = live; $('status').textContent = 'Tap a screen to show it on the TV.'; if (moved) draw(); },
  trouble(e) { $('status').textContent = e.status === 401 ? 'Scan the code on the TV again.' : 'Trying to reach the TV…'; },
});
