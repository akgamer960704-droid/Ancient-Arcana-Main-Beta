package com.ancientarcana.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent world registry of all Another World 100x100 Sanctuaries, their paired isolated
 * 10,000-block-spaced portals inside ancient_arcana:another_world, and ore-populated chunk keys.
 */
public class AnotherWorldSavedData extends SavedData {
    private static final String DATA_NAME = "ancient_arcana_another_world_portals";

    public static final class PortalRecord {
        public final int portalId;
        public final UUID ownerUuid;
        public final BlockPos overworldCenter;
        public final BlockPos dimensionCenter;
        public final float facingYaw;
        public boolean doorOpen;
        @Nullable
        public UUID overworldGateUuid;
        @Nullable
        public UUID dimensionGateUuid;

        public PortalRecord(
                int portalId,
                UUID ownerUuid,
                BlockPos overworldCenter,
                BlockPos dimensionCenter,
                float facingYaw,
                boolean doorOpen,
                @Nullable UUID overworldGateUuid,
                @Nullable UUID dimensionGateUuid) {
            this.portalId = portalId;
            this.ownerUuid = ownerUuid;
            this.overworldCenter = overworldCenter;
            this.dimensionCenter = dimensionCenter;
            this.facingYaw = facingYaw;
            this.doorOpen = doorOpen;
            this.overworldGateUuid = overworldGateUuid;
            this.dimensionGateUuid = dimensionGateUuid;
        }

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("PortalId", portalId);
            tag.putUUID("Owner", ownerUuid);
            tag.putLong("OverworldCenter", overworldCenter.asLong());
            tag.putLong("DimensionCenter", dimensionCenter.asLong());
            tag.putFloat("FacingYaw", facingYaw);
            tag.putBoolean("DoorOpen", doorOpen);
            if (overworldGateUuid != null) tag.putUUID("OverworldGate", overworldGateUuid);
            if (dimensionGateUuid != null) tag.putUUID("DimensionGate", dimensionGateUuid);
            return tag;
        }

