package com.ancientarcana.entity;

import com.ancientarcana.registry.ModEntities;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Vector3f;

/**
 * Levitating crafted relic spawned upon completion of a 5-minute Alchemist Cauldron Ancient Infusion.
 * Smoothly floats upward out of the cauldron and hovers above it shining in radiant golden rays
 * until a player clicks (right-click or left-click) to pick it up. Never despawns or burns.
 */
public class CauldronRitualResultEntity extends Entity {
    public static final int RISE_DURATION_TICKS = 36; // ~1.8s smooth float upward
    public static final double RISE_HEIGHT = 0.92D;

    private static final EntityDataAccessor<ItemStack> DATA_ITEM =
            SynchedEntityData.defineId(CauldronRitualResultEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Integer> DATA_AGE =
            SynchedEntityData.defineId(CauldronRitualResultEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_BASE_Y =
            SynchedEntityData.defineId(CauldronRitualResultEntity.class, EntityDataSerializers.FLOAT);

    private static final DustParticleOptions GOLD_SPARKLE = new DustParticleOptions(new Vector3f(1.0F, 0.86F, 0.30F), 1.05F);
    private static final DustParticleOptions WHITE_GOLD = new DustParticleOptions(new Vector3f(1.0F, 0.97F, 0.80F), 0.90F);

    public CauldronRitualResultEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public CauldronRitualResultEntity(Level level, double x, double startY, double z, ItemStack resultStack) {
        this(ModEntities.CAULDRON_RITUAL_RESULT.get(), level);
        this.setPos(x, startY, z);
        this.entityData.set(DATA_ITEM, resultStack.copy());
        this.entityData.set(DATA_AGE, 0);
        this.entityData.set(DATA_BASE_Y, (float) startY);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_ITEM, ItemStack.EMPTY);
        this.entityData.define(DATA_AGE, 0);
        this.entityData.define(DATA_BASE_Y, 0.0F);
    }

    public ItemStack getResultItem() {
        return this.entityData.get(DATA_ITEM);
    }

    public int getFloatAge() {
        return this.entityData.get(DATA_AGE);
    }

    public float getBaseY() {
        return this.entityData.get(DATA_BASE_Y);
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public float getPickRadius() {
        return 0.18F;
    }

    @Override
    public boolean isInvulnerable() {
        return true;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        int age = getFloatAge();
        float baseY = getBaseY();

        // Smooth cubic ease-out ascent out of the cauldron, then gentle celestial hover bobbing
        double riseT = Mth.clamp(age / (double) RISE_DURATION_TICKS, 0.0D, 1.0D);
        double easedRise = 1.0D - Math.pow(1.0D - riseT, 3.0D);
        double bob = riseT >= 1.0D ? Math.sin((age - RISE_DURATION_TICKS) * 0.08D) * 0.075D : 0.0D;
        double targetY = baseY + easedRise * RISE_HEIGHT + bob;

        if (!this.level().isClientSide) {
            if (getResultItem().isEmpty()) {
                this.discard();
                return;
            }
            this.setPos(getX(), targetY, getZ());
            this.entityData.set(DATA_AGE, age + 1);

            if (this.level() instanceof ServerLevel sl) {
                if (age % 5 == 0) {
                    double ang = age * 0.25D;
                    double rx = Math.cos(ang) * 0.34D;
                    double rz = Math.sin(ang) * 0.34D;
                    sl.sendParticles(GOLD_SPARKLE, getX() + rx, targetY + 0.32D, getZ() + rz, 1, 0.04D, 0.08D, 0.04D, 0.01D);
                }
                if (age % 12 == 0) {
                    sl.sendParticles(ParticleTypes.END_ROD, getX(), targetY + 0.35D, getZ(), 1, 0.22D, 0.22D, 0.22D, 0.012D);
                }
            }
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        return claimBy(player);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Player player) {
            claimBy(player);
        }
        return false;
    }

    private InteractionResult claimBy(Player player) {
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        ItemStack reward = getResultItem().copy();
        if (reward.isEmpty()) {
            this.discard();
            return InteractionResult.CONSUME;
        }

        if (!player.getInventory().add(reward)) {
            player.drop(reward, false);
        }
        this.level().playSound(null, this.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.85F, 1.08F);
        this.level().playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.15F);

        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(GOLD_SPARKLE, getX(), getY() + 0.35D, getZ(), 20, 0.26D, 0.26D, 0.26D, 0.04D);
            sl.sendParticles(WHITE_GOLD, getX(), getY() + 0.35D, getZ(), 12, 0.22D, 0.22D, 0.22D, 0.04D);
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.35D, getZ(), 10, 0.24D, 0.24D, 0.24D, 0.05D);
        }

        this.discard();
        return InteractionResult.CONSUME;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("ResultItem")) {
            this.entityData.set(DATA_ITEM, ItemStack.of(tag.getCompound("ResultItem")));
        }
        this.entityData.set(DATA_AGE, tag.getInt("FloatAge"));
        this.entityData.set(DATA_BASE_Y, tag.contains("BaseY") ? tag.getFloat("BaseY") : (float) getY());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        ItemStack stack = getResultItem();
        if (!stack.isEmpty()) {
            tag.put("ResultItem", stack.save(new CompoundTag()));
        }
        tag.putInt("FloatAge", getFloatAge());
        tag.putFloat("BaseY", getBaseY());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96.0D * 96.0D;
    }
}
