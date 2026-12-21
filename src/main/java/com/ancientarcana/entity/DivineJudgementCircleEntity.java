package com.ancientarcana.entity;

import com.ancientarcana.event.DisintegrationEvents;
import com.ancientarcana.network.ModNetwork;
import com.ancientarcana.network.packet.SyncDivineSkyPacket;
import com.ancientarcana.registry.ModDamageTypes;
import com.ancientarcana.registry.ModEffects;
import com.ancientarcana.registry.ModEntities;
import com.ancientarcana.registry.ModSounds;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.util.Utils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.UUID;

/**
 * Chunk-wide (minimum 16x16 blocks, auto-scaled for giant bosses) Divine Judgement GeckoLib entity.
 * Strict 3-animation lifecycle:
 *   0. PHASE_EXPAND (3.0s)  -> 'expand_lock' (unfolds & pulls all foes smoothly to exact center BEFORE chant!)
 *   1. PHASE_RITUAL (60.0s) -> 'ritual' (12 Minecraft alphabet circles ignite sequentially + thunderstorm lightning)
 *   2. PHASE_IMPACT (5.4s)  -> 'impact' (0..2.4s gold beam -> 2.4..3.5s 8 chains break -> 3.55..5.4s top circles fall)
 * Automatically restores clear skies once the spell concludes.
 */
public class DivineJudgementCircleEntity extends Entity implements GeoEntity {
    public static final int PHASE_EXPAND = 0;
    public static final int PHASE_RITUAL = 1;
    public static final int PHASE_IMPACT = 2;

    public static final float BASE_RADIUS = 8.0F;
    public static final int POST_IMPACT_TICKS = 112; // 5.6s so full 5.4s 3-phase impact animation finishes cleanly

    private static final RawAnimation ANIM_EXPAND = RawAnimation.begin().thenPlayAndHold("expand_lock");
    private static final RawAnimation ANIM_RITUAL = RawAnimation.begin().thenPlayAndHold("ritual");
    private static final RawAnimation ANIM_IMPACT = RawAnimation.begin().thenPlay("impact");

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(DivineJudgementCircleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_PHASE_TICKS =
            SynchedEntityData.defineId(DivineJudgementCircleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_SCALE =
            SynchedEntityData.defineId(DivineJudgementCircleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_RADIUS =
            SynchedEntityData.defineId(DivineJudgementCircleEntity.class, EntityDataSerializers.FLOAT);

    private static final DustParticleOptions GOLD_MOTE = new DustParticleOptions(new Vector3f(1.0F, 0.84F, 0.30F), 1.8F);
    private static final DustParticleOptions WHITE_GOLD_MOTE = new DustParticleOptions(new Vector3f(1.0F, 0.98F, 0.88F), 2.0F);
    private static final DustParticleOptions AMBER_MOTE = new DustParticleOptions(new Vector3f(0.92F, 0.56F, 0.14F), 1.6F);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private UUID casterUUID;
    private boolean stormCleared = false;

    public DivineJudgementCircleEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public DivineJudgementCircleEntity(Level level, LivingEntity caster, Vec3 centerPos, float scale, double radius) {
        this(ModEntities.DIVINE_JUDGEMENT_CIRCLE.get(), level);
        this.casterUUID = caster.getUUID();
        this.setPos(centerPos.x, centerPos.y, centerPos.z);
        this.entityData.set(DATA_PHASE, PHASE_EXPAND);
        this.entityData.set(DATA_PHASE_TICKS, 0);
        this.entityData.set(DATA_SCALE, Math.max(1.0F, scale));
        this.entityData.set(DATA_RADIUS, (float) Math.max(BASE_RADIUS, radius));
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_PHASE, PHASE_EXPAND);
        this.entityData.define(DATA_PHASE_TICKS, 0);
        this.entityData.define(DATA_SCALE, 1.0F);
        this.entityData.define(DATA_RADIUS, BASE_RADIUS);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "divine_judgement_controller", 0, this::animationPredicate));
    }

