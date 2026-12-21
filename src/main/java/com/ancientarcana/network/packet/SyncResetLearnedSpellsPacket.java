package com.ancientarcana.network.packet;

import com.ancientarcana.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class SyncResetLearnedSpellsPacket {
    private final List<String> spellIds;

    public SyncResetLearnedSpellsPacket(List<String> spellIds) {
        this.spellIds = spellIds == null ? List.of() : List.copyOf(spellIds);
    }

    public static void encode(SyncResetLearnedSpellsPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.spellIds.size());
        for (String id : msg.spellIds) {
            buf.writeUtf(id);
        }
    }

    public static SyncResetLearnedSpellsPacket decode(FriendlyByteBuf buf) {
        int count = Math.max(0, Math.min(256, buf.readVarInt()));
        List<String> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(buf.readUtf());
        }
        return new SyncResetLearnedSpellsPacket(ids);
    }

    public static void handle(SyncResetLearnedSpellsPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        ClientPacketHandler.handleResetLearnedSpells(msg.spellIds))
        );
        ctx.get().setPacketHandled(true);
    }
}
