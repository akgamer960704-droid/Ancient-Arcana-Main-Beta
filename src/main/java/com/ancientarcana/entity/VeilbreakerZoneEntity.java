package com.ancientarcana.entity;

import com.ancientarcana.api.IVeilConcealedBlock;
import com.ancientarcana.api.IVeilConcealedEntity;
import com.ancientarcana.api.VeilbreakerRevealEvent;
import com.ancientarcana.network.ModNetwork;
import com.ancientarcana.network.packet.PlayChantAudioPacket;
import com.ancientarcana.network.packet.SyncVeilbreakerStatePacket;
import com.ancientarcana.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 50x50 (25-block radius) full-build-height Veilbreaker field + Godly Celestial Eye in the sky (30 seconds).
 * Eye animation lifecycle:
 *   0. PHASE_OPEN   (0.0s .. 2.2s, ticks 0..44)    -> Closed gilded eye materializes high in the sky & opens wide.
 *   1. PHASE_SEARCH (2.2s .. 27.6s, ticks 45..551) -> Moves, blinks, scans the 50x50 expanse, and focuses gaze on revealed targets.
 *   2. PHASE_CLOSE  (27.6s .. 30.0s, ticks 552..599)-> Solemnly closes, fades BG music out cleanly, and vanishes.
 */
public class VeilbreakerZoneEntity extends Entity implements GeoEntity {
    public static final float RADIUS = 25.0F;             // 50x50 diameter
    public static final int DURATION_TICKS = 600;         // 30 real-time seconds
    public static final int OPEN_END_TICK = 44;           // 2.2s opening animation
    public static final int CLOSE_START_TICK = 552;       // Final 2.4s (48 ticks) closing & vanish animation

    public static final int PHASE_OPEN   = 0;
    public static final int PHASE_SEARCH = 1;
    public static final int PHASE_CLOSE  = 2;

    public static final String NBT_CONCEALED = "AncientArcanaVeilConcealed";
    public static final String NBT_REVEALED  = "AncientArcanaVeilRevealed";

    private static final RawAnimation ANIM_OPEN   = RawAnimation.begin().thenPlayAndHold("open");
    private static final RawAnimation ANIM_SEARCH = RawAnimation.begin().thenLoop("search_idle");
    private static final RawAnimation ANIM_CLOSE  = RawAnimation.begin().thenPlayAndHold("close_vanish");

