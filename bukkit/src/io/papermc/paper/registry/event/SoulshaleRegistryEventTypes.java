// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.registry.event;

import dev.soulshale.bukkit.PaperCommands;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.lifecycle.event.handler.LifecycleEventHandler;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEventType;
import io.papermc.paper.registry.RegistryBuilder;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.event.type.RegistryEntryAddConfiguration;
import io.papermc.paper.registry.event.type.RegistryEntryAddEventType;
import java.util.function.Predicate;

/**
 * The registry lifecycle event types on Soulshale (found through {@link java.util.ServiceLoader};
 * in the API's package because the provider interface is package-private). Composition fires in
 * the bootstrap and adds the plugin's entries as a data pack; entry additions (changing the
 * server's own entries) are accepted and never fire.
 */
public final class SoulshaleRegistryEventTypes implements RegistryEventTypeProvider {
    public SoulshaleRegistryEventTypes() {}

    @Override
    public <T, B extends RegistryBuilder<T>> RegistryEntryAddEventType<T, B> registryEntryAdd(
            RegistryEventProvider<T, B> type) {
        String name = "registry_entry_add:" + type.registryKey().key().asString();
        return new RegistryEntryAddEventType<>() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public RegistryEntryAddConfiguration<T> newHandler(
                    LifecycleEventHandler<? super RegistryEntryAddEvent<T, B>> handler) {
                return new EntryAdd<>();
            }
        };
    }

    @Override
    public <T, B extends RegistryBuilder<T>> LifecycleEventType.Prioritizable<BootstrapContext, RegistryComposeEvent<T, B>>
            registryCompose(RegistryEventProvider<T, B> type) {
        return PaperCommands.prioritized("registry_compose:" + type.registryKey().key().asString());
    }

    /** The configuration of an entry addition handler (it never runs). */
    private static final class EntryAdd<T> implements RegistryEntryAddConfiguration<T> {
        @Override
        public RegistryEntryAddConfiguration<T> filter(Predicate<TypedKey<T>> filter) {
            return this;
        }

        @Override
        public RegistryEntryAddConfiguration<T> priority(int priority) {
            return this;
        }

        @Override
        public RegistryEntryAddConfiguration<T> monitor() {
            return this;
        }
    }
}
