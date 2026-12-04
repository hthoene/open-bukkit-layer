# Multiverse-Core adapter

Lets [Multiverse-Core](https://github.com/Multiverse/Multiverse-Core) sort entity types into
spawn categories on Soulshale without NMS mode. Multiverse reads each type's mob category from
Minecraft's internal classes (`SpawnCategoryMapper`); this adapter provides its own class of that
name, which takes the categories from Soulshale (Vanilla's mob categories). Multiverse's per-world
spawn settings per category then work as on Paper.

## Licence

GPL-3.0-only, like the Bukkit layer it extends. It is Soulshale's own code written against the
mapper's interface: it contains no code of Multiverse-Core (BSD-3-Clause), and the Multiverse jar
it is compiled against (`libraries.txt`) is never shipped. It is built into its own jar
(`compat/soulshale-compat-multiverse-core.jar`), which the layer attaches only to Multiverse-Core.
