# eco adapter

Lets [eco](https://modrinth.com/plugin/eco-plugin) (and the plugins built on it, such as
EcoItems and libreforge) add their crafting recipes on the Open Bukkit Layer. eco adds recipes by
changing the recipe manager inside Minecraft's server classes, which the Soulshale server does not
run its game in; this adapter provides its own class of that name (`RecipeManager` of eco's 26.3
internals), which adds and removes the recipes through the Bukkit API instead, so players can
craft them.

## Licence

GPL-3.0-only, like the Open Bukkit Layer it extends. It is the Open Bukkit Layer's own code written
against the replaced class's members: it contains no code of eco, and the eco jar it is compiled
against (`libraries.txt`) is never shipped. It is built into its own jar
(`compat/openbukkit-compat-eco.jar`), which the layer attaches only to eco.
