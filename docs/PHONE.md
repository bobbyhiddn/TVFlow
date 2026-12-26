# The phone control pattern

Every phone gets the same four things, top to bottom:

1. **Screens:** one button for each, with the current one marked.
2. **Preview:** a small live copy of the TV, so nobody has to look up.
3. **Controls:** what this screen needs, and nothing else. This is the part you write.
4. **Pad:** scroll, and previous or next screen. It stays at the bottom, under the thumb.

## Two kinds of tap

| | Steer | Act |
|---|---|---|
| What changes | What everyone is looking at | The data itself |
| Call | `c.move({bed: 'Shade'})` | `c.act('tick', {job: 2})` |
| Where it lives | `c.view`, cleared when the screen changes | `data.json`, with undo |
| What you write | Nothing on the server | A function in `actions.py` |

Start with steering. Add an action only when someone on the couch needs to change something.

## The pieces

| You want to | Use | See it in |
|---|---|---|
| Pick one of a few, such as a filter or a period | `choose(options, current, pick)` | checklist |
| Open one of many | `rows(items, open)` | dashboard |
| Get back out | `back(label, press)` | dashboard |
| Step through in order | `stepper(label, back, next)` (leave one out to disable it) | slideshow |
| Count up and down | `counter(label, value, less, more)` | scoreboard |
| Set a level | `slider(label, value, min, max, set)` | |
| Do one thing | `button(label, press)` | scoreboard |
| Show something only the phone holder sees | `card(title, ...)` | slideshow |

## Rules that hold up in a living room

- **The phone and the TV open the same thing.** Tapping "Shade" on either one opens it on both.
- **Mirror the TV's words and order,** so people can find on the phone what they see on the TV.
- **Always leave a way back.** If a view can open, show `back()` while it is open. The TV remote's Back button clears the view too.
- **Ask before anything that wipes data.** The scoreboard keeps the question in the view: `c.move({sure: true})`.
- **Big targets, few of them.** Buttons are at least 3.4rem tall. More than about 20 rows wants a filter first.
- **Private on the phone is not secret.** Notes left off the TV screen are still sent to every connected device. Use `public.py` for real secrets.

## Writing an action

```python
def tick(data, job):
    if not isinstance(job, int) or isinstance(job, bool) or not 0 <= job < len(data["jobs"]):
        raise ValueError("There is no job like that.")
    data["jobs"][job]["done"] = not data["jobs"][job]["done"]

ACTIONS = {"tick": tick}
```

Edit the data in place. Check every value, because it came from a phone. A `ValueError` message is shown on the phone and nothing is saved.
