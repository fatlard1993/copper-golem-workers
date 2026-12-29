# Copper Golem Workers

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/copper-golem-workers"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Copper golems that sort with their eyes open, and learn a job when you show them one.

![Four copper golems in front of a wall of chests around a copper chest: one with the plain copper knob on its rod, sorting, and three whose knobs are orange, lime and light blue, each holding what its program carries](screenshots/copper-golem-workers.jpg)

The copper golem's sorting is a good idea done blind. It opens a chest before it looks inside, forgets everything after each delivery, and never reaches past the ten nearest chests. Here it does the same job with its eyes open:

- **It remembers** what it saw in every chest it opened, and walks a stack straight to the chest that holds it.
- **Whole stacks**, as big as the copper chest holds.
- **Things go beside their kind**: oak planks to the spruce planks, polished andesite to the andesite.
- **No jams.** An item with nowhere at all to go goes back to the copper chest, so the rest still gets sorted.
- **It tidies up**: what is left lying on the floor is put away too.
- **It keeps ice boxes**, with [Lets Cook](https://github.com/fatlard1993/lets-cook) installed: food goes in them first, and they never want for ice while a chest has some.
- **It leaves alone what you say.** Point at a chest, or at two corners of an area, and golems [sort around it](docs/sorting.md#leave-alone).
- **Every chest in reach**, any within 32 blocks out and 8 up or down.

## Programs

A golem can do more than sort. Give it a program and it runs that instead, step by step, round and round.

- **Show it.** Press Record in your golem's programs and you become it for a minute; everything you do is written down as a step. Hold sneak to finish.
- **Or write it**, a step a line: `take #logs from nearest chest`, `use nearest lever`, `wait 40`. A program can repeat, choose, wait for redstone, answer a goat horn, and ask whoever clicks it a question.
- **Sneak and right-click your own golem with an empty hand** to open your programs. A golem nobody owns is claimed by the first player to do that.
- Each program has a colour, which its golems wear on the knob of their rod. A sorting golem's knob stays copper.
- **Share** a program with a player, with the whole server, or as text. **Statue** turns a golem into a statue you can carry, its program kept in the copper.

![The program screen open on a program called Cobble mover, in the blocks view: chips for Sort and three programs across the top, then rows for when powered, take cobblestone from the nearest copper chest, put cobblestone into a chest, and wait 20 ticks, over the verb buttons](screenshots/copper-golem-workers-screen.jpg)

A golem opens what its owner may open, and nothing more.

## Golem puzzles

With [PvP Dimensions](https://github.com/fatlard1993/pvp-dimensions) installed, `/pvp play copper-golem-workers-justfatlard:golem_puzzles` opens a room with a job in it that only a golem may do, and a foreman with hints. Eight levels, from fetching a stack to running a shop.

## Learn more

- [How it sorts](docs/sorting.md): what a sorting golem remembers, how much it carries, where an item with no chest of its own goes, and how far it reaches.
- [Who it works for](docs/owners.md): claiming a golem, and the locked chests, doors and glued blocks it may open or break.
- [Programs](docs/programs.md): recording, editing, sharing and statues, every step a program can take, repeats, choices, clicks and questions, goat horns, and when it runs.
- [Example programs](docs/examples.md): fourteen worked programs, from chest to chest on a lever to a doorman, a shopkeeper and a ferry called over with a goat horn, each on one line to paste.
- [Golem puzzles](docs/puzzles.md): the eight rooms, what each teaches, and the foreman's hints.
- [The toolsmith will teach you](docs/toolsmith.md): the lessons a toolsmith gives with [Village Quests](https://github.com/fatlard1993/village-quests), from your first golem to a program that talks back.

## For server owners

### Installing

Server-side, beside [Fabric API](https://modrinth.com/mod/fabric-api) and [Pandorical](https://github.com/fatlard1993/pandorical). [PvP Dimensions](https://github.com/fatlard1993/pvp-dimensions), where installed, plays the golem puzzles. Players need Pandorical on their own game as well: a server running it turns away a Java game without it. The program screen is drawn by it; programs can be given by command or by Record too. Development notes are in [DEVELOPMENT.md](DEVELOPMENT.md).

### For datapacks

Where a golem takes from and puts into are block tags: `copper-golem-workers-justfatlard:sources` (copper chests) and `copper-golem-workers-justfatlard:destinations` (chests and trapped chests). Add barrels, or anything else with an inventory. `copper-golem-workers-justfatlard:ice_boxes` is what it keeps food and ice in, and the item tag `copper-golem-workers-justfatlard:not_for_ice_boxes` is food it does not put there first.

### License

MIT, see [LICENSE](LICENSE).
