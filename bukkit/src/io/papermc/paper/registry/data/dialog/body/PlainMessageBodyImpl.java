// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.registry.data.dialog.body;

import net.kyori.adventure.text.Component;

/** A dialog's plain message body, Paper's class (plugins construct it directly). */
public record PlainMessageBodyImpl(Component contents, int width) implements PlainMessageDialogBody {
    public PlainMessageBodyImpl {
        if (width < 1 || width > 1024) {
            throw new IllegalArgumentException("width must be between 1 and 1024, was " + width);
        }
    }

    public PlainMessageBodyImpl(Component contents) {
        this(contents, 200);
    }
}
