# Example programs

The mod's tests run each of these exactly as written here, in a world built for it: doing its job, then idling without a step failing. They say `nearest` throughout, so they work wherever the blocks they name are within 16 blocks of the golem. The game's text boxes take one line, so under each is the same program on one line, steps between `;`, to copy and paste into a line of a program's Text view.

### Chest to chest on a lever

Moves one stack from a barrel into a chest each time the lever is switched on. A daylight sensor, an observer or a pressure plate does as well as a lever.

```
when powered nearest lever
take any from nearest barrel
put any into nearest chest
```

To paste:

```
when powered nearest lever; take any from nearest barrel; put any into nearest chest
```

### Tree farm

When there is a tree: an axe from the barrel, every log in reach cut, the axe put back, and the logs into the chest. Then the saplings lying about are picked up, one planted and the rest put in the chest.

```
if nearest #logs is #logs
  take #axes from nearest barrel
  repeat 8
    if nearest #logs is #logs
      break nearest #logs
    end
  end
  put #axes into nearest barrel
  pick up #logs
  if holding #logs
    put any into nearest chest
  end
end
pick up #saplings
if holding #saplings
  place on nearest #dirt
end
if holding any
  put any into nearest chest
end
wait 200
```

To paste:

```
if nearest #logs is #logs; take #axes from nearest barrel; repeat 8; if nearest #logs is #logs; break nearest #logs; end; end; put #axes into nearest barrel; pick up #logs; if holding #logs; put any into nearest chest; end; end; pick up #saplings; if holding #saplings; place on nearest #dirt; end; if holding any; put any into nearest chest; end; wait 200
```

It plants on the nearest open dirt or grass. It reaches three blocks up from where it stands, so a taller trunk keeps its top: keep the trees short, or give it somewhere higher to stand.

### Sheep shearer

Shears from the barrel, the nearest unshorn sheep sheared, the shears put back and the wool gathered into the chest. With every sheep shorn it waits for them to eat grass and grow wool again.

```
take shears from nearest barrel
use on nearest sheep
put shears into nearest barrel
pick up #wool
if holding any
  put any into nearest chest
end
wait 200
```

To paste:

```
take shears from nearest barrel; use on nearest sheep; put shears into nearest barrel; pick up #wool; if holding any; put any into nearest chest; end; wait 200
```

### Wheat farm

When some wheat is grown: that wheat cut, the wheat into the chest, a seed planted back where it grew and the rest of the seeds put away. Wheat still growing is left alone. Water the field, as any field: dry farmland left bare turns back to dirt, sometimes before the golem is back from the chest with the seed.

```
if nearest wheat is grown
  break nearest grown wheat
  put any into nearest chest
  pick up wheat_seeds
  if holding wheat_seeds
    place on nearest farmland
  end
  if holding any
    put any into nearest chest
  end
end
wait 100
```

To paste:

```
if nearest wheat is grown; break nearest grown wheat; put any into nearest chest; pick up wheat_seeds; if holding wheat_seeds; place on nearest farmland; end; if holding any; put any into nearest chest; end; end; wait 100
```

Any crop with an age works the same way: carrots, potatoes, beetroot, nether wart.

### Fenced store

A barrel kept in a fenced pen, out of reach of everything but the golem. Each time the lever is switched on, the golem opens the gate, brings a stack out to the chest if the barrel has any, and shuts the gate behind it. With the gate shut the barrel is not its nearest, so the if looks in it only once the gate is open.

```
when powered nearest lever
use nearest #fence_gates
if nearest barrel has any
  take any from nearest barrel
  put any into nearest chest
end
use nearest #fence_gates
```

To paste:

```
when powered nearest lever; use nearest #fence_gates; if nearest barrel has any; take any from nearest barrel; put any into nearest chest; end; use nearest #fence_gates
```

`use` opens a shut gate and shuts an open one, so the program opens and shuts it in turn.

### Doorman

Opens the door when Alice or Bob comes near, and shuts it once they have gone. Put your own guests' names in place of theirs, as many as you like between commas.

```
if nearest #doors is open
  if not Alice,Bob near
    use nearest #doors
  end
else
  if Alice,Bob near
    use nearest #doors
  end
end
wait 10
```

To paste:

```
if nearest #doors is open; if not Alice,Bob near; use nearest #doors; end; else; if Alice,Bob near; use nearest #doors; end; end; wait 10
```

It sees players within eight blocks, walls or no walls, so stand it just inside. Lock the door with More Doors (`/doors lock`) and nobody else opens it by hand, while a golem opens its owner's locked door. Asking whether the door is open first means it never ends up the wrong way round, whoever else opens or shuts it. With [Kragle](https://github.com/fatlard1993/kragle) installed, glue the golem and nobody but you can hurt it; wax it so it does not weather into a statue.

