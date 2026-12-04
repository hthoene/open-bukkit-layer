# Duels adapter

Lets [Duels](https://modrinth.com/plugin/duels-optimised) run on Soulshale without NMS mode. Duels
renames the pages of its menus through CraftBukkit's inventory classes and reads player head
profiles through CraftBukkit's skull meta; this adapter provides its own classes of those names
(`Inventories`, `Skulls`), which use the Bukkit API and the layer's inventories instead.

## Licence

GPL-3.0-only, like the Bukkit layer it extends. It is Soulshale's own code written against the
replaced classes' members: it contains no code of Duels, and the Duels jar it is compiled against
(`libraries.txt`) is never shipped. It is built into its own jar (`compat/soulshale-compat-duels.jar`),
which the layer attaches only to Duels.
