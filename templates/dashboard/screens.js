// A dashboard: an overview, then a chart you can open up from the phone or the TV remote.
app({name: 'Garden'});

screen('Today', c => [
  h('h1', {}, c.data.headline),
  h('div', {className: 'grid'}, c.data.tiles.map(t => tile(t.value, t.label))),
  grid(card('Coming up', table(['Day', 'Job'], c.data.jobs.map(j => [j.day, j.job]))), join()),
], {join: true});

const total = b => b.crops.reduce((n, x) => n + x.value, 0), beds = c => c.data.beds.map(b => ({name: b.name, value: total(b), label: `${total(b)} plants`}));
screen('Beds', c => {
  const bed = c.data.beds.find(b => b.name === c.view.bed);
  return bed
    ? [h('h1', {}, `${bed.name}: ${total(bed)} plants`), card('', bars(bed.crops)), h('div', {}, button('‹ All beds', () => c.move({bed: null})))]
    : [h('h1', {}, 'What is growing where'), card('', bars(beds(c), name => c.move({bed: name})))];
}, {
  // Pattern: open and back out. The phone lists what is on the TV; a tap opens it on both.
  phone: c => c.view.bed ? back('All beds', () => c.move({bed: null})) : rows(beds(c), b => c.move({bed: b.name})),
});