    private PlayState animationPredicate(AnimationState<DivineJudgementCircleEntity> state) {
        int phase = getPhase();
        if (phase == PHASE_IMPACT) {
            state.getController().setAnimation(ANIM_IMPACT);
        } else if (phase == PHASE_RITUAL) {
            state.getController().setAnimation(ANIM_RITUAL);
        } else {
            state.getController().setAnimation(ANIM_EXPAND);
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    public int getPhase() {
        return this.entityData.get(DATA_PHASE);
    }

    public void setPhase(int phase) {
        this.entityData.set(DATA_PHASE, phase);
        this.entityData.set(DATA_PHASE_TICKS, 0);
    }

    public int getPhaseTicks() {
        return this.entityData.get(DATA_PHASE_TICKS);
    }

    public float getCircleScale() {
        return this.entityData.get(DATA_SCALE);
    }

    public float getCircleRadius() {
        return this.entityData.get(DATA_RADIUS);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }

        ServerLevel serverLevel = (ServerLevel) this.level();
        int phase = getPhase();
        int ticks = getPhaseTicks() + 1;
        this.entityData.set(DATA_PHASE_TICKS, ticks);

        if (phase == PHASE_IMPACT) {
            // Secondary golden chain-shatter audio cue right as chains snap (2.45s = 49 ticks)
            if (ticks == 49) {
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 3.0F, 0.72F);
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.8F, 0.65F);
            }
            if (ticks >= POST_IMPACT_TICKS) {
                clearDivineStormWeather(serverLevel);
                this.discard();
            }
            return;
        }

        LivingEntity caster = getCaster(serverLevel);
        if (caster == null || !caster.isAlive() || caster.isRemoved()) {
            clearDivineStormWeather(serverLevel);
            this.discard();
            return;
        }

        float radius = getCircleRadius();

        // Spawn dramatic nearby visual-only thunderstorm lightning bolts around the Sanctuary perimeter!
        if (ticks % 24 == 10 && this.random.nextFloat() < 0.72F) {
            spawnNearbyStormLightning(serverLevel, radius);
        }

        // PHASE_EXPAND (3.0s BEFORE chant starts): smoothly pull all enemies & bosses to the EXACT center of the circle!
        if (phase == PHASE_EXPAND) {
            pullEntitiesToCenter(serverLevel, radius + 3.0D, 0.22D);
            if (ticks > 140) {
                clearDivineStormWeather(serverLevel);
                this.discard();
            }
            return;
        }

        // PHASE_RITUAL (1-minute chant): keep every trapped foe pinned dead-center & silenced inside the Sanctuary!
        if (phase == PHASE_RITUAL) {
            pullEntitiesToCenter(serverLevel, radius + 1.0D, 0.38D);

            if (ticks % 200 == 0) {
                serverLevel.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.4F, 1.05F + (ticks / 2400.0F));
            }
            if (ticks % 4 == 0) {
                double ang = this.random.nextDouble() * Math.PI * 2.0D;
                double dist = this.random.nextDouble() * radius;
                double px = getX() + Math.cos(ang) * dist;
                double py = getY() + 1.0D + this.random.nextDouble() * (18.0D * getCircleScale());
                double pz = getZ() + Math.sin(ang) * dist;
                serverLevel.sendParticles(GOLD_MOTE, px, py, pz, 2, 0.4D, 0.6D, 0.4D, 0.02D);
            }

