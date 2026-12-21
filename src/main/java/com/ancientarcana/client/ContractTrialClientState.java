package com.ancientarcana.client;

import net.minecraft.core.BlockPos;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ContractTrialClientState {
    private static final Map<Integer, Float> ENTITY_ALPHAS = new ConcurrentHashMap<>();
    private static boolean inTrial = false;
    private static BlockPos arenaCenter = BlockPos.ZERO;
    private static int arenaHalf = 250;

    private ContractTrialClientState() {
    }

    public static void startTrial(int mobEntityId, float alpha, BlockPos center, int half) {
        inTrial = true;
        arenaCenter = center;
        arenaHalf = half;
        ENTITY_ALPHAS.clear();
        if (mobEntityId >= 0) {
            ENTITY_ALPHAS.put(mobEntityId, alpha);
        }
    }

    public static void updateMobAlpha(int mobEntityId, float alpha) {
        if (mobEntityId >= 0) {
            ENTITY_ALPHAS.put(mobEntityId, Math.max(0.0F, Math.min(1.0F, alpha)));
        }
    }

    public static float getEntityAlpha(int entityId) {
        return ENTITY_ALPHAS.getOrDefault(entityId, 1.0F);
    }

    public static boolean isInTrial() {
        return inTrial;
    }

    public static BlockPos getArenaCenter() {
        return arenaCenter;
    }

    public static int getArenaHalf() {
        return arenaHalf;
    }

    public static void clear() {
        inTrial = false;
        ENTITY_ALPHAS.clear();
    }
}
