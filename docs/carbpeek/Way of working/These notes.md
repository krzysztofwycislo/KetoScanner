---
parent: "[[Way of working]]"
order: 5
---
# These notes

A task that makes a note untrue updates it in the same commit, and `py docs/build_map.py` draws the mind map again.

- Every note is one card: its title and its first paragraph go on the map, and more detail may follow below. A note's children live in a folder of the same name next to it (`Mobile app.md` and `Mobile app/Features.md`).
- Each note's properties name the note above it, such as `parent: "[[Mobile app/Features]]"` (`"[[CarbPeek]]"` for a main part), and `order` sets its place among its siblings. These are the only links, so the graph view shows the same tree as the map.
- A platform has three children: Features, Release and General. Each platform is released differently, so each has its own Release.
- A feature that uses the network has one child per API: what it calls and where.
- A note without a parent is left off the map. Only big changes belong here, never single bugs or small screen changes.
