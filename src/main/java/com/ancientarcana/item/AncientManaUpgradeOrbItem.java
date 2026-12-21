package com.ancientarcana.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class AncientManaUpgradeOrbItem extends Item {
    public static final int MANA_BONUS = 1000;

    public AncientManaUpgradeOrbItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
