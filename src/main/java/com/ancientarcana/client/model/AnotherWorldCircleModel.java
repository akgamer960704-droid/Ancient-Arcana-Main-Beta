package com.ancientarcana.client.model;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.AnotherWorldCircleEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class AnotherWorldCircleModel extends GeoModel<AnotherWorldCircleEntity> {
    private static final ResourceLocation MODEL = AncientArcana.id("geo/another_world_circle.geo.json");
    private static final ResourceLocation TEXTURE = AncientArcana.id("textures/entity/another_world_circle.png");
    private static final ResourceLocation ANIMATION = AncientArcana.id("animations/another_world_circle.animation.json");

    @Override
    public ResourceLocation getModelResource(AnotherWorldCircleEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(AnotherWorldCircleEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(AnotherWorldCircleEntity animatable) {
        return ANIMATION;
    }
}
