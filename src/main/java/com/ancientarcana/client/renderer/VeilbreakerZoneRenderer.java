package com.ancientarcana.client.renderer;

import com.ancientarcana.client.model.VeilbreakerEyeModel;
import com.ancientarcana.entity.VeilbreakerZoneEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Full-bright GeckoLib 4 renderer for Veilbreaker's colossal Godly Celestial Eye in the sky.
 * - Never frustum-culls while standing underneath in the 50x50 circle.
 * - Applies subtle live gaze tracking onto the 'eye_iris' bone whenever hidden blocks or entities are discovered.
 * - The subtle 50x50 outer border ring and through-blocks X-ray block outlines continue rendering cleanly
 *   in VeilbreakerClientRenderer.
 */
public class VeilbreakerZoneRenderer extends GeoEntityRenderer<VeilbreakerZoneEntity> {
    private float activeGazeOffsetX = 0.0F;
    private float activeGazeOffsetZ = 0.0F;

    public VeilbreakerZoneRenderer(EntityRendererProvider.Context context) {
        super(context, new VeilbreakerEyeModel());
        this.shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(VeilbreakerZoneEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public RenderType getRenderType(
            VeilbreakerZoneEntity animatable,
            ResourceLocation texture,
            @Nullable MultiBufferSource bufferSource,
            float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void render(
            VeilbreakerZoneEntity entity,
            float entityYaw,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight) {
        // Live gaze tracking offset (in world blocks, 1 block = 16 model units -> max ~1.25 blocks iris shift)
        if (entity.getPhase() == VeilbreakerZoneEntity.PHASE_SEARCH) {
            this.activeGazeOffsetX = entity.getGazeX() * 1.15F;
            this.activeGazeOffsetZ = entity.getGazeZ() * 0.55F;
        } else {
            this.activeGazeOffsetX = 0.0F;
            this.activeGazeOffsetZ = 0.0F;
        }
        super.render(entity, 0.0F, partialTick, poseStack, bufferSource, LightTexture.FULL_BRIGHT);
    }

    @Override
    public void renderCubesOfBone(
            PoseStack poseStack,
            GeoBone bone,
            VertexConsumer buffer,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha) {
        if ("eye_iris".equals(bone.getName()) && (Math.abs(this.activeGazeOffsetX) > 0.01F || Math.abs(this.activeGazeOffsetZ) > 0.01F)) {
            poseStack.pushPose();
            poseStack.translate(this.activeGazeOffsetX, 0.0F, this.activeGazeOffsetZ);
            super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, red, green, blue, alpha);
            poseStack.popPose();
            return;
        }
        super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
