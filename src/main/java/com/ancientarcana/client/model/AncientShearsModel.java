package com.ancientarcana.client.model;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.item.AncientShearsItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class AncientShearsModel extends GeoModel<AncientShearsItem> {
    private static final ResourceLocation MODEL = AncientArcana.id("geo/ancient_shears.geo.json");
    private static final ResourceLocation TEXTURE = AncientArcana.id("textures/item/ancient_shears.png");
    private static final ResourceLocation ANIMATION = AncientArcana.id("animations/ancient_shears.animation.json");

    @Override
    public ResourceLocation getModelResource(AncientShearsItem animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(AncientShearsItem animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(AncientShearsItem animatable) {
        return ANIMATION;
    }
}
