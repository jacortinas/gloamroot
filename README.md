# Gloamroot

A magic mod you grow. Fabric or NeoForge, Minecraft 26.4.1, written in Clojure over a thin Java shell. No menus.

## The loop

Botania's core loop is the base: burn something, shoot the mana, spend it. The code and art are our own.

| Block | What it does |
|---|---|
| **Emberbell** | Burns dropped furnace fuel within 3 blocks, one piece at a time, for 3 mana every 2 ticks. Coal is worth 1,200. Feeds a Sporecaster within 6 blocks. What it cannot pass on is lost once it is full. |
| **Supperbell** | Eats dropped food within 1 block. A meal is worth its hunger points squared x 70 mana: bread 1,750, steak 4,480. Feeds a Sporecaster within 6 blocks. |
| **Sporecaster** | Holds 1,000 mana and fires it in bursts of 160 where it is aimed. It fires only if the burst would land on a pool, or another Sporecaster, with room. |
| **Stillpool** | Holds 10,000 mana. The surface shows how full it is. |
| **Copper Sporecaster**, **Copper Basin** | Weak versions made of copper. See below. |
| **Rainbell** | Draws from a pool within 10 blocks and rains on crops within 4: 40 mana per growth stage, up to 20 stages a minute. |
| **Hearthbell** | Draws from a pool within 10 blocks and runs furnaces, smokers and blast furnaces within 5, with no fuel and half as fast again. About 200 mana per item in a furnace. |
| **Broomsedge** | Sweeps up what lies within 5 blocks, into the containers it touches. Needs no mana. See below. |

**Starting out:** the first recipes need wild plants, so a garden begins with a walk.

| Plant | Where it grows | What it is for |
|---|---|---|
| **Duskwort** | Forests and plains | Both Sporecasters, Dowsing Twig, Broomsedge |
| **Cinderwort** | Savannas, meadows, windswept hills | Emberbell |
| **Rillstar** | Beside water, nearly anywhere | Rainbell |
| **Mawroot** | Dark forests, pale gardens, jungles | Supperbell |
| **Ashlily** | Deserts and badlands | Hearthbell |
| **Greyroot** | Out of the side of a bank or cliff | Dowsing Twig |

Bone meal on a wild flower has a one in five chance of bringing up another beside it. Left alone, they also spread
slowly. Five of a kind close together is a crowd, and it stops there. Greyroot cannot be planted: it snaps off at a stump, which
grows back in a few days if you leave it.

**Copper** takes mana easily and leaks it, and carries more as it greens:

| | Bright | Fully green | Gold or stone |
|---|---|---|---|
| Sporecaster holds | 250 | 500 | 1,000 |
| Burst | 40 | 80 | 160 |
| Full strength for | 6 blocks | 6 blocks | 12 blocks |
| Pool holds | 2,000 | 2,600 | 10,000 |

Honeycomb stops the greening. An axe takes off the wax, then the green. No copper basin can hold enough for Dewsteel.

**Feeding a Supperbell:** it likes variety. The same dish again is worth a half, then a third, and so on. Different
dishes in a row are worth up to 1.8 times as much, and its burp rises in pitch as it gets happier. It eats a whole
stack as one meal and ruins any food that lands near it while it chews, so feed it one item at a time. Chewing
takes half a second per hunger point.

**A garden that feeds itself:** Rainbells grow potatoes, a Hearthbell bakes them, a Supperbell turns them into mana.

**Mana crafting:** drop things into a Stillpool and it changes them, up to ten every half second, for as long as it
has the mana. A red mote over an item means the pool cannot afford it yet.

| In any pool | Mana | | Over a Changestone | Mana |
|---|---|---|---|---|
| Iron ingot -> **Dewsteel** | 3,000 | | Cobblestone -> sand | 50 |
| Ender pearl -> **Dewpearl** | 6,000 | | Soul sand -> soul soil | 120 |
| | | | Flint -> gunpowder | 200 |
| | | | Redstone -> glowstone dust | 300 |
| | | | Blue orchid -> allium | 400 |
| | | | Rotten flesh -> leather | 600 |
| | | | Cactus -> slimeball | 1,200 |
| | | | Blaze rod -> nether wart | 4,000 |
| | | | Book and quill -> name tag | 6,000 |

