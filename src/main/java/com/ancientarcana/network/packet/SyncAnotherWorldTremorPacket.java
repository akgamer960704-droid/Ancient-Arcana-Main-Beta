package com.ancientarcana.network.packet;

import com.ancientarcana.client.AnotherWorldClientEvents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncAnotherWorldTremorPacket {
    private final float intensity;
    private final int durationTicks;

    public SyncAnotherWorldTremorPacket(float intensity, int durationTicks) {
        this.intensity = intensity;
        this.durationTicks = durationTicks;
    }

    public static void encode(SyncAnotherWorldTremorPacket msg, FriendlyByteBuf buf) {
        buf.writeFloat(msg.intensity);
        buf.writeInt(msg.durationTicks);
    }

    public static SyncAnotherWorldTremorPacket decode(FriendlyByteBuf buf) {
        return new SyncAnotherWorldTremorPacket(buf.readFloat(), buf.readInt());
    }

    public static void handle(SyncAnotherWorldTremorPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        AnotherWorldClientEvents.triggerTremor(msg.intensity, msg.durationTicks))
        );
        ctx.get().setPacketHandled(true);
    }
}
