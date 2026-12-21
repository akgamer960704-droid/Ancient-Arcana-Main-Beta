package com.ancientarcana.client;

import com.ancientarcana.AncientArcana;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class AnotherWorldClientEvents {
    private static float tremorIntensity = 0.0F;
    private static int tremorTicks = 0;
    private static int tremorMaxTicks = 1;

    public static void triggerTremor(float intensity, int durationTicks) {
        tremorIntensity = Math.max(tremorIntensity, intensity);
        tremorTicks = Math.max(tremorTicks, durationTicks);
        tremorMaxTicks = Math.max(1, tremorTicks);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (tremorTicks > 0) {
            tremorTicks--;
            if (tremorTicks == 0) {
                tremorIntensity = 0.0F;
            }
        }
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (tremorTicks <= 0 || tremorIntensity <= 0.001F) {
            return;
        }
        float fade = Mth.clamp(tremorTicks / (float) tremorMaxTicks, 0.0F, 1.0F);
        float amp = tremorIntensity * fade;
        double t = (tremorMaxTicks - tremorTicks) + event.getPartialTick();
        float yawJitter = (float) (Math.sin(t * 2.9D) * 1.45D * amp);
        float pitchJitter = (float) (Math.cos(t * 3.7D) * 1.15D * amp);
        float rollJitter = (float) (Math.sin(t * 4.3D + 1.2D) * 1.85D * amp);
        event.setYaw(event.getYaw() + yawJitter);
        event.setPitch(event.getPitch() + pitchJitter);
        event.setRoll(event.getRoll() + rollJitter);
    }
}
