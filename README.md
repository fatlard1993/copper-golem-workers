# Copper Golem Workers

A Minecraft Fabric mod. Copper golems that sort properly.

## What This Mod Does

The copper golem's sorting is a good idea done blind. It carries an item to the nearest chest it has not tried, opens it, waits, and only then looks inside. It forgets everything after each delivery, never reaches past the ten nearest chests, carries an item with no home forever, and drops anything into the nearest empty chest. Here it does the same job with its eyes open:

- **It remembers.** A golem remembers what it saw in every chest it opened, and walks a stack straight to the chest that holds it. Rearrange your storage and it learns the new layout as it goes: what it remembers is checked when it gets there, and forgotten after a day.
- **Whole stacks.** It carries a whole stack at a time, as big as the copper chest holds. With [stackz](https://github.com/fatlard1993/stackz) installed, that is a whole stackz stack.
- **Things go beside their kind.** An item with no chest of its own goes to the chest whose items are most like it: oak planks to the spruce planks, polished andesite to the andesite, then things near it in the creative menu. Only with nothing like it does it start an empty chest.
- **No jams.** An item with nowhere at all to go goes back to the copper chest and is left there for a while, so the rest still gets sorted.
- **Every chest in reach**, not only the ten nearest, including the third row of a wall of chests.

## Who It Works For

A copper golem works for the player who built it. A golem nobody owns (built by a dispenser, or there before this mod) is claimed by the first player to **sneak and right-click it with an empty hand**. Doing it again tells you whose it is.

A golem opens what its owner may open, and nothing more:

- A chest locked with [Chest Utils](https://github.com/fatlard1993/chest-utils) is sorted into by its owner's golems and their guests' golems, and nobody else's.
- A door locked with [More Doors](https://github.com/fatlard1993/moredoor) opens for its owner's golems and their guests' golems. Without this, any mob walks through a locked door.
- An operator's golem gets no operator's pass: it is a worker, not a key to every chest on the server.
- A block glued with [Kragle](https://github.com/fatlard1993/kragle) is broken only by the golems of whoever glued it, and a locked chest or door only by golems whose owner may break it.
- A golem nobody owns opens only what is open to everyone, and breaks nothing locked.

## For Datapacks

Where a golem takes from and puts into are block tags: `copper-golem-workers-justfatlard:sources` (copper chests) and `copper-golem-workers-justfatlard:destinations` (chests and trapped chests). Add barrels, or anything else with an inventory.

## Programs

A golem can do more than sort. Give it a program and it runs that instead, step by step, round and round:

```
take #logs from nearest chest
put any into 10 64 -3
flip nearest lever
break 4 64 7
place 4 64 7
press nearest #buttons
wait 40
sort
```

| Step | What it does |
|---|---|
| `take <item> from <where>` | Takes a whole stack from a container. Needs an empty hand |
| `put <item> into <where>` | Puts what it holds into a container |
| `press <where>` / `flip <where>` | Presses a button, flips a lever |
| `break <where>` | Breaks a block as a copper pickaxe does: as slowly, and with drops only where a copper pickaxe gets them. What drops lands in its hand |
| `place <where>` | Places the block it holds |
| `walk to <where>` | Walks there, onto a pressure plate or just to be there |
| `wait <ticks>` | Stands still |
| `sort` | Files what it holds, as a sorting golem would |

An item is `any`, an id like `cobblestone`, or a tag like `#logs`. A place is a position, `x y z`, or `nearest` and a block id or tag: `nearest chest`, `nearest #buttons`. For taking and putting, nearest means the nearest container that can do it. Bare names are Minecraft's.

### When It Runs

A program runs over and over unless a line says when:

| Line | Runs |
|---|---|
| `when powered <where>` | once each time that block becomes powered. A pulse that comes while it is busy runs it once more after |
| `while powered <where>` | over and over, for as long as that block is powered |

Anything redstone can do can set a golem off: a button, an observer, a daylight sensor, a comparator reading a chest. A lever, button or pressure plate counts as powered when it is on; any other block when power reaches it.

A step it cannot do stops the run: it puffs smoke, puts back whatever it was carrying, walks home and rests before starting over. Its owner can ask why with `/golem program`, which says which step stopped and what was wrong.

### Showing It

**Sneak and right-click your own golem with an empty hand and you become it** for a minute: its size, its reach, holding only what it holds. Everything you do is written down as a step: open a container to take its first stack or put yours, place, break, press, flip, step on a pressure plate. Hold sneak to finish, and you are back where you stood with everything you had. Your things are kept safe meanwhile, even through a crash.

### Editing It

**Right-click your own golem with an empty hand** (while it holds nothing) to open its program, or look at it and use `/golem program edit`. The screen shows it two ways, and you can switch between them freely:

- **Blocks**: a row a step, with a box for each item and place. Add steps with the verb buttons, and move or remove them with the arrows and the cross.
- **Text**: a line a step, as written above.

A line that does not make sense is marked red, and the first problem is said underneath. Nothing reaches the golem until **Save**, which waits until every line is right. **Sort instead** forgets the program. The screen needs Pandorical on the player's side.

Without it, `/golem program set <steps>`, looking at your golem, with `;` between steps. `/golem program` shows it, and `/golem program clear` sets it sorting again.

Steps are written down by exact position; change one to `nearest` to make it find its own.

## Installing

Server-side, beside [Pandorical](https://github.com/fatlard1993/pandorical). Players need nothing. Development notes are in [DEVELOPMENT.md](DEVELOPMENT.md).

## License

MIT, see [LICENSE](LICENSE).
