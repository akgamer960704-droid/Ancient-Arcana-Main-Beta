package com.ancientarcana.compat.jei;

import net.minecraft.world.item.ItemStack;

import java.util.List;

public record AncientCauldronJeiRecipe(
        String id,
        List<ItemStack> inputs,
        ItemStack output,
        String durationText,
        String footerHint
) {}
