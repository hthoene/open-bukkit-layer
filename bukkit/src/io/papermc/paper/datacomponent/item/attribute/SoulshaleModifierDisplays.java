// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.datacomponent.item.attribute;

import dev.soulshale.bukkit.VUseComponents;
import net.kyori.adventure.text.ComponentLike;

/**
 * The displays of attribute modifiers on Soulshale (found through {@link java.util.ServiceLoader};
 * in the API's package, as the bridge is not public).
 */
public final class SoulshaleModifierDisplays implements AttributeModifierDisplayBridge {
    @Override
    public AttributeModifierDisplay.Default reset() {
        return VUseComponents.Display.DEFAULT;
    }

    @Override
    public AttributeModifierDisplay.Hidden hidden() {
        return VUseComponents.Display.HIDDEN;
    }

    @Override
    public AttributeModifierDisplay.OverrideText override(ComponentLike text) {
        return new VUseComponents.OverrideDisplay(text.asComponent());
    }
}
