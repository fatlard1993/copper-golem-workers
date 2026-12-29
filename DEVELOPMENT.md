# Development

## Building

```
./gradlew build
```

or, from anywhere in the suite, `mc-build copper-golem-workers`.

Compiles against Pandorical's working tree as a subproject. The mod itself names
no other mod: chest-utils, moredoor and Kragle each register their own locks
with Pandorical's work rights, which a golem's work asks. The gametests compile
and run against their built jars, so the locks are tested for real; if one is
checked out but not built, the build stops and says so rather than quietly
dropping those tests. stackz is never compiled against: a golem asks every stack
and container its own limit, which is all stackz changes.

The program language and the runner that carries a program out live in
Pandorical (`justfatlard.pandorical.program`), shared with every worker that
runs programs, NPCs included. This mod is the golem's side of it.

## How it fits together

| class | what it holds |
|---|---|
| `Sorting` | the behaviour that replaces vanilla's sorter in the golem's brain: choosing, walking, opening, taking, putting |
| `Ledger` | what a golem saw in each container (saved on the golem) |
| `Likeness` | how alike two items are: family by narrow tag or name stem, category by creative-menu order |
| `Owners` | who a golem works for (saved), building and claiming |
| `Access` | what a golem may open or break, as Pandorical's work rights answer for its owner's id |
| `Library` | a player's programs (saved on the player), Sort built in, and the limit setting |
| `Programs` | the program a golem runs (its own copy, by id, so it works while its owner is away), keeping it current, and why its last run failed |
| `Rods` | the program's colour on the knob of the golem's rod, as a Pandorical overlay |
| `LeftAlone` | chests and areas golems do not sort, saved with each dimension; `appliesTo` says whose golems, `mayRemove` who may take one off |
| `Marking` | pointing at a chest or an area to leave alone, and the outlines |
| `IceBoxes` | what a sorting golem keeps in an ice box: which food goes there first, how much ice, and when it is low |
| `GolemWorker` | the golem as Pandorical's runner drives it: walking and looking by its brain, resting by the brain's cooldown, sorting by `Sorting`, vanilla's chest animations, its copper words |
| `Hands` | what only the golem's own navigation answers: how far a path gets it, and standing still |
| `Possession` | becoming the golem to record a program |
| `ProgramScreen` | the Pandorical screen: the library's chips, blocks view and text view |
| `GolemCommand` | `/golem program` (show, set, edit, use, delete, clear, keep), `/golem programs`, `/golem share` and `/golem shelf` |
| `Sharing`, `Shelf` | offering a program to a player as a notice, the one-line text form; the server's shelf of shared programs, kept on the overworld |
| `puzzle/GolemPuzzles` | the golem puzzles, a game of PvP Dimensions declared as its `pvp-dimensions-game` entrypoint and so loaded only beside it: each level built, checked once a second, the foreman's talk and hints |
| `puzzle/Puzzles`, `puzzle/Room` | the levels, each with its job, hints, the programs that solve it and the check; the room they are built in, swept bare between levels |
| `integration/GolemLessons` | with Village Quests loaded, the toolsmith's seven lessons through its `LessonApi`; a lesson about something built rather than carried checks the player's saved programs, their golems within 16 blocks or a statue in their inventory (`Statues.programOn`) |

`CopperGolemAiMixin` swaps the sorter in where the golem's brain is built,
handing `Sorting` vanilla's animation callbacks unchanged. `Sorting` extends
vanilla's class only so the brain still takes it; it overrides every method
that does anything.

The owner of a built golem comes from `BlockItemMixin`, which holds the placing
player for the length of `BlockItem.place`: the pumpkin builds the golem inside
its own placing, before anything else hears of the player. `CopperGolemMixin`
reads it in `CopperGolem.spawn`, which vanilla calls only for a built golem.

`ServerPlayerMixin` takes the drop key while a player is a golem: the whole
stack is thrown the golem's way and recorded as a `throw` step, instead of the
one item the key would drop.

`DoorBlockMixin` runs at priority 900, ahead of moredoor's own `setOpen`
injection, which swings a door for any mob.

The rod textures in `assets/.../textures/entity/rod/` are the knob of the
vanilla copper golem texture (the 4x4x4 box at texture offset 37, 0), its
shading kept by brightness, in each dye's colour.

## Tests

```
./gradlew test
```

runs the program model's unit tests: parsing, printing, triggers, and the
draft both screen views edit.

The README's example programs live in `src/gametest/resources/examples`, one
`.golem` file each. The unit tests check that the README shows each file exactly,
and its one-line paste form too. The `Examples` gametest runs each file in a
yard built as its notes say, then idles them all and fails on any step that
failed. To change an example, change its file, then the README's two copies.

Each golem puzzle's last hint is a program that solves it. `PuzzleAnswersTest`
checks every one parses and is shown in the hint; the `PuzzlesSolve` gametest
builds all eight rooms side by side, runs those programs, and fails on any level
they leave unsolved, or any solved before a golem has worked. It needs PvP
Dimensions built (`mc-build pvp-dimensions`), which the build compiles against.
With `-Ppictures`, `GolemsPictured` also plays the pen through `/pvp play`, its
golem given the answer, and takes the puzzles page's picture,
`screenshots/golem_puzzles`, cropped with `mc-shots --crop 60,0,1590,850`.

```
xvfb-run -a -s "-screen 0 2048x1152x24" ./gradlew runClientGameTest -Ptest.level=full
```

Without `-Ptest.level=full` only the smoke run happens, and every test still
prints PASSED. Each body prints its own lines (how many ticks a delivery took),
so a full run can be told from a smoke one.

The client loads Pandorical from `../pandorical/build/libs`, which any other
build that includes Pandorical rewrites. A run that crashes at load with
`invalid LOC header` lost that race, not a test. To run undisturbed, copy the
committed trees and the sibling jars somewhere private and run there:

```
I=/some/private/dir; mkdir -p $I
git -C ../pandorical archive --prefix=pandorical/ HEAD | tar -x -C $I
git archive --prefix=copper-golem-workers/ HEAD | tar -x -C $I
for m in chest-utils moredoor kragle stackz; do
  mkdir -p $I/$m/build/libs; cp ../$m/gradle.properties $I/$m/
  cp ../$m/build/libs/$m-$(grep ^mod_version ../$m/gradle.properties | cut -d= -f2 | tr -d ' ').jar $I/$m/build/libs/
done
cd $I/copper-golem-workers && xvfb-run -a -s "-screen 0 2048x1152x24" ./gradlew runClientGameTest -Ptest.level=full
```

chest-utils, moredoor and stackz go on the tests' runtime from their built
jars. With stackz there, the whole-stack test moves 200 at once.

## The icon

```
python3 generate_icon.py
```

draws `icon.png` from the vanilla copper golem texture in Loom's cached
Minecraft jar (the face, its eyes, nose and rod) and this mod's light blue
rod texture for the knob. Same input, same bytes.
