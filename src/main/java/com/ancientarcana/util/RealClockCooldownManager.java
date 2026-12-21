package com.ancientarcana.util;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.data.PlayerAncientData;
import com.ancientarcana.registry.ModSpells;
import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.capabilities.magic.PlayerCooldowns;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persistent real-world wall-clock cooldown manager for ALL Ancient School Mythic spells,
 * plus the global Mythic lockout while an Aegis Seal ritual/subjugation battle is active.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class RealClockCooldownManager {
    public static final long DISINTEGRATION_COOLDOWN_MS = 150L * 60_000L;     // 2.5 real-life hours
    public static final long DIVINE_JUDGEMENT_COOLDOWN_MS = 300L * 60_000L;   // 5.0 real-life hours
    public static final long ANOTHER_WORLD_COOLDOWN_MS = 600L * 60_000L;      // 10.0 real-life hours
    public static final long VEILBREAKER_COOLDOWN_MS = 15L * 60_000L;         // 15 real-life minutes
    public static final long AEGIS_SEAL_COOLDOWN_MS = 15L * 60_000L;          // 15 real-life minutes
    public static final long SOVEREIGN_CONTRACT_COOLDOWN_MS = 20L * 60_000L;  // 20 real-life minutes
    public static final long FORGEMASTER_COOLDOWN_MS = 10L * 60_000L;         // 10 real-life minutes

    private static final Set<UUID> MYTHIC_LOCKED_PLAYERS = ConcurrentHashMap.newKeySet();

    public static void setMythicLocked(UUID playerUuid, boolean locked) {
        if (playerUuid == null) return;
        if (locked) {
            MYTHIC_LOCKED_PLAYERS.add(playerUuid);
        } else {
            MYTHIC_LOCKED_PLAYERS.remove(playerUuid);
        }
    }

    public static boolean isMythicLocked(UUID playerUuid) {
        return playerUuid != null && MYTHIC_LOCKED_PLAYERS.contains(playerUuid);
    }

    public static long getCooldownDurationMs(AbstractSpell spell) {
        if (spell == null) {
            return 0L;
        }
        if (ModSpells.DISINTEGRATION.isPresent() && spell == ModSpells.DISINTEGRATION.get()) {
            return DISINTEGRATION_COOLDOWN_MS;
        }
        if (ModSpells.DIVINE_JUDGEMENT.isPresent() && spell == ModSpells.DIVINE_JUDGEMENT.get()) {
            return DIVINE_JUDGEMENT_COOLDOWN_MS;
        }
        if (ModSpells.ANOTHER_WORLD.isPresent() && spell == ModSpells.ANOTHER_WORLD.get()) {
            return ANOTHER_WORLD_COOLDOWN_MS;
        }
        if (ModSpells.VEILBREAKER.isPresent() && spell == ModSpells.VEILBREAKER.get()) {
            return VEILBREAKER_COOLDOWN_MS;
        }
        if (ModSpells.AEGIS_SEAL.isPresent() && spell == ModSpells.AEGIS_SEAL.get()) {
            return AEGIS_SEAL_COOLDOWN_MS;
        }
        if (ModSpells.SOVEREIGN_CONTRACT.isPresent() && spell == ModSpells.SOVEREIGN_CONTRACT.get()) {
            return SOVEREIGN_CONTRACT_COOLDOWN_MS;
        }
        if (ModSpells.ANCIENT_FORGEMASTER.isPresent() && spell == ModSpells.ANCIENT_FORGEMASTER.get()) {
            return FORGEMASTER_COOLDOWN_MS;
        }
        return Math.max(1000L, spell.getSpellCooldown() * 50L);
    }

    public static long getRemainingMs(Player player, AbstractSpell spell) {
        if (player == null || spell == null || player.getAbilities().instabuild) {
            return 0L;
        }
        long readyAt = PlayerAncientData.getSpellCooldownReadyAt(player, spell.getSpellId());
        if (readyAt <= 0L) {
            return 0L;
        }
        long rem = readyAt - System.currentTimeMillis();
        if (rem <= 0L) {
            PlayerAncientData.clearSpellCooldown(player, spell.getSpellId());
            return 0L;
        }
        return rem;
    }

    public static boolean isOnCooldown(Player player, AbstractSpell spell) {
        return getRemainingMs(player, spell) > 0L;
    }

    public static void startCooldown(ServerPlayer player, AbstractSpell spell) {
        if (player == null || spell == null) {
            return;
        }
        if (player.getAbilities().instabuild) {
            clearCooldown(player, spell);
            return;
        }
        long durationMs = getCooldownDurationMs(spell);
        if (durationMs <= 0L) {
            return;
        }
        PlayerAncientData.setSpellCooldownReadyAt(player, spell.getSpellId(), System.currentTimeMillis() + durationMs);
        syncSingleSpellToHud(player, spell, durationMs, durationMs);
    }

    public static void clearCooldown(ServerPlayer player, AbstractSpell spell) {
        if (player == null || spell == null) {
            return;
        }
        PlayerAncientData.clearSpellCooldown(player, spell.getSpellId());
        MagicData md = MagicData.getPlayerMagicData(player);
        if (md != null) {
            removeIssCooldownSafe(md.getPlayerCooldowns(), spell);
            syncIssCooldownsSafe(md.getPlayerCooldowns(), player);
        }
    }

    public static void clearAllAncientCooldowns(ServerPlayer player) {
        if (player == null) {
            return;
        }
        PlayerAncientData.clearAllSpellCooldowns(player);
        MagicData md = MagicData.getPlayerMagicData(player);
        if (md != null) {
            PlayerCooldowns cds = md.getPlayerCooldowns();
            for (AbstractSpell spell : SpellRegistry.getEnabledSpells()) {
                if (AncientSpellHelper.isAncientSpell(spell)) {
                    removeIssCooldownSafe(cds, spell);
                }
            }
            syncIssCooldownsSafe(cds, player);
        }
    }

    public static String formatRemaining(long ms) {
        long totalSec = Math.max(1L, (ms + 999L) / 1000L);
        long hours = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        if (hours > 0L) {
            return hours + "h " + mins + "m " + secs + "s";
        }
        if (mins > 0L) {
            return mins + "m " + secs + "s";
        }
        return secs + "s";
    }

    public static void syncAllCooldownsForPlayer(ServerPlayer player) {
        if (player == null) {
            return;
        }
        MagicData md = MagicData.getPlayerMagicData(player);
        if (md == null) {
            return;
        }
        PlayerCooldowns cds = md.getPlayerCooldowns();
        boolean changed = false;

        if (player.getAbilities().instabuild) {
            for (AbstractSpell spell : SpellRegistry.getEnabledSpells()) {
                if (AncientSpellHelper.isAncientSpell(spell) && cds.isOnCooldown(spell)) {
                    removeIssCooldownSafe(cds, spell);
                    changed = true;
                }
            }
            if (changed) {
                syncIssCooldownsSafe(cds, player);
            }
            return;
        }

        for (String spellId : PlayerAncientData.getAllCooldownSpellIds(player)) {
            AbstractSpell spell = SpellRegistry.getSpell(spellId);
            if (spell == null || spell == SpellRegistry.none()) {
                PlayerAncientData.clearSpellCooldown(player, spellId);
                continue;
            }
            long remMs = getRemainingMs(player, spell);
            if (remMs <= 0L) {
                if (cds.isOnCooldown(spell)) {
                    removeIssCooldownSafe(cds, spell);
                    changed = true;
                }
            } else {
                long totalMs = Math.max(remMs, getCooldownDurationMs(spell));
                setIssCooldownSafe(cds, spell, (int) Math.min(Integer.MAX_VALUE, totalMs / 50L), (int) Math.min(Integer.MAX_VALUE, remMs / 50L));
                changed = true;
            }
        }

        for (AbstractSpell spell : SpellRegistry.getEnabledSpells()) {
            if (AncientSpellHelper.isAncientSpell(spell) && cds.isOnCooldown(spell) && getRemainingMs(player, spell) <= 0L) {
                removeIssCooldownSafe(cds, spell);
                changed = true;
            }
        }

        if (changed) {
            syncIssCooldownsSafe(cds, player);
        }
    }

    private static void syncSingleSpellToHud(ServerPlayer player, AbstractSpell spell, long totalMs, long remMs) {
        MagicData md = MagicData.getPlayerMagicData(player);
        if (md == null) {
            return;
        }
        PlayerCooldowns cds = md.getPlayerCooldowns();
        setIssCooldownSafe(cds, spell, (int) Math.min(Integer.MAX_VALUE, totalMs / 50L), (int) Math.min(Integer.MAX_VALUE, remMs / 50L));
        syncIssCooldownsSafe(cds, player);
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncAllCooldownsForPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        MYTHIC_LOCKED_PLAYERS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer sp)) {
            return;
        }
        if (sp.tickCount % 40 == 0) {
            syncAllCooldownsForPlayer(sp);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onSpellPreCast(SpellPreCastEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        AbstractSpell spell = SpellRegistry.getSpell(event.getSpellId());
        if (spell == null || !AncientSpellHelper.isAncientSpell(spell)) {
            return;
        }
        // Global Mythic lockout while an Aegis Seal ritual or subjugation battle is active
        if (!player.getAbilities().instabuild && isMythicLocked(player.getUUID())) {
            event.setCanceled(true);
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.mythic_locked_aegis")
                            .withStyle(ChatFormatting.RED),
                    true
            );
            return;
        }
        if (player.getAbilities().instabuild) {
            MagicData md = MagicData.getPlayerMagicData(player);
            if (md != null && md.getPlayerCooldowns().isOnCooldown(spell)) {
                removeIssCooldownSafe(md.getPlayerCooldowns(), spell);
                syncIssCooldownsSafe(md.getPlayerCooldowns(), player);
            }
            return;
        }
        long remMs = getRemainingMs(player, spell);
        if (remMs > 0L) {
            event.setCanceled(true);
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.real_cooldown",
                            spell.getDisplayName(player),
                            formatRemaining(remMs)).withStyle(ChatFormatting.RED),
                    true
            );
        }
    }

    private static void removeIssCooldownSafe(PlayerCooldowns cds, AbstractSpell spell) {
        try {
            Method m = PlayerCooldowns.class.getMethod("removeCooldown", String.class);
            m.invoke(cds, spell.getSpellId());
            return;
        } catch (Throwable ignored) {
        }
        try {
            Method m = PlayerCooldowns.class.getMethod("removeCooldown", AbstractSpell.class);
            m.invoke(cds, spell);
        } catch (Throwable ignored) {
        }
    }

    private static void setIssCooldownSafe(PlayerCooldowns cds, AbstractSpell spell, int totalTicks, int remainingTicks) {
        try {
            Method m = PlayerCooldowns.class.getMethod("addCooldown", String.class, int.class, int.class);
            m.invoke(cds, spell.getSpellId(), Math.max(1, totalTicks), Math.max(1, remainingTicks));
            return;
        } catch (Throwable ignored) {
        }
        try {
            Method m = PlayerCooldowns.class.getMethod("addCooldown", AbstractSpell.class, int.class, int.class);
            m.invoke(cds, spell, Math.max(1, totalTicks), Math.max(1, remainingTicks));
            return;
        } catch (Throwable ignored) {
        }
        try {
            Method m = PlayerCooldowns.class.getMethod("addCooldown", AbstractSpell.class, int.class);
            m.invoke(cds, spell, Math.max(1, remainingTicks));
        } catch (Throwable ignored) {
        }
    }

    private static void syncIssCooldownsSafe(PlayerCooldowns cds, ServerPlayer player) {
        try {
            Method m = PlayerCooldowns.class.getMethod("syncToPlayer", ServerPlayer.class);
            m.invoke(cds, player);
        } catch (Throwable ignored) {
        }
    }
}
