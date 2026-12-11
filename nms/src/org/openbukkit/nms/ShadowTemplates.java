// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.serialization.Dynamic;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.ResourceManagerTemplateSource;

/**
 * The shadow server's structure templates ({@code MinecraftServer.getStructureTemplateManager}):
 * the {@code structure/*.nbt} files of the server's data packs, read on demand, as plugins that
 * read jigsaw pools or place structures need them (Iris). Created without its constructor, which
 * needs the world's storage for templates saved in game; Soulshale keeps those itself.
 */
final class ShadowTemplates {
    private ShadowTemplates() {}

    static StructureTemplateManager create(ResourceManager resources, RegistryAccess registries) {
        StructureTemplateManager manager = Fields.allocate(StructureTemplateManager.class);
        ResourceManagerTemplateSource source = new ResourceManagerTemplateSource(
                LAZY_FIXER,
                registries.lookupOrThrow(Registries.BLOCK),
                resources,
                new FileToIdConverter("structure", ".nbt"));
        Fields.set(manager, StructureTemplateManager.class, "structureRepository", new ConcurrentHashMap<>());
        Fields.set(manager, StructureTemplateManager.class, "resourceManagerSource", source);
        Fields.set(manager, StructureTemplateManager.class, "sources", List.of(source));
        return manager;
    }

    /**
     * Mojang's data fixer, taken only when a template is older than the game ({@link DataFixerLease}
     * builds it then and releases it after a while): reading current templates costs no fixer.
     */
    static final DataFixer LAZY_FIXER = new DataFixer() {
        @Override
        public <T> Dynamic<T> update(DSL.TypeReference type, Dynamic<T> input, int version, int newVersion) {
            return version == newVersion ? input : DataFixers.getDataFixer().update(type, input, version, newVersion);
        }

        @Override
        public Schema getSchema(int key) {
            return DataFixers.getDataFixer().getSchema(key);
        }
    };
}
