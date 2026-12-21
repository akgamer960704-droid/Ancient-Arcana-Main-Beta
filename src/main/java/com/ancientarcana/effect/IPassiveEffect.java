package com.ancientarcana.effect;

/**
 * Marker interface for all effects belonging to the Passive Effect category.
 * Passive effects cannot be removed by milk, cleansing spells, or items; they expire naturally,
 * clear cleanly in Creative mode, or clear upon death with the passive death penalty.
 */
public interface IPassiveEffect {
    default AncientEffectCategory getAncientCategory() {
        return AncientEffectCategory.PASSIVE;
    }
}