The **Changestone** goes directly under the pool. It is crafted from both new materials.

**Hoppers and pipes** put things in; the pool throws what it makes out into the world, and a Broomsedge picks it up.

- **In:** a hopper or pipe can feed a pool, copper or stone, from any side. The pool takes only what it can change, and could ever
  pay for: a Copper Basin refuses iron. You can see what waits floating in it.
- **Out:** never by hopper or pipe. What it makes leaps up and falls back into the pool, just as when you throw things in by hand.
- **With no mana** it waits, with a red mote.
- **With nobody to pick things up**, a pool on a hopper stops when one full stack lies in it, and that stack does not rot.
- **Break it** and it drops what it holds. If it can no longer change what is waiting, it spits it out.

**Broomsedge** sweeps up what lies within 5 blocks, up to 8 things every half second, into any chest, barrel or other container it
touches. It needs no mana.

- Things go to a container that already holds some, or else to any with room. What fits nowhere is left lying.
- It waits a second after a thing falls, and leaves alone whatever lies in a pool that will change it.
- It does not know what your other plants eat. Keep it more than 5 blocks from where you drop an Emberbell's coal.

**Recipes** are data, one file each in `data/gloamroot/recipe/infusion`. A data pack can add its own, or replace one of ours with a
file of the same name:

```json
{
	"type": "gloamroot:infusion",
	"ingredient": "#minecraft:logs",
	"under": "gloamroot:changestone",
	"mana": 100,
	"result": { "id": "minecraft:stick", "count": 8 }
}
```

`ingredient` and `under` take a name, a list or a tag. Without `under`, any pool will do; a recipe for the block beneath goes first.
Recipe viewers such as JEI do not show these yet.

**Aiming:** a Sporecaster faces the way you do when you plant it. To aim it, right-click it with the
**Dowsing Twig**, then right-click the target. A line of lights shows the path: cyan if it lands, red if not.

**Reach:** look at a flower with the Dowsing Twig in either hand and a box of coloured glass shows what it works on, with a tile on
the ground for every block. How far each one draws mana from a pool is not shown.

**Bursts** fly at 4 blocks a second. A gold Sporecaster's keep full strength for 12 blocks and are gone by 20. Solid blocks stop them;
leaves and plants do not. A caster has one burst in the air at a time, so a nearer pool fills faster. Breaking a
caster loses its burst.

## The Allbough (a rough trial)

A dimension with no ground: the inside of a canopy that has no outside. Leaves as big as islands, tilted any way, joined
by branches that run in every direction. Where five or more meet there is a knot, which is level and mossy.

- **`/allbough`** goes there and comes back. It needs cheats, and stands in for a real way in. Where you came from is
  forgotten when the game closes; after that it takes you to the world's spawn.
- **Falling never hurts there**, and whoever falls out of the bottom comes back in at the top.
- **There is one biome so far**, the Greenwood. Nothing lives, grows or spawns in it yet.

`canopy.clj` is the shape of it, with no Minecraft inside. Everything comes from a hash of the seed and a 64-block cell, so
any chunk can be made alone and in any order.

The sky is drawn in place of the End's, in two parts. `art/sky.clj` paints the far leaves and branches, nearly black, on to
a box: a few that fill half the view, and many so far off that they are small. Suns drift in front of them, one pixel each. Wherever that picture is clear, the shader `allbough_sky.fsh` draws the void, and moves it: black holes that bend
the light behind them, other universes, wormholes, whales, ships, and something with too many arms. It all repeats every
twenty minutes, without a seam.

## The look

Old stone, black iron and flowers that remember something, made to sit beside vanilla: sixteen pixels a side, muted
colours, and magic as the only bright thing. No block model has more than 16 faces, and `paint` fails if one does.
The Sporecaster's turning pod and the pool's surface are drawn by `render.clj` and are not in that count. A plant
looks at whoever plants it, though only the Supperbell has a face to show for it.

