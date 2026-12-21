package com.ancientarcana.client.renderer;

import com.ancientarcana.client.model.DivineJudgementCircleModel;
import com.ancientarcana.entity.DivineJudgementCircleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Fullbright depth-writing GeckoLib renderer for Divine Judgement.
 * Dynamically scales the 1-chunk base Sanctuary to fit colossal bosses cleanly while blocking
 * sky clouds behind the upper rune crown.
 */
public class DivineJudgementCircleRenderer extends GeoEntityRenderer<DivineJudgementCircleEntity> {

    public DivineJudgementCircleRenderer(EntityRendererProvider.Context context) {
        super(context, new DivineJudgementCircleModel());
        this.shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(DivineJudgementCircleEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public RenderType getRenderType(
            DivineJudgementCircleEntity animatable,
            ResourceLocation texture,
            @Nullable MultiBufferSource bufferSource,
            float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void render(
            DivineJudgementCircleEntity entity,
            float entityYaw,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight) {
        float scale = Math.max(1.0F, entity.getCircleScale());
        poseStack.pushPose();
        poseStack.scale(scale, scale, scale);
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }
}
