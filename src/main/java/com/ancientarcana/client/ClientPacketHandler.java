package com.ancientarcana.client;

import com.ancientarcana.client.audio.AncientChantAudioManager;
import com.ancientarcana.client.camera.AncientCinematicCamera;
import com.ancientarcana.command.AncientResetCommand;
import com.ancientarcana.data.VoiceProfile;
import com.ancientarcana.network.packet.PlayChantAudioPacket;
import com.ancientarcana.network.packet.SyncCinematicCameraPacket;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.capabilities.magic.SyncedSpellData;
import io.redspace.ironsspellbooks.player.ClientMagicData;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public class ClientPacketHandler {

    public static void handleSyncVoice(VoiceProfile profile) {
        ClientAncientState.setVoiceProfile(profile);
    }

    public static void handleVeilbreakerState(
            boolean remove,
            int zoneEntityId,
            double x, double y, double z,
            float radius,
            int ageTicks,
            int durationTicks,
            int remainingTicks,
            List<Integer> entityIds,
            List<BlockPos> blocks) {
        if (remove) {
            VeilbreakerClientState.removeZone(zoneEntityId);
        } else {
            VeilbreakerClientState.updateZone(zoneEntityId, x, y, z, radius, ageTicks, durationTicks, remainingTicks, entityIds, blocks);
        }
    }

    public static void handleCursedDomain(boolean remove, UUID domainId, double cx, double cy, double cz, float radius) {
        if (remove) {
            CursedDomainClientState.close(domainId);
        } else {
            CursedDomainClientState.open(domainId, cx, cy, cz, radius);
        }
    }

    public static void handleDivineSky(boolean active) {
        ClientAncientState.setDivineStormActive(active);
    }

    public static void handleResetLearnedSpells(List<String> spellIds) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || spellIds == null || spellIds.isEmpty()) {
            return;
        }
        SyncedSpellData synced = ClientMagicData.getSyncedSpellData(mc.player);
        if (synced == null) {
            return;
        }
        for (String id : spellIds) {
            AbstractSpell spell = SpellRegistry.getSpell(id);
            if (spell != null && spell != SpellRegistry.none()) {
                AncientResetCommand.removeSpellFromSyncedData(synced, spell);
            }
        }
    }

    public static void handleRitualLock(boolean locked, double x, double y, double z) {
        ClientAncientState.setRitualLocked(locked, x, y, z);
        if (locked) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen != null) {
                mc.setScreen(null);
            }
        }
    }

    public static void handleChantAudio(int entityId, ResourceLocation soundId, float volume, int mode) {
        switch (mode) {
            case PlayChantAudioPacket.MODE_STOP_ALL -> AncientChantAudioManager.stopForEntity(entityId);
            case PlayChantAudioPacket.MODE_FADE_AMBIENT_ONLY -> AncientChantAudioManager.fadeAmbientForEntity(entityId);
            case PlayChantAudioPacket.MODE_PLAY_WITH_AMBIENT -> AncientChantAudioManager.playForEntity(entityId, soundId, volume, true, false);
            case PlayChantAudioPacket.MODE_START_AMBIENT_ONLY -> AncientChantAudioManager.startCastAmbientForEntity(entityId);
            case PlayChantAudioPacket.MODE_PLAY_SHOUT -> AncientChantAudioManager.playForEntity(entityId, soundId, volume, false, true);
            case PlayChantAudioPacket.MODE_IMPACT_BANG -> AncientChantAudioManager.playImpactBangForLocalCaster();
            default -> AncientChantAudioManager.playForEntity(entityId, soundId, volume, false, false);
        }
    }

    public static void handleSyncForgeState(
            boolean active,
            boolean readyToClaim,
            int ticksRemaining,
            int totalTicks,
            String label,
            @Nullable ResourceLocation firstIcon,
            @Nullable ResourceLocation secondIcon) {
        ClientAncientState.updateForgeState(active, readyToClaim, ticksRemaining, totalTicks, label, firstIcon, secondIcon);
        AncientChantAudioManager.syncForgemasterMusic(active && !readyToClaim && ticksRemaining > 0);
    }

    public static void handleCinematicCamera(int action, int targetEntityId, int durationTicks, float sceneScale, int impactDurationTicks) {
        if (action == SyncCinematicCameraPacket.ACTION_START) {
            AncientCinematicCamera.start(targetEntityId, durationTicks, sceneScale, impactDurationTicks);
        } else if (action == SyncCinematicCameraPacket.ACTION_IMPACT) {
            AncientCinematicCamera.triggerImpact();
        } else {
            AncientCinematicCamera.stop();
        }
    }
}