    private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
            SynchedEntityData.defineId(VeilbreakerZoneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DURATION_TICKS =
            SynchedEntityData.defineId(VeilbreakerZoneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_RADIUS =
            SynchedEntityData.defineId(VeilbreakerZoneEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(VeilbreakerZoneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_GAZE_X =
            SynchedEntityData.defineId(VeilbreakerZoneEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_GAZE_Z =
            SynchedEntityData.defineId(VeilbreakerZoneEntity.class, EntityDataSerializers.FLOAT);

    private static final DustParticleOptions DARK_VEIL_DUST = new DustParticleOptions(new Vector3f(0.08F, 0.04F, 0.14F), 1.65F);
    private static final DustParticleOptions SHADOW_MIST_DUST = new DustParticleOptions(new Vector3f(0.18F, 0.08F, 0.26F), 1.35F);
    private static final DustParticleOptions BORDER_CYAN_DUST = new DustParticleOptions(new Vector3f(0.45F, 0.92F, 0.98F), 0.95F);
    private static final DustParticleOptions BORDER_GOLD_DUST = new DustParticleOptions(new Vector3f(0.96F, 0.80F, 0.34F), 0.90F);
    private static final DustParticleOptions SKY_GOLD_MOTE = new DustParticleOptions(new Vector3f(1.0F, 0.88F, 0.42F), 1.55F);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    @Nullable
    private UUID casterUUID;
    private boolean musicFaded = false;
    private int gazeHoldTicks = 0;
    private float targetGazeX = 0.0F;
    private float targetGazeZ = 0.0F;
    private final Set<Integer> activeGlowingEntities = new HashSet<>();
    private final Set<BlockPos> revealedBlocks = new HashSet<>();
    private final Set<UUID> revealedEntityUuids = new HashSet<>();

    public VeilbreakerZoneEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public VeilbreakerZoneEntity(Level level, @Nullable LivingEntity caster, Vec3 centerPos) {
        this(ModEntities.VEILBREAKER_ZONE.get(), level);
        this.casterUUID = caster != null ? caster.getUUID() : null;
        this.setPos(centerPos.x, centerPos.y, centerPos.z);
        this.entityData.set(DATA_AGE_TICKS, 0);
        this.entityData.set(DATA_DURATION_TICKS, DURATION_TICKS);
        this.entityData.set(DATA_RADIUS, RADIUS);
        this.entityData.set(DATA_PHASE, PHASE_OPEN);
        this.entityData.set(DATA_GAZE_X, 0.0F);
        this.entityData.set(DATA_GAZE_Z, 0.0F);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_AGE_TICKS, 0);
        this.entityData.define(DATA_DURATION_TICKS, DURATION_TICKS);
        this.entityData.define(DATA_RADIUS, RADIUS);
        this.entityData.define(DATA_PHASE, PHASE_OPEN);
        this.entityData.define(DATA_GAZE_X, 0.0F);
        this.entityData.define(DATA_GAZE_Z, 0.0F);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "veilbreaker_eye_controller", 4, this::animationPredicate));
    }

    private PlayState animationPredicate(AnimationState<VeilbreakerZoneEntity> state) {
        int phase = getPhase();
        if (phase == PHASE_CLOSE) {
            state.getController().setAnimation(ANIM_CLOSE);
        } else if (phase == PHASE_SEARCH) {
            state.getController().setAnimation(ANIM_SEARCH);
        } else {
            state.getController().setAnimation(ANIM_OPEN);
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    public int getAgeTicks() {
        return this.entityData.get(DATA_AGE_TICKS);
    }

    public int getDurationTicks() {
        return this.entityData.get(DATA_DURATION_TICKS);
    }

    public float getZoneRadius() {
        return this.entityData.get(DATA_RADIUS);
    }

    public int getPhase() {
        return this.entityData.get(DATA_PHASE);
    }

    public float getGazeX() {
        return this.entityData.get(DATA_GAZE_X);
    }

    public float getGazeZ() {
        return this.entityData.get(DATA_GAZE_Z);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }

        ServerLevel serverLevel = (ServerLevel) this.level();
        int age = getAgeTicks();
        int duration = getDurationTicks();

        if (age >= duration) {
            fadeCasterMusicIfLastZone(serverLevel);
            ModNetwork.sendToDimension(serverLevel, SyncVeilbreakerStatePacket.remove(this.getId()));
            this.discard();
            return;
        }

        // Transition Godly Eye animation phases cleanly across the 30-second spell
        int curPhase = getPhase();
        if (age >= CLOSE_START_TICK && curPhase != PHASE_CLOSE) {
            this.entityData.set(DATA_PHASE, PHASE_CLOSE);
            // Solemn closing chime + smoothly fade out the BG music as the eye closes & vanishes
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.35F, 0.85F);
            serverLevel.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.15F, 0.72F);
            fadeCasterMusicIfLastZone(serverLevel);
        } else if (age >= OPEN_END_TICK && age < CLOSE_START_TICK && curPhase == PHASE_OPEN) {
            this.entityData.set(DATA_PHASE, PHASE_SEARCH);
        }

        // Smoothly interpolate or decay live gaze focus toward discovered hidden targets
        if (this.gazeHoldTicks > 0) {
            this.gazeHoldTicks--;
        } else {
            this.targetGazeX = 0.0F;
            this.targetGazeZ = 0.0F;
        }
        float curGx = getGazeX();
        float curGz = getGazeZ();
        float nextGx = Mth.lerp(0.18F, curGx, this.targetGazeX);
        float nextGz = Mth.lerp(0.18F, curGz, this.targetGazeZ);
        if (Math.abs(nextGx - curGx) > 0.005F || Math.abs(nextGz - curGz) > 0.005F) {
            this.entityData.set(DATA_GAZE_X, nextGx);
            this.entityData.set(DATA_GAZE_Z, nextGz);
        }

        Player caster = getCasterPlayer(serverLevel);
        boolean stateChanged = (age == 0);

        // Scan entities every 2 ticks (and immediately on tick 0) across full build height
        if (age == 0 || age % 2 == 0) {
            if (scanAndRevealEntities(serverLevel, caster)) {
                stateChanged = true;
            }
        }

        // Fast palette-filtered full-build-height block scan on tick 0 and every 10 ticks
        if (age == 0 || age % 10 == 0) {
            if (scanAndRevealBlocks(serverLevel, caster)) {
                stateChanged = true;
            }
        }

        // Subtle outer border perimeter shimmer particles + drifting golden sky motes beneath the Godly Eye
        if (age % 3 == 0) {
            float r = getZoneRadius();
            for (int k = 0; k < 4; k++) {
                double ang = (age * 0.09D) + k * (Math.PI * 0.5D);
                double px = getX() + Math.cos(ang) * r;
                double pz = getZ() + Math.sin(ang) * r;
                double py = getY() + 0.18D + (k % 2) * 0.18D;
                serverLevel.sendParticles(k % 2 == 0 ? BORDER_GOLD_DUST : BORDER_CYAN_DUST,
                        px, py, pz, 1, 0.05D, 0.08D, 0.05D, 0.005D);
            }
        }
        if (age >= 18 && age < CLOSE_START_TICK + 12 && age % 5 == 0) {
            double ang = this.random.nextDouble() * Math.PI * 2.0D;
            double dist = 2.0D + this.random.nextDouble() * 7.5D;
            double sx = getX() + Math.cos(ang) * dist;
            double sy = getY() + 18.2D + (this.random.nextDouble() - 0.5D) * 2.2D;
            double sz = getZ() + Math.sin(ang) * dist;
            serverLevel.sendParticles(SKY_GOLD_MOTE, sx, sy, sz, 1, 0.25D, 0.35D, 0.25D, 0.01D);
            if (age % 15 == 0) {
                serverLevel.sendParticles(ParticleTypes.END_ROD, sx, sy - 0.8D, sz, 1, 0.4D, 0.4D, 0.4D, 0.015D);
            }
        }

        // Sync live glowing entities + glowing revealed blocks to clients whenever changed or every 15 ticks
        if (stateChanged || age % 15 == 0) {
            int remaining = Math.max(1, duration - age);
            ModNetwork.sendToDimension(serverLevel, SyncVeilbreakerStatePacket.update(
                    this.getId(),
                    getX(), getY(), getZ(),
                    getZoneRadius(),
                    age, duration, remaining,
                    this.activeGlowingEntities,
                    this.revealedBlocks
            ));
        }

        this.entityData.set(DATA_AGE_TICKS, age + 1);
    }

    private void focusEyeGazeToward(double worldX, double worldZ) {
        double dx = worldX - getX();
        double dz = worldZ - getZ();
        double len = Math.hypot(dx, dz);
        if (len > 0.5D) {
            this.targetGazeX = (float) Mth.clamp(dx / len, -1.0D, 1.0D);
            this.targetGazeZ = (float) Mth.clamp(dz / len, -1.0D, 1.0D);
            this.gazeHoldTicks = 50; // Hold focused gaze for ~2.5s when something hidden is discovered
        }
    }

    private void fadeCasterMusicIfLastZone(ServerLevel serverLevel) {
        if (this.musicFaded || this.casterUUID == null) {
            return;
        }
        this.musicFaded = true;
        Player caster = getCasterPlayer(serverLevel);
        if (caster == null) {
            return;
        }
        // If the caster spawned a newer overlapping Veilbreaker zone (e.g. in Creative), keep the BG music running!
        AABB wide = this.getBoundingBox().inflate(128.0D);
        List<VeilbreakerZoneEntity> others = serverLevel.getEntitiesOfClass(
                VeilbreakerZoneEntity.class, wide,
                z -> z != this && z.isAlive() && this.casterUUID.equals(z.casterUUID) && z.getPhase() != PHASE_CLOSE
        );
        if (others.isEmpty()) {
            ModNetwork.sendToTrackingAndSelf(caster, PlayChantAudioPacket.fadeAmbientOnly(caster.getId()));
        }
    }

    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        if (!this.level().isClientSide && this.level() instanceof ServerLevel sl) {
            fadeCasterMusicIfLastZone(sl);
        }
    }

