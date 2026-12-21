package com.ancientarcana.entity;

import com.ancientarcana.network.ModNetwork;
import com.ancientarcana.network.packet.SyncAnotherWorldTremorPacket;
import com.ancientarcana.registry.ModEntities;
import com.ancientarcana.world.AnotherWorldDimensions;
import com.ancientarcana.world.AnotherWorldOrePopulator;
import com.ancientarcana.world.AnotherWorldSavedData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Permanent unbreakable Another World Gate Sanctuary (another_world_gate_animated.bbmodel v3).
 * - 6 Synchronized GeckoLib Animations: emerge (8.5s), idle_closed (8.0s), open_door (29.5s),
 *   idle_open (8.0s), close_door (29.5s), and guardian_divine_judgement (6.0s intruder defense).
 * - Owner-Only Synchronized Door: Right-clicking toggles both this Gate and its paired counterpart
 *   inside ancient_arcana:another_world (or back in the Overworld).
 * - Portal Rift: While STATE_OPEN, stepping into the vortex doorway teleports between paired gates.
 */
public class AnotherWorldGateEntity extends Entity implements GeoEntity {
    public static final int STATE_EMERGING = 0;         // 8.5s = 170 ticks
    public static final int STATE_CLOSED = 1;           // idle_closed
    public static final int STATE_OPENING = 2;          // 29.5s = 590 ticks
    public static final int STATE_OPEN = 3;             // idle_open (portal active!)
    public static final int STATE_CLOSING = 4;          // 29.5s = 590 ticks
    public static final int STATE_GUARDIAN_DEFENSE = 5; // 6.0s loop while intruders are inside closed sanctuary

    public static final int EMERGE_TICKS = 170;
    public static final int DOOR_CYCLE_TICKS = 590;

