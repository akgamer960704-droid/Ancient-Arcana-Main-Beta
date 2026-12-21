package com.ancientarcana.aegis;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Persistent data & universal pacifist taming helper for Aegis Seal.
 * Stored inside each mob's persistent NBT so it attaches cleanly to ANY vanilla, modded, or boss Mob.
 */
public final class AegisSealData {
    public static final String ROOT_TAG = "AncientArcanaAegisSeal";
    public static final int MODE_STAY = 0;
    public static final int MODE_WANDER = 1;
    public static final int MODE_FOLLOW = 2;

    /** 5 in-game Minecraft days = 5 * 24,000 = 120,000 world ticks. */
    public static final long SHEAR_COOLDOWN_TICKS = 120_000L;

    private AegisSealData() {
    }

    private static CompoundTag getRoot(LivingEntity entity) {
        CompoundTag pd = entity.getPersistentData();
        if (!pd.contains(ROOT_TAG)) {
            pd.put(ROOT_TAG, new CompoundTag());
        }
        return pd.getCompound(ROOT_TAG);
    }

    public static boolean isSealed(@Nullable LivingEntity entity) {
        return entity != null && entity.getPersistentData().contains(ROOT_TAG)
                && entity.getPersistentData().getCompound(ROOT_TAG).getBoolean("Sealed");
    }

    public static boolean isSubjugating(@Nullable LivingEntity entity) {
        return entity != null && entity.getPersistentData().contains(ROOT_TAG)
                && entity.getPersistentData().getCompound(ROOT_TAG).getBoolean("Subjugating");
    }

    @Nullable
    public static UUID getOwnerUuid(@Nullable LivingEntity entity) {
        if (entity == null || !entity.getPersistentData().contains(ROOT_TAG)) return null;
        CompoundTag root = entity.getPersistentData().getCompound(ROOT_TAG);
        return root.hasUUID("OwnerUUID") ? root.getUUID("OwnerUUID") : null;
    }

    @Nullable
    public static UUID getSubjugatorUuid(@Nullable LivingEntity entity) {
        if (entity == null || !entity.getPersistentData().contains(ROOT_TAG)) return null;
        CompoundTag root = entity.getPersistentData().getCompound(ROOT_TAG);
        return root.hasUUID("SubjugatorUUID") ? root.getUUID("SubjugatorUUID") : null;
    }

    @Nullable
    public static UUID getCircleUuid(@Nullable LivingEntity entity) {
        if (entity == null || !entity.getPersistentData().contains(ROOT_TAG)) return null;
        CompoundTag root = entity.getPersistentData().getCompound(ROOT_TAG);
        return root.hasUUID("CircleUUID") ? root.getUUID("CircleUUID") : null;
    }

    public static int getCommandMode(LivingEntity entity) {
        if (!isSealed(entity)) return MODE_STAY;
        return entity.getPersistentData().getCompound(ROOT_TAG).getInt("CommandMode");
    }

    public static void setCommandMode(LivingEntity entity, int mode, Vec3 anchorPos) {
        CompoundTag root = getRoot(entity);
        root.putInt("CommandMode", mode);
        root.putDouble("AnchorX", anchorPos.x);
        root.putDouble("AnchorY", anchorPos.y);
        root.putDouble("AnchorZ", anchorPos.z);
        if (entity instanceof TamableAnimal tamable) {
            tamable.setOrderedToSit(mode == MODE_STAY);
        }
    }

    public static Vec3 getAnchorPos(LivingEntity entity) {
        CompoundTag root = getRoot(entity);
        if (!root.contains("AnchorX")) {
            return entity.position();
        }
        return new Vec3(root.getDouble("AnchorX"), root.getDouble("AnchorY"), root.getDouble("AnchorZ"));
    }

    public static String getCommandModeName(int mode) {
        return switch (mode) {
            case MODE_STAY -> "Sit / Stay";
            case MODE_WANDER -> "Wander (10x10)";
            case MODE_FOLLOW -> "Follow";
            default -> "Sit / Stay";
        };
    }

    public static void beginSubjugation(Mob mob, UUID casterUuid, UUID circleUuid) {
        CompoundTag root = getRoot(mob);
        root.putBoolean("Subjugating", true);
        root.putUUID("SubjugatorUUID", casterUuid);
        root.putUUID("CircleUUID", circleUuid);
        mob.setGlowingTag(true);
    }

    public static void clearSubjugation(LivingEntity mob) {
        if (!mob.getPersistentData().contains(ROOT_TAG)) return;
        CompoundTag root = mob.getPersistentData().getCompound(ROOT_TAG);
        root.putBoolean("Subjugating", false);
        root.remove("SubjugatorUUID");
        root.remove("CircleUUID");
        mob.setGlowingTag(false);
    }

