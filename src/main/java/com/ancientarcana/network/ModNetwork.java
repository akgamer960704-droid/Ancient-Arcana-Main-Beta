package com.ancientarcana.network;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.network.packet.CursedGrimoireActionPacket;
import com.ancientarcana.network.packet.EldritchManuscriptActionPacket;
import com.ancientarcana.network.packet.GrimoirePageTurnPacket;
import com.ancientarcana.network.packet.LearnAncientSpellPacket;
import com.ancientarcana.network.packet.PlayChantAudioPacket;
import com.ancientarcana.network.packet.SyncAnotherWorldTremorPacket;
import com.ancientarcana.network.packet.SyncCinematicCameraPacket;
import com.ancientarcana.network.packet.SyncContractTrialPacket;
import com.ancientarcana.network.packet.SyncCursedDomainPacket;
import com.ancientarcana.network.packet.SyncDivineSkyPacket;
import com.ancientarcana.network.packet.SyncForgeStatePacket;
import com.ancientarcana.network.packet.SyncResetLearnedSpellsPacket;
import com.ancientarcana.network.packet.SyncRitualLockPacket;
import com.ancientarcana.network.packet.SyncShearsAnimPacket;
import com.ancientarcana.network.packet.SyncVeilbreakerStatePacket;
import com.ancientarcana.network.packet.SyncVoiceProfilePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public class ModNetwork {
    private static final String PROTOCOL_VERSION = "7";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            AncientArcana.id("main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static int packetId = 0;

    private static int nextId() {
        return packetId++;
    }

    public static void register() {
        CHANNEL.messageBuilder(LearnAncientSpellPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .encoder(LearnAncientSpellPacket::encode)
                .decoder(LearnAncientSpellPacket::decode)
                .consumerMainThread(LearnAncientSpellPacket::handle)
                .add();

        CHANNEL.messageBuilder(GrimoirePageTurnPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .encoder(GrimoirePageTurnPacket::encode)
                .decoder(GrimoirePageTurnPacket::decode)
                .consumerMainThread(GrimoirePageTurnPacket::handle)
                .add();

        CHANNEL.messageBuilder(CursedGrimoireActionPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .encoder(CursedGrimoireActionPacket::encode)
                .decoder(CursedGrimoireActionPacket::decode)
                .consumerMainThread(CursedGrimoireActionPacket::handle)
                .add();

        CHANNEL.messageBuilder(EldritchManuscriptActionPacket.class, nextId(), NetworkDirection.PLAY_TO_SERVER)
                .encoder(EldritchManuscriptActionPacket::encode)
                .decoder(EldritchManuscriptActionPacket::decode)
                .consumerMainThread(EldritchManuscriptActionPacket::handle)
                .add();

        CHANNEL.messageBuilder(SyncRitualLockPacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncRitualLockPacket::encode)
                .decoder(SyncRitualLockPacket::decode)
                .consumerMainThread(SyncRitualLockPacket::handle)
                .add();

        CHANNEL.messageBuilder(SyncVoiceProfilePacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncVoiceProfilePacket::encode)
                .decoder(SyncVoiceProfilePacket::decode)
                .consumerMainThread(SyncVoiceProfilePacket::handle)
                .add();

        CHANNEL.messageBuilder(PlayChantAudioPacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PlayChantAudioPacket::encode)
                .decoder(PlayChantAudioPacket::decode)
                .consumerMainThread(PlayChantAudioPacket::handle)
                .add();

        CHANNEL.messageBuilder(SyncForgeStatePacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncForgeStatePacket::encode)
                .decoder(SyncForgeStatePacket::decode)
                .consumerMainThread(SyncForgeStatePacket::handle)
                .add();

        CHANNEL.messageBuilder(SyncCinematicCameraPacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncCinematicCameraPacket::encode)
                .decoder(SyncCinematicCameraPacket::decode)
                .consumerMainThread(SyncCinematicCameraPacket::handle)
                .add();

        CHANNEL.messageBuilder(SyncDivineSkyPacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncDivineSkyPacket::encode)
                .decoder(SyncDivineSkyPacket::decode)
                .consumerMainThread(SyncDivineSkyPacket::handle)
                .add();

        CHANNEL.messageBuilder(SyncResetLearnedSpellsPacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncResetLearnedSpellsPacket::encode)
                .decoder(SyncResetLearnedSpellsPacket::decode)
                .consumerMainThread(SyncResetLearnedSpellsPacket::handle)
                .add();

        CHANNEL.messageBuilder(SyncVeilbreakerStatePacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncVeilbreakerStatePacket::encode)
                .decoder(SyncVeilbreakerStatePacket::decode)
                .consumerMainThread(SyncVeilbreakerStatePacket::handle)
                .add();

        CHANNEL.messageBuilder(SyncCursedDomainPacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncCursedDomainPacket::encode)
                .decoder(SyncCursedDomainPacket::decode)
                .consumerMainThread(SyncCursedDomainPacket::handle)
                .add();

        CHANNEL.messageBuilder(SyncShearsAnimPacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncShearsAnimPacket::encode)
                .decoder(SyncShearsAnimPacket::decode)
                .consumerMainThread(SyncShearsAnimPacket::handle)
                .add();

        CHANNEL.messageBuilder(SyncContractTrialPacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncContractTrialPacket::encode)
                .decoder(SyncContractTrialPacket::decode)
                .consumerMainThread(SyncContractTrialPacket::handle)
                .add();

        CHANNEL.messageBuilder(SyncAnotherWorldTremorPacket.class, nextId(), NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncAnotherWorldTremorPacket::encode)
                .decoder(SyncAnotherWorldTremorPacket::decode)
                .consumerMainThread(SyncAnotherWorldTremorPacket::handle)
                .add();
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }

    public static void sendToPlayer(ServerPlayer player, Object packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendToTrackingAndSelf(Entity entity, Object packet) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), packet);
    }

    public static void sendToDimension(ServerLevel level, Object packet) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), packet);
    }
}
