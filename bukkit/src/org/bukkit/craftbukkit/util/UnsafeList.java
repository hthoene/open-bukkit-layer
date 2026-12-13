// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.util;

import java.util.ArrayList;
import java.util.Collection;

/** Compatibility name: CraftBukkit's array list without checks; here an ordinary {@link ArrayList}. */
public class UnsafeList<E> extends ArrayList<E> {
    private static final long serialVersionUID = 1L;

    public UnsafeList() {}

    public UnsafeList(int capacity) {
        super(capacity);
    }

    public UnsafeList(Collection<? extends E> elements) {
        super(elements);
    }
}
