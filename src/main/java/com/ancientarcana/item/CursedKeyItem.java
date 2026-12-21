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

public class CursedKeyItem extends Item {
    private static final int CURSED_KEY_COLOR = 0xD938B8;

    public CursedKeyItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.ancient_arcana.cursed_key.desc")
                .withStyle(Style.EMPTY.withColor(CURSED_KEY_COLOR)));
        tooltip.add(Component.translatable("tooltip.ancient_arcana.cursed_key.origin")
                .withStyle(ChatFormatting.GRAY));
    }
}
