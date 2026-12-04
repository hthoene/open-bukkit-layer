// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.NamespacedKey;
import org.bukkit.structure.Structure;

/**
 * {@link org.bukkit.Server#getStructureManager}: the structures plugins register, and where the
 * world keeps saved ones ({@code generated/<namespace>/structures}). Structure files are not
 * read or written yet.
 */
final class VStructureManager implements org.bukkit.structure.StructureManager {
    private final Map<NamespacedKey, Structure> registered = new ConcurrentHashMap<>();
    private final File world;

    VStructureManager(File world) {
        this.world = world;
    }

    private static UnsupportedOperationException missing(String what) {
        return new UnsupportedOperationException("Soulshale: StructureManager." + what + " is not implemented yet");
    }

    @Override
    public Map<NamespacedKey, Structure> getStructures() {
        return Map.copyOf(registered);
    }

    /** A registered structure; one only a file or a data pack has cannot be read yet. */
    @Override
    public Structure getStructure(NamespacedKey key) {
        Structure s = registered.get(key);
        if (s == null && (key.getNamespace().equals(NamespacedKey.MINECRAFT) || getStructureFile(key).isFile())) {
            throw missing("getStructure (structure files)");
        }
        return s;
    }

    @Override
    public Structure registerStructure(NamespacedKey key, Structure structure) {
        return registered.put(key, structure);
    }

    @Override
    public Structure unregisterStructure(NamespacedKey key) {
        return registered.remove(key);
    }

    @Override
    public Structure loadStructure(NamespacedKey key, boolean register) {
        throw missing("loadStructure");
    }

    @Override
    public Structure loadStructure(NamespacedKey key) {
        throw missing("loadStructure");
    }

    @Override
    public void saveStructure(NamespacedKey key) {
        throw missing("saveStructure");
    }

    @Override
    public void saveStructure(NamespacedKey key, Structure structure) {
        throw missing("saveStructure");
    }

    @Override
    public void deleteStructure(NamespacedKey key) throws IOException {
        deleteStructure(key, true);
    }

    @Override
    public void deleteStructure(NamespacedKey key, boolean unregister) throws IOException {
        if (unregister) {
            registered.remove(key);
        }
        Files.deleteIfExists(getStructureFile(key).toPath());
    }

    @Override
    public File getStructureFile(NamespacedKey key) {
        return new File(world, "generated/" + key.getNamespace() + "/structures/" + key.getKey() + ".nbt");
    }

    @Override
    public Structure loadStructure(File file) {
        throw missing("loadStructure");
    }

    @Override
    public Structure loadStructure(InputStream stream) {
        throw missing("loadStructure");
    }

    @Override
    public void saveStructure(File file, Structure structure) {
        throw missing("saveStructure");
    }

    @Override
    public void saveStructure(OutputStream stream, Structure structure) {
        throw missing("saveStructure");
    }

    @Override
    public Structure createStructure() {
        throw missing("createStructure");
    }

    @Override
    public Structure copy(Structure structure) {
        throw missing("copy");
    }
}
