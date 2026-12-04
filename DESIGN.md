# Design

Where this mod is going, decided before it was built. What is built is in
DEVELOPMENT.md; this is the plan the building follows.

## What a copper golem is here

A worker that does things with its hands, slowly and visibly, on its owner's
behalf. Moving items between containers, pressing buttons, flipping levers,
breaking and placing blocks. Nothing it does is anything its body could not.

## Stage 1: the sorter, fixed

Vanilla's sorting (`TransportItemsBetweenContainers`) searches blind: it opens
the nearest chest it has not tried, waits three seconds, and only then looks.
It forgets everything after each delivery, can never reach past the ten nearest
chests, jams for good on an item with no home, and drops anything into the
nearest empty chest. Replaced, keeping its animations and sounds:

- **A ledger.** What the golem saw in each chest, kept with the golem and
  saved. A held item goes straight to its known home. Seen too long ago counts
  as not seen.
- **Choosing**: a chest it knows holds the item, then a chest it has not
  looked in, then the chest whose items are most like it (same family: a shared
  narrow tag or the same block in another variant; then same creative-menu
  category), then an empty chest, which starts a new category.
- **Homeless items go back.** With nowhere to go, the stack is returned to a
  copper chest and skipped there for a while, so the next stack gets sorted.
- **Whole stacks.** It takes a whole slot and asks every stack and container
  its own limit, so stackz's stacks move whole.
- **Blocks by tag.** Where it takes from and puts to are block tags
  (`copper-golem-workers-justfatlard:sources`, `:destinations`), vanilla's
  blocks by default, extendable by datapack.

## Ownership and permissions

A golem works with its **owner's** rights: never the rights of whoever wrote
the program it runs, since programs are copied. No operator bypass. Checked as
each action runs, not when it was recorded. An unowned golem is nobody: it uses
only unlocked and public things.

- Owner: the player who built it (placed the pumpkin), or who claimed an
  unowned one by sneak-using it with an empty hand.
- chest-utils locks, moredoor door locks: an owner's golem opens what its owner
  may open. Kragle: a golem breaks a glued block only if its owner glued it.

## Stage 2: programs

- **Recording by possession.** Press Record in your golem's program screen
  (or, on a client without one, sneak-use it with an empty hand) and become
  it for a short time: its eyes, reach, speed and one stack in hand.
  What you do is recorded as intent, not motion: steps the golem pathfinds
  between on replay.
