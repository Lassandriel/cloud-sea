# Cloud Sea

A NeoForge mod for Minecraft 1.21.1. It replaces the empty void below floating
islands with a thick sea of clouds. Falling off an island is no longer the end,
just a quick trip home.

## What it does

- Fills the bottom of the Overworld (height -48 to about -8) with a wavy layer
  of cloud blocks. Only air is replaced.
- The clouds always get full sky light, so the shadow of an island does not look
  like a black hole. At night they get dark as usual. If Distant Horizons is
  installed, this also works for clouds in the distance.
- Landing on the clouds never causes fall damage.
- A player in survival or adventure mode who touches the clouds is teleported
  to their bed, or to the world spawn without a bed. In a separate island
  dimension they return to the nearest island. The animal or boat they ride
  comes along if they stay in the same dimension.
- Nothing can be placed within 3 blocks above the clouds, not even water or
  lava. A player who stands or swims there is carried back too.
- Items and experience that land on the clouds come back to their owner or the
  nearest player, up to 64 blocks away sideways.
- Structures that would end up hidden below the clouds, because there is no
  island at that place, do not generate. Strongholds are not affected.
- If the world spawn lies on the clouds, it is moved to the nearest island.
- If Architectury API is installed, its event list is made safe to use from
  several threads. This stops a random `ConcurrentModificationException` while
  the game loads with many mods.

## Requirements

- Minecraft 1.21.1 with NeoForge 21.1, on both client and server
- [Aetherial Islands](https://modrinth.com/datapack/aetherial-islands) by Klinbee

## Source layout

| Path | Content |
|---|---|
| `src/main/java` | The Java code: block, world generation feature, event listeners, four mixins |
| `src/main/resources` | Mod metadata, models, texture, world generation files |
| `build.py` | Builds the jar without Gradle |

## Building

You need Python 3, a JDK 21 or newer, and a launcher folder in which NeoForge
21.1.268 for Minecraft 1.21.1 is installed (the folder that contains
`libraries` and `versions`).

```
python build.py <launcher folder> <output jar> [path to javac]
```

## License

All Rights Reserved. You may read the code here. Please ask before you reuse it.
