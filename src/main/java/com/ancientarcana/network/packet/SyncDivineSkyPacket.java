package com.ancientarcana.network.packet;

import com.ancientarcana.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncDivineSkyPacket {
    private final boolean active;

    public SyncDivineSkyPacket(boolean active) {
        this.active = active;
    }

    public static SyncDivineSkyPacket start() {
        return new SyncDivineSkyPacket(true);
    }

    public static SyncDivineSkyPacket stop() {
        return new SyncDivineSkyPacket(false);
    }

    public static void encode(SyncDivineSkyPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.active);
    }

    public static SyncDivineSkyPacket decode(FriendlyByteBuf buf) {
        return new SyncDivineSkyPacket(buf.readBoolean());
    }

    public static void handle(SyncDivineSkyPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        ClientPacketHandler.handleDivineSky(msg.active))
        );
        ctx.get().setPacketHandled(true);
    }
}
