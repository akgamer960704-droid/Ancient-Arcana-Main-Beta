package com.ancientarcana.effect;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Custom Ancient Arcana effect categories extending beyond standard Beneficial / Harmful / Neutral effects.
 * PASSIVE effects represent permanent-until-expiry arcane burdens (such as Overdraw) that cannot be cured
 * by milk, spells, or items, and carry a severe penalty if forcibly cleared through death.
 */
public enum AncientEffectCategory {
    PASSIVE("passive", ChatFormatting.DARK_RED);

    private final String id;
    private final ChatFormatting formatting;

    AncientEffectCategory(String id, ChatFormatting formatting) {
        this.id = id;
        this.formatting = formatting;
    }

    public String getId() {
        return this.id;
    }

    public ChatFormatting getFormatting() {
        return this.formatting;
    }

    public Component getDisplayName() {
        return Component.translatable("effect.ancient_arcana.category." + this.id).withStyle(this.formatting);
    }
}
