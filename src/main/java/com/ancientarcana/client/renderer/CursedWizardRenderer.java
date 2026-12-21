package com.ancientarcana.client.renderer;

import com.ancientarcana.client.model.CursedWizardModel;
import com.ancientarcana.entity.CursedWizardEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class CursedWizardRenderer extends GeoEntityRenderer<CursedWizardEntity> {
    public CursedWizardRenderer(EntityRendererProvider.Context context) {
        super(context, new CursedWizardModel());
        this.shadowRadius = 0.55F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public RenderType getRenderType(
            CursedWizardEntity animatable,
            ResourceLocation texture,
            @Nullable MultiBufferSource bufferSource,
            float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }
}
