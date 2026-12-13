// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.util;

import java.util.Random;

/** Compatibility name: a Java {@link Random} as Mojang's {@code RandomSource} (NMS mode), for world generators. */
public final class RandomSourceWrapper implements net.minecraft.util.RandomSource {
    private final Random random;

    public RandomSourceWrapper(Random random) {
        this.random = random;
    }

    /** Not supported, as on Paper: a wrapped random has no forks. */
    @Override
    public net.minecraft.util.RandomSource fork() {
        throw new UnsupportedOperationException("fork");
    }

    /** Not supported, as on Paper. */
    @Override
    public net.minecraft.world.level.levelgen.PositionalRandomFactory forkPositional() {
        throw new UnsupportedOperationException("forkPositional");
    }

    @Override
    public void setSeed(long seed) {
        random.setSeed(seed);
    }

    @Override
    public int nextInt() {
        return random.nextInt();
    }

    @Override
    public int nextInt(int bound) {
        return random.nextInt(bound);
    }

    @Override
    public long nextLong() {
        return random.nextLong();
    }

    @Override
    public boolean nextBoolean() {
        return random.nextBoolean();
    }

    @Override
    public float nextFloat() {
        return random.nextFloat();
    }

    @Override
    public double nextDouble() {
        return random.nextDouble();
    }

    @Override
    public double nextGaussian() {
        return random.nextGaussian();
    }

    /** Mojang's {@code RandomSource} as a Java {@link Random}, as on Paper (Bukkit generators and populators). */
    public static final class RandomWrapper extends Random {
        private final net.minecraft.util.RandomSource random;

        public RandomWrapper(net.minecraft.util.RandomSource random) {
            this.random = random;
        }

        @Override
        public void setSeed(long seed) {
            // Random's constructor sets a seed before the wrapped source is there.
            if (random != null) {
                random.setSeed(seed);
            }
        }

        @Override
        public int nextInt() {
            return random.nextInt();
        }

        @Override
        public int nextInt(int bound) {
            return random.nextInt(bound);
        }

        @Override
        public int nextInt(int origin, int bound) {
            return random.nextInt(origin, bound);
        }

        @Override
        public long nextLong() {
            return random.nextLong();
        }

        @Override
        public boolean nextBoolean() {
            return random.nextBoolean();
        }

        @Override
        public float nextFloat() {
            return random.nextFloat();
        }

        @Override
        public double nextDouble() {
            return random.nextDouble();
        }

        @Override
        public double nextGaussian() {
            return random.nextGaussian();
        }
    }
}
