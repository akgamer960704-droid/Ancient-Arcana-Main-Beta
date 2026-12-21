package com.ancientarcana.client.model;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.AegisSealCircleEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class AegisSealCircleModel extends GeoModel<AegisSealCircleEntity> {
    private static final ResourceLocation MODEL = AncientArcana.id("geo/aegis_seal_circle.geo.json");
    private static final ResourceLocation TEXTURE = AncientArcana.id("textures/entity/aegis_seal_circle.png");
    private static final ResourceLocation ANIMATION = AncientArcana.id("animations/aegis_seal_circle.animation.json");

    @Override
    public ResourceLocation getModelResource(AegisSealCircleEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(AegisSealCircleEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(AegisSealCircleEntity animatable) {
        return ANIMATION;
    }
}
