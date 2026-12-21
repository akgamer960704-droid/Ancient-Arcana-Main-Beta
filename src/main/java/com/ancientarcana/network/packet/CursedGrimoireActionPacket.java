package com.ancientarcana.network.packet;

import com.ancientarcana.entity.CursedAncientGrimoireEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class CursedGrimoireActionPacket {
    public static final int ACTION_TURN_PAGE = 0;
    public static final int ACTION_LEARN_SPELL = 1;

    private final int entityId;
    private final int action;
    private final int delta;
    private final String spellId;

    public CursedGrimoireActionPacket(int entityId, int action, int delta, String spellId) {
        this.entityId = entityId;
        this.action = action;
        this.delta = delta;
        this.spellId = spellId != null ? spellId : "";
    }

    public static CursedGrimoireActionPacket pageTurn(int entityId, int delta) {
        return new CursedGrimoireActionPacket(entityId, ACTION_TURN_PAGE, delta, "");
    }

    public static CursedGrimoireActionPacket learnSpell(int entityId, String spellId) {
        return new CursedGrimoireActionPacket(entityId, ACTION_LEARN_SPELL, 0, spellId);
    }

    public static void encode(CursedGrimoireActionPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.entityId);
        buf.writeByte(msg.action);
        buf.writeInt(msg.delta);
        buf.writeUtf(msg.spellId);
    }

    public static CursedGrimoireActionPacket decode(FriendlyByteBuf buf) {
        return new CursedGrimoireActionPacket(buf.readInt(), buf.readByte(), buf.readInt(), buf.readUtf());
    }

    public static void handle(CursedGrimoireActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) {
            ctx.get().setPacketHandled(true);
            return;
        }
        ctx.get().enqueueWork(() -> {
            Entity entity = player.serverLevel().getEntity(msg.entityId);
            if (entity instanceof CursedAncientGrimoireEntity cursed) {
                if (msg.action == ACTION_TURN_PAGE) {
                    cursed.requestPageTurn(player, msg.delta);
                } else if (msg.action == ACTION_LEARN_SPELL) {
                    cursed.attemptLearnSpell(player, msg.spellId);
                }
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
