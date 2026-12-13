# Multiverse-Core adapter

Lets [Multiverse-Core](https://github.com/Multiverse/Multiverse-Core) sort entity types into
spawn categories on the Open Bukkit Layer without NMS mode. Multiverse reads each type's mob category from
Minecraft's internal classes (`SpawnCategoryMapper`); this adapter provides its own class of that
name, which takes the categories from the server (Vanilla's mob categories). Multiverse's per-world
spawn settings per category then work as on Paper. It has the members of Multiverse 5.8 and of the 5.x versions
before it (whose `getSpawnCategory` returns the category itself, not an `Option`).

## Licence

GPL-3.0-only, like the Open Bukkit Layer it extends. It is the Open Bukkit Layer's own code written against the
mapper's interface: it contains no code of Multiverse-Core (BSD-3-Clause), and the Multiverse jar
it is compiled against (`libraries.txt`) is never shipped. It is built into its own jar
(`compat/openbukkit-compat-multiverse-core.jar`), which the layer attaches only to Multiverse-Core.
