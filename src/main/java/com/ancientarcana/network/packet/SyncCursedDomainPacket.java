package com.ancientarcana.network.packet;

import com.ancientarcana.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public class SyncCursedDomainPacket {
    private final boolean remove;
    private final UUID domainId;
    private final double cx, cy, cz;
    private final float radius;

    public SyncCursedDomainPacket(boolean remove, UUID domainId, double cx, double cy, double cz, float radius) {
        this.remove = remove;
        this.domainId = domainId;
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
        this.radius = radius;
    }

    public static SyncCursedDomainPacket open(UUID domainId, double cx, double cy, double cz, float radius) {
        return new SyncCursedDomainPacket(false, domainId, cx, cy, cz, radius);
    }

    public static SyncCursedDomainPacket close(UUID domainId) {
        return new SyncCursedDomainPacket(true, domainId, 0.0D, 0.0D, 0.0D, 0.0F);
    }

    public static void encode(SyncCursedDomainPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.remove);
        buf.writeUUID(msg.domainId);
        if (!msg.remove) {
            buf.writeDouble(msg.cx);
            buf.writeDouble(msg.cy);
            buf.writeDouble(msg.cz);
            buf.writeFloat(msg.radius);
        }
    }

    public static SyncCursedDomainPacket decode(FriendlyByteBuf buf) {
        boolean remove = buf.readBoolean();
        UUID id = buf.readUUID();
        if (remove) {
            return close(id);
        }
        return open(id, buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat());
    }

    public static void handle(SyncCursedDomainPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        ClientPacketHandler.handleCursedDomain(msg.remove, msg.domainId, msg.cx, msg.cy, msg.cz, msg.radius))
        );
        ctx.get().setPacketHandled(true);
    }
}
