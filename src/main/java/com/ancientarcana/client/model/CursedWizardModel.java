package com.ancientarcana.client.model;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.CursedWizardEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class CursedWizardModel extends GeoModel<CursedWizardEntity> {
    private static final ResourceLocation MODEL = AncientArcana.id("geo/cursed_wizard.geo.json");
    private static final ResourceLocation TEXTURE = AncientArcana.id("textures/entity/cursed_wizard.png");
    private static final ResourceLocation ANIMATION = AncientArcana.id("animations/cursed_wizard.animation.json");

    @Override
    public ResourceLocation getModelResource(CursedWizardEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(CursedWizardEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(CursedWizardEntity animatable) {
        return ANIMATION;
    }
}
