package com.ancientarcana.client.renderer;

import com.ancientarcana.client.model.AnotherWorldCircleModel;
import com.ancientarcana.entity.AnotherWorldCircleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class AnotherWorldCircleRenderer extends GeoEntityRenderer<AnotherWorldCircleEntity> {
    public AnotherWorldCircleRenderer(EntityRendererProvider.Context context) {
        super(context, new AnotherWorldCircleModel());
        this.shadowRadius = 0.0F;
    }

    @Override
    public RenderType getRenderType(
            AnotherWorldCircleEntity animatable,
            ResourceLocation texture,
            @Nullable MultiBufferSource bufferSource,
            float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void render(
            AnotherWorldCircleEntity entity,
            float entityYaw,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, LightTexture.FULL_BRIGHT);
    }
}
