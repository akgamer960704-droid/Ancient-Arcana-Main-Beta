package com.ancientarcana.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side registry of active 30-second Veilbreaker zones, their currently-glowing revealed entities
 * (cleared immediately if an entity leaves the 50x50 circle or the spell expires), and their X-ray glowing blocks.
 */
public class VeilbreakerClientState {
    public record ActiveZone(
            int zoneEntityId,
            double x, double y, double z,
            float radius,
            int startClientTick,
            int totalDurationTicks,
            long expiresAtGameTime,
            Set<Integer> glowingEntityIds,
            Set<BlockPos> glowingBlocks) {}

    private static final Map<Integer, ActiveZone> ACTIVE_ZONES = new ConcurrentHashMap<>();

    public static void updateZone(
            int zoneEntityId,
            double x, double y, double z,
            float radius,
            int ageTicks,
            int durationTicks,
            int remainingTicks,
            List<Integer> entityIds,
            List<BlockPos> blocks) {
        Minecraft mc = Minecraft.getInstance();
        long now = mc.level != null ? mc.level.getGameTime() : 0L;
        int approxStart = (int) (now - ageTicks);
        ACTIVE_ZONES.put(zoneEntityId, new ActiveZone(
                zoneEntityId, x, y, z, radius,
                approxStart,
                Math.max(1, durationTicks),
                now + Math.max(1, remainingTicks) + 4L,
                new HashSet<>(entityIds),
                new HashSet<>(blocks)
        ));
    }

    public static void removeZone(int zoneEntityId) {
        ACTIVE_ZONES.remove(zoneEntityId);
    }

    public static void clearAll() {
        ACTIVE_ZONES.clear();
    }

    public static Collection<ActiveZone> getActiveZones() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return List.of();
        }
        long now = mc.level.getGameTime();
        ACTIVE_ZONES.entrySet().removeIf(e -> now > e.getValue().expiresAtGameTime());
        return ACTIVE_ZONES.values();
    }

    public static boolean isEntityVeilGlowing(int entityId) {
        for (ActiveZone zone : getActiveZones()) {
            if (zone.glowingEntityIds().contains(entityId)) {
                return true;
            }
        }
        return false;
    }
}
