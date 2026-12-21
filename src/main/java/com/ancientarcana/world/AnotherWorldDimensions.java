package com.ancientarcana.world;

import com.ancientarcana.AncientArcana;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

public final class AnotherWorldDimensions {
    public static final ResourceKey<Level> ANOTHER_WORLD_LEVEL =
            ResourceKey.create(Registries.DIMENSION, AncientArcana.id("another_world"));
    public static final ResourceKey<DimensionType> ANOTHER_WORLD_TYPE =
            ResourceKey.create(Registries.DIMENSION_TYPE, AncientArcana.id("another_world"));

    public static final ResourceKey<Level> STARRY_VOID_LEVEL =
            ResourceKey.create(Registries.DIMENSION, AncientArcana.id("starry_void"));
    public static final ResourceKey<DimensionType> STARRY_VOID_TYPE =
            ResourceKey.create(Registries.DIMENSION_TYPE, AncientArcana.id("starry_void"));

    /** Flat grass surface elevation in the Another World superflat dimension. */
    public static final int ANOTHER_WORLD_SURFACE_Y = -18;
    /** Horizontal spacing between independent portals inside Another World (10,000 blocks). */
    public static final int PORTAL_ISOLATION_SPACING = 10_000;
    /** Sanctuary half-width (50 blocks each direction = 100x100 footprint). */
    public static final int SANCTUARY_HALF_SIZE = 50;

    private AnotherWorldDimensions() {
    }
}
