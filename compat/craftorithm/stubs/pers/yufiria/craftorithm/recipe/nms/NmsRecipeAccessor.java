// SPDX-License-Identifier: GPL-3.0-only
package pers.yufiria.craftorithm.recipe.nms;

/** Compile-time stand-in of Craftorithm's recipe access (its methods are declared by the adapter). */
public interface NmsRecipeAccessor {
    pers.yufiria.craftorithm.crypticlib.compat.Compat<NmsRecipeAccessor> COMPAT = null;

    enum RegisterResult {
        SUCCESS,
        UNSUPPORTED_VERSION,
        UNSUPPORTED_RECIPE_TYPE
    }
}