    private boolean scanAndRevealEntities(ServerLevel serverLevel, @Nullable Player caster) {
        float r = getZoneRadius();
        double rSq = r * r;
        AABB fullHeightBox = new AABB(
                getX() - r - 1.0D, serverLevel.getMinBuildHeight(), getZ() - r - 1.0D,
                getX() + r + 1.0D, serverLevel.getMaxBuildHeight(), getZ() + r + 1.0D
        );

        List<Entity> candidates = serverLevel.getEntities(this, fullHeightBox,
                e -> e != null && e.isAlive() && (this.casterUUID == null || !e.getUUID().equals(this.casterUUID)));

        Set<Integer> nextGlowing = new HashSet<>();

        for (Entity e : candidates) {
            double dx = e.getX() - getX();
            double dz = e.getZ() - getZ();
            if (dx * dx + dz * dz > rSq) {
                continue;
            }

            boolean justRevealed = false;
            boolean alreadyRevealed = this.revealedEntityUuids.contains(e.getUUID())
                    || e.getPersistentData().getBoolean(NBT_REVEALED);

            if (e instanceof IVeilConcealedEntity concealed) {
                if (concealed.isVeilConcealed()) {
                    concealed.onVeilBroken(serverLevel, caster);
                    e.getPersistentData().putBoolean(NBT_REVEALED, true);
                    justRevealed = true;
                } else if (concealed.isVeilRevealed()) {
                    alreadyRevealed = true;
                }
            }

            if (e.getPersistentData().getBoolean(NBT_CONCEALED)) {
                e.getPersistentData().putBoolean(NBT_CONCEALED, false);
                e.getPersistentData().putBoolean(NBT_REVEALED, true);
                justRevealed = true;
            }

            if (e instanceof LivingEntity living && (living.hasEffect(MobEffects.INVISIBILITY) || living.isInvisible())) {
                living.removeEffect(MobEffects.INVISIBILITY);
                living.setInvisible(false);
                e.getPersistentData().putBoolean(NBT_REVEALED, true);
                justRevealed = true;
            }

            if (!justRevealed && !alreadyRevealed) {
                VeilbreakerRevealEvent.EntityReveal ev = new VeilbreakerRevealEvent.EntityReveal(serverLevel, caster, e);
                MinecraftForge.EVENT_BUS.post(ev);
                if (ev.isRevealed()) {
                    e.getPersistentData().putBoolean(NBT_REVEALED, true);
                    justRevealed = true;
                }
            }

            if (justRevealed) {
                this.revealedEntityUuids.add(e.getUUID());
                focusEyeGazeToward(e.getX(), e.getZ());
                spawnDarkRevealParticlesOnEntity(serverLevel, e);
                serverLevel.playSound(null, e.blockPosition(), SoundEvents.SCULK_BLOCK_CHARGE, SoundSource.PLAYERS, 0.85F, 1.35F);
                nextGlowing.add(e.getId());
            } else if (alreadyRevealed) {
                this.revealedEntityUuids.add(e.getUUID());
                nextGlowing.add(e.getId());
            }
        }

        if (!nextGlowing.equals(this.activeGlowingEntities)) {
            this.activeGlowingEntities.clear();
            this.activeGlowingEntities.addAll(nextGlowing);
            return true;
        }
        return false;
    }

