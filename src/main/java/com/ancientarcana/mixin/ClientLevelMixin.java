package com.ancientarcana.mixin;

import com.ancientarcana.client.ClientAncientState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Darkens the sky dome and storm clouds to dramatic brooding night-like thunderstorm tones
 * whenever Divine Judgement is being cast.
 */
@Mixin(ClientLevel.class)
public class ClientLevelMixin {
    private static final Vec3 STORM_NIGHT_SKY = new Vec3(0.032D, 0.042D, 0.088D);
    private static final Vec3 STORM_NIGHT_CLOUDS = new Vec3(0.11D, 0.125D, 0.185D);

    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void ancientArcana$darkenDivineStormSky(Vec3 pos, float partialTick, CallbackInfoReturnable<Vec3> cir) {
        if (ClientAncientState.isDivineStormActive()) {
            cir.setReturnValue(STORM_NIGHT_SKY);
        }
    }

    @Inject(method = "getCloudColor", at = @At("RETURN"), cancellable = true)
    private void ancientArcana$darkenDivineStormClouds(float partialTick, CallbackInfoReturnable<Vec3> cir) {
        if (ClientAncientState.isDivineStormActive()) {
            cir.setReturnValue(STORM_NIGHT_CLOUDS);
        }
    }
}
