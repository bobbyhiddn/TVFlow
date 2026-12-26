app({name: 'My TV app'});

screen('Hello', c => [
  h('h1', {}, c.data.title),
  grid(card('What to do next', list(c.data.next)), join()),
], {join: true});
