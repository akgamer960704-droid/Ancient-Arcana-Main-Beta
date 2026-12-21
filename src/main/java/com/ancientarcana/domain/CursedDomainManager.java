package com.ancientarcana.domain;

import com.ancientarcana.entity.CursedWizardEntity;
import com.ancientarcana.network.ModNetwork;
import com.ancientarcana.network.packet.SyncCursedDomainPacket;
import com.ancientarcana.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Manages Cursed Wizard Domain Expansions:
 * - Creates a flat unbreakable obsidian-starlight floor + unbreakable spherical dome shell (R = 18 blocks)
 *   with zero structures inside and ONLY the duelist player + Cursed Wizard permitted inside.
 * - Grants particle-free Night Vision while inside the starry black dome.
 * - Restores every original block and BlockEntity NBT cleanly once the duel ends (win, loss, or server restart).
 */
public class CursedDomainManager {
    public static final int DOMAIN_RADIUS = 18;
    private static final DustParticleOptions ABYSS_DUST = new DustParticleOptions(new Vector3f(0.05F, 0.02F, 0.09F), 1.8F);

    public static boolean isPlayerInDomain(ServerLevel level, UUID playerUUID) {
        return findDomainForPlayer(level, playerUUID) != null;
    }

    @Nullable
    public static CursedDomainSavedData.DomainRecord findDomainForPlayer(ServerLevel level, UUID playerUUID) {
        CursedDomainSavedData data = CursedDomainSavedData.get(level);
        for (CursedDomainSavedData.DomainRecord rec : data.getDomains().values()) {
            if (rec.playerUUID.equals(playerUUID)) {
                return rec;
            }
        }
        return null;
    }

    @Nullable
    public static CursedDomainSavedData.DomainRecord findDomainById(ServerLevel level, UUID domainId) {
        return CursedDomainSavedData.get(level).getDomains().get(domainId);
    }

    @Nullable
    public static CursedDomainSavedData.DomainRecord findDomainContaining(ServerLevel level, BlockPos pos) {
        CursedDomainSavedData data = CursedDomainSavedData.get(level);
        for (CursedDomainSavedData.DomainRecord rec : data.getDomains().values()) {
            double dx = pos.getX() - rec.center.getX();
            double dy = pos.getY() - rec.center.getY();
            double dz = pos.getZ() - rec.center.getZ();
            double r = rec.radius + 1.5D;
            if (dy >= -2.0D && (dx * dx + dy * dy + dz * dz) <= r * r) {
                return rec;
            }
        }
        return null;
    }

