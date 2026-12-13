// SPDX-License-Identifier: GPL-3.0-only
package pers.yufiria.craftorithm.crypticlib.compat;

/** Compile-time stand-in of Craftorithm's implementations per Minecraft version. */
public class Compat<T> {
    public Compat<T> register(String minimumVersion, java.util.function.Supplier<T> implementation) {
        throw new AssertionError("stub");
    }
}
