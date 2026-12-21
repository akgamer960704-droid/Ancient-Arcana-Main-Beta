package com.ancientarcana.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

import java.util.Set;

public class PlayerAncientData {
    private static final String ROOT_TAG = "AncientArcanaData";
    private static final String KEY_VOICE = "VoiceProfile";
    private static final String KEY_REAL_COOLDOWNS = "RealClockCooldowns";
    private static final String KEY_DEFERRED_OVERDRAW_MINS = "DeferredOverdrawMinutes";

    private static CompoundTag getOrCreateRoot(Player player) {
        CompoundTag persisted = player.getPersistentData();
        CompoundTag forgePersisted = persisted.getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(Player.PERSISTED_NBT_TAG)) {
            persisted.put(Player.PERSISTED_NBT_TAG, forgePersisted);
        }
        if (!forgePersisted.contains(ROOT_TAG)) {
            forgePersisted.put(ROOT_TAG, new CompoundTag());
        }
        return forgePersisted.getCompound(ROOT_TAG);
    }

    private static CompoundTag getOrCreateCooldowns(Player player) {
        CompoundTag root = getOrCreateRoot(player);
        if (!root.contains(KEY_REAL_COOLDOWNS)) {
            root.put(KEY_REAL_COOLDOWNS, new CompoundTag());
        }
        return root.getCompound(KEY_REAL_COOLDOWNS);
    }

    public static VoiceProfile getVoiceProfile(Player player) {
        CompoundTag root = getOrCreateRoot(player);
        if (!root.contains(KEY_VOICE)) {
            return VoiceProfile.MALE;
        }
        return VoiceProfile.fromId(root.getString(KEY_VOICE));
    }

    public static void setVoiceProfile(Player player, VoiceProfile profile) {
        CompoundTag root = getOrCreateRoot(player);
        root.putString(KEY_VOICE, profile.getId());
    }

    public static long getSpellCooldownReadyAt(Player player, String spellId) {
        return getOrCreateCooldowns(player).getLong(spellId);
    }

    public static void setSpellCooldownReadyAt(Player player, String spellId, long readyAtEpochMs) {
        getOrCreateCooldowns(player).putLong(spellId, readyAtEpochMs);
    }

    public static void clearSpellCooldown(Player player, String spellId) {
        getOrCreateCooldowns(player).remove(spellId);
    }

    public static void clearAllSpellCooldowns(Player player) {
        getOrCreateRoot(player).put(KEY_REAL_COOLDOWNS, new CompoundTag());
    }

    public static Set<String> getAllCooldownSpellIds(Player player) {
        return Set.copyOf(getOrCreateCooldowns(player).getAllKeys());
    }

    public static int getDeferredOverdrawMinutes(Player player) {
        return getOrCreateRoot(player).getInt(KEY_DEFERRED_OVERDRAW_MINS);
    }

    public static void setDeferredOverdrawMinutes(Player player, int minutes) {
        if (minutes <= 0) {
            getOrCreateRoot(player).remove(KEY_DEFERRED_OVERDRAW_MINS);
        } else {
            getOrCreateRoot(player).putInt(KEY_DEFERRED_OVERDRAW_MINS, minutes);
        }
    }

    public static void copyFrom(Player oldPlayer, Player newPlayer) {
        CompoundTag oldRoot = getOrCreateRoot(oldPlayer);
        CompoundTag newPersisted = newPlayer.getPersistentData();
        CompoundTag newForge = newPersisted.getCompound(Player.PERSISTED_NBT_TAG);
        newForge.put(ROOT_TAG, oldRoot.copy());
        newPersisted.put(Player.PERSISTED_NBT_TAG, newForge);
    }
}
