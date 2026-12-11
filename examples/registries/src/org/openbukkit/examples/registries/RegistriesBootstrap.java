// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.registries;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.event.RegistryEvents;
import io.papermc.paper.registry.keys.EnchantmentKeys;
import net.kyori.adventure.key.Key;

/** Changes an existing registry entry and adds a new one, as Paper plugins do in their bootstrap. */
public final class RegistriesBootstrap implements PluginBootstrap {
    @Override
    public void bootstrap(BootstrapContext context) {
        var lifecycle = context.getLifecycleManager();
        lifecycle.registerEventHandler(RegistryEvents.ENCHANTMENT
                .entryAdd()
                .newHandler(event -> event.builder().maxLevel(10))
                .filter(EnchantmentKeys.SHARPNESS));
        lifecycle.registerEventHandler(RegistryEvents.DECORATED_POT_PATTERN
                .compose()
                .newHandler(event -> event.registry()
                        .register(
                                TypedKey.create(RegistryKey.DECORATED_POT_PATTERN, Key.key("openbukkit:probe")),
                                b -> b.assetId(Key.key("openbukkit:probe_pottery_pattern")))));
    }
}
