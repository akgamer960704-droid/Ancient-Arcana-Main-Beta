package com.ancientarcana.command;

import com.ancientarcana.entity.EldritchManuscriptEntity;
import com.ancientarcana.event.OverdrawEvents;
import com.ancientarcana.network.ModNetwork;
import com.ancientarcana.network.packet.SyncResetLearnedSpellsPacket;
import com.ancientarcana.registry.ModSpells;
import com.ancientarcana.util.AncientSpellHelper;
import com.ancientarcana.util.RealClockCooldownManager;
import com.mojang.brigadier.CommandDispatcher;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.capabilities.magic.SyncedSpellData;
import io.redspace.ironsspellbooks.setup.PacketDistributor;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Creative-ONLY testing command to reset learned spells in the Ancient Grimoire and Eldritch Manuscript:
 *   /ancient reset grimoire    - Resets all learned Ancient Grimoire spells (server + client synced)
 *   /ancient reset manuscript  - Resets all learned Eldritch Manuscript spells (server + client synced)
 *   /ancient reset cooldowns   - Clears all Ancient real-clock cooldowns & Passive Effects
 *   /ancient reset all         - Resets Grimoire, Manuscript, cooldowns, and Passive Effects
 * Strictly disabled in Survival / Adventure / Spectator mode.
 */
