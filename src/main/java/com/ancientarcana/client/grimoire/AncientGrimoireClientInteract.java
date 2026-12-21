package com.ancientarcana.client.grimoire;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.AncientGrimoireEntity;
import com.ancientarcana.entity.CursedAncientGrimoireEntity;
import com.ancientarcana.item.AncientGrimoireItem;
import com.ancientarcana.item.CursedAncientGrimoireItem;
import com.ancientarcana.network.ModNetwork;
import com.ancientarcana.network.packet.CursedGrimoireActionPacket;
import com.ancientarcana.network.packet.GrimoirePageTurnPacket;
import com.ancientarcana.network.packet.LearnAncientSpellPacket;
import com.ancientarcana.util.AncientSpellHelper;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.player.ClientMagicData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class AncientGrimoireClientInteract {
    public static final int HOLD_TICKS_REQUIRED = 20; // 1.0 second

    private static AncientGrimoirePageHitbox.PageHit currentHit = AncientGrimoirePageHitbox.PageHit.EMPTY;
    private static boolean currentHitIsCursed = false;
    private static int holdingEntityId = -1;
    private static String holdingSpellId = "";
    private static int holdTicks = 0;
    private static boolean sentForCurrentPress = false;
    private static int pageTurnCooldown = 0;

    public static AncientGrimoirePageHitbox.PageHit getCurrentHit() {
        return currentHit;
    }

    public static float getHoldProgress(int entityId, String spellId) {
        if (holdingEntityId == entityId && holdingSpellId.equals(spellId) && holdTicks > 0) {
            return Math.min(1.0F, holdTicks / (float) HOLD_TICKS_REQUIRED);
        }
        return 0.0F;
    }

    public static void reset() {
        currentHit = AncientGrimoirePageHitbox.PageHit.EMPTY;
        currentHitIsCursed = false;
        holdingEntityId = -1;
        holdingSpellId = "";
        holdTicks = 0;
        sentForCurrentPress = false;
        pageTurnCooldown = 0;
    }

    private static void sendPageTurn(int entityId, boolean isCursed, int delta) {
        if (isCursed) {
            ModNetwork.sendToServer(CursedGrimoireActionPacket.pageTurn(entityId, delta));
        } else {
            ModNetwork.sendToServer(new GrimoirePageTurnPacket(entityId, delta));
        }
    }

    private static void sendLearnSpell(int entityId, boolean isCursed, String spellId) {
        if (isCursed) {
            ModNetwork.sendToServer(CursedGrimoireActionPacket.learnSpell(entityId, spellId));
        } else {
            ModNetwork.sendToServer(new LearnAncientSpellPacket(spellId, entityId));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || mc.player.isShiftKeyDown()) {
            return;
        }
        if (currentHit.type() == AncientGrimoirePageHitbox.HitType.NONE) {
            return;
        }
        double scroll = event.getScrollDelta();
        if (Math.abs(scroll) > 0.01D) {
            event.setCanceled(true);
            if (pageTurnCooldown <= 0) {
                int delta = scroll < 0 ? 1 : -1;
                sendPageTurn(currentHit.entityId(), currentHitIsCursed, delta);
                pageTurnCooldown = 6;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || mc.player.isShiftKeyDown()) {
            return;
        }
        if (currentHit.type() == AncientGrimoirePageHitbox.HitType.NONE) {
            return;
        }
        if (currentHit.type() == AncientGrimoirePageHitbox.HitType.CORNER_PREV
                || currentHit.type() == AncientGrimoirePageHitbox.HitType.CORNER_NEXT) {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (pageTurnCooldown <= 0) {
                int delta = (currentHit.type() == AncientGrimoirePageHitbox.HitType.CORNER_NEXT) ? 1 : -1;
                sendPageTurn(currentHit.entityId(), currentHitIsCursed, delta);
                pageTurnCooldown = 8;
            }
        } else if (currentHit.type() == AncientGrimoirePageHitbox.HitType.SPELL) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.screen != null) {
            reset();
            return;
        }
        if (pageTurnCooldown > 0) {
            pageTurnCooldown--;
        }

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        AABB search = player.getBoundingBox().inflate(6.5D);

        AncientGrimoirePageHitbox.PageHit best = AncientGrimoirePageHitbox.PageHit.EMPTY;
        boolean bestIsCursed = false;

        List<AncientGrimoireEntity> books = mc.level.getEntitiesOfClass(
                AncientGrimoireEntity.class, search,
                b -> b.isAlive() && b.getBookState() == AncientGrimoireEntity.STATE_OPEN
        );
        for (AncientGrimoireEntity book : books) {
            AncientGrimoirePageHitbox.PageHit hit = AncientGrimoirePageHitbox.raycast(book, eye, look, 5.5D);
            if (hit.type() != AncientGrimoirePageHitbox.HitType.NONE && hit.distance() < best.distance()) {
                best = hit;
                bestIsCursed = false;
            }
        }

        List<CursedAncientGrimoireEntity> cursedBooks = mc.level.getEntitiesOfClass(
                CursedAncientGrimoireEntity.class, search,
                b -> b.isAlive() && b.getBookState() == CursedAncientGrimoireEntity.STATE_OPEN
        );
        for (CursedAncientGrimoireEntity book : cursedBooks) {
            AncientGrimoirePageHitbox.PageHit hit = AncientGrimoirePageHitbox.raycast(book, eye, look, 5.5D);
            if (hit.type() != AncientGrimoirePageHitbox.HitType.NONE && hit.distance() < best.distance()) {
                best = hit;
                bestIsCursed = true;
            }
        }

        currentHit = best;
        currentHitIsCursed = bestIsCursed;

        boolean rightHeld = mc.options.keyUse.isDown() && !player.isShiftKeyDown();
        if (!rightHeld) {
            holdingEntityId = -1;
            holdingSpellId = "";
            holdTicks = 0;
            sentForCurrentPress = false;
            return;
        }

        if (best.type() != AncientGrimoirePageHitbox.HitType.SPELL) {
            holdingEntityId = -1;
            holdingSpellId = "";
            holdTicks = 0;
            return;
        }

        AbstractSpell spell = bestIsCursed
                ? CursedAncientGrimoireEntity.resolveSpellForPage(best.pageNumber())
                : AncientGrimoireEntity.resolveSpellForPage(best.pageNumber());
        if (spell == null) {
            holdTicks = 0;
            return;
        }

        if (bestIsCursed && AncientSpellHelper.isForgemasterSpell(spell)
                && !AncientSpellHelper.hasLearnedAllPrerequisiteCursedSpells(player)) {
            if (!sentForCurrentPress) {
                player.displayClientMessage(
                        Component.translatable("message.ancient_arcana.forgemaster_locked_cursed").withStyle(ChatFormatting.DARK_RED),
                        true
                );
                sentForCurrentPress = true;
            }
            holdTicks = 0;
            return;
        }

        if (AncientSpellHelper.isSpellLearned(player, spell)) {
            if (!sentForCurrentPress) {
                player.displayClientMessage(
                        Component.translatable("message.ancient_arcana.already_learned", spell.getDisplayName(player))
                                .withStyle(ChatFormatting.GOLD),
                        true
                );
                sentForCurrentPress = true;
            }
            holdTicks = 0;
            return;
        }

        int reqMana = bestIsCursed ? CursedAncientGrimoireItem.REQUIRED_MANA : AncientGrimoireItem.REQUIRED_MANA;
        if (!player.getAbilities().instabuild) {
            double maxMana = player.getAttributeValue(AttributeRegistry.MAX_MANA.get());
            float currentMana = ClientMagicData.getPlayerMana();
            if (maxMana < reqMana || currentMana < reqMana) {
                if (!sentForCurrentPress) {
                    String msgKey = bestIsCursed
                            ? "message.ancient_arcana.cursed_grimoire_requires_mana"
                            : "message.ancient_arcana.grimoire_requires_mana";
                    player.displayClientMessage(
                            Component.translatable(msgKey, reqMana).withStyle(ChatFormatting.RED),
                            true
                    );
                    sentForCurrentPress = true;
                }
                holdTicks = 0;
                return;
            }
        }

        String sid = spell.getSpellId();
        if (holdingEntityId != best.entityId() || !holdingSpellId.equals(sid)) {
            holdingEntityId = best.entityId();
            holdingSpellId = sid;
            holdTicks = 0;
        }

        if (sentForCurrentPress) {
            return;
        }

        holdTicks++;
        if (holdTicks % 5 == 0 && holdTicks < HOLD_TICKS_REQUIRED) {
            player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.45F, 0.85F + (holdTicks / (float) HOLD_TICKS_REQUIRED) * 0.65F);
        }

        if (holdTicks >= HOLD_TICKS_REQUIRED) {
            sentForCurrentPress = true;
            sendLearnSpell(best.entityId(), bestIsCursed, sid);
            holdTicks = 0;
        }
    }
}
