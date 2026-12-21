package com.ancientarcana.client.model;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.EldritchManuscriptEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class EldritchManuscriptModel extends GeoModel<EldritchManuscriptEntity> {
    private static final ResourceLocation MODEL = AncientArcana.id("geo/eldritch_manuscript.geo.json");
    private static final ResourceLocation TEXTURE = AncientArcana.id("textures/entity/eldritch_manuscript_entity.png");
    private static final ResourceLocation ANIMATION = AncientArcana.id("animations/eldritch_manuscript.animation.json");

    @Override
    public ResourceLocation getModelResource(EldritchManuscriptEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(EldritchManuscriptEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(EldritchManuscriptEntity animatable) {
        return ANIMATION;
    }
}
