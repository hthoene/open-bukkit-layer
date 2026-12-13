// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.adventure;

/**
 * Compatibility name: an Adventure text as Mojang's {@code Component} (NMS mode), which plugins put
 * into Mojang's packets (scoreboard libraries). It is converted to Mojang's form once, when first read.
 */
public final class AdventureComponent implements net.minecraft.network.chat.Component {
    final net.kyori.adventure.text.Component adventure;
    private net.minecraft.network.chat.Component vanilla;

    public AdventureComponent(net.kyori.adventure.text.Component adventure) {
        this.adventure = adventure;
    }

    /** Mojang's form of the text. */
    public net.minecraft.network.chat.Component deepConverted() {
        net.minecraft.network.chat.Component v = vanilla;
        if (v == null) {
            v = PaperAdventure.asVanilla(adventure);
            vanilla = v;
        }
        return v;
    }

    /** Mojang's form if it was made already, else null. */
    public net.minecraft.network.chat.Component deepConvertedIfPresent() {
        return vanilla;
    }

    @Override
    public net.minecraft.network.chat.Style getStyle() {
        return deepConverted().getStyle();
    }

    @Override
    public net.minecraft.network.chat.ComponentContents getContents() {
        return deepConverted().getContents();
    }

    @Override
    public String getString() {
        return deepConverted().getString();
    }

    @Override
    public java.util.List<net.minecraft.network.chat.Component> getSiblings() {
        return deepConverted().getSiblings();
    }

    @Override
    public net.minecraft.network.chat.MutableComponent plainCopy() {
        return deepConverted().plainCopy();
    }

    @Override
    public net.minecraft.network.chat.MutableComponent copy() {
        return deepConverted().copy();
    }

    @Override
    public net.minecraft.util.FormattedCharSequence getVisualOrderText() {
        return deepConverted().getVisualOrderText();
    }

    /** The Adventure text this one stands for. */
    public net.kyori.adventure.text.Component adventure$component() {
        return adventure;
    }

    @Override
    public int hashCode() {
        return deepConverted().hashCode();
    }

    @Override
    public boolean equals(Object other) {
        return other == this || deepConverted().equals(other);
    }
}
