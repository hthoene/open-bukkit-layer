// SPDX-License-Identifier: Apache-2.0
package io.papermc.paper.world.saveddata;

import net.minecraft.world.Difficulty;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.WritableLevelData;

/**
 * Paper's type of {@code ServerLevel.serverLevelData}: plugins built against Paper (squaremap)
 * link to the field with this type, which NMS mode adds next to Mojang's. Here a view of the
 * shadow level's data, read from Soulshale.
 */
public final class PaperLevelOverrides implements WritableLevelData {
    private final WritableLevelData data;

    public PaperLevelOverrides(WritableLevelData data) {
        this.data = data;
    }

    @Override
    public void setSpawn(LevelData.RespawnData respawnData) {
        data.setSpawn(respawnData);
    }

    @Override
    public LevelData.RespawnData getRespawnData() {
        return data.getRespawnData();
    }

    @Override
    public long getGameTime() {
        return data.getGameTime();
    }

    @Override
    public boolean isHardcore() {
        return data.isHardcore();
    }

    @Override
    public Difficulty getDifficulty() {
        return data.getDifficulty();
    }

    @Override
    public boolean isDifficultyLocked() {
        return data.isDifficultyLocked();
    }
}
