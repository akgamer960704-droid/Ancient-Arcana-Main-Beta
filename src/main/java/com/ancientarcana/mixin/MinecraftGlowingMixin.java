package com.ancientarcana.mixin;

import com.ancientarcana.client.VeilbreakerClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Grants a crisp through-blocks spectral glow outline to any revealed entity inside an active
 * Veilbreaker 50x50 circle without adding any potion icon or modifying server MobEffects.
 */
@Mixin(Minecraft.class)
public class MinecraftGlowingMixin {

    @Inject(method = "shouldEntityAppearGlowing", at = @At("RETURN"), cancellable = true)
    private void ancientArcana$glowVeilRevealedEntities(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && entity != null && VeilbreakerClientState.isEntityVeilGlowing(entity.getId())) {
            cir.setReturnValue(true);
        }
    }
}
