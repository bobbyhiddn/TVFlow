// A scoreboard: anyone with a phone can keep score.
app({name: 'Game night'});

screen('Scores', c => {
  const best = Math.max(...c.data.teams.map(t => t.score)), lead = c.data.teams.filter(t => t.score === best);
  return [
    h('h1', {}, best === 0 ? 'Ready to play' : lead.length > 1 ? 'It is a tie' : `In the lead: ${lead[0].name}`),
    h('div', {className: 'grid'}, c.data.teams.map(t => h('section', {className: 'card score' + (best && t.score === best ? ' ahead' : '')}, h('h2', {}, t.name), h('b', {}, String(t.score))))),
  ];
}, {
  // Pattern: count up and down. Starting over asks first, so a stray tap cannot wipe the scores.
  phone: c => [
    c.data.teams.map((t, i) => counter(t.name, t.score, () => c.act('score', {team: i, by: -1}), () => c.act('score', {team: i, by: 1}))),
    c.view.sure ? choose([{label: 'Keep the scores', value: 'no'}, {label: 'Start over', value: 'yes'}], null, v => { if (v === 'yes') c.act('reset', {}); c.move({sure: false}); }) : button('New game', () => c.move({sure: true})),
  ],
});
screen('Connect', () => [h('h1', {}, 'Keep score from your phone'), join()], {join: true});
