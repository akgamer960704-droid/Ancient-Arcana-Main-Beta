package com.ancientarcana.mixin;

import com.ancientarcana.client.ContractTrialClientState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityOpacityMixin<T extends LivingEntity, M extends EntityModel<T>> {

    @SuppressWarnings("unchecked")
    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void ancientArcana$translucentRenderTypeForContract(
            T entity,
            boolean bodyVisible,
            boolean translucent,
            boolean glowing,
            CallbackInfoReturnable<RenderType> cir) {
        if (entity != null && ContractTrialClientState.getEntityAlpha(entity.getId()) < 0.99F) {
            EntityRenderer<T> renderer = (EntityRenderer<T>) (Object) this;
            cir.setReturnValue(RenderType.entityTranslucent(renderer.getTextureLocation(entity)));
        }
    }

    @Redirect(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"
            )
    )
    private void ancientArcana$applyContractTrialAlpha(
            M model,
            PoseStack poseStack,
            VertexConsumer buffer,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha,
            T entity,
            float entityYaw,
            float partialTicks,
            PoseStack renderPoseStack,
            MultiBufferSource bufferSource,
            int renderPackedLight) {
        float trialAlpha = entity != null ? ContractTrialClientState.getEntityAlpha(entity.getId()) : 1.0F;
        if (trialAlpha >= 0.99F) {
            model.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
            return;
        }
        float finalAlpha = alpha * trialAlpha;
        if (finalAlpha <= 0.01F) {
            return;
        }
        float r = Math.min(1.0F, red * 0.92F + 0.10F);
        float g = Math.min(1.0F, green * 0.86F + 0.06F);
        float b = Math.min(1.0F, blue * 0.96F + 0.14F);
        model.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, r, g, b, finalAlpha);
    }
}
