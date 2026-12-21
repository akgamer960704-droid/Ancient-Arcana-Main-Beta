package com.ancientarcana.network.packet;

import com.ancientarcana.entity.EldritchManuscriptEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class EldritchManuscriptActionPacket {
    public static final int ACTION_SELECT_SPELL = 0;
    public static final int ACTION_LEARN_SPELL = 1;
    public static final int ACTION_SCROLL_OFFSET = 2;

    private final int entityId;
    private final int action;
    private final String spellId;
    private final int delta;

    public EldritchManuscriptActionPacket(int entityId, int action, String spellId, int delta) {
        this.entityId = entityId;
        this.action = action;
        this.spellId = spellId != null ? spellId : "";
        this.delta = delta;
    }

    public static EldritchManuscriptActionPacket selectSpell(int entityId, String spellId) {
        return new EldritchManuscriptActionPacket(entityId, ACTION_SELECT_SPELL, spellId, 0);
    }

    public static EldritchManuscriptActionPacket learnSpell(int entityId, String spellId) {
        return new EldritchManuscriptActionPacket(entityId, ACTION_LEARN_SPELL, spellId, 0);
    }

    public static EldritchManuscriptActionPacket scrollSpiral(int entityId, int delta) {
        return new EldritchManuscriptActionPacket(entityId, ACTION_SCROLL_OFFSET, "", delta);
    }

    public static void encode(EldritchManuscriptActionPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.entityId);
        buf.writeInt(msg.action);
        buf.writeUtf(msg.spellId, 128);
        buf.writeInt(msg.delta);
    }

    public static EldritchManuscriptActionPacket decode(FriendlyByteBuf buf) {
        return new EldritchManuscriptActionPacket(
                buf.readInt(),
                buf.readInt(),
                buf.readUtf(128),
                buf.readInt()
        );
    }

    public static void handle(EldritchManuscriptActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) {
                return;
            }
            Entity entity = player.level().getEntity(msg.entityId);
            if (!(entity instanceof EldritchManuscriptEntity manuscript)) {
                return;
            }
            switch (msg.action) {
                case ACTION_SELECT_SPELL -> manuscript.selectSpell(player, msg.spellId);
                case ACTION_LEARN_SPELL -> manuscript.attemptLearnSpell(player, msg.spellId);
                case ACTION_SCROLL_OFFSET -> manuscript.adjustSpiralOffset(player, msg.delta);
                default -> {}
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
