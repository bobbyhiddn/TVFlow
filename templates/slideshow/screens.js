// A slideshow: the phone moves through it and holds your speaker notes. The notes never go on the TV screen.
app({name: 'Slides'});

const at = c => Math.min(c.view.slide || 0, c.data.slides.length - 1);
screen('Slides', c => {
  const s = c.data.slides[at(c)];
  // A picture goes in this folder: {"image": "lake.jpg"} shows /app/lake.jpg
  return [h('div', {className: 'slide'}, h('h1', {}, s.title), s.image && h('img', {src: `/app/${s.image}`, alt: s.title}), s.points && list(s.points)), h('p', {}, `${at(c) + 1} of ${c.data.slides.length}`)];
}, {
  // Pattern: step through, with private notes.
  phone: c => {
    const i = at(c), n = c.data.slides.length;
    return [
      stepper(`${i + 1} of ${n}`, i > 0 && (() => c.move({slide: i - 1})), i < n - 1 && (() => c.move({slide: i + 1}))),
      card('Your notes', h('p', {}, c.data.slides[i].notes || 'None for this slide.')),
      rows(c.data.slides.map((s, k) => ({name: s.title, label: k === i ? 'Showing' : String(k + 1), k})), s => c.move({slide: s.k})),
    ];
  },
});
screen('Connect', () => [h('h1', {}, 'Run the slides from your phone'), join()], {join: true});