            if (ticks > 1300) {
                clearDivineStormWeather(serverLevel);
                this.discard();
            }
        }
    }

    /** Pulls all non-caster enemies & bosses inside the Sanctuary smoothly toward the exact circle center. */
    private void pullEntitiesToCenter(ServerLevel serverLevel, double searchRadius, double lerpFactor) {
        double radiusSq = searchRadius * searchRadius;
        double height = Math.max(32.0D, 26.0D * getCircleScale());
        AABB box = new AABB(
                getX() - searchRadius - 2.0D, getY() - 6.0D, getZ() - searchRadius - 2.0D,
                getX() + searchRadius + 2.0D, getY() + height, getZ() + searchRadius + 2.0D
        );
        List<LivingEntity> inside = serverLevel.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != null && e.isAlive() && !(e instanceof CursedWizardEntity) && !e.getUUID().equals(this.casterUUID));

        for (LivingEntity foe : inside) {
            double dx = foe.getX() - getX();
            double dz = foe.getZ() - getZ();
            if (dx * dx + dz * dz > radiusSq) {
                continue;
            }
            foe.addEffect(new MobEffectInstance(ModEffects.SACRED_DAZE.get(), 25, 0, false, false, true));
            foe.setDeltaMovement(Vec3.ZERO);
            foe.hurtMarked = true;
            foe.fallDistance = 0.0F;
            if (foe instanceof Mob mob) {
                mob.getNavigation().stop();
            }
            if (foe instanceof ServerPlayer sp) {
                MagicData md = MagicData.getPlayerMagicData(sp);
                if (md != null && md.isCasting()) {
                    Utils.serverSideCancelCast(sp, true);
                }
            }

            // Target exact center XZ; keep ground mobs grounded at circle Y, bring flying bosses neatly into center beam height
            double targetY = foe.isNoGravity() || foe instanceof EnderDragon
                    ? getY() + Math.min(8.5D * getCircleScale(), Math.max(2.5D, foe.getY() - getY()))
                    : getY();
            Vec3 centerAnchor = new Vec3(getX(), targetY, getZ());
            if (foe.position().distanceToSqr(centerAnchor) > 0.02D) {
                Vec3 nextPos = foe.position().lerp(centerAnchor, lerpFactor);
                if (foe instanceof ServerPlayer sp) {
                    sp.teleportTo(serverLevel, nextPos.x, nextPos.y, nextPos.z, sp.getYRot(), sp.getXRot());
                } else {
                    foe.setPos(nextPos.x, nextPos.y, nextPos.z);
                }
            }
        }
    }

    /** Spawns dramatic visual-only thunderstorm lightning bolts hitting nearby outside the Sanctuary perimeter. */
    private void spawnNearbyStormLightning(ServerLevel serverLevel, float radius) {
        double ang = this.random.nextDouble() * Math.PI * 2.0D;
        double dist = radius + 4.0D + this.random.nextDouble() * 18.0D;
        double lx = getX() + Math.cos(ang) * dist;
        double lz = getZ() + Math.sin(ang) * dist;
        int ly = serverLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(lx), (int) Math.floor(lz));
        if (ly <= serverLevel.getMinBuildHeight()) {
            ly = (int) Math.floor(getY());
        }
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(serverLevel);
        if (bolt != null) {
            bolt.moveTo(lx, ly, lz);
            bolt.setVisualOnly(true); // Pure spectacle — zero fire griefing and never burns dropped loot!
            serverLevel.addFreshEntity(bolt);
        }
    }

    /** Clears thunderstorm weather to clear sky and turns off client storm-night sky & rain suppression. */
    public void clearDivineStormWeather(ServerLevel serverLevel) {
        if (this.stormCleared) {
            return;
        }
        this.stormCleared = true;
        serverLevel.setWeatherParameters(12000, 0, false, false);
        ModNetwork.sendToDimension(serverLevel, SyncDivineSkyPacket.stop());
    }

    /**
     * Unleashes Divine Judgement:
     * Kills ALL non-caster enemies & bosses inside the scaled Sanctuary, dropping ALL possible loot with 0 XP.
     */
    public void triggerExecution(ServerLevel serverLevel, LivingEntity caster) {
        if (getPhase() == PHASE_IMPACT) {
            return;
        }
        setPhase(PHASE_IMPACT);

        serverLevel.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 4.5F, 0.50F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 4.2F, 0.78F);
        serverLevel.playSound(null, this.blockPosition(), ModSounds.DISINTEGRATION_IMPACT.get(), SoundSource.PLAYERS, 3.2F, 0.85F);

        float radius = getCircleRadius();
        double radiusSq = (radius + 2.0D) * (radius + 2.0D);
        double height = Math.max(36.0D, 28.0D * getCircleScale());
        AABB area = new AABB(
                getX() - radius - 3.0D, getY() - 8.0D, getZ() - radius - 3.0D,
                getX() + radius + 3.0D, getY() + height, getZ() + radius + 3.0D
        );

        DamageSource divineSource = new DamageSource(
                serverLevel.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ModDamageTypes.DISINTEGRATION),
                this,
                caster
        );

        List<LivingEntity> targets = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
                e -> e != null && e.isAlive() && !(e instanceof CursedWizardEntity) && (caster == null || !e.getUUID().equals(caster.getUUID())));

        for (LivingEntity target : targets) {
            double dx = target.getX() - getX();
            double dz = target.getZ() - getZ();
            if (dx * dx + dz * dz > radiusSq) {
                continue;
            }
            target.removeEffect(ModEffects.SACRED_DAZE.get());
            DisintegrationEvents.markDivineJudgement(target.getUUID(), serverLevel.getGameTime());
            target.skipDropExperience();

            if (caster instanceof ServerPlayer sp) {
                target.setLastHurtByPlayer(sp);
            }
            if (caster != null) {
                target.setLastHurtByMob(caster);
            }
            target.invulnerableTime = 0;

            if (target instanceof EnderDragon dragon) {
                dragon.hurt(dragon.head, divineSource, 1_000_000.0F);
                if (dragon.isAlive()) {
                    dragon.setHealth(0.0F);
                    dragon.die(divineSource);
                }
            } else {
                target.hurt(divineSource, 1_000_000.0F);
                if (target.isAlive()) {
                    target.invulnerableTime = 0;
                    target.setHealth(0.0F);
                    target.die(divineSource);
                }
            }

            serverLevel.sendParticles(WHITE_GOLD_MOTE, target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                    36, 1.4D, 2.2D, 1.4D, 0.08D);
        }

        double spread = radius * 0.55D;
        serverLevel.sendParticles(WHITE_GOLD_MOTE, getX(), getY() + 4.0D, getZ(), 90, spread, 5.0D, spread, 0.10D);
        serverLevel.sendParticles(GOLD_MOTE, getX(), getY() + 6.0D, getZ(), 110, spread, 7.0D, spread, 0.12D);
        serverLevel.sendParticles(AMBER_MOTE, getX(), getY() + 2.0D, getZ(), 85, spread, 3.0D, spread, 0.08D);
        serverLevel.sendParticles(ParticleTypes.FLASH, getX(), getY() + 3.0D, getZ(), 6, 2.0D, 2.0D, 2.0D, 0.0D);
    }

    public void abortRitual(ServerLevel serverLevel) {
        clearDivineStormWeather(serverLevel);
        this.discard();
    }

    private LivingEntity getCaster(ServerLevel level) {
        if (this.casterUUID == null) {
            return null;
        }
        Entity e = level.getEntity(this.casterUUID);
        return e instanceof LivingEntity living ? living : null;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Caster")) {
            this.casterUUID = tag.getUUID("Caster");
        }
        this.entityData.set(DATA_PHASE, tag.getInt("Phase"));
        this.entityData.set(DATA_PHASE_TICKS, tag.getInt("PhaseTicks"));
        this.entityData.set(DATA_SCALE, Math.max(1.0F, tag.getFloat("CircleScale")));
        this.entityData.set(DATA_RADIUS, Math.max(BASE_RADIUS, tag.getFloat("CircleRadius")));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.casterUUID != null) {
            tag.putUUID("Caster", this.casterUUID);
        }
        tag.putInt("Phase", getPhase());
        tag.putInt("PhaseTicks", getPhaseTicks());
        tag.putFloat("CircleScale", getCircleScale());
        tag.putFloat("CircleRadius", getCircleRadius());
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
