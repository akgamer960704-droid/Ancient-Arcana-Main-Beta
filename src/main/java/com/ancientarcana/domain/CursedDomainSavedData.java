package com.ancientarcana.domain;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Disk-persisted backup of all terrain & BlockEntity NBT overwritten by active Cursed Wizard
 * Domain Expansions so villages and structures ALWAYS restore 100% intact, even across server restarts.
 */
public class CursedDomainSavedData extends SavedData {
    private static final String DATA_NAME = "ancient_arcana_cursed_domains";

    public static class SavedBlockEntry {
        public final BlockState state;
        @Nullable
        public final CompoundTag blockEntityTag;

        public SavedBlockEntry(BlockState state, @Nullable CompoundTag blockEntityTag) {
            this.state = state;
            this.blockEntityTag = blockEntityTag;
        }
    }

    public static class DomainRecord {
        public final UUID domainId;
        public final UUID playerUUID;
        public final UUID villagerUUID;
        public final BlockPos center;
        public final int radius;
        public final Map<BlockPos, SavedBlockEntry> savedBlocks = new HashMap<>();

        public DomainRecord(UUID domainId, UUID playerUUID, UUID villagerUUID, BlockPos center, int radius) {
            this.domainId = domainId;
            this.playerUUID = playerUUID;
            this.villagerUUID = villagerUUID;
            this.center = center;
            this.radius = radius;
        }
    }

    private final Map<UUID, DomainRecord> domains = new HashMap<>();

    public static CursedDomainSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                tag -> load(level, tag),
                CursedDomainSavedData::new,
                DATA_NAME
        );
    }

    public Map<UUID, DomainRecord> getDomains() {
        return this.domains;
    }

    public void putDomain(DomainRecord record) {
        this.domains.put(record.domainId, record);
        setDirty();
    }

    public DomainRecord removeDomain(UUID domainId) {
        DomainRecord removed = this.domains.remove(domainId);
        if (removed != null) {
            setDirty();
        }
        return removed;
    }

    @Override
    public CompoundTag save(CompoundTag root) {
        ListTag list = new ListTag();
        for (DomainRecord rec : this.domains.values()) {
            CompoundTag dt = new CompoundTag();
            dt.putUUID("DomainId", rec.domainId);
            dt.putUUID("PlayerUUID", rec.playerUUID);
            dt.putUUID("VillagerUUID", rec.villagerUUID);
            dt.putInt("CX", rec.center.getX());
            dt.putInt("CY", rec.center.getY());
            dt.putInt("CZ", rec.center.getZ());
            dt.putInt("Radius", rec.radius);

            ListTag blocks = new ListTag();
            for (Map.Entry<BlockPos, SavedBlockEntry> e : rec.savedBlocks.entrySet()) {
                CompoundTag bt = new CompoundTag();
                bt.putLong("P", e.getKey().asLong());
                bt.put("S", NbtUtils.writeBlockState(e.getValue().state));
                if (e.getValue().blockEntityTag != null) {
                    bt.put("BE", e.getValue().blockEntityTag.copy());
                }
                blocks.add(bt);
            }
            dt.put("Blocks", blocks);
            list.add(dt);
        }
        root.put("Domains", list);
        return root;
    }

    public static CursedDomainSavedData load(ServerLevel level, CompoundTag root) {
        CursedDomainSavedData data = new CursedDomainSavedData();
        if (!root.contains("Domains", Tag.TAG_LIST)) {
            return data;
        }
        var blockLookup = level.holderLookup(Registries.BLOCK);
        ListTag list = root.getList("Domains", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag dt = list.getCompound(i);
            DomainRecord rec = new DomainRecord(
                    dt.getUUID("DomainId"),
                    dt.getUUID("PlayerUUID"),
                    dt.getUUID("VillagerUUID"),
                    new BlockPos(dt.getInt("CX"), dt.getInt("CY"), dt.getInt("CZ")),
                    Math.max(8, dt.getInt("Radius"))
            );
            ListTag blocks = dt.getList("Blocks", Tag.TAG_COMPOUND);
            for (int j = 0; j < blocks.size(); j++) {
                CompoundTag bt = blocks.getCompound(j);
                BlockPos pos = BlockPos.of(bt.getLong("P"));
                BlockState state = NbtUtils.readBlockState(blockLookup, bt.getCompound("S"));
                CompoundTag beTag = bt.contains("BE", Tag.TAG_COMPOUND) ? bt.getCompound("BE") : null;
                rec.savedBlocks.put(pos, new SavedBlockEntry(state, beTag));
            }
            data.domains.put(rec.domainId, rec);
        }
        return data;
    }
}