        public static PortalRecord load(CompoundTag tag) {
            return new PortalRecord(
                    tag.getInt("PortalId"),
                    tag.getUUID("Owner"),
                    BlockPos.of(tag.getLong("OverworldCenter")),
                    BlockPos.of(tag.getLong("DimensionCenter")),
                    tag.getFloat("FacingYaw"),
                    tag.getBoolean("DoorOpen"),
                    tag.hasUUID("OverworldGate") ? tag.getUUID("OverworldGate") : null,
                    tag.hasUUID("DimensionGate") ? tag.getUUID("DimensionGate") : null
            );
        }
    }

    private final List<PortalRecord> portals = new ArrayList<>();
    private final Set<Long> populatedOreChunks = new HashSet<>();
    private int nextPortalId = 0;

    public static AnotherWorldSavedData get(MinecraftServer server) {
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            return new AnotherWorldSavedData();
        }
        return overworld.getDataStorage().computeIfAbsent(
                AnotherWorldSavedData::load,
                AnotherWorldSavedData::new,
                DATA_NAME
        );
    }

    public static AnotherWorldSavedData load(CompoundTag tag) {
        AnotherWorldSavedData data = new AnotherWorldSavedData();
        data.nextPortalId = tag.getInt("NextPortalId");
        if (tag.contains("Portals", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Portals", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                data.portals.add(PortalRecord.load(list.getCompound(i)));
            }
        }
        if (tag.contains("PopulatedOreChunks", Tag.TAG_LONG_ARRAY)) {
            for (long key : tag.getLongArray("PopulatedOreChunks")) {
                data.populatedOreChunks.add(key);
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("NextPortalId", this.nextPortalId);
        ListTag list = new ListTag();
        for (PortalRecord rec : this.portals) {
            list.add(rec.save());
        }
        tag.put("Portals", list);
        long[] chunks = new long[this.populatedOreChunks.size()];
        int idx = 0;
        for (long key : this.populatedOreChunks) {
            chunks[idx++] = key;
        }
        tag.putLongArray("PopulatedOreChunks", chunks);
        return tag;
    }

    public boolean isOreChunkPopulated(long chunkKey) {
        return this.populatedOreChunks.contains(chunkKey);
    }

    public void markOreChunkPopulated(long chunkKey) {
        if (this.populatedOreChunks.add(chunkKey)) {
            setDirty();
        }
    }

    public List<PortalRecord> getPortals() {
        return this.portals;
    }

    @Nullable
    public PortalRecord getById(int portalId) {
        for (PortalRecord r : this.portals) {
            if (r.portalId == portalId) return r;
        }
        return null;
    }

    /** Returns true if a new 100x100 sanctuary centered at candidate would overlap an existing Overworld sanctuary. */
    public boolean overlapsExistingOverworldSanctuary(BlockPos candidate) {
        int minSeparation = AnotherWorldDimensions.SANCTUARY_HALF_SIZE * 2; // 100 blocks
        for (PortalRecord r : this.portals) {
            int dx = Math.abs(candidate.getX() - r.overworldCenter.getX());
            int dz = Math.abs(candidate.getZ() - r.overworldCenter.getZ());
            if (dx < minSeparation && dz < minSeparation) {
                return true;
            }
        }
        return false;
    }

    /** Returns true if pos lies inside any registered 100x100 Overworld or Another World sanctuary footprint. */
    public boolean isInsideAnySanctuary(Level level, BlockPos pos) {
        boolean isDim = level.dimension().equals(AnotherWorldDimensions.ANOTHER_WORLD_LEVEL);
        boolean isOw = level.dimension().equals(Level.OVERWORLD);
        if (!isDim && !isOw) {
            return false;
        }
        int half = AnotherWorldDimensions.SANCTUARY_HALF_SIZE;
        for (PortalRecord r : this.portals) {
            BlockPos c = isDim ? r.dimensionCenter : r.overworldCenter;
            if (Math.abs(pos.getX() - c.getX()) <= half && Math.abs(pos.getZ() - c.getZ()) <= half) {
                return true;
            }
        }
        return false;
    }

    /** Allocates a fresh isolated portal coordinates slot on a 10,000-block square spiral inside Another World. */
    public PortalRecord registerPortal(UUID ownerUuid, BlockPos overworldCenter, float facingYaw) {
        int id = this.nextPortalId++;
        BlockPos dimCenter = computeSpiralCoordinates(id);
        PortalRecord rec = new PortalRecord(id, ownerUuid, overworldCenter.immutable(), dimCenter, facingYaw, false, null, null);
        this.portals.add(rec);
        setDirty();
        return rec;
    }

    /**
     * Deterministic square spiral:
     * id=0 -> (0, 0), id=1 -> (10000, 0), id=2 -> (10000, 10000), id=3 -> (0, 10000), id=4 -> (-10000, 10000)...
     */
    public static BlockPos computeSpiralCoordinates(int index) {
        if (index <= 0) {
            return new BlockPos(0, AnotherWorldDimensions.ANOTHER_WORLD_SURFACE_Y + 1, 0);
        }
        int x = 0;
        int z = 0;
        int dx = 1;
        int dz = 0;
        int segLen = 1;
        int segPassed = 0;
        int turns = 0;
        for (int step = 0; step < index; step++) {
            x += dx;
            z += dz;
            segPassed++;
            if (segPassed == segLen) {
                segPassed = 0;
                int tmp = dx;
                dx = -dz;
                dz = tmp;
                turns++;
                if (turns % 2 == 0) {
                    segLen++;
                }
            }
        }
        return new BlockPos(
                x * AnotherWorldDimensions.PORTAL_ISOLATION_SPACING,
                AnotherWorldDimensions.ANOTHER_WORLD_SURFACE_Y + 1,
                z * AnotherWorldDimensions.PORTAL_ISOLATION_SPACING
        );
    }
}
