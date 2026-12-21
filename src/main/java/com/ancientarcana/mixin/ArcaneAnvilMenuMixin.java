package com.ancientarcana.mixin;

import com.ancientarcana.item.AncientManaUpgradeOrbItem;
import com.ancientarcana.item.AncientSpellBookItem;
import com.ancientarcana.item.CursedManaUpgradeOrbItem;
import com.ancientarcana.registry.ModItems;
import com.ancientarcana.spell.IContractSummonInfo;
import com.ancientarcana.util.AncientSpellHelper;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.spells.ISpellContainerMutable;
import io.redspace.ironsspellbooks.api.spells.SpellData;
import io.redspace.ironsspellbooks.gui.arcane_anvil.ArcaneAnvilMenu;
import io.redspace.ironsspellbooks.item.Scroll;
import io.redspace.ironsspellbooks.item.UpgradeOrbItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ArcaneAnvilMenu.class, remap = false)
public abstract class ArcaneAnvilMenuMixin extends ItemCombinerMenu {
    @Unique
    private static final ResourceLocation LEGENDARY_INK_ID = new ResourceLocation("irons_spellbooks", "legendary_ink");

    protected ArcaneAnvilMenuMixin(@Nullable MenuType<?> menuType, int containerId, Inventory playerInventory, ContainerLevelAccess access) {
        super(menuType, containerId, playerInventory, access);
    }

    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true, remap = true)
    private void ancientArcana$handleCustomAnvilRecipes(CallbackInfo ci) {
        ItemStack base = this.inputSlots.getItem(0);
        ItemStack material = this.inputSlots.getItem(1);

        if (base.isEmpty() || material.isEmpty()) {
            return;
        }

        boolean isAncientManaOrb = material.is(ModItems.ANCIENT_MANA_UPGRADE_ORB.get());
        boolean isCursedManaOrb = material.is(ModItems.CURSED_MANA_UPGRADE_ORB.get());

        // 1. Ancient Spellbook + Ancient Mana Upgrade Orb (+1,000) OR Cursed Mana Orb (+10,000)
        if (base.getItem() instanceof AncientSpellBookItem && (isAncientManaOrb || isCursedManaOrb)) {
            if (AncientSpellBookItem.canUpgradeMana(base)) {
                ItemStack result = base.copy();
                result.setCount(1);
                int bonus = isCursedManaOrb ? CursedManaUpgradeOrbItem.MANA_BONUS : AncientManaUpgradeOrbItem.MANA_BONUS;
                AncientSpellBookItem.addBonusMana(result, bonus);
                this.resultSlots.setItem(0, result);
            } else {
                this.resultSlots.setItem(0, ItemStack.EMPTY);
            }
            ci.cancel();
            return;
        }

        // 2. Block Ancient / Cursed Mana Orbs on any non-Ancient Spellbook item
        if (isAncientManaOrb || isCursedManaOrb) {
            this.resultSlots.setItem(0, ItemStack.EMPTY);
            ci.cancel();
            return;
        }

        // 3. Block standard Iron's Upgrade Orbs on Ancient Spellbook
        if (base.getItem() instanceof AncientSpellBookItem && material.getItem() instanceof UpgradeOrbItem) {
            this.resultSlots.setItem(0, ItemStack.EMPTY);
            ci.cancel();
            return;
        }

        // 4. Contract Summon Scroll + Legendary Ink -> +1 level up to tier cap (Neutral 8, Passive 5, Hostile 3, Boss 3)
        if (base.getItem() instanceof Scroll) {
            SpellData baseSpell = ISpellContainer.get(base).getSpellAtIndex(0);
            if (baseSpell != null && baseSpell.getSpell() instanceof IContractSummonInfo contractInfo) {
                Item legInk = ForgeRegistries.ITEMS.getValue(LEGENDARY_INK_ID);
                if (legInk != null && material.is(legInk)) {
                    int nextLevel = baseSpell.getLevel() + 1;
                    if (nextLevel <= contractInfo.getContractMaxLevel()) {
                        ItemStack upgraded = base.copy();
                        upgraded.setCount(1);
                        ISpellContainerMutable mutable = ISpellContainer.get(upgraded).mutableCopy();
                        mutable.removeSpellAtIndex(0);
                        mutable.addSpellAtIndex(baseSpell.getSpell(), nextLevel, 0, true);
                        ISpellContainer.set(upgraded, mutable.toImmutable());
                        this.resultSlots.setItem(0, upgraded);
                    } else {
                        this.resultSlots.setItem(0, ItemStack.EMPTY);
                    }
                    ci.cancel();
                    return;
                }
            }
        }

        // 5. Block imbuing or upgrading Mythic Ancient scrolls onto non-Ancient Spellbooks / weapons / armor
        if (material.getItem() instanceof Scroll) {
            SpellData scrollSpell = ISpellContainer.get(material).getSpellAtIndex(0);
            if (scrollSpell != null && AncientSpellHelper.isAncientSpell(scrollSpell.getSpell())) {
                this.resultSlots.setItem(0, ItemStack.EMPTY);
                ci.cancel();
                return;
            }
        }
        if (base.getItem() instanceof Scroll) {
            SpellData scrollSpell = ISpellContainer.get(base).getSpellAtIndex(0);
            if (scrollSpell != null && AncientSpellHelper.isAncientSpell(scrollSpell.getSpell())) {
                this.resultSlots.setItem(0, ItemStack.EMPTY);
                ci.cancel();
            }
        }
    }
}
