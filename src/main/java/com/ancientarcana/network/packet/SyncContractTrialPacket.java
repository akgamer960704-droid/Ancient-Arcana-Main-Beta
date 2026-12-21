package com.ancientarcana.network.packet;

import com.ancientarcana.client.ContractTrialClientState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncContractTrialPacket {
    public static final int ACTION_END = 0;
    public static final int ACTION_START = 1;
    public static final int ACTION_FADE = 2;

    private final int action;
    private final int mobEntityId;
    private final float alpha;
    private final boolean glowing;
    private final BlockPos arenaCenter;
    private final int arenaHalf;

    public SyncContractTrialPacket(int action, int mobEntityId, float alpha, boolean glowing, BlockPos arenaCenter, int arenaHalf) {
        this.action = action;
        this.mobEntityId = mobEntityId;
        this.alpha = alpha;
        this.glowing = glowing;
        this.arenaCenter = arenaCenter;
        this.arenaHalf = arenaHalf;
    }

    public static SyncContractTrialPacket start(int mobEntityId, float alpha, BlockPos center, int half) {
        return new SyncContractTrialPacket(ACTION_START, mobEntityId, alpha, true, center, half);
    }

    public static SyncContractTrialPacket fade(int mobEntityId, float alpha, boolean glowing) {
        return new SyncContractTrialPacket(ACTION_FADE, mobEntityId, alpha, glowing, BlockPos.ZERO, 250);
    }

    public static SyncContractTrialPacket end() {
        return new SyncContractTrialPacket(ACTION_END, -1, 1.0F, false, BlockPos.ZERO, 250);
    }

    public static void encode(SyncContractTrialPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.action);
        buf.writeInt(msg.mobEntityId);
        buf.writeFloat(msg.alpha);
        buf.writeBoolean(msg.glowing);
        buf.writeBlockPos(msg.arenaCenter);
        buf.writeInt(msg.arenaHalf);
    }

    public static SyncContractTrialPacket decode(FriendlyByteBuf buf) {
        return new SyncContractTrialPacket(buf.readByte(), buf.readInt(), buf.readFloat(), buf.readBoolean(), buf.readBlockPos(), buf.readInt());
    }

    public static void handle(SyncContractTrialPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                    if (msg.action == ACTION_END) {
                        ContractTrialClientState.clear();
                    } else if (msg.action == ACTION_START) {
                        ContractTrialClientState.startTrial(msg.mobEntityId, msg.alpha, msg.arenaCenter, msg.arenaHalf);
                    } else if (msg.action == ACTION_FADE) {
                        ContractTrialClientState.updateMobAlpha(msg.mobEntityId, msg.alpha);
                    }
                })
        );
        ctx.get().setPacketHandled(true);
    }
}
