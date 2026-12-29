# Programs

A golem can do more than sort. Give it a program and it runs that instead, step by step, round and round.

### Showing it

**Press Record in your golem's programs and you become it** for a minute: its size, its reach, holding only what it holds. Everything you do is written down as a step: open a container to take its first stack or put yours, throw what you hold with the drop key, place, break, use a button or lever, step on a pressure plate. Waiting, choosing, picking things up, using an item on a creature and trading are not shown but written in after, and a click that cannot be shown says so. Hold sneak to finish, and you are back where you stood with everything you had, looking at what you showed it: a new program, its steps ready to change, run or build on. Your things are kept safe meanwhile, even through a crash: you get them back, where you stood, the next time you join, once nothing is holding you at the spawn ([Spawn Lock](https://github.com/fatlard1993/spawn-lock)'s password, say).

On a game that cannot show the program screen, sneaking and right-clicking your own golem with an empty hand becomes it straight away, and what you showed it comes back in chat.

### Your programs

Programs are yours, not the golem's: you keep up to 16 (a server setting), and give any of them to any golem you own. **Sort** comes first, built in. It is what a golem does until you give it something else, and you can read it and copy it but not change or delete it. Each program has a colour, which its golems wear on the knob of their rod, so you can tell at a glance who is doing what. A sorting golem's knob stays copper.

Save a program and every golem of yours running it takes the change.

### Editing them

**Sneak and right-click your own golem with an empty hand** to open your programs, or look at it and use `/golem program edit`. A plain right-click is the game's own: it takes what the golem is holding. A chip across the top for each program; the one the golem runs is green. The chosen one shows two ways, and you can switch between them freely:

