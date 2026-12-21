package com.ancientarcana.client.model;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.DivineJudgementCircleEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class DivineJudgementCircleModel extends GeoModel<DivineJudgementCircleEntity> {
    private static final ResourceLocation MODEL = AncientArcana.id("geo/divine_judgement.geo.json");
    private static final ResourceLocation TEXTURE = AncientArcana.id("textures/entity/divine_judgement.png");
    private static final ResourceLocation ANIMATION = AncientArcana.id("animations/divine_judgement.animation.json");

    @Override
    public ResourceLocation getModelResource(DivineJudgementCircleEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(DivineJudgementCircleEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(DivineJudgementCircleEntity animatable) {
        return ANIMATION;
    }
}
