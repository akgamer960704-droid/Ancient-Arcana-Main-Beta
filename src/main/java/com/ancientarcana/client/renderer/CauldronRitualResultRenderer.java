package com.ancientarcana.client.renderer;

import com.ancientarcana.entity.CauldronRitualResultEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * Renders the finished Alchemist Cauldron relic floating above the cauldron,
 * enveloped in rotating volumetric 3D golden light rays until picked up.
 */
public class CauldronRitualResultRenderer extends EntityRenderer<CauldronRitualResultEntity> {
    private static final float HALF_SQRT_3 = (float) (Math.sqrt(3.0D) / 2.0D);

    public CauldronRitualResultRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(
            CauldronRitualResultEntity entity,
            float entityYaw,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight) {
        ItemStack stack = entity.getResultItem();
        if (stack.isEmpty()) {
            return;
        }

        float time = entity.getFloatAge() + partialTick;
        float riseFade = Mth.clamp(time / 16.0F, 0.0F, 1.0F);

        poseStack.pushPose();
        poseStack.translate(0.0D, 0.34D, 0.0D);

        // 1. Radiant Volumetric 3D Golden Rays shining outward in all directions!
        renderGoldenRays(poseStack, bufferSource, time, riseFade);

        // 2. Crisp Full-Bright Rotating Crafted Relic Item
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees((time * 2.2F) % 360.0F));
        float itemScale = 1.45F * (0.75F + 0.25F * riseFade);
        poseStack.scale(itemScale, itemScale, itemScale);
        Minecraft.getInstance().getItemRenderer().renderStatic(
                stack,
                ItemDisplayContext.GROUND,
                LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                bufferSource,
                entity.level(),
                entity.getId()
        );
        poseStack.popPose();

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    private static void renderGoldenRays(PoseStack poseStack, MultiBufferSource bufferSource, float time, float fade) {
        VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
        RandomSource rng = RandomSource.create(43219L);
        int rayCount = 12;
        float spinPhase = time * 0.012F;

        poseStack.pushPose();
        for (int i = 0; i < rayCount; i++) {
            poseStack.mulPose(Axis.XP.rotationDegrees(rng.nextFloat() * 360.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(rng.nextFloat() * 360.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(rng.nextFloat() * 360.0F + spinPhase * (42.0F + i * 3.5F)));

            float pulse = 0.86F + 0.14F * Mth.sin(time * 0.14F + i * 1.1F);
            float rayLen = (0.78F + rng.nextFloat() * 0.52F) * pulse * fade;
            float rayWidth = (0.14F + rng.nextFloat() * 0.09F) * pulse;
            int coreAlpha = Math.round(185.0F * fade);

            Matrix4f mat = poseStack.last().pose();
            // 3-sided radiant golden light cone (white-gold core -> warm transparent amber tip)
            vertexCore(vc, mat, coreAlpha);
            vertexTip(vc, mat, -HALF_SQRT_3 * rayWidth, rayLen, -0.5F * rayWidth);
            vertexTip(vc, mat,  HALF_SQRT_3 * rayWidth, rayLen, -0.5F * rayWidth);

            vertexCore(vc, mat, coreAlpha);
            vertexTip(vc, mat,  HALF_SQRT_3 * rayWidth, rayLen, -0.5F * rayWidth);
            vertexTip(vc, mat,  0.0F,                   rayLen,  rayWidth);

            vertexCore(vc, mat, coreAlpha);
            vertexTip(vc, mat,  0.0F,                   rayLen,  rayWidth);
            vertexTip(vc, mat, -HALF_SQRT_3 * rayWidth, rayLen, -0.5F * rayWidth);
        }
        poseStack.popPose();
    }

    private static void vertexCore(VertexConsumer vc, Matrix4f mat, int alpha) {
        vc.vertex(mat, 0.0F, 0.0F, 0.0F).color(255, 246, 192, alpha).endVertex();
    }

    private static void vertexTip(VertexConsumer vc, Matrix4f mat, float x, float y, float z) {
        vc.vertex(mat, x, y, z).color(255, 190, 42, 0).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(CauldronRitualResultEntity entity) {
        return null;
    }
}
