package com.ancientarcana.client.model;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.CursedAncientGrimoireEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class CursedAncientGrimoireModel extends GeoModel<CursedAncientGrimoireEntity> {
    private static final ResourceLocation MODEL = AncientArcana.id("geo/cursed_ancient_grimoire.geo.json");
    private static final ResourceLocation TEXTURE = AncientArcana.id("textures/entity/cursed_ancient_grimoire.png");
    private static final ResourceLocation ANIMATION = AncientArcana.id("animations/cursed_ancient_grimoire.animation.json");

    @Override
    public ResourceLocation getModelResource(CursedAncientGrimoireEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(CursedAncientGrimoireEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(CursedAncientGrimoireEntity animatable) {
        return ANIMATION;
    }
}