public class AncientResetCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("ancient")
                .requires(source -> source.hasPermission(0))
                .then(Commands.literal("reset")
                        .then(Commands.literal("grimoire")
                                .executes(ctx -> executeReset(ctx.getSource(), ResetTarget.GRIMOIRE)))
                        .then(Commands.literal("manuscript")
                                .executes(ctx -> executeReset(ctx.getSource(), ResetTarget.MANUSCRIPT)))
                        .then(Commands.literal("cooldowns")
                                .executes(ctx -> executeReset(ctx.getSource(), ResetTarget.COOLDOWNS)))
                        .then(Commands.literal("all")
                                .executes(ctx -> executeReset(ctx.getSource(), ResetTarget.ALL)))));
    }

    private enum ResetTarget {
        GRIMOIRE, MANUSCRIPT, COOLDOWNS, ALL
    }

    private static List<AbstractSpell> collectAllGrimoireSpells() {
        Set<AbstractSpell> all = new LinkedHashSet<>(AncientSpellHelper.getAllMythicGrimoireSpells());
        if (ModSpells.DISINTEGRATION.isPresent()) {
            all.add(ModSpells.DISINTEGRATION.get());
        }
        if (ModSpells.DIVINE_JUDGEMENT.isPresent()) {
            all.add(ModSpells.DIVINE_JUDGEMENT.get());
        }
        if (ModSpells.VEILBREAKER.isPresent()) {
            all.add(ModSpells.VEILBREAKER.get());
        }
        if (ModSpells.ANCIENT_FORGEMASTER.isPresent()) {
            all.add(ModSpells.ANCIENT_FORGEMASTER.get());
        }
        return new ArrayList<>(all);
    }

    private static int executeReset(CommandSourceStack source, ResetTarget target) {
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            source.sendFailure(Component.literal("Only players can run /ancient reset."));
            return 0;
        }
        // Strictly enforce Creative mode ONLY — blocked in Survival even with cheats enabled
        if (!player.getAbilities().instabuild) {
            source.sendFailure(Component.translatable("message.ancient_arcana.reset_creative_only")
                    .withStyle(ChatFormatting.RED));
            return 0;
        }

        int grimoireCleared = 0;
        int manuscriptCleared = 0;
        List<String> allRemovedIds = new ArrayList<>();

        if (target == ResetTarget.GRIMOIRE || target == ResetTarget.ALL) {
            List<String> ids = forgetSpells(player, collectAllGrimoireSpells());
            grimoireCleared = ids.size();
            allRemovedIds.addAll(ids);
        }
        if (target == ResetTarget.MANUSCRIPT || target == ResetTarget.ALL) {
            List<String> ids = forgetSpells(player, EldritchManuscriptEntity.getAllEldritchSpells());
            manuscriptCleared = ids.size();
            allRemovedIds.addAll(ids);
        }
        if (target == ResetTarget.COOLDOWNS || target == ResetTarget.ALL) {
            RealClockCooldownManager.clearAllAncientCooldowns(player);
            OverdrawEvents.forceClearPassiveEffects(player);
        }

        // Always sync to client via BOTH Iron's Spells' native sync AND our dedicated client packet!
        if (!allRemovedIds.isEmpty()) {
            syncLearnedSpellsToClient(player, allRemovedIds);
        }

        switch (target) {
            case GRIMOIRE -> player.sendSystemMessage(
                    Component.translatable("message.ancient_arcana.reset_grimoire_done", grimoireCleared)
                            .withStyle(ChatFormatting.GOLD));
            case MANUSCRIPT -> player.sendSystemMessage(
                    Component.translatable("message.ancient_arcana.reset_manuscript_done", manuscriptCleared)
                            .withStyle(ChatFormatting.AQUA));
            case COOLDOWNS -> player.sendSystemMessage(
                    Component.translatable("message.ancient_arcana.reset_cooldowns_done")
                            .withStyle(ChatFormatting.GREEN));
            case ALL -> player.sendSystemMessage(
                    Component.translatable("message.ancient_arcana.reset_all_done", grimoireCleared, manuscriptCleared)
                            .withStyle(ChatFormatting.GOLD));
        }
        return 1;
    }

    private static List<String> forgetSpells(ServerPlayer player, List<AbstractSpell> spells) {
        List<String> removedIds = new ArrayList<>();
        MagicData magicData = MagicData.getPlayerMagicData(player);
        if (magicData == null) {
            return removedIds;
        }
        SyncedSpellData synced = magicData.getSyncedData();

        for (AbstractSpell spell : spells) {
            if (spell == null) {
                continue;
            }
            boolean wasLearned = synced.isSpellLearned(spell);
            if (!wasLearned) {
                continue;
            }
            removeSpellFromSyncedData(synced, spell);
            // Verify removal succeeded
            if (!synced.isSpellLearned(spell)) {
                removedIds.add(spell.getSpellId());
            }
        }
        return removedIds;
    }

    /**
     * Removes a learned spell from Iron's Spells' SyncedSpellData (safe to call on BOTH server & client).
     * Tries native forget/unlearn methods first, then falls back to inspecting all Collection/Map fields.
     */
    public static boolean removeSpellFromSyncedData(SyncedSpellData synced, AbstractSpell spell) {
        if (synced == null || spell == null) {
            return false;
        }
        if (tryInvokeForgetMethod(synced, spell) && !synced.isSpellLearned(spell)) {
            return true;
        }
        if (tryRemoveFromInternalFields(synced, spell) && !synced.isSpellLearned(spell)) {
            return true;
        }
        // Final fallback: some ISS versions treat learnSpell(spell, false) as unlearn
        try {
            Method m = SyncedSpellData.class.getMethod("learnSpell", AbstractSpell.class, boolean.class);
            m.invoke(synced, spell, false);
            if (!synced.isSpellLearned(spell)) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return !synced.isSpellLearned(spell);
    }

    private static boolean tryInvokeForgetMethod(SyncedSpellData synced, AbstractSpell spell) {
        String[] methodNames = {"forgetSpell", "unlearnSpell", "removeLearnedSpell", "removeSpell"};
        for (String name : methodNames) {
            try {
                Method m = SyncedSpellData.class.getMethod(name, AbstractSpell.class);
                m.invoke(synced, spell);
                return true;
            } catch (Throwable ignored) {
            }
            try {
                Method m = SyncedSpellData.class.getMethod(name, AbstractSpell.class, boolean.class);
                m.invoke(synced, spell, true);
                return true;
            } catch (Throwable ignored) {
            }
            try {
                Method m = SyncedSpellData.class.getMethod(name, String.class);
                m.invoke(synced, spell.getSpellId());
                return true;
            } catch (Throwable ignored) {
            }
            try {
                Method m = SyncedSpellData.class.getMethod(name, ResourceLocation.class);
                m.invoke(synced, spell.getSpellResource());
                return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static boolean tryRemoveFromInternalFields(SyncedSpellData synced, AbstractSpell spell) {
        String id = spell.getSpellId();
        ResourceLocation rl = spell.getSpellResource();
        boolean removedAny = false;

        Class<?> cls = synced.getClass();
        while (cls != null && cls != Object.class) {
            for (Field f : cls.getDeclaredFields()) {
                try {
                    f.setAccessible(true);
                    Object val = f.get(synced);
                    if (val instanceof Collection<?> col) {
                        if (col.remove(id) || col.remove(rl) || col.remove(spell)) {
                            removedAny = true;
                        }
                    } else if (val instanceof Map<?, ?> map) {
                        if (map.remove(id) != null || map.remove(rl) != null || map.remove(spell) != null) {
                            removedAny = true;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            cls = cls.getSuperclass();
        }
        return removedAny;
    }

    private static void syncLearnedSpellsToClient(ServerPlayer player, List<String> removedIds) {
        MagicData md = MagicData.getPlayerMagicData(player);
        if (md != null) {
            SyncedSpellData synced = md.getSyncedData();
            // 1. Try SyncedSpellData's native 0-arg or (ServerPlayer) sync methods
            for (String name : new String[]{"doSync", "sync", "syncToPlayer"}) {
                try {
                    Method m = SyncedSpellData.class.getDeclaredMethod(name);
                    m.setAccessible(true);
                    m.invoke(synced);
                    break;
                } catch (Throwable ignored) {
                }
                try {
                    Method m = SyncedSpellData.class.getDeclaredMethod(name, ServerPlayer.class);
                    m.setAccessible(true);
                    m.invoke(synced, player);
                    break;
                } catch (Throwable ignored) {
                }
            }
            // 2. Also send Iron's Spells' native SyncPlayerDataPacket directly if present
            for (String pktClass : new String[]{
                    "io.redspace.ironsspellbooks.network.SyncPlayerDataPacket",
                    "io.redspace.ironsspellbooks.network.ClientboundSyncPlayerData"
            }) {
                try {
                    Class<?> clazz = Class.forName(pktClass);
                    Constructor<?> ctor = clazz.getConstructor(SyncedSpellData.class);
                    Object pkt = ctor.newInstance(synced);
                    Method send = PacketDistributor.class.getMethod("sendToPlayer", ServerPlayer.class, Object.class);
                    send.invoke(null, player, pkt);
                    break;
                } catch (Throwable ignored) {
                }
            }
        }
        // 3. Guaranteed Ancient Arcana client sync packet so 3D Grimoire & Manuscript flip back immediately!
        ModNetwork.sendToPlayer(player, new SyncResetLearnedSpellsPacket(removedIds));
    }
}
