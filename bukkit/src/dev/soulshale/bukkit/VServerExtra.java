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
 * Server methods that need none of {@link VServer}'s state: tick statistics from the server and
 * the recipes plugins add. Recipes are kept by the layer (plugins can add, find, list and
 * remove them); the server's own crafting does not use them yet.
 */
public abstract class VServerExtra implements Server {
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

    // ----- Recipes

    @Override
    public synchronized boolean addRecipe(Recipe recipe) {
        if (!(recipe instanceof Keyed keyed) || recipes.containsKey(keyed.getKey())) {
            return false;
        }
        recipes.put(keyed.getKey(), recipe);
        if (!recipeWarned) {
            recipeWarned = true;
            Native.log(SsCore.log_level.WARN, "Recipes that plugins add (first: " + keyed.getKey() + ") are kept for the "
                    + "plugins but cannot be crafted on Soulshale yet");
        }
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
        return recipes.get(key);
    }

    @Override
    public synchronized boolean hasRecipe(NamespacedKey key) {
        return recipes.containsKey(key);
    }

    @Override
    public synchronized boolean removeRecipe(NamespacedKey key) {
        if (key == null) {
            throw new IllegalArgumentException("NamespacedKey cannot be null");
        }
        return recipes.remove(key) != null;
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
    public synchronized List<Recipe> getRecipesFor(ItemStack result) {
        if (result == null) {
            throw new IllegalArgumentException("ItemStack cannot be null");
        }
        List<Recipe> out = new ArrayList<>();
        for (Recipe r : recipes.values()) {
            if (r.getResult().getType() == result.getType()) {
                out.add(r);
            }
        }
        return out;
    }

    @Override
    public synchronized Iterator<Recipe> recipeIterator() {
        Iterator<Recipe> it = new ArrayList<>(recipes.values()).iterator();
        return new Iterator<>() {
            private Recipe last;

            @Override
            public boolean hasNext() {
                return it.hasNext();
            }

            @Override
            public Recipe next() {
                last = it.next();
                return last;
            }

            @Override
            public void remove() {
                if (last instanceof Keyed k) {
                    removeRecipe(k.getKey());
                }
            }
        };
    }

    @Override
    public synchronized void clearRecipes() {
        recipes.clear();
    }

    @Override
    public synchronized void resetRecipes() {
        recipes.clear();
    }

    @Override
    public void updateRecipes() {}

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
