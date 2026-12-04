// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.*;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * Server methods that need none of {@link VServer}'s state: tick statistics from the server,
 * its recipes ({@link VRecipes}) and advancements ({@link VAdvancements}).
 */
public abstract class VServerExtra implements Server {
    /** The recipes plugins added, as they added them (also those the server cannot craft). */
    private final Map<NamespacedKey, Recipe> recipes = new LinkedHashMap<>();
    private boolean recipeWarned;

    protected VServerExtra() {}

    /** The server's tick statistics ({@code SsServer.ServerStats}); zeros when the server does not answer. */
    private static MemorySegment stats() {
        var s = Native.scratch();
        MemorySegment out = s.alloc(SsServer.ServerStats.SIZE);
        out.set(JAVA_INT, SsServer.ServerStats.size, (int) SsServer.ServerStats.SIZE);
        if (SsServer.stats(Native.plugin, out) != SsCore.status.OK) {
            out.fill((byte) 0);
        }
        return out;
    }

    /** Ticks per second; the server measures the last 100 ticks, so all three averages are that value. */
    @Override
    public double[] getTPS() {
        double tps = stats().get(JAVA_DOUBLE, SsServer.ServerStats.tps);
        return new double[] {tps, tps, tps};
    }

    @Override
    public double getAverageTickTime() {
        return stats().get(JAVA_DOUBLE, SsServer.ServerStats.mspt);
    }

    /** The last 100 tick times in nanoseconds: the server reports their average, so every entry is it. */
    @Override
    public long[] getTickTimes() {
        long[] out = new long[100];
        Arrays.fill(out, Math.round(getAverageTickTime() * 1_000_000));
        return out;
    }

    /** CraftBukkit's {@code syncCommands} (PlugManX after loading a plugin): every online player gets its command tree again. */
    public void syncCommands() {
        Commands.updateAll();
    }

    /** The layer runs plugin code only while the server ticks, so it never sees the server paused. */
    @Override
    public boolean isPaused() {
        return false;
    }

    // ----- Recipes (VRecipes): the server's recipe manager; the recipes plugins added come back as they added them.

    @Override
    public synchronized boolean addRecipe(Recipe recipe) {
        if (!(recipe instanceof Keyed keyed) || recipes.containsKey(keyed.getKey())) {
            return false;
        }
        if (VRecipes.available()) {
            try {
                if (!VRecipes.add(recipe)) {
                    return false;
                }
                recipes.put(keyed.getKey(), recipe);
                return true;
            } catch (VRecipes.Unsupported e) {
                Native.log(SsCore.log_level.WARN, "Recipe " + keyed.getKey() + " is kept for its plugin but cannot be crafted: "
                        + e.getMessage());
            }
        } else if (!recipeWarned) {
            recipeWarned = true;
            Native.log(SsCore.log_level.WARN, "Recipes that plugins add (first: " + keyed.getKey() + ") are kept for the "
                    + "plugins but cannot be crafted: the server offers no recipes to plugins");
        }
        recipes.put(keyed.getKey(), recipe);
        return true;
    }

    @Override
    public synchronized boolean addRecipes(Iterable<Recipe> list) {
        boolean all = true;
        for (Recipe r : list) {
            all &= addRecipe(r);
        }
        return all;
    }

    @Override
    public synchronized Recipe getRecipe(NamespacedKey key) {
        if (key == null) {
            throw new IllegalArgumentException("NamespacedKey cannot be null");
        }
        Recipe added = recipes.get(key);
        return added != null || !VRecipes.available() ? added : VRecipes.get(key);
    }

    @Override
    public synchronized boolean hasRecipe(NamespacedKey key) {
        return key != null && (recipes.containsKey(key) || VRecipes.available() && VRecipes.has(key));
    }

    /** Removes a recipe a plugin added; the data pack recipes stay (false for them). */
    @Override
    public synchronized boolean removeRecipe(NamespacedKey key) {
        if (key == null) {
            throw new IllegalArgumentException("NamespacedKey cannot be null");
        }
        boolean kept = recipes.remove(key) != null;
        boolean removed = VRecipes.available() && VRecipes.remove(key);
        return kept || removed;
    }

