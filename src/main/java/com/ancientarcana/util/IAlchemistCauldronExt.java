package com.ancientarcana.util;

import net.minecraft.world.item.ItemStack;

import java.util.List;

public interface IAlchemistCauldronExt {
    int ancientArcana$getMythicBrewTicks();
    void ancientArcana$setMythicBrewTicks(int ticks);
    void ancientArcana$resetCookTime(int slot);

    List<ItemStack> ancientArcana$getRitualItems();
    int ancientArcana$getRitualTicks();
    void ancientArcana$setRitualTicks(int ticks);
    boolean ancientArcana$tryInsertRitualItem(ItemStack stack);
    ItemStack ancientArcana$popLastRitualItem();
    void ancientArcana$clearRitualItems();
    String ancientArcana$getActiveRitualName();
    boolean ancientArcana$isRitualActive();
    boolean ancientArcana$hasHeat();
    int ancientArcana$getMythicInkMb();
}
