package com.ancientarcana.client.renderer;

import com.ancientarcana.client.model.AnotherWorldGateModel;
import com.ancientarcana.entity.AnotherWorldGateEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class AnotherWorldGateRenderer extends GeoEntityRenderer<AnotherWorldGateEntity> {
    public AnotherWorldGateRenderer(EntityRendererProvider.Context context) {
        super(context, new AnotherWorldGateModel());
        this.shadowRadius = 0.0F;
    }

    @Override
    public RenderType getRenderType(
            AnotherWorldGateEntity animatable,
            ResourceLocation texture,
            @Nullable MultiBufferSource bufferSource,
            float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void render(
            AnotherWorldGateEntity entity,
            float entityYaw,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entity.getFacingYaw()));
        super.render(entity, 0.0F, partialTick, poseStack, bufferSource, packedLight);
        poseStack.popPose();
    }
}
