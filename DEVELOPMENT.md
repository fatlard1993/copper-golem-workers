# Development

## Building

```
./gradlew build
```

or, from anywhere in the suite, `mc-build copper-golem-workers`.

Compiles against Pandorical's working tree as a subproject, and against
chest-utils' and moredoor's built jars as optional compile-only dependencies. If
either is checked out but not built, the build stops and says so rather than
quietly dropping the lock checks. stackz is never compiled against: a golem asks
every stack and container its own limit, which is all stackz changes.

## How it fits together

| class | what it holds |
|---|---|
| `Sorting` | the behaviour that replaces vanilla's sorter in the golem's brain: choosing, walking, opening, taking, putting |
| `Ledger` | what a golem saw in each container (saved on the golem) |
| `Likeness` | how alike two items are: family by narrow tag or name stem, category by creative-menu order |
| `Containers` | taking a whole stack and putting one in, by the container's own limits |
| `Owners` | who a golem works for (saved), building and claiming |
| `Access` | what a golem may open or break: vanilla's lock, then chest-utils, moredoor and Kragle, by its owner's id |
| `program/` | programs as data, no Minecraft: steps, targets, the trigger, parsing and printing, and `Draft`, the lines both screen views edit |
| `Programs` | the program a golem has (saved as its text) and why its last run failed |
| `Runner` | carries out a program's steps, waiting on its trigger |
| `Hands`, `Tool` | what a golem's body can reach and see; breaking and placing as a copper pickaxe and a hand |
| `Possession` | becoming the golem to record a program |
| `ProgramScreen` | the Pandorical screen: blocks view and text view |
| `GolemCommand` | `/golem program` |

`CopperGolemAiMixin` swaps the sorter in where the golem's brain is built,
handing `Sorting` vanilla's animation callbacks unchanged. `Sorting` extends
vanilla's class only so the brain still takes it; it overrides every method
that does anything.

The owner of a built golem comes from `BlockItemMixin`, which holds the placing
player for the length of `BlockItem.place`: the pumpkin builds the golem inside
its own placing, before anything else hears of the player.

`DoorBlockMixin` runs at priority 900, ahead of moredoor's own `setOpen`
injection, which swings a door for any mob.

## Tests

```
./gradlew test
```

runs the program model's unit tests: parsing, printing, triggers, and the
draft both screen views edit.

```
xvfb-run -a -s "-screen 0 2048x1152x24" ./gradlew runClientGameTest -Ptest.level=full
```

Without `-Ptest.level=full` only the smoke run happens, and every test still
prints PASSED. Each body prints its own lines (how many ticks a delivery took),
so a full run can be told from a smoke one.

chest-utils, moredoor and stackz go on the tests' runtime from their built
jars. With stackz there, the whole-stack test moves 200 at once.