### Defender

Fights any monster that comes within eight blocks, and walks back to its post when none is left: its `home`, where it stood when it was given the program, or where its statue was placed.

```
if monster near
  attack nearest monster
else
  walk to home
end
```

To paste:

```
if monster near; attack nearest monster; else; walk to home; end
```

Give it a sword first: with an empty hand it fights with its fists. A copper golem has little health, so glue it with [Kragle](https://github.com/fatlard1993/kragle) if you have it.

### Combat robot

Fights whatever monster is nearest, wherever it is, and keeps fighting while there is one.

```
attack nearest monster
```

To paste:

```
attack nearest monster
```

Give it a sword, run this, then press **Statue**: you have a robot in your pocket, sword and all. Place it in the middle of a fight and it wakes fighting. Make a few the same way and they stack.

### Shopkeeper

Swaps a diamond for an emerald. Stock a barrel beside it with diamonds, one to a slot, and stand a chest beside it for the takings. A player holding an emerald is asked whether to trade; anyone else is told what it wants.

```
on click with emerald
  look at clicker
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

To paste:

```
on click with emerald; look at clicker; ask Swap your Emerald for a Diamond?; choice Yes; take emerald from clicker; put emerald into nearest chest; take diamond from nearest barrel; give diamond to clicker; choice No; end; end; on click; ask Bring me an Emerald, and we can trade.; end; end
```

A take takes a whole stack, so one diamond to a slot hands over one at a time. Wax it, and with [Kragle](https://github.com/fatlard1993/kragle) glue it, and it keeps shop with nobody able to hurt it.

### Floor sweeper

Whatever lies on the floor within three blocks of a chest goes into it: under a mob farm, or by a door where players drop things.

```
pick up any near nearest chest
if holding any
  put any into nearest chest
end
wait 40
```

To paste:

```
pick up any near nearest chest; if holding any; put any into nearest chest; end; wait 40
```

### Lamplighter

The lever on at night and off by day, for lamps, a door or a gate.

```
if night
  if not powered nearest lever
    use nearest lever
  end
else
  if powered nearest lever
    use nearest lever
  end
end
wait 100
```

To paste:

```
if night; if not powered nearest lever; use nearest lever; end; else; if powered nearest lever; use nearest lever; end; end; wait 100
```

### Ferryman

With [Big Boats](https://github.com/fatlard1993/big-boats), a golem on the deck of a docked ship takes whoever clicks it to one of two berths, for an Emerald.

```
on click with emerald
  ask Where to?
  choice Harbour Town
    take 1 emerald from clicker
    sail to Harbour Town
    put emerald into nearest chest
  choice Lighthouse
    take 1 emerald from clicker
    sail to Lighthouse
    put emerald into nearest chest
  end
end
on click
  ask The fare is an Emerald.
  end
end
```

To paste:

```
on click with emerald; ask Where to?; choice Harbour Town; take 1 emerald from clicker; sail to Harbour Town; put emerald into nearest chest; choice Lighthouse; take 1 emerald from clicker; sail to Lighthouse; put emerald into nearest chest; end; end; on click; ask The fare is an Emerald.; end; end
```

Name the two berths first: dock a ship in each and use `/ship-berth name Harbour Town` aboard her, then Lighthouse. Put a chest on deck for the fares, near the helm. She stays where she last went until somebody there sails back, so a busy crossing wants a ship and a golem at each end. The rest is in Big Boats' [ferry guide](https://github.com/fatlard1993/big-boats/blob/main/docs/ferries.md).

### Called ferry

With [Big Boats](https://github.com/fatlard1993/big-boats), a golem on the deck of a docked ship brings her over to whichever shore a goat horn calls from: a Ponder horn blown at Harbour Town, a Sing horn at Lighthouse.

```
on horn ponder
  sail to Harbour Town
end
on horn sing
  sail to Lighthouse
end
```

To paste:

```
on horn ponder; sail to Harbour Town; end; on horn sing; sail to Lighthouse; end
```

She sails empty and docks. Called by somebody already aboard, she takes them along as a passenger. She has to hear the horn: within its range, 256 blocks, and in a part of the world that is awake, which it is only with a player near enough. See [Goat horns](programs.md#goat-horns). Put the ferryman's `on click` lines above in the same program and one golem does both.

### Gate that opens to a horn

A golem beside a fence gate opens it when anybody nearby blows a goat horn, any horn, and shuts it five seconds later.

```
on horn
  use nearest #fence_gates
  wait 100
  use nearest #fence_gates
end
```

To paste:

```
on horn; use nearest #fence_gates; wait 100; use nearest #fence_gates; end
```

For a gate that knows your horn from another's, name the call: `on horn admire`. For a gate that opens to you alone, put the `use` lines inside an `if YourName near`: that is within 8 blocks of the golem.
