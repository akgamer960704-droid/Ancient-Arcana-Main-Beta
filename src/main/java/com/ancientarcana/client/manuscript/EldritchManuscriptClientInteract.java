package com.ancientarcana.client.manuscript;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.EldritchManuscriptEntity;
import com.ancientarcana.network.ModNetwork;
import com.ancientarcana.network.packet.EldritchManuscriptActionPacket;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.client.Minecraft;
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

/**
 * Handles direct in-world crosshair interaction with open 3D Eldritch Manuscripts:
 * - Main Spiral View:
 *     * Right-Click the Center Eye icon to cycle to the next set of Eldritch spells (whenever > 6 spells exist)
 *     * Mouse Scroll also cycles spell pages smoothly if > 6 spells exist
 *     * Right-Click any spell sketch medallion to trigger the Eldritch reveal burst & inspect that spell
 * - Spell Detail View:
 *     * Right-Click Press to Learn to absorb the Eldritch spell and dissolve the manuscript
 * - Shift + Right-Click rolls the scroll closed so reopening returns to the full spiral list.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class EldritchManuscriptClientInteract {
    private static EldritchManuscriptHitbox.ScrollHit currentHit = EldritchManuscriptHitbox.ScrollHit.EMPTY;
    private static int clickCooldown = 0;

    public static EldritchManuscriptHitbox.ScrollHit getCurrentHit() {
        return currentHit;
    }

    public static void reset() {
        currentHit = EldritchManuscriptHitbox.ScrollHit.EMPTY;
        clickCooldown = 0;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || mc.player.isShiftKeyDown()) {
            return;
        }
        if (currentHit.type() == EldritchManuscriptHitbox.HitType.NONE) {
            return;
        }
        if (!(mc.level.getEntity(currentHit.entityId()) instanceof EldritchManuscriptEntity manuscript)
                || manuscript.hasSelectedSpell()
                || !manuscript.hasMultiplePages()) {
            return;
        }
        double scroll = event.getScrollDelta();
        if (Math.abs(scroll) > 0.01D) {
            event.setCanceled(true);
            if (clickCooldown <= 0) {
                int delta = scroll < 0 ? 1 : -1;
                ModNetwork.sendToServer(EldritchManuscriptActionPacket.scrollSpiral(currentHit.entityId(), delta));
                clickCooldown = 6;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteractionTriggered(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || mc.player.isShiftKeyDown()) {
            return;
        }
        if (currentHit.type() == EldritchManuscriptHitbox.HitType.NONE) {
            return;
        }

        event.setSwingHand(false);
        event.setCanceled(true);

        if (clickCooldown > 0) {
            return;
        }
        if (!(mc.level.getEntity(currentHit.entityId()) instanceof EldritchManuscriptEntity manuscript)) {
            return;
        }

        if (currentHit.type() == EldritchManuscriptHitbox.HitType.CENTER_EYE) {
            if (manuscript.hasMultiplePages()) {
                ModNetwork.sendToServer(EldritchManuscriptActionPacket.scrollSpiral(manuscript.getId(), 1));
                clickCooldown = 8;
            }
        } else if (currentHit.type() == EldritchManuscriptHitbox.HitType.SPIRAL_SLOT) {
            AbstractSpell spell = manuscript.getSpellAtSpiralSlot(currentHit.slotIndex());
            if (spell != null) {
                ModNetwork.sendToServer(EldritchManuscriptActionPacket.selectSpell(manuscript.getId(), spell.getSpellId()));
                clickCooldown = 10;
            }
        } else if (currentHit.type() == EldritchManuscriptHitbox.HitType.LEARN_BUTTON) {
            String sid = manuscript.getSelectedSpellId();
            if (!sid.isEmpty()) {
                ModNetwork.sendToServer(EldritchManuscriptActionPacket.learnSpell(manuscript.getId(), sid));
                clickCooldown = 12;
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (clickCooldown > 0) {
            clickCooldown--;
        }

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.screen != null) {
            reset();
            return;
        }

        Vec3 eyePos = player.getEyePosition(1.0F);
        Vec3 lookDir = player.getViewVector(1.0F);
        AABB search = player.getBoundingBox().inflate(7.0D);
        List<EldritchManuscriptEntity> scrolls = mc.level.getEntitiesOfClass(EldritchManuscriptEntity.class, search);

        EldritchManuscriptHitbox.ScrollHit bestHit = EldritchManuscriptHitbox.ScrollHit.EMPTY;
        for (EldritchManuscriptEntity scroll : scrolls) {
            if (scroll.getScrollState() != EldritchManuscriptEntity.STATE_OPEN) {
                continue;
            }
            EldritchManuscriptHitbox.ScrollHit hit = EldritchManuscriptHitbox.raycast(scroll, eyePos, lookDir, 6.5D);
            if (hit.type() != EldritchManuscriptHitbox.HitType.NONE && hit.distance() < bestHit.distance()) {
                bestHit = hit;
            }
        }
        currentHit = bestHit;
    }
}
