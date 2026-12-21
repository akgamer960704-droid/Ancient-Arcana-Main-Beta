package com.ancientarcana.entity;

import com.ancientarcana.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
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

import java.util.UUID;

public class ContractCircleEntity extends Entity implements GeoEntity {
    public static final int PHASE_SUMMON = 0;        // 3.0s (60 ticks)
    public static final int PHASE_CHANNEL = 1;       // 6.0s loop
    public static final int PHASE_TRIAL_PULSE = 2;   // 2.0s straining pulse loop
    public static final int PHASE_COMPLETE = 3;      // 2.8s (56 ticks) unlock & vanish

    private static final RawAnimation ANIM_SUMMON = RawAnimation.begin().thenPlayAndHold("summon_cast");
    private static final RawAnimation ANIM_CHANNEL = RawAnimation.begin().thenLoop("contract_channel");
    private static final RawAnimation ANIM_TRIAL_PULSE = RawAnimation.begin().thenLoop("trial_active_pulse");
    private static final RawAnimation ANIM_COMPLETE = RawAnimation.begin().thenPlayAndHold("contract_complete");

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(ContractCircleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_PHASE_TICKS =
            SynchedEntityData.defineId(ContractCircleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_CIRCLE_SCALE =
            SynchedEntityData.defineId(ContractCircleEntity.class, EntityDataSerializers.FLOAT);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private UUID targetMobUuid;

    public ContractCircleEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public ContractCircleEntity(Level level, double x, double y, double z, float scale, @Nullable UUID targetMobUuid) {
        this(ModEntities.CONTRACT_CIRCLE.get(), level);
        this.setPos(x, y, z);
        this.setCircleScale(scale);
        this.targetMobUuid = targetMobUuid;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_PHASE, PHASE_SUMMON);
        this.entityData.define(DATA_PHASE_TICKS, 0);
        this.entityData.define(DATA_CIRCLE_SCALE, 1.0F);
    }

    public int getPhase() {
        return this.entityData.get(DATA_PHASE);
    }

    public void setPhase(int phase) {
        this.entityData.set(DATA_PHASE, phase);
        this.entityData.set(DATA_PHASE_TICKS, 0);
    }

    public float getCircleScale() {
        return this.entityData.get(DATA_CIRCLE_SCALE);
    }

    public void setCircleScale(float scale) {
        this.entityData.set(DATA_CIRCLE_SCALE, Math.max(0.75F, scale));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) return;

        ServerLevel serverLevel = (ServerLevel) this.level();
        int ticks = this.entityData.get(DATA_PHASE_TICKS) + 1;
        this.entityData.set(DATA_PHASE_TICKS, ticks);
        int phase = getPhase();

        if (phase == PHASE_SUMMON && ticks >= 60) {
            setPhase(PHASE_CHANNEL);
        } else if (phase == PHASE_COMPLETE && ticks >= 56) {
            this.discard();
            return;
        }

        // Keep target mob centered strictly inside the inner golden circle during ritual channeling
        if (this.targetMobUuid != null && (phase == PHASE_SUMMON || phase == PHASE_CHANNEL)) {
            Entity tObj = serverLevel.getEntity(this.targetMobUuid);
            if (!(tObj instanceof LivingEntity living) || !living.isAlive()) {
                setPhase(PHASE_COMPLETE);
                return;
            }
            Vec3 toCenter = this.position().subtract(living.position());
            double horiz = Math.hypot(toCenter.x, toCenter.z);
            if (horiz > 0.20D) {
                double pull = Math.min(0.30D, horiz * 0.16D);
                living.setDeltaMovement(
                        (toCenter.x / horiz) * pull,
                        living.getDeltaMovement().y * 0.6D,
                        (toCenter.z / horiz) * pull
                );
                living.hurtMarked = true;
            }
            living.setGlowingTag(true);
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "contract_circle_ctrl", 2, this::predicate));
    }

    private PlayState predicate(AnimationState<ContractCircleEntity> state) {
        switch (getPhase()) {
            case PHASE_SUMMON -> state.getController().setAnimation(ANIM_SUMMON);
            case PHASE_CHANNEL -> state.getController().setAnimation(ANIM_CHANNEL);
            case PHASE_TRIAL_PULSE -> state.getController().setAnimation(ANIM_TRIAL_PULSE);
            case PHASE_COMPLETE -> state.getController().setAnimation(ANIM_COMPLETE);
            default -> state.getController().setAnimation(ANIM_CHANNEL);
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        double r = 5.0D * getCircleScale();
        return super.getBoundingBoxForCulling().inflate(r, 4.5D * getCircleScale(), r);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.entityData.set(DATA_PHASE, tag.getInt("Phase"));
        this.entityData.set(DATA_PHASE_TICKS, tag.getInt("PhaseTicks"));
        setCircleScale(tag.contains("CircleScale") ? tag.getFloat("CircleScale") : 1.0F);
        if (tag.hasUUID("TargetMob")) this.targetMobUuid = tag.getUUID("TargetMob");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Phase", getPhase());
        tag.putInt("PhaseTicks", this.entityData.get(DATA_PHASE_TICKS));
        tag.putFloat("CircleScale", getCircleScale());
        if (this.targetMobUuid != null) tag.putUUID("TargetMob", this.targetMobUuid);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
