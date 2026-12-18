# How it sorts

The copper golem's sorting is a good idea done blind. It carries an item to the nearest chest it has not tried, opens it, waits, and only then looks inside. It forgets everything after each delivery, never reaches past the ten nearest chests, carries an item with no home forever, and drops anything into the nearest empty chest. Here it does the same job with its eyes open:

- **It remembers.** A golem remembers what it saw in every chest it opened, and walks a stack straight to the chest that holds it. Rearrange your storage and it learns the new layout as it goes: what it remembers is checked when it gets there, and forgotten after a day.
- **Whole stacks.** It carries a whole stack at a time, as big as the copper chest holds. With [stackz](https://github.com/fatlard1993/stackz) installed, that is a whole stackz stack.
- **Things go beside their kind.** An item with no chest of its own goes to the chest whose items are most like it: oak planks to the spruce planks, polished andesite to the andesite, then things near it in the creative menu. Only with nothing like it does it start an empty chest.
- **No jams.** An item with nowhere at all to go goes back to the copper chest and is left there for a while, so the rest still gets sorted.
- **Every chest in reach**, not only the ten nearest: any within 32 blocks out and 8 up or down, including the third row of a wall of chests.