    private static final RawAnimation ANIM_EMERGE = RawAnimation.begin().thenPlayAndHold("emerge");
    private static final RawAnimation ANIM_IDLE_CLOSED = RawAnimation.begin().thenLoop("idle_closed");
    private static final RawAnimation ANIM_OPEN_DOOR = RawAnimation.begin().thenPlayAndHold("open_door");
    private static final RawAnimation ANIM_IDLE_OPEN = RawAnimation.begin().thenLoop("idle_open");
    private static final RawAnimation ANIM_CLOSE_DOOR = RawAnimation.begin().thenPlayAndHold("close_door");
    private static final RawAnimation ANIM_GUARDIAN_JUDGEMENT = RawAnimation.begin().thenLoop("guardian_divine_judgement");

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(AnotherWorldGateEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
            SynchedEntityData.defineId(AnotherWorldGateEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_FACING_YAW =
            SynchedEntityData.defineId(AnotherWorldGateEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_PORTAL_ID =
            SynchedEntityData.defineId(AnotherWorldGateEntity.class, EntityDataSerializers.INT);

    private static final Map<UUID, Long> PORTAL_COOLDOWNS = new ConcurrentHashMap<>();

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private UUID ownerUuid;
    private int defenseGraceTicks = 0;

    public AnotherWorldGateEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.blocksBuilding = true;
    }

    public AnotherWorldGateEntity(Level level, double x, double y, double z, float yaw, UUID ownerUuid, int portalId, boolean startEmerging) {
        this(ModEntities.ANOTHER_WORLD_GATE.get(), level);
        this.setPos(x, y, z);
        this.setFacingYaw(yaw);
        this.ownerUuid = ownerUuid;
        this.setPortalId(portalId);
        this.setGateState(startEmerging ? STATE_EMERGING : STATE_CLOSED);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_STATE, STATE_CLOSED);
        this.entityData.define(DATA_STATE_TICKS, 0);
        this.entityData.define(DATA_FACING_YAW, 0.0F);
        this.entityData.define(DATA_PORTAL_ID, -1);
    }

    public int getGateState() {
        return this.entityData.get(DATA_STATE);
    }

    public void setGateState(int state) {
        this.entityData.set(DATA_STATE, state);
        this.entityData.set(DATA_STATE_TICKS, 0);
    }

    public int getStateTicks() {
        return this.entityData.get(DATA_STATE_TICKS);
    }

    public float getFacingYaw() {
        return this.entityData.get(DATA_FACING_YAW);
    }

    public void setFacingYaw(float yaw) {
        this.entityData.set(DATA_FACING_YAW, yaw);
        this.setYRot(yaw);
        this.yRotO = yaw;
    }

    public int getPortalId() {
        return this.entityData.get(DATA_PORTAL_ID);
    }

    public void setPortalId(int id) {
        this.entityData.set(DATA_PORTAL_ID, id);
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    public void setOwnerUuid(@Nullable UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        ServerLevel serverLevel = (ServerLevel) this.level();
        int state = getGateState();
        int ticks = getStateTicks() + 1;
        this.entityData.set(DATA_STATE_TICKS, ticks);

        if (state == STATE_EMERGING) {
            if (ticks == 1 || ticks == 60 || ticks == 120) {
                serverLevel.playSound(null, blockPosition(), SoundEvents.WARDEN_EMERGE, SoundSource.BLOCKS, 3.0F, 0.55F);
                sendNearbyTremors(serverLevel, 1.35F, 50);
            }
            if (ticks == 152) {
                serverLevel.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 3.5F, 0.45F);
                sendNearbyTremors(serverLevel, 2.2F, 24);
                serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 1.0D, getZ(), 6, 4.5D, 0.5D, 4.5D, 0.0D);
            }
            if (ticks % 4 == 0) {
                serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() + 0.5D, getZ(), 8, 5.0D, 0.4D, 5.0D, 0.04D);
            }
            if (ticks >= EMERGE_TICKS) {
                setGateState(STATE_CLOSED);
            }
        } else if (state == STATE_OPENING) {
            if (ticks == 10) {
                serverLevel.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.8F, 0.72F);
            } else if (ticks == 220) {
                serverLevel.playSound(null, blockPosition(), SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 2.2F, 0.45F);
            } else if (ticks == 340) {
                serverLevel.playSound(null, blockPosition(), SoundEvents.PORTAL_TRIGGER, SoundSource.BLOCKS, 1.4F, 0.88F);
            }
            if (ticks >= DOOR_CYCLE_TICKS) {
                setGateState(STATE_OPEN);
                syncDoorStateToSavedData(serverLevel, true);
            }
        } else if (state == STATE_CLOSING) {
            if (ticks == 220) {
                serverLevel.playSound(null, blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 2.2F, 0.45F);
            }
            if (ticks >= DOOR_CYCLE_TICKS) {
                setGateState(STATE_CLOSED);
                syncDoorStateToSavedData(serverLevel, false);
            }
        } else if (state == STATE_OPEN) {
            // Ambient cyan-violet portal particles & teleport check
            if (ticks % 6 == 0) {
                serverLevel.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 3.2D, getZ(), 10, 2.0D, 2.2D, 2.0D, 0.15D);
                serverLevel.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 3.2D, getZ(), 3, 1.8D, 2.0D, 1.8D, 0.02D);
            }
            if (ticks % 3 == 0) {
                checkPortalPassage(serverLevel);
            }
        } else if (state == STATE_CLOSED || state == STATE_GUARDIAN_DEFENSE) {
            if (ticks % 10 == 0) {
                tickGuardianIntruderDefense(serverLevel, state);
            }
        }
    }

    private void tickGuardianIntruderDefense(ServerLevel serverLevel, int currentState) {
        AABB guardZone = new AABB(getX() - 18.0D, getY() - 3.0D, getZ() - 18.0D, getX() + 18.0D, getY() + 16.0D, getZ() + 18.0D);
        List<LivingEntity> intruders = serverLevel.getEntitiesOfClass(LivingEntity.class, guardZone, e -> {
            if (e == null || !e.isAlive()) return false;
            if (e instanceof Player p) {
                if (p.getAbilities().instabuild || p.isSpectator()) return false;
                return this.ownerUuid != null && !this.ownerUuid.equals(p.getUUID());
            }
            return e instanceof Enemy;
        });

        if (!intruders.isEmpty()) {
            this.defenseGraceTicks = 40;
            if (currentState != STATE_GUARDIAN_DEFENSE) {
                setGateState(STATE_GUARDIAN_DEFENSE);
                serverLevel.playSound(null, blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 2.0F, 0.65F);
            }
            // Every 2.0s during Guardian Divine Judgement, smite intruders with radiant judgement bolts
            if (getStateTicks() % 40 == 20) {
                for (LivingEntity intruder : intruders) {
                    intruder.hurt(serverLevel.damageSources().magic(), 14.0F);
                    Vec3 push = intruder.position().subtract(position()).normalize().scale(1.25D);
                    intruder.push(push.x, 0.45D, push.z);
                    intruder.hurtMarked = true;
                    serverLevel.sendParticles(ParticleTypes.FLASH, intruder.getX(), intruder.getY() + 1.0D, intruder.getZ(), 1, 0, 0, 0, 0);
                    serverLevel.sendParticles(ParticleTypes.END_ROD, intruder.getX(), intruder.getY() + 1.2D, intruder.getZ(), 18, 0.5D, 0.8D, 0.5D, 0.08D);
                    serverLevel.playSound(null, intruder.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.BLOCKS, 0.9F, 1.45F);
                }
            }
        } else if (currentState == STATE_GUARDIAN_DEFENSE) {
            this.defenseGraceTicks -= 10;
            if (this.defenseGraceTicks <= 0) {
                setGateState(STATE_CLOSED);
            }
        }
    }

    private void checkPortalPassage(ServerLevel serverLevel) {
        int pid = getPortalId();
        if (pid < 0) return;
        AABB doorway = new AABB(getX() - 3.2D, getY(), getZ() - 3.2D, getX() + 3.2D, getY() + 6.5D, getZ() + 3.2D);
        List<ServerPlayer> travelers = serverLevel.getEntitiesOfClass(ServerPlayer.class, doorway, p -> p != null && p.isAlive());
        if (travelers.isEmpty()) return;

        long now = System.currentTimeMillis();
        MinecraftServer server = serverLevel.getServer();
        AnotherWorldSavedData data = AnotherWorldSavedData.get(server);
        AnotherWorldSavedData.PortalRecord rec = data.getById(pid);
        if (rec == null) return;

        boolean currentlyInAnotherWorld = serverLevel.dimension().equals(AnotherWorldDimensions.ANOTHER_WORLD_LEVEL);
        ServerLevel destLevel = server.getLevel(currentlyInAnotherWorld ? Level.OVERWORLD : AnotherWorldDimensions.ANOTHER_WORLD_LEVEL);
        if (destLevel == null) return;

        for (ServerPlayer player : travelers) {
            // Owner-only portal entry (Creative players can also inspect)
            if (this.ownerUuid != null && !this.ownerUuid.equals(player.getUUID()) && !player.getAbilities().instabuild) {
                continue;
            }
            long readyAt = PORTAL_COOLDOWNS.getOrDefault(player.getUUID(), 0L);
            if (now < readyAt) continue;

            PORTAL_COOLDOWNS.put(player.getUUID(), now + 3500L);

            BlockPos destCenter = currentlyInAnotherWorld ? rec.overworldCenter : rec.dimensionCenter;
            if (!currentlyInAnotherWorld) {
                ensureDimensionCounterpartGate(destLevel, rec);
            }

            // Land cleanly 7 blocks in front of the destination gate facing outward
            double yawRad = Math.toRadians(rec.facingYaw);
            double landX = destCenter.getX() + 0.5D - Math.sin(yawRad) * 7.5D;
            double landZ = destCenter.getZ() + 0.5D + Math.cos(yawRad) * 7.5D;
            double landY = destCenter.getY() + 0.2D;

            player.teleportTo(destLevel, landX, landY, landZ, rec.facingYaw, 0.0F);
            destLevel.playSound(null, BlockPos.containing(landX, landY, landZ), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.9F, 1.05F);
            destLevel.sendParticles(ParticleTypes.END_ROD, landX, landY + 1.0D, landZ, 28, 0.6D, 0.9D, 0.6D, 0.05D);
        }
    }

    public static AnotherWorldGateEntity ensureDimensionCounterpartGate(ServerLevel dimLevel, AnotherWorldSavedData.PortalRecord rec) {
        if (rec.dimensionGateUuid != null) {
            Entity existing = dimLevel.getEntity(rec.dimensionGateUuid);
            if (existing instanceof AnotherWorldGateEntity gate && gate.isAlive()) {
                return gate;
            }
        }
        AnotherWorldOrePopulator.prepareSanctuaryCourtyard(dimLevel, rec.dimensionCenter);
        AnotherWorldGateEntity gate = new AnotherWorldGateEntity(
                dimLevel,
                rec.dimensionCenter.getX() + 0.5D,
                rec.dimensionCenter.getY(),
                rec.dimensionCenter.getZ() + 0.5D,
                rec.facingYaw,
                rec.ownerUuid,
                rec.portalId,
                false
        );
        gate.setGateState(rec.doorOpen ? STATE_OPEN : STATE_CLOSED);
        dimLevel.addFreshEntity(gate);
        rec.dimensionGateUuid = gate.getUUID();
        AnotherWorldSavedData.get(dimLevel.getServer()).setDirty();
        return gate;
    }

    private void syncDoorStateToSavedData(ServerLevel serverLevel, boolean open) {
        int pid = getPortalId();
        if (pid < 0) return;
        AnotherWorldSavedData data = AnotherWorldSavedData.get(serverLevel.getServer());
        AnotherWorldSavedData.PortalRecord rec = data.getById(pid);
        if (rec != null) {
            rec.doorOpen = open;
            data.setDirty();
        }
    }

    private void syncDoorTransitionToCounterpart(ServerLevel serverLevel, int nextState) {
        int pid = getPortalId();
        if (pid < 0) return;
        MinecraftServer server = serverLevel.getServer();
        AnotherWorldSavedData data = AnotherWorldSavedData.get(server);
        AnotherWorldSavedData.PortalRecord rec = data.getById(pid);
        if (rec == null) return;

        boolean currentlyInAnotherWorld = serverLevel.dimension().equals(AnotherWorldDimensions.ANOTHER_WORLD_LEVEL);
        ServerLevel otherLevel = server.getLevel(currentlyInAnotherWorld ? Level.OVERWORLD : AnotherWorldDimensions.ANOTHER_WORLD_LEVEL);
        if (otherLevel == null) return;

        UUID otherUuid = currentlyInAnotherWorld ? rec.overworldGateUuid : rec.dimensionGateUuid;
        if (!currentlyInAnotherWorld && otherUuid == null) {
            AnotherWorldGateEntity created = ensureDimensionCounterpartGate(otherLevel, rec);
            created.setGateState(nextState);
            return;
        }
        if (otherUuid != null) {
            Entity e = otherLevel.getEntity(otherUuid);
            if (e instanceof AnotherWorldGateEntity otherGate && otherGate.isAlive()) {
                otherGate.setGateState(nextState);
            }
        }
    }

    private void sendNearbyTremors(ServerLevel serverLevel, float intensity, int ticks) {
        AABB area = new AABB(getX() - 96.0D, getY() - 48.0D, getZ() - 96.0D, getX() + 96.0D, getY() + 64.0D, getZ() + 96.0D);
        for (ServerPlayer sp : serverLevel.getEntitiesOfClass(ServerPlayer.class, area)) {
            ModNetwork.sendToPlayer(sp, new SyncAnotherWorldTremorPacket(intensity, ticks));
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        // Strictly owner-only door control!
        if (this.ownerUuid != null && !this.ownerUuid.equals(player.getUUID())) {
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.another_world_owner_only")
                            .withStyle(ChatFormatting.RED),
                    true
            );
            return InteractionResult.CONSUME;
        }

        ServerLevel serverLevel = (ServerLevel) this.level();
        int state = getGateState();
        if (state == STATE_CLOSED || state == STATE_GUARDIAN_DEFENSE) {
            setGateState(STATE_OPENING);
            syncDoorTransitionToCounterpart(serverLevel, STATE_OPENING);
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.another_world_gate_opening")
                            .withStyle(ChatFormatting.AQUA),
                    true
            );
        } else if (state == STATE_OPEN) {
            setGateState(STATE_CLOSING);
            syncDoorTransitionToCounterpart(serverLevel, STATE_CLOSING);
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.another_world_gate_closing")
                            .withStyle(ChatFormatting.AQUA),
                    true
            );
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "another_world_gate_ctrl", 4, this::predicate));
    }

    private PlayState predicate(AnimationState<AnotherWorldGateEntity> state) {
        switch (getGateState()) {
            case STATE_EMERGING -> state.getController().setAnimation(ANIM_EMERGE);
            case STATE_CLOSED -> state.getController().setAnimation(ANIM_IDLE_CLOSED);
            case STATE_OPENING -> state.getController().setAnimation(ANIM_OPEN_DOOR);
            case STATE_OPEN -> state.getController().setAnimation(ANIM_IDLE_OPEN);
            case STATE_CLOSING -> state.getController().setAnimation(ANIM_CLOSE_DOOR);
            case STATE_GUARDIAN_DEFENSE -> state.getController().setAnimation(ANIM_GUARDIAN_JUDGEMENT);
            default -> state.getController().setAnimation(ANIM_IDLE_CLOSED);
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(48.0D, 48.0D, 48.0D);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double dist) {
        return dist < 256.0D * 256.0D;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setGateState(tag.getInt("GateState"));
        this.entityData.set(DATA_STATE_TICKS, tag.getInt("StateTicks"));
        setFacingYaw(tag.getFloat("FacingYaw"));
        setPortalId(tag.getInt("PortalId"));
        if (tag.hasUUID("Owner")) {
            this.ownerUuid = tag.getUUID("Owner");
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("GateState", getGateState());
        tag.putInt("StateTicks", getStateTicks());
        tag.putFloat("FacingYaw", getFacingYaw());
        tag.putInt("PortalId", getPortalId());
        if (this.ownerUuid != null) {
            tag.putUUID("Owner", this.ownerUuid);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
