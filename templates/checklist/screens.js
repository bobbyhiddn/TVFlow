// A shared list: pick whose jobs to see, and tick them off from any phone.
app({name: 'Weekend'});

const mine = c => c.data.jobs.map((j, i) => ({...j, i})).filter(j => !c.view.who || j.who === c.view.who);
screen('Jobs', c => {
  const jobs = mine(c), left = jobs.filter(j => !j.done).length;
  return [
    h('h1', {}, left ? `${left} left${c.view.who ? ` for ${c.view.who}` : ''}` : 'All done'),
    grid(card('Jobs', checks(jobs.map(j => ({text: `${j.text} (${j.who})`, done: j.done})))), join()),
  ];
}, {
  join: true,
  // Patterns: filter, and tick. Filtering only changes the view. Ticking changes the data, through actions.py.
  phone: c => [
    choose([{label: 'Everyone', value: ''}, ...c.data.people], c.view.who || '', who => c.move({who})),
    rows(mine(c).map(j => ({...j, name: j.text, label: j.done ? '✓' : 'To do'})), j => c.act('tick', {job: j.i})),
  ],
});
