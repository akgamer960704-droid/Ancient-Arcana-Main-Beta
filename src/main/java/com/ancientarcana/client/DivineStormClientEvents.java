package com.ancientarcana.client;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.registry.ModEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Darkens horizon fog to match the brooding night-like thunderstorm clouds during Divine Judgement.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class DivineStormClientEvents {

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (!ClientAncientState.isDivineStormActive()) {
            return;
        }
        Player player = Minecraft.getInstance().player;
        if (player != null && player.hasEffect(ModEffects.SACRED_DAZE.get())) {
            return;
        }
        event.setRed(0.045F);
        event.setGreen(0.055F);
        event.setBlue(0.105F);
    }
}