- **Steps**: walk to, take, put, throw toward (the drop key, aimed: the arc lands where it says), use (a button pressed, a lever flipped, a gate, wooden door or trapdoor opened or shut: one
  verb, since what a hand does is the block's business), step on, break (as a copper
  pickaxe breaks, at its tier and speed), place, place on (the room on top of
  a block: a sapling on grass), pick up (items on the ground, walked to,
  and waited beside while just dropped; never ones the game keeps from
  being picked up; anywhere in reach, or with near only around a place,
  since tying it to a block made every farm's layout serve the step), wait,
  and built-ins such as
  sort.
- **Targets**: an exact position, or the nearest block matching a block id or
  tag. Every block match anywhere takes an id or a tag. `nearest grown <crop>`
  narrows the nearest to a crop at its last age, the same test as `is grown`:
  a field ripens unevenly, and `break nearest wheat` would cut whatever wheat
  was closest. A word in the place, not block states, which nobody types.
  Nearest is the nearest the golem has a way to, in steps and ifs alike, so
  an if asks about the block its steps will walk to; a shut gate or door
  then decides what a program can get at, whether a player works the gate or
  the program does with use. Recording records a gate or trapdoor worked, a
  way the golem never opens on its own; a wooden door it opens as it walks. Triggers are watched, not walked
  to, and take the nearest by distance. The twelve nearest are tried for a
  path, nearest first: pathfinding is the cost, and a dozen shut away is a
  build no golem is meant to work.
- **Generalized when recorded**: "took 16 cobblestone from slot 3" is "take
  cobblestone".
- **Failure**: a step that cannot be done abandons the run; the golem goes
  home and shows it. Tried again on the next trigger. It never improvises.

## Stage 3: the screen and triggers

- A Pandorical screen with two views of one program: blocks, and free text.
  The text is what is saved, so the two round-trip exactly.
- The screen opens on sneak-use with an empty hand, the gesture that claims
  an unowned golem; a plain empty hand stays vanilla's, which takes what the
  golem holds. Recording is a button on it, Record, not a gesture of its
  own: showing is a way to start writing, so a finished recording opens
  the screen on the program it made.
- A tool is what the golem holds, taken and put like anything else: no
  tool hand or equip step. `break` cuts with it where it beats the copper
  pickaxe, faster or getting drops, and only then wears it; the drops land
  beside the block when the hand is full of something else. `use` and
  `use on` use what it holds through a stand-in player at the golem
  (Fabric's FakePlayer), since vanilla items and mobs answer only players:
  what comes back goes back in its hand, worn, used up or changed (a bucket
  of milk).
- Retargeting a step is pointing, not recording: the place box's button
  closes the screen and the next block the player clicks, as themselves,
  fills it. No minute running and no golem's view for one position; where
  the golem can reach is still checked when it runs. The unsaved edits are
  held aside meanwhile, and wait for the screen's next opening on that
  golem if the player clicked from too far to reopen it.
- Sharing is a notice to one player, the server's shelf for everyone, or one
  line of text out of the game. Not books: the text is the program already,
  and a line with `;` between steps pastes back into the text view, which
  turns it into lines, and into `/golem program set`. The shelf is kept with
  the world, read-only to all but who shared it and operators, and running
  from it gives the golem its own copy, as running any program does.
- Redstone is the trigger language (observers, comparators, daylight
  sensors). Rather than the home block only, a trigger is a line of the
  program, `when powered <where>` (a run a pulse) or `while powered <where>`
  (runs while powered), so it is written, read and edited like a step, and
  can watch any block, including the nearest of a kind. No line: it loops.
- Typing redraws nothing but the red marks and the problem line, so the box
  being typed in keeps the keyboard. Save refuses a program that does not
  parse: a golem never runs half of what was being typed.
- Repeats and choices are lines too: `repeat N`, `if <condition>`, `else`
  and `end`, in the same flat list as the steps, each opener matched to its
  end as the program is read. Kept flat rather than nested so that a line is
  a row in the blocks view and a row in the text, and nesting is indentation.
  Conditions are asked on the spot, never walked to: what a block is, its
  crop grown, a container full, empty or holding so many, a door or gate
  open, power and its strength, someone or some mob near, items on the
  ground, day, night, rain, the golem's own health and copper. One form for
  all of them, `<where> is|has ...`, so a new observation is a word, not new
  grammar. Not `while`: that word is the trigger's. `use` toggles a door, so
  `is open` is what lets a program put one the way it wants it, whoever else
  worked it last. `near` takes several names between commas, any of them, a
  guest list, rather than an `or` for every condition.
- Programs belong to players, not golems: a library on the player, up to
  16 of their own (a server setting, 1 to 32), any of them given to any
  golem they own. Sort is built in and first: readable and copyable,
  never changed or deleted, and what a golem runs until told otherwise.
  It reads as the steps it amounts to (take from the nearest source, sort),
  though a golem on Sort runs the full sorter; a copy runs the steps.
- A golem keeps its own copy of its program, by id, so it works while its
  owner is offline. Saving reaches loaded golems at once and others when
  they next look while the owner is online. Deleting sets loaded golems
  back to Sort; an unloaded one keeps the program rather than losing it
  mid-job.
- Each program has a colour, worn on the knob of its golems' rods (a
  Pandorical overlay; vanilla clients see copper). Sort's is copper.