    public static long getRemainingShearCooldownTicks(LivingEntity entity, long currentWorldTick) {
        if (!isSealed(entity)) return 0L;
        CompoundTag root = getRoot(entity);
        if (!root.contains("LastShearTick")) return 0L;
        long last = root.getLong("LastShearTick");
        long elapsed = currentWorldTick - last;
        return Math.max(0L, SHEAR_COOLDOWN_TICKS - elapsed);
    }

    public static void markSheared(LivingEntity entity, long currentWorldTick) {
        getRoot(entity).putLong("LastShearTick", currentWorldTick);
    }

    /**
     * Completes universal pacifist Aegis Seal taming:
     * - Marks mob sealed & persistent (never despawns)
     * - Heals mob to full HP
     * - Invokes native vanilla & modded taming hooks for custom riding/sitting animations
     * - Strips all combat/target/defense AI so the mob stays strictly pacifist
     * - Strips ServerBossEvent boss bars cleanly for bosses
     */
    public static void finalizePacifistTame(Mob mob, Player owner, boolean isBoss) {
        CompoundTag root = getRoot(mob);
        root.putBoolean("Sealed", true);
        root.putBoolean("Subjugating", false);
        root.putBoolean("WasBoss", isBoss);
        root.putUUID("OwnerUUID", owner.getUUID());
        root.putInt("CommandMode", MODE_STAY);
        root.putDouble("AnchorX", mob.getX());
        root.putDouble("AnchorY", mob.getY());
        root.putDouble("AnchorZ", mob.getZ());
        root.remove("SubjugatorUUID");
        root.remove("CircleUUID");

        mob.setGlowingTag(false);
        mob.setPersistenceRequired();
        mob.setHealth(mob.getMaxHealth());
        mob.clearFire();
        mob.setTarget(null);
        mob.setLastHurtByMob(null);
        mob.setLastHurtMob(null);

        // Invoke native vanilla / modded taming hooks so custom riding & sitting animations activate cleanly
        applyNativeTameHooks(mob, owner);

        // Enforce strict pacifism (strip targetSelector combat/owner-defense goals)
        stripCombatTargets(mob);

        // On Bosses: clear ServerBossEvent tracking & hide boss bar
        if (isBoss) {
            clearBossEvents(mob);
        }
    }

    public static void stripCombatTargets(Mob mob) {
        mob.setTarget(null);
        mob.setLastHurtByMob(null);
        mob.setLastHurtMob(null);
        List<Goal> toRemove = new ArrayList<>();
        for (WrappedGoal wg : mob.targetSelector.getAvailableGoals()) {
            Goal g = wg.getGoal();
            if (g instanceof TargetGoal || g.getClass().getSimpleName().toLowerCase().contains("target")
                    || g.getClass().getSimpleName().toLowerCase().contains("hurtby")
                    || g.getClass().getSimpleName().toLowerCase().contains("owner")) {
                toRemove.add(g);
            }
        }
        for (Goal g : toRemove) {
            mob.targetSelector.removeGoal(g);
        }
    }

    private static void applyNativeTameHooks(Mob mob, Player owner) {
        if (mob instanceof TamableAnimal tamable) {
            tamable.tame(owner);
            tamable.setOrderedToSit(true);
            return;
        }
        if (mob instanceof AbstractHorse horse) {
            horse.tameWithName(owner);
            return;
        }
        // Safe reflection fallback for modded tameable entities (Ice and Fire, Alex's Mobs, Mowzie's, etc.)
        Class<?> cls = mob.getClass();
        tryInvoke(cls, mob, "tame", new Class<?>[]{Player.class}, new Object[]{owner});
        tryInvoke(cls, mob, "setTame", new Class<?>[]{boolean.class}, new Object[]{true});
        tryInvoke(cls, mob, "setTamed", new Class<?>[]{boolean.class}, new Object[]{true});
        tryInvoke(cls, mob, "setOwnerUUID", new Class<?>[]{UUID.class}, new Object[]{owner.getUUID()});
    }

    private static void tryInvoke(Class<?> cls, Object target, String methodName, Class<?>[] params, Object[] args) {
        try {
            Method m = cls.getMethod(methodName, params);
            m.invoke(target, args);
        } catch (Throwable ignored) {
        }
    }

    /** Clears all ServerBossEvent instances on any vanilla or modded boss entity so the boss bar disappears cleanly. */
    public static void clearBossEvents(LivingEntity boss) {
        Class<?> cur = boss.getClass();
        while (cur != null && cur != Object.class) {
            for (Field f : cur.getDeclaredFields()) {
                if (BossEvent.class.isAssignableFrom(f.getType())) {
                    try {
                        f.setAccessible(true);
                        Object val = f.get(boss);
                        if (val instanceof ServerBossEvent sbe) {
                            sbe.removeAllPlayers();
                            sbe.setVisible(false);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            cur = cur.getSuperclass();
        }
    }
}
