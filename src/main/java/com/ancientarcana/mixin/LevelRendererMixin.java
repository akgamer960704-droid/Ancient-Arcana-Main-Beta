package com.ancientarcana.mixin;

import com.ancientarcana.client.ClientAncientState;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses falling rain and snow particles during Divine Judgement while keeping the
 * dark thunderstorm clouds, thunder atmosphere, and nearby lightning bolts intact.
 */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
    private void ancientArcana$suppressRainAndSnowDuringDivineJudgement(
            LightTexture lightTexture,
            float partialTick,
            double camX,
            double camY,
            double camZ,
            CallbackInfo ci) {
        if (ClientAncientState.isDivineStormActive()) {
            ci.cancel();
        }
    }
}