    @Override
    public synchronized boolean removeRecipes(Iterable<NamespacedKey> keys) {
        boolean all = true;
        for (NamespacedKey k : keys) {
            all &= removeRecipe(k);
        }
        return all;
    }

    @Override
    @SuppressWarnings("deprecation")
    public synchronized List<Recipe> getRecipesFor(ItemStack result) {
        if (result == null) {
            throw new IllegalArgumentException("ItemStack cannot be null");
        }
        List<Recipe> out = new ArrayList<>();
        Iterator<Recipe> it = recipeIterator();
        while (it.hasNext()) {
            Recipe r = it.next();
            ItemStack made = r.getResult();
            if (made != null && made.getType() == result.getType()
                    && (result.getDurability() == -1 || result.getDurability() == made.getDurability())) {
                out.add(r);
            }
        }
        return out;
    }

    /** Every recipe of the server (special recipes without a Bukkit class left out), read as the iterator goes. */
    @Override
    public synchronized Iterator<Recipe> recipeIterator() {
        List<String> all = new ArrayList<>();
        recipes.keySet().forEach(k -> all.add(k.toString()));
        if (VRecipes.available()) {
            for (String id : VRecipes.ids()) {
                NamespacedKey k = NamespacedKey.fromString(id);
                if (k != null && !recipes.containsKey(k)) {
                    all.add(id);
                }
            }
        }
        Iterator<String> ids = all.iterator();
        return new Iterator<>() {
            private Recipe next;
            private Recipe last;

            @Override
            public boolean hasNext() {
                while (next == null && ids.hasNext()) {
                    NamespacedKey k = NamespacedKey.fromString(ids.next());
                    next = k == null ? null : getRecipe(k);
                }
                return next != null;
            }

            @Override
            public Recipe next() {
                if (!hasNext()) {
                    throw new java.util.NoSuchElementException();
                }
                last = next;
                next = null;
                return last;
            }

            @Override
            public void remove() {
                if (last instanceof Keyed k && !removeRecipe(k.getKey())) {
                    throw new UnsupportedOperationException("Soulshale: removing data pack recipes is not implemented yet");
                }
            }
        };
    }

    /** Clearing would also drop the data pack recipes, which the server keeps. */
    @Override
    public synchronized void clearRecipes() {
        throw new UnsupportedOperationException("Soulshale: removing data pack recipes is not implemented yet");
    }

    /** Back to the data pack recipes: every recipe the plugins added goes. */
    @Override
    public synchronized void resetRecipes() {
        for (NamespacedKey k : new ArrayList<>(recipes.keySet())) {
            removeRecipe(k);
        }
    }

    /** The server sends recipe changes to every player at the next tick itself. */
    @Override
    public void updateRecipes() {}

    // ----- Advancements (VAdvancements)

    @Override
    public org.bukkit.advancement.Advancement getAdvancement(NamespacedKey key) {
        if (key == null) {
            throw new IllegalArgumentException("NamespacedKey cannot be null");
        }
        return VAdvancements.get(key);
    }

    @Override
    public Iterator<org.bukkit.advancement.Advancement> advancementIterator() {
        return VAdvancements.iterator();
    }

    private final org.bukkit.ServerTickManager tickManager = Impl.create(VTickManager.class);

    @Override
    public org.bukkit.ServerTickManager getServerTickManager() {
        return tickManager;
    }

    /** The server's tick rate ({@code /tick}): the rate from the server's statistics, changes as the command. */
    public abstract static class VTickManager implements org.bukkit.ServerTickManager {
        protected VTickManager() {}

        @Override
        public float getTickRate() {
            return (float) stats().get(JAVA_DOUBLE, SsServer.ServerStats.tick_rate);
        }

        @Override
        public void setTickRate(float rate) {
            if (rate < 1 || rate > 10000) {
                throw new IllegalArgumentException("The tick rate must be between 1 and 10000");
            }
            command("tick rate " + rate);
        }

        @Override
        public void setFrozen(boolean frozen) {
            command(frozen ? "tick freeze" : "tick unfreeze");
        }

        private static void command(String line) {
            var s = Native.scratch();
            Ctx.check(SsCommands.run_console(Native.plugin, s.str(line)), "ServerTickManager");
        }
    }
}