The textures and `models/block` are written by `paint`, so change them there. `models/item` is edited by hand.

## Commands

Run them through mise (`mise exec -- ./gradlew ...`) to get Java 25.

| Task | Use |
|---|---|
| `runClient` | Play it. The blocks are in the Natural Blocks creative tab. |
| `testRules` | The mana rules and the shape of the Allbough, without Minecraft: a few seconds |
| `checkClojure` | Loads every namespace against the real game: typos, reflection |
| `runGameTest` | The garden in a real server, with hoppers, and pipes as other mods would use them |
| `runClientGameTest` | Plants and aims by hand in the real client, takes photos, reopens the world. Then visits the Allbough and times it, and looks for wild plants in an ordinary world: `GLOAMROOT_SPOTS=20` searches 20 places, not 3 |
| `runPackagedGarden` | The same, from the packaged jar |
| `paint` | Redraws every texture, icon and block model from `art/paint.clj` |
| `build` | Both jars, in `build/libs`: `gloamroot-fabric` and `gloamroot-neoforge` |

The tasks above that start the game start Fabric's. NeoForge's have names of their own, so that one command never starts two games:

| Task | Use |
|---|---|
| `runNeoClient`, `runNeoServer` | Play it on NeoForge |
| `runNeoGameTest` | The same garden tests as `runGameTest` |
| `runNeoPackagedGarden` | Those tests beside the packaged jar, where only the jar brings Clojure |
| `runNeoPackagedClient` | The packaged jar in the real client, as `Guest`. It can join a world that `runNeoClient` has open to the network |

`runClientGameTest` leans on a Fabric tool, so nothing plays the NeoForge client by itself. Look at it by hand, or through the REPL.
With the Mac's screen locked it hangs at its loading window, unless `neoforge/run/config/fml.toml` says `earlyWindowControl = false`.

## Layout

- `src/main`, `src/client`: the mod. Nothing here may name Fabric or NeoForge.
- `src/fabric`, `src/fabricClient`, `src/neoforge`: what differs. Each has its own `gloamroot.loader` and
  `gloamroot.client.loader`, with the same functions, so the mod never knows which it got. Whatever one needs, give to both.
- `src/main/java/gloamroot/shell`: the Java shell. It holds no rules.
- `rules.clj`: pure rules, `[kind state senses] -> [state effects]`. A flower's `:area` is both what it works on and what the twig shows
- `infusions.clj`: finds what a pool turns something into. The recipes themselves are data
- `world.clj`: senses the level, flies the bursts and carries out effects
- `twig.clj`: the Dowsing Twig
- `wild.clj`: how wild plants spread and grow back. Where they grow is data, in `data/gloamroot/worldgen`, and each loader
  has a `biome_modifier` for every plant
- `canopy.clj`, `allbough.clj`: the shape of the Allbough, and the place itself
- `client/wisp.clj`, `client/render.clj`: how things move and glow
- `client/sky.clj`, `client/skybox.clj`, `shaders/core/allbough_sky.*`: the Allbough's sky
- `src/dev`: the REPL, never shipped
- `art/paint.clj`, `art/sky.clj`, `art/kit.clj`: the look of everything, and the tools it is drawn with

The root project is Fabric's build, and `neoforge/build.gradle` builds the same sources for NeoForge.

**NeoForge adds methods to Minecraft's classes.** Where it adds one with a name we use, Clojure cannot tell them apart and guesses
while the game runs. Heed any `Reflection warning` that `runNeoGameTest` prints. It is why a living block has `remember` and
not `setData`.

## The live REPL

In development the game listens on `localhost:7888`. Change the world only on the server thread:

```clojure
(require 'gloamroot.dev 'gloamroot.world)
(gloamroot.dev/on-server
  (.remember (gloamroot.world/living-at (.overworld @gloamroot.dev/server) [0 -59 0]) {:mana 9999} true))
```

Off that thread Minecraft reports every block entity as missing. When you redefine a function that has a
`^double` or `^long` return hint, keep the hint, or its compiled callers will fail.
