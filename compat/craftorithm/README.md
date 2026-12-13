# Craftorithm adapter

Lets [Craftorithm](https://www.spigotmc.org/resources/108429/) add its recipes on the Open Bukkit
Layer. On Paper, Craftorithm puts its recipes into the recipe manager inside Minecraft's server
classes, which the Soulshale server does not run its game in; this adapter provides its own class
of that name (`NmsRecipeAccessor260300` of Craftorithm's Paper internals, the ones it loads on 26.3
and newer), which adds and removes the recipes through the Bukkit API instead (brewing recipes as
Paper's potion mixes), so players can craft them. Craftorithm's own ingredients (item ids) reach the
server as the Bukkit choice each one stands for: an ingredient that only Craftorithm's own matching
tells apart (an item of another plugin with a vanilla base item) matches like that base item.

## Licence

GPL-3.0-only, like the Open Bukkit Layer it extends. It is the Open Bukkit Layer's own code written
against the replaced class's members: it contains no code of Craftorithm. The types of Craftorithm
it is compiled against are stand-ins (`stubs/`), never part of its jar.
