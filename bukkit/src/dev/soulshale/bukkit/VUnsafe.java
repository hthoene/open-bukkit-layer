// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.*;
import java.lang.foreign.MemorySegment;
import org.bukkit.Material;
import org.bukkit.UnsafeValues;
import org.bukkit.material.MaterialData;
import org.bukkit.plugin.PluginDescriptionFile;

import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * Bukkit's {@link UnsafeValues}, as far as plugins use it without server internals. Legacy
 * (pre-1.13) materials convert with {@link LegacyMaterials}.
 */
@SuppressWarnings("deprecation")
public abstract class VUnsafe implements UnsafeValues {
    /** A potion's data: in NMS mode from Mojang's {@code potion} registry, else its variants only. */
    @Override
    public org.bukkit.potion.PotionType.InternalPotionData getInternalPotionData(org.bukkit.NamespacedKey key) {
        return NmsMode.running() ? NmsMode.potionData(key) : new VPotionMeta.Variants(key);
    }

    static final VUnsafe INSTANCE = Impl.create(VUnsafe.class);

    /**
     * Adds an advancement from its JSON, read as a data pack's advancement file; null (logged)
     * when the server rejects the JSON, as CraftBukkit does.
     */
    @Override
    public org.bukkit.advancement.Advancement loadAdvancement(org.bukkit.NamespacedKey key, String advancement) {
        if (org.bukkit.Bukkit.getAdvancement(key) != null) {
            throw new IllegalArgumentException("Advancement " + key + " already exists.");
        }
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        int status = SsAdvancements.load(Native.plugin, s.str(key.toString()), s.str(advancement), out);
        if (status != SsCore.status.OK || out.get(JAVA_INT, 0) == 0) {
            org.bukkit.Bukkit.getLogger().warning("Error loading advancement " + key + ": " + Native.lastError());
            return null;
        }
        return org.bukkit.Bukkit.getAdvancement(key);
    }

    /** Removes an advancement {@link #loadAdvancement} added; false for others and unknown ones. */
    @Override
    public boolean removeAdvancement(org.bukkit.NamespacedKey key) {
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        return SsAdvancements.remove(Native.plugin, s.str(key.toString()), out) == SsCore.status.OK
                && out.get(JAVA_INT, 0) != 0;
    }

    @Override
    public Material toLegacy(Material material) {
        return LegacyMaterials.legacy(material, false);
    }

    @Override
    public Material fromLegacy(Material material) {
        return LegacyMaterials.modern(material, 0, false);
    }

    @Override
    public Material fromLegacy(MaterialData data) {
        return fromLegacy(data, false);
    }

    @Override
    public Material fromLegacy(MaterialData data, boolean itemPriority) {
        return LegacyMaterials.modern(data.getItemType(), data.getData(), itemPriority);
    }

    @Override
    public org.bukkit.block.data.BlockData fromLegacy(Material material, byte data) {
        return LegacyMaterials.blockData(material, data);
    }

    /** A material of a stack serialized by an older version ({@code ItemStack.deserialize}): old names too. */
    @Override
    public Material getMaterial(String material, int version) {
        Material m = Material.getMaterial(material);
        if (m == null) {
            String to = LegacyNames.newName("org/bukkit/Material", material);
            m = to != null ? Material.getMaterial(to) : null;
        }
        return m;
    }

    @Override
    public int getDataVersion() {
        return 5023;
    }

    @Override
    public int getProtocolVersion() {
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        return SsNetwork.protocol_version(Native.plugin, out) == SsCore.status.OK ? out.get(JAVA_INT, 0) : 777;
    }

    /** A plugin without api-version is a legacy one ({@code UnsafeValues.isLegacyPlugin}), as on Paper. */
    @Override
    public boolean isSupportedApiVersion(String apiVersion) {
        return apiVersion != null && !LegacyApi.older(apiVersion, "1.13");
    }

    @Override
    public void checkSupported(PluginDescriptionFile pdf) {
    }

    @Override
    public String getMainLevelName() {
        return "world";
    }

    @Override
    public org.bukkit.inventory.ItemStack deserializeStack(java.util.Map<String, Object> args) {
        StringBuilder b = new StringBuilder("{id:").append(Snbt.quote(String.valueOf(args.get("id"))))
                .append(",count:").append(args.get("count") instanceof Number n ? n.intValue() : 1);
        if (args.get("components") instanceof String c && !c.isBlank()) {
            b.append(",components:").append(c);
        }
        return VItemStack.fromSnbt(b.append('}').toString());
    }

    /** The current name of a constant the API renamed ({@code EntityType}, {@code ENDER_CRYSTAL}); the name itself otherwise. */
    @Override
    public String get(Class<?> type, String value) {
        String to = type == null || value == null ? null : LegacyNames.newName(type.getName().replace('.', '/'), value);
        return to != null ? to : value;
    }

    @Override
    public <B extends org.bukkit.Keyed> B get(io.papermc.paper.registry.RegistryKey<B> registry, org.bukkit.NamespacedKey key) {
        return io.papermc.paper.registry.RegistryAccess.registryAccess().getRegistry(registry).get(key);
    }
}
