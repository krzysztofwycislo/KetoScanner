---
parent: "[[Flow]]"
order: 1
---
# Way of working

One owner with several Claude chats, in use since December 2026. A developer takes a task from plan to approval. This vault describes the project; the local task board holds the work.

## Roles

One owner with several Claude chats: Architect, two Developers, Designer, Salesman and User QA.

| Role | Does |
|---|---|
| Owner | Decides, approves every change, pushes, and does everything with accounts |
| Architect | Product and technical advice, keeps the task board in order |
| Developers | Each takes one task from start to finish, in a folder and on a branch of its own |
| Designer | Designs the screens on one design canvas |
| Salesman | Market, money, store texts and a second check of facts |
| User QA | Uses the app like a shopper and runs the rare regression test |

## Helpers

A developer doesn't write code itself: an analyst plans, a coder per platform builds, a reviewer checks, and a tester tries it.

## How a change flows

A task on the board, then plan, build, review and test. The owner approves before the commit, and decides when `develop` goes into `master`.

## Rules

This vault is the project's documentation and is public: what each part is, its architecture and the decisions. The task board is kept locally and holds the work: what changes, the plan, the log of each change, and private details. A task points to its note here, and a new feature gets its note, marked "Planned", before it is built. Builds run on the PC; GitHub only holds the code. The repository is public, so nothing secret is committed.

## These notes

A task that makes a note untrue updates it in the same commit, and `py docs/build_map.py` draws the mind map again.

- Every note is one card: its title and its first paragraph go on the map, and more detail may follow below. A note's children live in a folder of the same name next to it (`Mobile app.md` and `Mobile app/Features.md`).
- Each note's properties name the note above it, such as `parent: "[[Mobile app/Features]]"` (`"[[CarbPeek]]"` for a main part), and `order` sets its place among its siblings. These are the only links, so the graph view shows the same tree as the map.
- A main part has a `color` property (such as `"#42a5f5"`). The script paints that part's cards on the map and its notes in the graph view with it.
- A platform has three children: Features, Release and General. Each platform is released differently, so each has its own Release.
- A child is a note of its own only if it is a real part of the tree: a feature, an API or data source a feature uses, or a separate part of the project. Steps and aspects (signing, backups, rules) are `##` sections in their parent's note, and only the note's first paragraph goes on the map, so it sums them up.
- A feature that uses the network has one child per API: what it calls and where.
- `Flow` is the part about how the project is worked on and laid out. Two trees stand apart from the main one, below it on the map and as their own clusters in the graph: `Decisions`, one note per decision with its reason, and `Reference`, measurements and research the project relies on, each saying when it was checked. `DETACHED` in `build_map.py` lists them.
- A note without a parent is left off the map. Only big changes belong here, never single bugs or small screen changes.
