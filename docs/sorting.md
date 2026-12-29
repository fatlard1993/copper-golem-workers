# How it sorts

The copper golem's sorting is a good idea done blind. It carries an item to the nearest chest it has not tried, opens it, waits, and only then looks inside. It forgets everything after each delivery, never reaches past the ten nearest chests, carries an item with no home forever, and drops anything into the nearest empty chest. Here it does the same job with its eyes open:

- **It remembers.** A golem remembers what it saw in every chest it opened, and walks a stack straight to the chest that holds it. Rearrange your storage and it learns the new layout as it goes: what it remembers is checked when it gets there, and forgotten after a day.
- **Whole stacks.** It carries a whole stack at a time, as big as the copper chest holds. With [stackz](https://github.com/fatlard1993/stackz) installed, that is a whole stackz stack.
- **Things go beside their kind.** An item with no chest of its own goes to the chest whose items are most like it: oak planks to the spruce planks, polished andesite to the andesite, then things near it in the creative menu. Only with nothing like it does it start an empty chest.
- **No jams.** An item with nowhere at all to go goes back to the copper chest and is left there for a while, so the rest still gets sorted.
- **Every chest in reach**, not only the ten nearest: any within 32 blocks out and 8 up or down, including the third row of a wall of chests.

## Leave alone

Some chests are not for sorting: a shop's stock, a trap, your own mess. Sneak and right-click your golem with an empty hand to open its programs, and choose Sort. Under its steps is what is left alone, and two buttons to add to it:

- **A chest**: the screen closes, and you right-click the chest. Either half of a double chest stands for both.
- **An area**: you right-click two opposite corners, one at the bottom and one at the top. The area is every block from one to the other, those two with it, up to 128 each way, and its size is shown as you look for the second. Two corners on the floor make an area only as high as the floor, with no chest in it, and the screen says so.

Sneak to cancel. While the list is open, and while you point, what is left alone near you is outlined.

A golem takes nothing from what is left alone, puts nothing in it, fetches no ice from it, and picks nothing up off the floor of an area. This goes for copper chests, chests and ice boxes, and for every sorting golem in that dimension, whoever's it is. A golem on its way there turns round. If it was carrying something, that goes to another home, or back to a copper chest, and with neither the golem holds it until there is somewhere.

The ✕ beside an entry takes it off the list, for whoever added it or an operator.

A program's `sort` step leaves the same things alone. Its `take` and `put` do not: they are you saying so. That includes a copy of Sort, whose first step takes from the nearest copper chest whether it is left alone or not.

## What is on the floor

With nothing in its hand, a sorting golem picks up what has been left lying about, as far off as it reaches for chests, and puts it where it belongs.

- **Not straight away.** Something has to lie there ten seconds first, so what you drop for a friend, or by mistake, is yours to pick up. After that it goes in a chest, and so does whatever spills when you die near your golem without a grave or a head to hold it.
- **Only with a copper chest in reach** that has room, as that is where a thing with no other home goes.
- **Not out of water**, so the stream of a farm still carries its drops to your hopper.
- A golem running a program does only what the program says. It has [`pick up`](programs.md) for this.

## Ice boxes

With [Lets Cook](https://github.com/fatlard1993/lets-cook) installed, a sorting golem looks after the ice boxes in reach.

- **Food goes in an ice box first**, before even a chest that holds the same food, and to a chest when the boxes are full. Rotten flesh, spider eyes, poisonous potatoes, pufferfish, chorus fruit, golden apples and water buckets are left to the chests.
- **What only goes into food**, like wheat or eggs, joins its own kind in a box. Otherwise it goes to a chest, and to a box only when no chest suits it.
- **It keeps them in ice.** When a box is down to a quarter of its ice, the golem fetches more from a chest or copper chest. It keeps 16 ice in each box, or 4 packed ice, 1 blue ice, 64 snow blocks or 16 snowballs, whichever the box has in it, and leaves the rest where it is.
- **It has to know where the ice is.** It remembers the chests it has seen ice in, and looks in ones it does not know. Ice put in the copper chest is always found.
