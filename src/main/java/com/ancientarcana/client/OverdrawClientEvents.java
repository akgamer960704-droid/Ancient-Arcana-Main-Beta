package com.ancientarcana.client;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.registry.ModEffects;
import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-side mechanics for the Overdraw Passive Effect:
 * - Reverses player movement controls (forward/back & left/right inverted).
 * - Creates a shader-safe blurry/hazy arcane-exhaustion screen effect (close hazy fog + gentle swimming
 *   camera blur sway + layered translucent chromatic-crimson vignette) with 100% Embeddium/Oculus compatibility.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class OverdrawClientEvents {

    private static boolean isOverdrawnLocalPlayer() {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        return player != null
                && !player.getAbilities().instabuild
                && player.hasEffect(ModEffects.OVERDRAW.get());
    }

    /** Invert movement controls while Overdraw is active (unless locked by an active ritual or Sacred Daze). */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onMovementInput(MovementInputUpdateEvent event) {
        Player player = event.getEntity();
        if (player == null || player.getAbilities().instabuild || ClientAncientState.isRitualLocked()) {
            return;
        }
        if (player.hasEffect(ModEffects.SACRED_DAZE.get()) || !player.hasEffect(ModEffects.OVERDRAW.get())) {
            return;
        }
        Input input = event.getInput();
        input.forwardImpulse = -input.forwardImpulse;
        input.leftImpulse = -input.leftImpulse;
        boolean oldUp = input.up;
        boolean oldDown = input.down;
        boolean oldLeft = input.left;
        boolean oldRight = input.right;
        input.up = oldDown;
        input.down = oldUp;
        input.left = oldRight;
        input.right = oldLeft;
    }

    /** Soft hazy close-distance blur fog (skips if Sacred Daze fog is active). */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        if (!isOverdrawnLocalPlayer()) {
            return;
        }
        Player player = Minecraft.getInstance().player;
        if (player != null && player.hasEffect(ModEffects.SACRED_DAZE.get())) {
            return;
        }
        double t = (player.tickCount + event.getPartialTick()) * 0.08D;
        float pulse = (float) (Math.sin(t) * 1.4D);
        event.setNearPlaneDistance(2.2F);
        event.setFarPlaneDistance(16.5F + pulse);
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (!isOverdrawnLocalPlayer()) {
            return;
        }
        Player player = Minecraft.getInstance().player;
        if (player != null && player.hasEffect(ModEffects.SACRED_DAZE.get())) {
            return;
        }
        // Subtle desaturated violet-crimson exhaustion haze
        event.setRed(Mth.lerp(0.45F, event.getRed(), 0.42F));
        event.setGreen(Mth.lerp(0.45F, event.getGreen(), 0.28F));
        event.setBlue(Mth.lerp(0.45F, event.getBlue(), 0.46F));
    }

    /** Subtle woozy unfocused sway while Overdraw is active. */
    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!isOverdrawnLocalPlayer()) {
            return;
        }
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        double t = (player.tickCount + event.getPartialTick()) * 0.11D;
        event.setRoll(event.getRoll() + (float) (Math.sin(t) * 3.4D));
        event.setPitch(event.getPitch() + (float) (Math.cos(t * 1.3D) * 1.1D));
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (!isOverdrawnLocalPlayer()) {
            return;
        }
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        double t = (player.tickCount + event.getPartialTick()) * 0.09D;
        event.setFOV(event.getFOV() + Math.sin(t) * 3.2D);
    }

    /** Multi-layered soft translucent blur haze & crimson-violet exhaustion vignette across the viewport. */
    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.VIGNETTE.type()) {
            return;
        }
        if (!isOverdrawnLocalPlayer()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui) {
            return;
        }
        GuiGraphics gg = event.getGuiGraphics();
        int w = event.getWindow().getGuiScaledWidth();
        int h = event.getWindow().getGuiScaledHeight();

        float time = (player.tickCount + event.getPartialTick()) * 0.08F;
        float pulse = 0.82F + 0.18F * Mth.sin(time);

        // Full-screen translucent misty blur veil
        int veilAlpha = Math.round(46.0F * pulse);
        gg.fill(0, 0, w, h, (veilAlpha << 24) | 0x3A2038);

        // Soft layered border blur bands framing the screen edges
        int bands = 7;
        for (int i = 0; i < bands; i++) {
            float frac = 1.0F - (i / (float) bands);
            int alpha = Math.round(24.0F * frac * pulse);
            int col = (alpha << 24) | 0x4A122C;
            int padX = Math.round((w * 0.022F) * (i + 1));
            int padY = Math.round((h * 0.028F) * (i + 1));
            // Top, Bottom, Left, Right feathered strips
            gg.fill(0, 0, w, padY, col);
            gg.fill(0, h - padY, w, h, col);
            gg.fill(0, padY, padX, h - padY, col);
            gg.fill(w - padX, padY, w, h - padY, col);
        }
    }
}
