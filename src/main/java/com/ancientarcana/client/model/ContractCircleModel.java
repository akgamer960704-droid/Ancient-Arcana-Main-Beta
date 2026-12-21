package com.ancientarcana.client.model;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.ContractCircleEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class ContractCircleModel extends GeoModel<ContractCircleEntity> {
    private static final ResourceLocation MODEL = AncientArcana.id("geo/contract_circle.geo.json");
    private static final ResourceLocation TEXTURE = AncientArcana.id("textures/entity/contract_circle.png");
    private static final ResourceLocation ANIMATION = AncientArcana.id("animations/contract_circle.animation.json");

    @Override
    public ResourceLocation getModelResource(ContractCircleEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(ContractCircleEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(ContractCircleEntity animatable) {
        return ANIMATION;
    }
}
