package com.ancientarcana.event;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.data.PlayerAncientData;
import com.ancientarcana.effect.IPassiveEffect;
import com.ancientarcana.registry.ModEffects;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import io.redspace.ironsspellbooks.setup.PacketDistributor;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side controller for the Passive Effects category and the compiled Overdraw effect:
 * - Triggers whenever a non-Creative player spends strictly > 20,000 mana:
 *     21K..30K -> 1m, 31K..40K -> 2m, 41K..50K -> 3m, ..., 100K -> 8m.
 * - Compiles Slowness II (attribute), Resistance III (-60% dmg), blocked mana regen (attribute + clamp),
 *   hunger pinned at 0 (zero starvation damage + eating blocked), fire & poison immunity, and blocked heart regen.
 * - Cannot be removed by milk, spells, or items; clears cleanly in Creative; clearing via death permanently
 *   destroys 1 random item across main inventory, hotbar, armor, and offhand.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class OverdrawEvents {
    public static final float OVERDRAW_MANA_THRESHOLD = 20_000.0F;
    public static final float OVERDRAW_STEP_MANA = 10_000.0F;

    private static final Map<UUID, Float> LAST_TICK_MANA = new ConcurrentHashMap<>();
    private static final Map<UUID, Float> OVERDRAW_MANA_CEILING = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_TRIGGER_TICK = new ConcurrentHashMap<>();
    private static final Set<UUID> ALLOW_PASSIVE_REMOVAL = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> PAUSED_FOR_CONTRACT_TRIAL = ConcurrentHashMap.newKeySet();

    /** Pauses Overdraw during a Sovereign Contract Starry Void trial so it applies only after exiting the arena. */
    public static void pauseOverdrawForTrial(ServerPlayer player) {
        if (player == null) return;
        UUID uuid = player.getUUID();
        PAUSED_FOR_CONTRACT_TRIAL.add(uuid);
        MobEffectInstance existing = player.getEffect(ModEffects.OVERDRAW.get());
        if (existing != null && !player.getAbilities().instabuild) {
            int remMins = Math.max(1, (existing.getDuration() + 1199) / 1200);
            int queued = Math.max(PlayerAncientData.getDeferredOverdrawMinutes(player), remMins);
            PlayerAncientData.setDeferredOverdrawMinutes(player, queued);
            forceClearPassiveEffects(player);
        }
    }

    /** Queues Overdraw minutes from a >20K Sovereign Contract cast to fire upon leaving the trial arena. */
    public static void queueDeferredOverdrawFromMana(ServerPlayer player, float manaSpent) {
        if (player == null || player.getAbilities().instabuild || manaSpent <= OVERDRAW_MANA_THRESHOLD) {
            return;
        }
        int minutes = computeDurationMinutes(manaSpent);
        if (minutes > 0) {
            int cur = PlayerAncientData.getDeferredOverdrawMinutes(player);
            PlayerAncientData.setDeferredOverdrawMinutes(player, Math.max(cur, minutes));
        }
    }

    /** Resumes and applies any queued Overdraw immediately once the player exits the Starry Void Trial Dimension. */
    public static void resumeOverdrawAfterTrial(ServerPlayer player) {
        if (player == null) return;
        PAUSED_FOR_CONTRACT_TRIAL.remove(player.getUUID());
        if (player.getAbilities().instabuild) {
            PlayerAncientData.setDeferredOverdrawMinutes(player, 0);
            return;
        }
        int deferredMins = PlayerAncientData.getDeferredOverdrawMinutes(player);
        PlayerAncientData.setDeferredOverdrawMinutes(player, 0);
        if (deferredMins > 0) {
            applyOverdrawMinutes(player, deferredMins);
        }
    }

    public static boolean isOverdrawPausedForTrial(UUID uuid) {
        return uuid != null && PAUSED_FOR_CONTRACT_TRIAL.contains(uuid);
    }

    private static void applyOverdrawMinutes(ServerPlayer player, int minutes) {
        if (player == null || player.getAbilities().instabuild || minutes <= 0) return;
        int durationTicks = minutes * 60 * 20;
        MobEffectInstance existing = player.getEffect(ModEffects.OVERDRAW.get());
        int finalTicks = existing != null ? Math.max(existing.getDuration(), durationTicks) : durationTicks;
        player.addEffect(new MobEffectInstance(ModEffects.OVERDRAW.get(), finalTicks, 0, false, false, true));
        MagicData magicData = MagicData.getPlayerMagicData(player);
        if (magicData != null) {
            OVERDRAW_MANA_CEILING.put(player.getUUID(), magicData.getMana());
        }
        player.getFoodData().setFoodLevel(0);
        player.getFoodData().setSaturation(0.0F);
        player.clearFire();
        player.removeEffect(MobEffects.POISON);
        player.displayClientMessage(
                Component.translatable("message.ancient_arcana.overdraw_applied", minutes + "m")
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                true
        );
    }

    public static int computeDurationMinutes(float manaSpent) {
        if (manaSpent <= OVERDRAW_MANA_THRESHOLD) {
            return 0;
        }
        return (int) Math.ceil((manaSpent - OVERDRAW_MANA_THRESHOLD) / OVERDRAW_STEP_MANA);
    }

    public static boolean hasOverdraw(LivingEntity entity) {
        return entity != null && entity.hasEffect(ModEffects.OVERDRAW.get());
    }

    /** Explicitly triggers Overdraw when a player spends strictly above 20K mana on a spell. */
    public static void triggerFromManaCost(ServerPlayer player, float manaSpent) {
        if (player == null || player.getAbilities().instabuild || manaSpent <= OVERDRAW_MANA_THRESHOLD) {
            return;
        }
        long nowTick = player.level().getGameTime();
        Long last = LAST_TRIGGER_TICK.get(player.getUUID());
        if (last != null && (nowTick - last) <= 5L) {
            return;
        }
        int minutes = computeDurationMinutes(manaSpent);
        if (minutes <= 0) {
            return;
        }
        if (isOverdrawPausedForTrial(player.getUUID())) {
            queueDeferredOverdrawFromMana(player, manaSpent);
            LAST_TRIGGER_TICK.put(player.getUUID(), nowTick);
            return;
        }
        LAST_TRIGGER_TICK.put(player.getUUID(), nowTick);

        int durationTicks = minutes * 60 * 20;
        MobEffectInstance existing = player.getEffect(ModEffects.OVERDRAW.get());
        int finalTicks = existing != null ? Math.max(existing.getDuration(), durationTicks) : durationTicks;

        player.addEffect(new MobEffectInstance(ModEffects.OVERDRAW.get(), finalTicks, 0, false, false, true));

        MagicData magicData = MagicData.getPlayerMagicData(player);
        if (magicData != null) {
            OVERDRAW_MANA_CEILING.put(player.getUUID(), magicData.getMana());
        }
        player.getFoodData().setFoodLevel(0);
        player.getFoodData().setSaturation(0.0F);
        player.clearFire();
        player.removeEffect(MobEffects.POISON);

        player.displayClientMessage(
                Component.translatable("message.ancient_arcana.overdraw_applied", minutes + "m")
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                true
        );
    }

    /** Safely removes all Passive Effects (used ONLY for Creative mode, testing reset command, or death). */
    public static void forceClearPassiveEffects(Player player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUUID();
        ALLOW_PASSIVE_REMOVAL.add(uuid);
        try {
            List<MobEffect> toRemove = new ArrayList<>();
            for (MobEffectInstance inst : player.getActiveEffects()) {
                if (inst.getEffect() instanceof IPassiveEffect) {
                    toRemove.add(inst.getEffect());
                }
            }
            for (MobEffect eff : toRemove) {
                player.removeEffect(eff);
            }
        } finally {
            ALLOW_PASSIVE_REMOVAL.remove(uuid);
            OVERDRAW_MANA_CEILING.remove(uuid);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        UUID uuid = player.getUUID();

        // Creative mode: zero Passive Effects, zero Overdraw penalties
        if (player.getAbilities().instabuild) {
            if (hasOverdraw(player)) {
                forceClearPassiveEffects(player);
            }
            MagicData md = MagicData.getPlayerMagicData(player);
            if (md != null) {
                LAST_TICK_MANA.put(uuid, md.getMana());
            }
            OVERDRAW_MANA_CEILING.remove(uuid);
            return;
        }

        MagicData magicData = MagicData.getPlayerMagicData(player);
        if (magicData != null) {
            float currentMana = magicData.getMana();
            Float prevMana = LAST_TICK_MANA.put(uuid, currentMana);
            if (prevMana != null) {
                float deltaSpent = prevMana - currentMana;
                if (deltaSpent > OVERDRAW_MANA_THRESHOLD) {
                    triggerFromManaCost(player, deltaSpent);
                }
            }

            if (hasOverdraw(player)) {
                Float ceiling = OVERDRAW_MANA_CEILING.get(uuid);
                if (ceiling == null) {
                    OVERDRAW_MANA_CEILING.put(uuid, currentMana);
                } else if (currentMana > ceiling + 0.01F) {
                    magicData.setMana(ceiling);
                    LAST_TICK_MANA.put(uuid, ceiling);
                    PacketDistributor.sendToPlayer(player, new SyncManaPacket(magicData));
                } else if (currentMana < ceiling) {
                    OVERDRAW_MANA_CEILING.put(uuid, currentMana);
                }
            } else {
                OVERDRAW_MANA_CEILING.remove(uuid);
            }
        }

        if (hasOverdraw(player)) {
            // Pin hunger at 0 (no starvation damage via LivingAttack/LivingHurt)
            if (player.getFoodData().getFoodLevel() != 0) {
                player.getFoodData().setFoodLevel(0);
            }
            if (player.getFoodData().getSaturationLevel() > 0.0F) {
                player.getFoodData().setSaturation(0.0F);
            }
            // Compiled Fire & Poison Resistance
            if (player.isOnFire()) {
                player.clearFire();
            }
            if (player.hasEffect(MobEffects.POISON)) {
                player.removeEffect(MobEffects.POISON);
            }
        }
    }

    /** Block starvation, fire, and poison attacks while Overdraw is active. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Player player) || player.getAbilities().instabuild || !hasOverdraw(player)) {
            return;
        }
        DamageSource source = event.getSource();
        if (source.is(DamageTypes.STARVE) || source.is(DamageTypeTags.IS_FIRE) || isPoisonDamage(source, player)) {
            if (source.is(DamageTypeTags.IS_FIRE)) {
                player.clearFire();
            }
            event.setCanceled(true);
        }
    }

    /** Compiled Resistance III (-60% incoming damage) + safeguard against starve/fire/poison damage. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Player player) || player.getAbilities().instabuild || !hasOverdraw(player)) {
            return;
        }
        DamageSource source = event.getSource();
        if (source.is(DamageTypes.STARVE) || source.is(DamageTypeTags.IS_FIRE) || isPoisonDamage(source, player)) {
            event.setAmount(0.0F);
            event.setCanceled(true);
            return;
        }
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setAmount(event.getAmount() * 0.40F); // Exact Resistance III (-60% damage)
        }
    }

    private static boolean isPoisonDamage(DamageSource source, Player player) {
        if (source == null) {
            return false;
        }
        String msgId = source.getMsgId();
        if (msgId != null && msgId.toLowerCase().contains("poison")) {
            return true;
        }
        return source.is(DamageTypes.MAGIC) && source.getEntity() == null && player.hasEffect(MobEffects.POISON);
    }

    /** Block all heart regeneration while Overdraw is active. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity instanceof Player player && !player.getAbilities().instabuild && hasOverdraw(player)) {
            event.setAmount(0.0F);
            event.setCanceled(true);
        }
    }

    /** Block eating food items while Overdraw is active. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onStartUseItem(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player && !player.getAbilities().instabuild && hasOverdraw(player)) {
            if (event.getItem().isEdible()) {
                event.setCanceled(true);
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(
                            Component.translatable("message.ancient_arcana.overdraw_cannot_eat").withStyle(ChatFormatting.RED),
                            true
                    );
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickFood(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (!player.getAbilities().instabuild && hasOverdraw(player) && event.getItemStack().isEdible()) {
            event.setCanceled(true);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.translatable("message.ancient_arcana.overdraw_cannot_eat").withStyle(ChatFormatting.RED),
                        true
                );
            }
        }
    }

    /** Block Poison from ever being applied during Overdraw (compiled poison immunity). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof Player player && !player.getAbilities().instabuild && hasOverdraw(player)) {
            if (event.getEffectInstance().getEffect() == MobEffects.POISON) {
                event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
            }
        }
    }

    /**
     * Passive Effects CANNOT be removed by milk, spells, or any curative means while the player is alive.
     * Only natural expiration, Creative mode, testing reset, or death can clear them.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEffectRemove(MobEffectEvent.Remove event) {
        if (!(event.getEffect() instanceof IPassiveEffect)) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Player player)) {
            return;
        }
        if (player.getAbilities().instabuild || !player.isAlive() || ALLOW_PASSIVE_REMOVAL.contains(player.getUUID())) {
            return;
        }
        MobEffectInstance inst = event.getEffectInstance();
        if (inst != null && inst.getDuration() > 1) {
            event.setCanceled(true);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.translatable("message.ancient_arcana.overdraw_uncurable").withStyle(ChatFormatting.DARK_RED),
                        true
                );
            }
        }
    }

    /**
     * Death Penalty for Passive Effects:
     * Dying removes Overdraw, but permanently destroys 1 single random item from the player's
     * entire inventory (main inventory, hotbar, offhand, or armor slots).
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.getAbilities().instabuild) {
            return;
        }
        boolean hasPassive = false;
        for (MobEffectInstance inst : player.getActiveEffects()) {
            if (inst.getEffect() instanceof IPassiveEffect) {
                hasPassive = true;
                break;
            }
        }
        if (!hasPassive) {
            return;
        }

        // Collect every non-empty slot across main inventory, armor, and offhand
        Inventory inv = player.getInventory();
        record SlotRef(int section, int index) {}
        List<SlotRef> populated = new ArrayList<>();
        for (int i = 0; i < inv.items.size(); i++) {
            if (!inv.items.get(i).isEmpty()) {
                populated.add(new SlotRef(0, i));
            }
        }
        for (int i = 0; i < inv.armor.size(); i++) {
            if (!inv.armor.get(i).isEmpty()) {
                populated.add(new SlotRef(1, i));
            }
        }
        for (int i = 0; i < inv.offhand.size(); i++) {
            if (!inv.offhand.get(i).isEmpty()) {
                populated.add(new SlotRef(2, i));
            }
        }

        if (!populated.isEmpty()) {
            SlotRef chosen = populated.get(player.getRandom().nextInt(populated.size()));
            ItemStack lost;
            if (chosen.section() == 0) {
                lost = inv.items.get(chosen.index()).copy();
                inv.items.set(chosen.index(), ItemStack.EMPTY);
            } else if (chosen.section() == 1) {
                lost = inv.armor.get(chosen.index()).copy();
                inv.armor.set(chosen.index(), ItemStack.EMPTY);
            } else {
                lost = inv.offhand.get(chosen.index()).copy();
                inv.offhand.set(chosen.index(), ItemStack.EMPTY);
            }
            player.sendSystemMessage(
                    Component.translatable("message.ancient_arcana.overdraw_death_penalty", lost.getHoverName())
                            .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
            );
        }

        forceClearPassiveEffects(player);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID uuid = event.getEntity().getUUID();
        LAST_TICK_MANA.remove(uuid);
        OVERDRAW_MANA_CEILING.remove(uuid);
        LAST_TRIGGER_TICK.remove(uuid);
        ALLOW_PASSIVE_REMOVAL.remove(uuid);
    }
}
