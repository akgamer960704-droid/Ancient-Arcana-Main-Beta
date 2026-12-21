package com.ancientarcana.network.packet;

import com.ancientarcana.client.AncientShearsClientAnim;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncShearsAnimPacket {
    public static final int ACTION_SNIP = 1;
    public static final int ACTION_STOP_BOSS_MUSIC = 2;

    private final int action;
    private final int playerEntityId;

    public SyncShearsAnimPacket(int action, int playerEntityId) {
        this.action = action;
        this.playerEntityId = playerEntityId;
    }

    public static SyncShearsAnimPacket snip(int playerEntityId) {
        return new SyncShearsAnimPacket(ACTION_SNIP, playerEntityId);
    }

    public static SyncShearsAnimPacket stopBossMusic() {
        return new SyncShearsAnimPacket(ACTION_STOP_BOSS_MUSIC, -1);
    }

    public static void encode(SyncShearsAnimPacket msg, FriendlyByteBuf buf) {
        buf.writeByte(msg.action);
        buf.writeInt(msg.playerEntityId);
    }

    public static SyncShearsAnimPacket decode(FriendlyByteBuf buf) {
        return new SyncShearsAnimPacket(buf.readByte(), buf.readInt());
    }

    public static void handle(SyncShearsAnimPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                    if (msg.action == ACTION_SNIP) {
                        AncientShearsClientAnim.playTwoHandedSnip(msg.playerEntityId);
                    } else if (msg.action == ACTION_STOP_BOSS_MUSIC) {
                        AncientShearsClientAnim.stopActiveBossMusic();
                    }
                })
        );
        ctx.get().setPacketHandled(true);
    }
}