    /** Opens a brand-new unbreakable starry black Domain Expansion enclosing ONLY player & villager. */
    @Nullable
    public static UUID openDomain(ServerLevel level, ServerPlayer player, CursedWizardEntity villager) {
        if (isPlayerInDomain(level, player.getUUID())) {
            return null;
        }

        int cx = (int) Math.floor((player.getX() + villager.getX()) * 0.5D);
        int cz = (int) Math.floor((player.getZ() + villager.getZ()) * 0.5D);
        int rawFloorY = (int) Math.floor(villager.getY()) - 1;
        int floorY = Math.max(level.getMinBuildHeight() + 4, Math.min(level.getMaxBuildHeight() - DOMAIN_RADIUS - 4, rawFloorY));
        BlockPos center = new BlockPos(cx, floorY, cz);

        // Prevent overlapping an existing domain
        if (findDomainContaining(level, center) != null) {
            return null;
        }

        UUID domainId = UUID.randomUUID();
        CursedDomainSavedData.DomainRecord rec = new CursedDomainSavedData.DomainRecord(
                domainId, player.getUUID(), villager.getUUID(), center, DOMAIN_RADIUS
        );

        BlockState floorState = ModBlocks.CURSED_DOMAIN_FLOOR.get().defaultBlockState();
        BlockState barrierState = ModBlocks.CURSED_DOMAIN_BARRIER.get().defaultBlockState();
        BlockState airState = Blocks.AIR.defaultBlockState();

        int r = DOMAIN_RADIUS;
        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();

        // 1. Snapshot every block in the hemisphere (and safety floor layer) and build the clean empty arena!
        for (int dy = -1; dy <= r + 1; dy++) {
            for (int dx = -r - 1; dx <= r + 1; dx++) {
                for (int dz = -r - 1; dz <= r + 1; dz++) {
                    double horizDist = Math.hypot(dx, dz);
                    double dist3D = Math.sqrt(dx * dx + dy * dy + dz * dz);

                    BlockState desired = null;
                    if (dy == -1) {
                        if (horizDist <= r + 0.5D) {
                            desired = barrierState; // Unbreakable sub-floor seal
                        }
                    } else if (dy == 0) {
                        if (horizDist <= r + 0.5D) {
                            desired = floorState;   // Flat unbreakable starlit obsidian arena ground!
                        }
                    } else {
                        if (dist3D <= r - 0.5D) {
                            desired = airState;     // 100% structure-free empty dome interior!
                        } else if (dist3D <= r + 0.85D) {
                            desired = barrierState; // Unbreakable solid dome shell!
                        }
                    }

                    if (desired == null) {
                        continue;
                    }

                    mpos.set(cx + dx, floorY + dy, cz + dz);
                    if (!level.isInWorldBounds(mpos)) {
                        continue;
                    }

                    BlockState original = level.getBlockState(mpos);
                    CompoundTag beTag = null;
                    BlockEntity be = level.getBlockEntity(mpos);
                    if (be != null) {
                        beTag = be.saveWithFullMetadata();
                        Clearable.tryClear(be); // Prevent chests/barrels/furnaces from spilling items onto arena floor!
                    }
                    rec.savedBlocks.put(mpos.immutable(), new CursedDomainSavedData.SavedBlockEntry(original, beTag));
                    level.setBlock(mpos, desired, 2 | 16);
                }
            }
        }

        CursedDomainSavedData.get(level).putDomain(rec);

        // 2. Evict EVERY non-participant entity from inside the dome cleanly to outside perimeter!
        evictNonParticipants(level, rec);

        // 3. Position ONLY the player and the Cursed Wizard cleanly inside facing each other on the flat ground!
        double arenaY = floorY + 1.05D;
        double pX = cx + 0.5D;
        double pZ = cz + 7.5D;
        double vX = cx + 0.5D;
        double vZ = cz - 7.5D;

        player.teleportTo(level, pX, arenaY, pZ, 180.0F, 0.0F);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0F;
        // Grant particle-free Night Vision immediately!
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, false, false, false));

        villager.setPos(vX, arenaY, vZ);
        villager.setYRot(0.0F);
        villager.setYHeadRot(0.0F);
        villager.setDeltaMovement(Vec3.ZERO);
        villager.fallDistance = 0.0F;

        // 4. Sync the starry black dome renderer to clients + ominous domain expansion audio!
        ModNetwork.sendToDimension(level, SyncCursedDomainPacket.open(
                domainId, cx + 0.5D, floorY + 1.0D, cz + 0.5D, DOMAIN_RADIUS
        ));
        level.playSound(null, center, SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, 1.35F, 0.55F);
        level.playSound(null, center, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.9F, 0.62F);
        level.sendParticles(ABYSS_DUST, cx + 0.5D, arenaY + 2.0D, cz + 0.5D, 65, 6.0D, 3.0D, 6.0D, 0.04D);
        level.sendParticles(ParticleTypes.SQUID_INK, cx + 0.5D, arenaY + 1.5D, cz + 0.5D, 45, 5.0D, 2.0D, 5.0D, 0.05D);

        return domainId;
    }

    /** Enforces boundaries, particle-free Night Vision, and keeps all outsiders out every tick. */
    public static void tickDomain(ServerLevel level, CursedDomainSavedData.DomainRecord rec, @Nullable CursedWizardEntity villager) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(rec.playerUUID);
        if (player == null || player.isRemoved() || player.level() != level) {
            // Player logged out or changed dimensions -> collapse domain cleanly and despawn villager
            if (villager != null && !villager.isRemoved()) {
                villager.discard();
            }
            closeDomain(level, rec.domainId, false);
            return;
        }

        // Refresh Night Vision cleanly with ZERO particles (ambient=false, visible=false, showIcon=false)
        if (level.getGameTime() % 20 == 0) {
            MobEffectInstance existing = player.getEffect(MobEffects.NIGHT_VISION);
            if (existing == null || existing.getDuration() < 220) {
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, false, false, false));
            }
        }

        // Keep duelist player strictly inside the dome!
        clampInsideDomain(level, player, rec);

        // Keep Cursed Wizard strictly inside the dome!
        if (villager != null && villager.isAlive()) {
            clampInsideDomain(level, villager, rec);
        }

        // Keep all outside mobs/players/items out of the dome!
        if (level.getGameTime() % 5 == 0) {
            evictNonParticipants(level, rec);
        }
    }

    private static void clampInsideDomain(ServerLevel level, LivingEntity entity, CursedDomainSavedData.DomainRecord rec) {
        double cx = rec.center.getX() + 0.5D;
        double floorTop = rec.center.getY() + 1.0D;
        double cz = rec.center.getZ() + 0.5D;
        double maxR = rec.radius - 1.35D;

        double dx = entity.getX() - cx;
        double dy = Math.max(0.0D, entity.getY() - floorTop);
        double dz = entity.getZ() - cz;
        double dist3D = Math.sqrt(dx * dx + dy * dy + dz * dz);

        boolean needsFix = entity.getY() < floorTop - 0.1D || dist3D > maxR;
        if (!needsFix) {
            return;
        }

        double nx = entity.getX();
        double ny = Math.max(floorTop + 0.05D, entity.getY());
        double nz = entity.getZ();
        if (dist3D > maxR && dist3D > 0.01D) {
            double scale = (maxR - 0.35D) / dist3D;
            nx = cx + dx * scale;
            ny = floorTop + Math.max(0.05D, dy * scale);
            nz = cz + dz * scale;
        }

        if (entity instanceof ServerPlayer sp) {
            sp.teleportTo(level, nx, ny, nz, sp.getYRot(), sp.getXRot());
        } else {
            entity.setPos(nx, ny, nz);
        }
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
    }

    private static void evictNonParticipants(ServerLevel level, CursedDomainSavedData.DomainRecord rec) {
        double cx = rec.center.getX() + 0.5D;
        double cy = rec.center.getY() + 1.0D;
        double cz = rec.center.getZ() + 0.5D;
        double r = rec.radius + 1.2D;

        AABB box = new AABB(cx - r, cy - 2.0D, cz - r, cx + r, cy + r + 2.0D, cz + r);
        List<Entity> others = level.getEntities((Entity) null, box, e -> {
            if (e == null || !e.isAlive()) {
                return false;
            }
            if (e.getUUID().equals(rec.playerUUID) || e.getUUID().equals(rec.villagerUUID)) {
                return false;
            }
            // Allow active spell projectiles/AOEs and dropped items inside the duel
            if (e instanceof Projectile || e instanceof ItemEntity) {
                return false;
            }
            // Allow non-living spell effect entities (Iron's Spells AOE/spell visuals, lightning, etc.)
            return e instanceof LivingEntity;
        });

        for (Entity other : others) {
            double dx = other.getX() - cx;
            double dz = other.getZ() - cz;
            double hDist = Math.hypot(dx, dz);
            if (hDist > rec.radius + 0.5D) {
                continue;
            }
            double dirX = hDist > 0.1D ? dx / hDist : 1.0D;
            double dirZ = hDist > 0.1D ? dz / hDist : 0.0D;
            double outX = cx + dirX * (rec.radius + 4.5D);
            double outZ = cz + dirZ * (rec.radius + 4.5D);
            int safeY = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (int) Math.floor(outX), (int) Math.floor(outZ));
            double outY = Math.max(cy, safeY + 0.5D);
            if (other instanceof ServerPlayer otherPlayer) {
                otherPlayer.teleportTo(level, outX, outY, outZ, otherPlayer.getYRot(), otherPlayer.getXRot());
            } else {
                other.setPos(outX, outY, outZ);
            }
            other.setDeltaMovement(Vec3.ZERO);
        }
    }

    /** Closes the domain cleanly, restores EVERY original village block & BlockEntity, and clears Night Vision. */
    public static void closeDomain(ServerLevel level, UUID domainId, boolean removePlayerNightVision) {
        CursedDomainSavedData.DomainRecord rec = CursedDomainSavedData.get(level).removeDomain(domainId);
        if (rec == null) {
            return;
        }

        // First wipe any temporary spell blocks (fire, ice, lava, water) left inside the dome
        int cx = rec.center.getX();
        int floorY = rec.center.getY();
        int cz = rec.center.getZ();
        int r = rec.radius;
        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
        for (int dy = -1; dy <= r + 1; dy++) {
            for (int dx = -r - 1; dx <= r + 1; dx++) {
                for (int dz = -r - 1; dz <= r + 1; dz++) {
                    mpos.set(cx + dx, floorY + dy, cz + dz);
                    if (!rec.savedBlocks.containsKey(mpos)) {
                        continue;
                    }
                    CursedDomainSavedData.SavedBlockEntry saved = rec.savedBlocks.get(mpos);
                    level.setBlock(mpos, saved.state, 2 | 16);
                    if (saved.blockEntityTag != null) {
                        BlockEntity be = level.getBlockEntity(mpos);
                        if (be != null) {
                            be.load(saved.blockEntityTag);
                            be.setChanged();
                        }
                    }
                }
            }
        }

        // Notify clients to remove the starry black dome sphere
        ModNetwork.sendToDimension(level, SyncCursedDomainPacket.close(domainId));

        if (removePlayerNightVision) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(rec.playerUUID);
            if (player != null) {
                MobEffectInstance nv = player.getEffect(MobEffects.NIGHT_VISION);
                if (nv != null && !nv.isVisible() && nv.getDuration() <= 265) {
                    player.removeEffect(MobEffects.NIGHT_VISION);
                }
                // Lift player cleanly onto safe air above restored terrain so they never suffocate in restored village houses!
                BlockPos feet = player.blockPosition();
                if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                        || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                    int topY = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                            feet.getX(), feet.getZ());
                    player.teleportTo(level, feet.getX() + 0.5D, topY + 0.1D, feet.getZ() + 0.5D, player.getYRot(), player.getXRot());
                }
            }
        }

        level.playSound(null, rec.center, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.35F, 0.72F);
        level.sendParticles(ABYSS_DUST, cx + 0.5D, floorY + 2.5D, cz + 0.5D, 50, 5.0D, 3.0D, 5.0D, 0.04D);
    }

    /** Restores any stale domains left on disk after an unexpected crash or server shutdown. */
    public static void restoreAllStaleDomains(ServerLevel level) {
        CursedDomainSavedData data = CursedDomainSavedData.get(level);
        if (data.getDomains().isEmpty()) {
            return;
        }
        List<UUID> ids = new ArrayList<>(data.getDomains().keySet());
        for (UUID id : ids) {
            closeDomain(level, id, false);
        }
    }

    /** Re-syncs all active domains in a dimension to a player who just joined. */
    public static void syncAllToPlayer(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        for (CursedDomainSavedData.DomainRecord rec : CursedDomainSavedData.get(level).getDomains().values()) {
            ModNetwork.sendToPlayer(player, SyncCursedDomainPacket.open(
                    rec.domainId,
                    rec.center.getX() + 0.5D,
                    rec.center.getY() + 1.0D,
                    rec.center.getZ() + 0.5D,
                    rec.radius
            ));
        }
    }
}