- **Blocks**: a row a step, with a box for each item and place. Add steps with the verb buttons, and move or remove them with the arrows and the cross. The **◎** at the end of a place box points at a block for it: the screen closes, you right-click the block, and the screen opens again where you left it with the ways to write that block under the steps. It takes the nearest of its kind when that finds the block you clicked, and the exact spot when it would not; click another to change it: the nearest ripe one of a crop, any log or any door, `home`, or this exact spot. Nearest keeps working when the golem is moved, an exact spot does not. For a `place` step it takes the open space against the side you clicked. Sneak to keep the box as it was.
- **Text**: a line a step, written as under [Writing one](#writing-one).

![The program screen open on a program called Cobble mover, in the blocks view: chips for Sort and three programs across the top, then rows for when powered, take cobblestone from the nearest copper chest, put cobblestone into a chest, and wait 20 ticks, over the verb buttons](../screenshots/copper-golem-workers-screen.jpg)

A line that does not make sense is marked red, and the first problem is said underneath. When a run went wrong, the same line says which step stopped it and why. **Save** keeps it once every line is right; **Run this** saves it if need be and gives it to the golem. **Copy**, **Delete** and the colour button do what they say; **Share** is below. The screen needs Pandorical on the player's side.

Without it, `/golem program set <steps>`, looking at your golem, with `;` between steps, gives the golem a new program, kept among yours if there is room. `/golem program` shows what it runs, and `/golem program clear` sets it sorting again. A recording is kept as a new program too. `/golem programs` lists yours, `/golem program use <name>` gives one (Sort included) to the golem you look at, and `/golem program delete <name>` deletes one.

A recording writes places down by exact position; change one to `nearest` to make it find its own.

### Sharing them

**Share**, on the screen, offers three ways:

- **A player's name** offers them a copy, in their notices (in chat on a client without the screen), to keep or turn down.
- **Server** puts a saved program on the server for everyone. The **≡** chip shows what is there: anyone can pick one, read it, run it on their golem or copy it to their own, whenever they like, whether or not the one who shared it is on. Only they, or an operator, take it off again, with **Remove**.
- **As text** puts the program in chat on one line, steps between `;`, with a **[copy]** to click: paste it outside the game to keep or pass on. Pasted back into a line of the text view, it comes in as its steps; it works in `/golem program set` too. `/golem program` and `/golem programs` have a [copy] beside each program as well.

Without the screen: `/golem share <player> <name>` offers one of yours to a player, `/golem share server <name>` puts it on the server, and `/golem shelf` lists what is there. `/golem shelf use <name>` gives one to the golem you look at, `/golem shelf copy <name>` keeps a copy among yours, and `/golem shelf remove <name>` takes yours off.

A program written by exact position works where those blocks are; one that says `nearest` works anywhere.

### Statues

**Statue**, on the screen, turns the golem into a copper golem statue where it stands, holding the program it runs and whatever is in its hand. A program can do the same with a `statue` step. Break the statue with a pickaxe and carry it like any other: its tooltip says what it runs and holds, and statues of the same program holding the same thing stack.

Place one and it wakes at once, yours, running its program from the top, with where you placed it as its `home`: a guard set down at its post, a fighter dropped into a fight. Its copper keeps its weathering and its wax. A statue a golem weathered into on its own stays a statue, as it always has, and an axe scrapes it back to life as the game does.

### Writing one

A program is written a step a line:

```
take #logs from nearest chest
put any into 10 64 -3
use nearest lever
break 4 64 7
place 4 64 7
use nearest #buttons
wait 40
sort
```

| Step | What it does |
|---|---|
| `take <item> from <where>` | Takes a whole stack from a container. Needs an empty hand |
| `put <item> into <where>` | Puts what it holds into a container |
| `pick up <item>` | Walks to items lying on the ground within its reach and picks them up, nearest first, as many as its hand holds. Ones just dropped, wool a moment off a sheep, it waits beside until they may be picked up. With none there, it goes straight on |
| `pick up <item> near <where>` | The same, only items lying within three blocks of a place: `pick up any near nearest chest` |
| `throw toward <where>` | Throws the whole stack it holds to land there: into a hopper, onto a farm, at your feet |
| `use <where>` | Uses a block as your hand would: presses a button, flips a lever, opens or shuts a gate, door or trapdoor. Holding a tool, uses it on it: a hoe tills, an axe strips, bone meal grows. Programs that say `press` or `flip` still read |
| `use on nearest <mob>` | Walks to the nearest of a kind (an id like `sheep`, or a `#tag`) what it holds would do something to, and uses it on it: shears on a sheep, a bucket on a cow. With none near, every sheep shorn, it goes straight on |
| `attack nearest <mob>` | Walks to the nearest of a kind (an id, a `#tag`, or `monster` for any hostile mob) and hits it with what it holds, as you would swing it, until it is dead or gone: a sword's damage, enchantments and wear. Never a player or anybody's pet. With none near, it goes straight on |
| `break <where>` | Breaks a block as a copper pickaxe does: as slowly, and with drops only where a copper pickaxe gets them. Holding a tool that is better at the block, an axe on a log, it uses that, and wears it; one worn out is gone, as yours would be. What drops lands in its hand, or beside the block when its hand holds something else |
| `place <where>` | Places the block it holds |
| `place on <where>` | Places the block it holds on top of a block, where there is room: `place on nearest grass_block` plants a sapling on the nearest grass with nothing above it |
| `walk to <where>` | Walks there, onto a pressure plate or just to be there |
| `look at <where>` | Turns to face it. `look at nearest player` faces the nearest player, and `nearest` with a mob's id or `#tag` faces the nearest of that kind. With none near, it goes straight on |
| `wait <ticks>` | Stands still, up to 1200 ticks (a minute) |
| `sort` | Files what it holds, as a sorting golem would |
| `statue` | Turns into a statue where it stands, program and all: see [Statues](#statues) |
| `sail to <berth>` | With [Big Boats](https://github.com/fatlard1993/big-boats): takes the helm of the ship it is on, or the nearest docked one, and sails her to a berth by its name, the player who clicked aboard. It works with its owner's rights to the ship. The fare goes back to the player if she does not get there: see [ferries](https://github.com/fatlard1993/big-boats/blob/main/docs/ferries.md) |
| `take <item> from clicker` | Inside an `on click`: takes what the player who clicked holds, all of it, or `take 1 emerald from clicker` for that many |
| `give <item> to clicker` | Inside an `on click`: hands what it holds to the player who clicked |
| `trade <item> for [count] <item>` | Inside an `on click`: sells what it holds to the player who clicked for a price: see [Clicks and questions](#clicks-and-questions) |
| `on click` ... `end` | Lines that run when a player right-clicks it: see [Clicks and questions](#clicks-and-questions) |
| `on horn` ... `end` | Lines that run when a player blows a goat horn it can hear: see [Goat horns](#goat-horns) |
| `ask <words>` ... `end` | Asks the player who clicked, with a button for each `choice` |

An item is `any`, an id like `cobblestone`, or a tag like `#logs`. A place is a position, `x y z`, or `nearest` and a block id or tag: `nearest chest`, `nearest #buttons`. `nearest grown wheat` is the nearest of a crop at its last age, ready to cut. `home` is where the golem stood when it was given its program: `walk to home` sends it back to its post. Bare names are Minecraft's. A program holds up to 64 steps.

Nearest means the nearest the golem can get to, within 16 blocks out and 8 up or down; for taking and putting, the nearest container that can do it. A chest behind a shut fence gate or iron door is not there for it, so a gate is a switch: open it and the golem works what is behind it, shut it and the golem goes on to the next nearest. `use` opens and shuts a fence gate, a wooden door or a trapdoor, so a program can open its own way in and shut it after. A golem opens wooden doors as it walks, so a wooden door shuts it out only when it is locked against the golem's owner. As with any mob, a block standing beside the fence is a step to climb over by, and a block within arm's reach over the fence is still in reach, as it would be for you. It tries the twelve nearest of a kind for a way to them; past twelve shut away, it finds none. The block a `when` or `while` line watches needs no way to it: a daylight sensor up on the roof works.

Fourteen worked programs are under [Example programs](examples.md).

### Repeats and choices

```
repeat 3
  take cobblestone from nearest chest
  if nearest barrel has cobblestone
    put any into nearest barrel
  else
    throw toward 4 64 7
  end
end
```

`repeat <times>` runs the lines down to its `end` that many times, up to 1000, then goes on. `if <condition>` runs the lines down to its `else` or `end` only when the condition holds, and the lines after the `else` when it does not. They nest. The condition is asked there and then, without walking anywhere:

| Condition | Holds when |
|---|---|
| `<where> is <block>` | that block, or one of a `#tag`, is there: `1 2 3 is air`, `nearest farmland is #crops` |
| `<where> is grown` | a crop, berry bush or wart there is at its last age |
| `<where> is open` | a door, gate or trapdoor there is open |
| `<where> is full` / `<where> is empty` | a container it may open there is full / empty |
| `<where> has <item>` / `<where> has <count> <item>` | a container it may open there holds a match, or at least that many all told |
| `holding <item>` / `holding <count> <item>` | what the golem holds matches, or at least that many; `holding any` is holding anything |
| `clicker holding <item>` / `clicker holding <count> <item>` | what the player who clicked holds matches, inside an `on click` or an `on horn` |
| `powered <where>` | that block is powered, as a trigger reads it |
| `power <where> above <n>` | its redstone strength beats n: a comparator's output, a wire's power, or what a comparator would read off a chest or barrel |
| `player near` / `<name> near` / `<mob> near` | any player, that player, or a mob by id or `#tag` is within 8 blocks of the golem; `monster near`, any hostile mob. Several between commas, `Alice,Bob near`, holds when any of them is |
| `items near <where>` | items lie on the ground there |
| `day` / `night` / `raining` | the time and the weather |
| `hurt` | the golem is not at full health |
| `exposed` / `weathered` / `oxidized` | the golem's copper has weathered that far, or further |
| `not <condition>` | the condition does not hold |

With `nearest`, a condition about a place holds when any matching block in range answers yes: `nearest chest is full` is any chest in range being full.

A condition whose place cannot be found (no barrel in range, a chunk not loaded) does not hold. A golem whose chunk unloads starts its program from the top when it comes back, a repeat's count with it.

In the blocks view, `repeat` and `if` come with their `end`, and the steps you add after them go inside, where a copper line marks the spot; the `end` button then closes the block, and steps go after it. The lines inside sit indented.

### Clicks and questions

```
on click with emerald
  ask Swap your Emerald for a Diamond?
  choice Yes
    take emerald from clicker
    put emerald into nearest chest
    take diamond from nearest barrel
    give diamond to clicker
  choice No
  end
end
on click
  ask Bring me an Emerald, and we can trade.
  end
end
```

`on click` runs the lines down to its `end` when a player right-clicks the golem, any player; `on click with <item>` only for one holding that. The first that matches, in the order written, runs: the golem stops what it was doing, runs those lines, then starts its program again from the top. The rest of the time the program steps over them. A click nothing matches is the game's, as it always was. Sneak with an empty hand to open its programs, as ever, and sneak holding an item to use it on the golem the game's way: honeycomb, an axe.

Inside, `clicker` is the player who clicked. `look at clicker` faces them; `take <item> from clicker` takes what they hold into the golem's empty hand, a payment, all of it, or `take 1 emerald from clicker` for just that many; `give <item> to clicker` hands over what the golem holds, walking up to them first (`put <item> into clicker` says the same). `if clicker holding <item>` asks what is in their hand.

`trade <item> for [count] <item>` sells what the golem holds: `trade diamond for 2 emerald`. With [Player Trade](https://github.com/fatlard1993/player-trade) installed it opens the trade screen, the golem's diamond on its side, and the golem accepts once the player has put two emeralds on theirs; anything past the price goes back to them. Without it, the two emeralds come out of the player's hand. With Player Trade, a `give` shows its item on that screen as a gift to accept, too. Turned down, closed or walked away from, the golem keeps what it offered and the run stops, as a failed step does.

`ask <words>` puts a question on the player's screen with a button for each `choice <words>` line down to its `end`, and runs the lines under the button pressed. An ask with no choices shows one OK button, to tell them something. The golem waits for an answer, facing them, for up to two minutes; closed, walked more than 8 blocks away from, or left unanswered, it goes on past the `end`. What an ask or a choice says keeps its capital letters.

`show <screen>` opens a screen you write yourself, as a JSON file in a datapack: `show mypack:forge` opens `data/mypack/pandorical/screens/forge.json`. Each `choice` under it names one of the screen's buttons by its id, and runs when that button is pressed; a button no choice names, or the screen closed, goes on past the `end`, as an ask does. `{clicker}` and `{worker}` in the screen's text become the player's name and the golem's. The file format is in [Pandorical's guide](https://github.com/fatlard1993/pandorical/blob/main/DEVELOPMENT.md#screen-files).

```
on click
  show mypack:forge
  choice take
    give diamond to clicker
  choice leave
  end
end
```

While one player's click runs, another's click is taken and nothing done with it. `on click` goes on its own, never inside a repeat, an if, or another on.

### Goat horns

```
on horn ponder
  sail to Harbour Town
end
on horn
  look at clicker
  use nearest #fence_gates
end
```

![The program screen on a program called Called ferry: on horn with ponder typed in its box, wait 20 ticks under it, and end, over the verb buttons, on horn among them beside on click](../screenshots/on-horn.png)

`on horn` runs the lines down to its `end` when a player blows a goat horn within earshot, any player and any horn. `on horn ponder` answers only that call. The game has eight: `ponder`, `sing`, `seek`, `feel`, `admire`, `call`, `yearn` and `dream`. A horn a datapack or a mod adds goes by its whole id: `on horn mypack:bugle`. It works as `on click` does: the first that matches, in the order written, runs, the golem stops its routine for it and starts again from the top after, and it goes on its own, never inside a repeat, an if, or another on. A program can have both.

Inside, `clicker` is whoever blew the horn, wherever they stand. `look at clicker` faces them. A `take`, `give` or `trade` needs them at hand: the golem walks toward them, and if it cannot get there in 20 seconds the run stops, as it does for a click. An `ask` or a `show` to somebody more than 8 blocks off is skipped, as one walked away from.

- **How far**: as far as the horn is heard, 256 blocks for the game's own.
- **A golem in a part of the world nobody is near hears nothing.** The game stands still away from players, past the server's simulation distance (10 chunks, 160 blocks, unless it was changed), and that is often nearer than a horn carries. The call is not kept for later. A chunk kept loaded with `/forceload` stays awake.
- **A horn still cooling down makes no sound**, so nothing answers it.
- **A golem already answering somebody carries on.** While it runs one player's click or horn, has a question on somebody's screen, or is sailing, a horn does nothing. No horn on the shore turns a ship round under her passenger.
- With `sail to`, whoever blew the horn is a passenger only if they are aboard already. Otherwise she comes over empty.

### When it runs

A program runs over and over unless a line says when:

| Line | Runs |
|---|---|
| `when powered <where>` | once each time that block becomes powered. A pulse that comes while it is busy runs it once more after |
| `while powered <where>` | over and over, for as long as that block is powered |

Anything redstone can do can set a golem off: a button, an observer, a daylight sensor, a comparator reading a chest. A lever, button or pressure plate counts as powered when it is on; any other block when power reaches it.

A step it cannot do stops the run: it puffs smoke, puts back whatever it was carrying, walks home and rests before starting over. Home is where it stood when it went from sorting to a program, or when `/golem program set` or a recording last gave it one; a program given any other way keeps the home it had. Its owner can ask why with `/golem program`, which says which step stopped and what was wrong.
