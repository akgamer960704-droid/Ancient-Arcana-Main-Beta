package com.ancientarcana.event;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.world.AnotherWorldDimensions;
import com.ancientarcana.world.AnotherWorldOrePopulator;
import com.ancientarcana.world.AnotherWorldSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Enforces:
 * 1. Zero natural mob spawning inside any 100x100 Another World Sanctuary (both Overworld & Another World dimension).
 * 2. Automatic one-time dynamic vanilla + modded ore generation in newly created chunks of ancient_arcana:another_world.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class AnotherWorldEvents {
    private static final String CHUNK_ORES_TAG = "AncientArcanaOresPopulated";

    @SubscribeEvent
    public static void onSpawnPlacementCheck(MobSpawnEvent.SpawnPlacementCheck event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (event.getSpawnType() == MobSpawnType.SPAWN_EGG || event.getSpawnType() == MobSpawnType.COMMAND) {
            return;
        }
        AnotherWorldSavedData data = AnotherWorldSavedData.get(serverLevel.getServer());
        if (data.isInsideAnySanctuary(serverLevel, event.getPos())) {
            event.setResult(Event.Result.DENY);
        }
    }

    @SubscribeEvent
    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        MobSpawnType type = event.getSpawnType();
        if (type == MobSpawnType.SPAWN_EGG || type == MobSpawnType.COMMAND || type == MobSpawnType.CONVERSION) {
            return;
        }
        BlockPos pos = BlockPos.containing(event.getX(), event.getY(), event.getZ());
        AnotherWorldSavedData data = AnotherWorldSavedData.get(serverLevel.getServer());
        if (data.isInsideAnySanctuary(serverLevel, pos)) {
            event.setSpawnCancelled(true);
        }
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!serverLevel.dimension().equals(AnotherWorldDimensions.ANOTHER_WORLD_LEVEL)) {
            return;
        }
        if (!(event.getChunk() instanceof LevelChunk levelChunk)) {
            return;
        }
        CompoundTag pData = levelChunk.getPersistentData();
        if (!pData.getBoolean(CHUNK_ORES_TAG)) {
            AnotherWorldOrePopulator.populateChunkOres(serverLevel, levelChunk);
            pData.putBoolean(CHUNK_ORES_TAG, true);
            levelChunk.setUnsaved(true);
        }
    }
}
