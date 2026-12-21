package com.ancientarcana.network.packet;

import com.ancientarcana.client.ClientPacketHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

public class SyncVeilbreakerStatePacket {
    private final boolean remove;
    private final int zoneEntityId;
    private final double x, y, z;
    private final float radius;
    private final int ageTicks;
    private final int durationTicks;
    private final int remainingTicks;
    private final List<Integer> glowingEntityIds;
    private final List<BlockPos> glowingBlocks;

    public SyncVeilbreakerStatePacket(
            boolean remove,
            int zoneEntityId,
            double x, double y, double z,
            float radius,
            int ageTicks,
            int durationTicks,
            int remainingTicks,
            List<Integer> glowingEntityIds,
            List<BlockPos> glowingBlocks) {
        this.remove = remove;
        this.zoneEntityId = zoneEntityId;
        this.x = x;
        this.y = y;
        this.z = z;
        this.radius = radius;
        this.ageTicks = ageTicks;
        this.durationTicks = durationTicks;
        this.remainingTicks = remainingTicks;
        this.glowingEntityIds = glowingEntityIds;
        this.glowingBlocks = glowingBlocks;
    }

    public static SyncVeilbreakerStatePacket update(
            int zoneEntityId,
            double x, double y, double z,
            float radius,
            int ageTicks,
            int durationTicks,
            int remainingTicks,
            Collection<Integer> entityIds,
            Collection<BlockPos> blocks) {
        return new SyncVeilbreakerStatePacket(
                false, zoneEntityId, x, y, z, radius, ageTicks, durationTicks, remainingTicks,
                new ArrayList<>(entityIds), new ArrayList<>(blocks)
        );
    }

    public static SyncVeilbreakerStatePacket remove(int zoneEntityId) {
        return new SyncVeilbreakerStatePacket(
                true, zoneEntityId, 0.0D, 0.0D, 0.0D, 0.0F, 0, 1, 0, List.of(), List.of()
        );
    }

    public static void encode(SyncVeilbreakerStatePacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.remove);
        buf.writeVarInt(msg.zoneEntityId);
        if (msg.remove) {
            return;
        }
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeFloat(msg.radius);
        buf.writeVarInt(msg.ageTicks);
        buf.writeVarInt(msg.durationTicks);
        buf.writeVarInt(msg.remainingTicks);

        int eCount = Math.min(512, msg.glowingEntityIds.size());
        buf.writeVarInt(eCount);
        for (int i = 0; i < eCount; i++) {
            buf.writeVarInt(msg.glowingEntityIds.get(i));
        }

        int bCount = Math.min(512, msg.glowingBlocks.size());
        buf.writeVarInt(bCount);
        for (int i = 0; i < bCount; i++) {
            buf.writeBlockPos(msg.glowingBlocks.get(i));
        }
    }

    public static SyncVeilbreakerStatePacket decode(FriendlyByteBuf buf) {
        boolean remove = buf.readBoolean();
        int id = buf.readVarInt();
        if (remove) {
            return remove(id);
        }
        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();
        float radius = buf.readFloat();
        int age = buf.readVarInt();
        int dur = buf.readVarInt();
        int rem = buf.readVarInt();

        int eCount = Math.max(0, Math.min(512, buf.readVarInt()));
        List<Integer> eIds = new ArrayList<>(eCount);
        for (int i = 0; i < eCount; i++) {
            eIds.add(buf.readVarInt());
        }

        int bCount = Math.max(0, Math.min(512, buf.readVarInt()));
        List<BlockPos> bList = new ArrayList<>(bCount);
        for (int i = 0; i < bCount; i++) {
            bList.add(buf.readBlockPos());
        }
        return new SyncVeilbreakerStatePacket(false, id, x, y, z, radius, age, dur, rem, eIds, bList);
    }

    public static void handle(SyncVeilbreakerStatePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        ClientPacketHandler.handleVeilbreakerState(
                                msg.remove, msg.zoneEntityId, msg.x, msg.y, msg.z, msg.radius,
                                msg.ageTicks, msg.durationTicks, msg.remainingTicks,
                                msg.glowingEntityIds, msg.glowingBlocks))
        );
        ctx.get().setPacketHandled(true);
    }
}
