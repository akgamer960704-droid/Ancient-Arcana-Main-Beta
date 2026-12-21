package com.ancientarcana.client.model;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.VeilbreakerZoneEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class VeilbreakerEyeModel extends GeoModel<VeilbreakerZoneEntity> {
    private static final ResourceLocation MODEL = AncientArcana.id("geo/veilbreaker_eye.geo.json");
    private static final ResourceLocation TEXTURE = AncientArcana.id("textures/entity/veilbreaker_eye.png");
    private static final ResourceLocation ANIMATION = AncientArcana.id("animations/veilbreaker_eye.animation.json");

    @Override
    public ResourceLocation getModelResource(VeilbreakerZoneEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(VeilbreakerZoneEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(VeilbreakerZoneEntity animatable) {
        return ANIMATION;
    }
}
