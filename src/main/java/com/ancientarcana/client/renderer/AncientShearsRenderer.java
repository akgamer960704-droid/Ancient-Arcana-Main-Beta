package com.ancientarcana.client.renderer;

import com.ancientarcana.client.model.AncientShearsModel;
import com.ancientarcana.item.AncientShearsItem;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class AncientShearsRenderer extends GeoItemRenderer<AncientShearsItem> {
    public AncientShearsRenderer() {
        super(new AncientShearsModel());
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }
}
