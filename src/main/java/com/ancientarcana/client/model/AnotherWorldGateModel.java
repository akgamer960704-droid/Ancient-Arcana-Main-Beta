package com.ancientarcana.client.model;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.AnotherWorldGateEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class AnotherWorldGateModel extends GeoModel<AnotherWorldGateEntity> {
    private static final ResourceLocation MODEL = AncientArcana.id("geo/another_world_gate.geo.json");
    private static final ResourceLocation TEXTURE = AncientArcana.id("textures/entity/another_world_gate.png");
    private static final ResourceLocation ANIMATION = AncientArcana.id("animations/another_world_gate.animation.json");

    @Override
    public ResourceLocation getModelResource(AnotherWorldGateEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(AnotherWorldGateEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(AnotherWorldGateEntity animatable) {
        return ANIMATION;
    }
}