    private boolean scanAndRevealBlocks(ServerLevel serverLevel, @Nullable Player caster) {
        float r = getZoneRadius();
        double rSq = r * r;
        int minBx = (int) Math.floor(getX() - r);
        int maxBx = (int) Math.ceil(getX() + r);
        int minBz = (int) Math.floor(getZ() - r);
        int maxBz = (int) Math.ceil(getZ() + r);
        int minCx = minBx >> 4;
        int maxCx = maxBx >> 4;
        int minCz = minBz >> 4;
        int maxCz = maxBz >> 4;

        boolean changed = false;

        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }

                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be == null || be.isRemoved()) {
                        continue;
                    }
                    BlockPos pos = be.getBlockPos();
                    double dx = (pos.getX() + 0.5D) - getX();
                    double dz = (pos.getZ() + 0.5D) - getZ();
                    if (dx * dx + dz * dz > rSq) {
                        continue;
                    }
                    BlockState state = be.getBlockState();
                    boolean justRevealed = false;
                    if (be instanceof IVeilConcealedBlock cb && cb.isVeilConcealed(serverLevel, pos, state)) {
                        cb.onVeilBroken(serverLevel, pos, state, caster);
                        justRevealed = true;
                    } else if (!this.revealedBlocks.contains(pos)) {
                        VeilbreakerRevealEvent.BlockReveal ev = new VeilbreakerRevealEvent.BlockReveal(serverLevel, caster, pos, state);
                        MinecraftForge.EVENT_BUS.post(ev);
                        if (ev.isRevealed()) {
                            justRevealed = true;
                        }
                    }
                    if (justRevealed) {
                        if (this.revealedBlocks.add(pos.immutable())) {
                            changed = true;
                        }
                        focusEyeGazeToward(pos.getX() + 0.5D, pos.getZ() + 0.5D);
                        spawnDarkRevealParticlesOnBlock(serverLevel, pos);
                    }
                }

                LevelChunkSection[] sections = chunk.getSections();
                for (int secIdx = 0; secIdx < sections.length; secIdx++) {
                    LevelChunkSection section = sections[secIdx];
                    if (section == null || section.hasOnlyAir()) {
                        continue;
                    }
                    if (!section.maybeHas(st -> st.getBlock() instanceof IVeilConcealedBlock)) {
                        continue;
                    }
                    int baseY = chunk.getSectionYFromSectionIndex(secIdx) << 4;
                    int baseX = cx << 4;
                    int baseZ = cz << 4;
                    for (int lx = 0; lx < 16; lx++) {
                        int wx = baseX + lx;
                        if (wx < minBx || wx > maxBx) {
                            continue;
                        }
                        double dx = (wx + 0.5D) - getX();
                        for (int lz = 0; lz < 16; lz++) {
                            int wz = baseZ + lz;
                            if (wz < minBz || wz > maxBz) {
                                continue;
                            }
                            double dz = (wz + 0.5D) - getZ();
                            if (dx * dx + dz * dz > rSq) {
                                continue;
                            }
                            for (int ly = 0; ly < 16; ly++) {
                                BlockState st = section.getBlockState(lx, ly, lz);
                                if (st.getBlock() instanceof IVeilConcealedBlock cb) {
                                    BlockPos pos = new BlockPos(wx, baseY + ly, wz);
                                    if (cb.isVeilConcealed(serverLevel, pos, st)) {
                                        cb.onVeilBroken(serverLevel, pos, st, caster);
                                        if (this.revealedBlocks.add(pos.immutable())) {
                                            changed = true;
                                        }
                                        focusEyeGazeToward(wx + 0.5D, wz + 0.5D);
                                        spawnDarkRevealParticlesOnBlock(serverLevel, pos);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return changed;
    }

    private static void spawnDarkRevealParticlesOnEntity(ServerLevel level, Entity entity) {
        double cx = entity.getX();
        double cy = entity.getY() + entity.getBbHeight() * 0.5D;
        double cz = entity.getZ();
        double sx = Math.max(0.35D, entity.getBbWidth() * 0.55D);
        double sy = Math.max(0.45D, entity.getBbHeight() * 0.45D);
        level.sendParticles(ParticleTypes.SQUID_INK, cx, cy, cz, 22, sx, sy, sx, 0.04D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, cx, cy, cz, 16, sx, sy, sx, 0.03D);
        level.sendParticles(DARK_VEIL_DUST, cx, cy, cz, 26, sx * 1.15D, sy * 1.15D, sx * 1.15D, 0.02D);
        level.sendParticles(SHADOW_MIST_DUST, cx, cy, cz, 14, sx, sy, sx, 0.02D);
    }

    private static void spawnDarkRevealParticlesOnBlock(ServerLevel level, BlockPos pos) {
        double cx = pos.getX() + 0.5D;
        double cy = pos.getY() + 0.5D;
        double cz = pos.getZ() + 0.5D;
        level.sendParticles(ParticleTypes.SQUID_INK, cx, cy, cz, 16, 0.48D, 0.48D, 0.48D, 0.03D);
        level.sendParticles(ParticleTypes.SMOKE, cx, cy, cz, 14, 0.48D, 0.48D, 0.48D, 0.025D);
        level.sendParticles(DARK_VEIL_DUST, cx, cy, cz, 20, 0.52D, 0.52D, 0.52D, 0.02D);
        level.playSound(null, pos, SoundEvents.SCULK_BLOCK_CHARGE, SoundSource.BLOCKS, 0.7F, 1.4F);
    }

    @Nullable
    private Player getCasterPlayer(ServerLevel level) {
        if (this.casterUUID == null) {
            return null;
        }
        return level.getServer().getPlayerList().getPlayer(this.casterUUID);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Caster")) {
            this.casterUUID = tag.getUUID("Caster");
        }
        this.entityData.set(DATA_AGE_TICKS, tag.getInt("AgeTicks"));
        this.entityData.set(DATA_DURATION_TICKS, Math.max(20, tag.getInt("DurationTicks")));
        this.entityData.set(DATA_RADIUS, Math.max(1.0F, tag.getFloat("ZoneRadius")));
        this.entityData.set(DATA_PHASE, tag.getInt("Phase"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.casterUUID != null) {
            tag.putUUID("Caster", this.casterUUID);
        }
        tag.putInt("AgeTicks", getAgeTicks());
        tag.putInt("DurationTicks", getDurationTicks());
        tag.putFloat("ZoneRadius", getZoneRadius());
        tag.putInt("Phase", getPhase());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256.0D * 256.0D;
    }
}
