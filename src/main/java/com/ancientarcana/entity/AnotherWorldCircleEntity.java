package com.ancientarcana.entity;

import com.ancientarcana.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.NetworkHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

public class AnotherWorldCircleEntity extends Entity implements GeoEntity {
    public static final int PHASE_SUMMON = 0;        // 4.0s (80 ticks)
    public static final int PHASE_RITUAL_LOOP = 1;   // looping
    public static final int PHASE_PORTAL_EMERGE = 2; // looping during gate emergence
    public static final int PHASE_VANISH = 3;        // 3.0s (60 ticks)

    private static final RawAnimation ANIM_SUMMON = RawAnimation.begin().thenPlayAndHold("summon");
    private static final RawAnimation ANIM_RITUAL_LOOP = RawAnimation.begin().thenLoop("ritual_loop");
    private static final RawAnimation ANIM_PORTAL_EMERGE = RawAnimation.begin().thenLoop("portal_emerge");
    private static final RawAnimation ANIM_VANISH = RawAnimation.begin().thenPlayAndHold("vanish");

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(AnotherWorldCircleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_PHASE_TICKS =
            SynchedEntityData.defineId(AnotherWorldCircleEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    public AnotherWorldCircleEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public AnotherWorldCircleEntity(Level level, double x, double y, double z) {
        this(ModEntities.ANOTHER_WORLD_CIRCLE.get(), level);
        this.setPos(x, y, z);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_PHASE, PHASE_SUMMON);
        this.entityData.define(DATA_PHASE_TICKS, 0);
    }

    public int getPhase() {
        return this.entityData.get(DATA_PHASE);
    }

    public void setPhase(int phase) {
        this.entityData.set(DATA_PHASE, phase);
        this.entityData.set(DATA_PHASE_TICKS, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        int ticks = this.entityData.get(DATA_PHASE_TICKS) + 1;
        this.entityData.set(DATA_PHASE_TICKS, ticks);
        int phase = getPhase();
        if (phase == PHASE_SUMMON && ticks >= 80) {
            setPhase(PHASE_RITUAL_LOOP);
        } else if (phase == PHASE_VANISH && ticks >= 60) {
            this.discard();
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "another_world_circle_ctrl", 2, this::predicate));
    }

    private PlayState predicate(AnimationState<AnotherWorldCircleEntity> state) {
        switch (getPhase()) {
            case PHASE_SUMMON -> state.getController().setAnimation(ANIM_SUMMON);
            case PHASE_RITUAL_LOOP -> state.getController().setAnimation(ANIM_RITUAL_LOOP);
            case PHASE_PORTAL_EMERGE -> state.getController().setAnimation(ANIM_PORTAL_EMERGE);
            case PHASE_VANISH -> state.getController().setAnimation(ANIM_VANISH);
            default -> state.getController().setAnimation(ANIM_RITUAL_LOOP);
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(60.0D, 24.0D, 60.0D);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double dist) {
        return dist < 256.0D * 256.0D;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.entityData.set(DATA_PHASE, tag.getInt("Phase"));
        this.entityData.set(DATA_PHASE_TICKS, tag.getInt("PhaseTicks"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Phase", getPhase());
        tag.putInt("PhaseTicks", this.entityData.get(DATA_PHASE_TICKS));
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
