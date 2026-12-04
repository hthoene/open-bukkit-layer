// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.datacomponent.item.blocksattacks;

import dev.soulshale.bukkit.VUseComponents;

/**
 * The builders of Paper's blocking values on Soulshale (found through {@link
 * java.util.ServiceLoader}; in the API's package, as the bridge is not public).
 */
public final class SoulshaleBlocksAttacks implements BlocksAttacksBridge {
    @Override
    public DamageReduction.Builder blocksAttacksDamageReduction() {
        return new VUseComponents.ReductionBuilder();
    }

    @Override
    public ItemDamageFunction.Builder blocksAttacksItemDamageFunction() {
        return new VUseComponents.DamageFunctionBuilder();
    }
}
