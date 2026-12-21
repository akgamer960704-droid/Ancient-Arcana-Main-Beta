package com.ancientarcana.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class CursedManaUpgradeOrbItem extends Item {
    public static final int MANA_BONUS = 10_000;
    private static final int CURSED_TEXT_COLOR = 0xD938B8;

    public CursedManaUpgradeOrbItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.ancient_arcana.cursed_mana_orb.bonus", String.format("%,d", MANA_BONUS))
                .withStyle(Style.EMPTY.withColor(CURSED_TEXT_COLOR)));
        tooltip.add(Component.translatable("tooltip.ancient_arcana.cursed_mana_orb.exclusive")
                .withStyle(ChatFormatting.GRAY));
    }
}
