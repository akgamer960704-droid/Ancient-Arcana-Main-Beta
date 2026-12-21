package com.ancientarcana.compat.jei;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.registry.ModItems;
import io.redspace.ironsspellbooks.registries.ItemRegistry;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

@JeiPlugin
public class AncientArcanaJeiPlugin implements IModPlugin {
    private static final ResourceLocation PLUGIN_UID = AncientArcana.id("jei_plugin");
    private static final ResourceLocation ALCHEMIST_CAULDRON_ID = new ResourceLocation("irons_spellbooks", "alchemist_cauldron");
    private static final ResourceLocation LEGENDARY_INK_ID = new ResourceLocation("irons_spellbooks", "legendary_ink");

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_UID;
    }

    private static ItemStack getCauldronCatalyst() {
        Item cauldron = ForgeRegistries.ITEMS.getValue(ALCHEMIST_CAULDRON_ID);
        return new ItemStack(cauldron != null && cauldron != Items.AIR ? cauldron : Items.CAULDRON);
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(
                new AncientCauldronJeiCategory(registration.getJeiHelpers().getGuiHelper(), getCauldronCatalyst())
        );
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        List<AncientCauldronJeiRecipe> recipes = new ArrayList<>();

        // 1. Mythic Ink (2:00 heated): 4x Legendary Ink (1,000mB) + 1x Ancient Knowledge Fragment -> 1x Mythic Ink
        Item legInk = ForgeRegistries.ITEMS.getValue(LEGENDARY_INK_ID);
        if (legInk != null && legInk != Items.AIR) {
            recipes.add(new AncientCauldronJeiRecipe(
                    "mythic_ink",
                    List.of(
                            new ItemStack(legInk, 4),
                            new ItemStack(ItemRegistry.LOST_KNOWLEDGE_FRAGMENT.get(), 1)
                    ),
                    new ItemStack(ModItems.MYTHIC_INK.get(), 1),
                    "2:00",
                    "Fill 1,000mB Legendary Ink + Fragment • Bottle Result"
            ));
        }

        // 2. Ancient Spellbook (5:00 heated): 2x Mythic Ink + 1x Ancient Codex + 1x Ancient Knowledge Fragment -> 1x Ancient Spellbook
        recipes.add(new AncientCauldronJeiRecipe(
                "ancient_spell_book",
                List.of(
                        new ItemStack(ModItems.MYTHIC_INK.get(), 2),
                        new ItemStack(ItemRegistry.NETHERITE_SPELL_BOOK.get(), 1),
                        new ItemStack(ItemRegistry.LOST_KNOWLEDGE_FRAGMENT.get(), 1)
                ),
                new ItemStack(ModItems.ANCIENT_SPELL_BOOK.get(), 1),
                "5:00",
                "Drop or Right-Click in Heated Cauldron • Click Floating Relic"
        ));

        // 3. Ancient Mana Upgrade Orb x6 (5:00 heated): 2x Mythic Ink + 1x Ancient Orb + 3x Mana Upgrade Orb -> 6x Ancient Mana Upgrade Orb
        recipes.add(new AncientCauldronJeiRecipe(
                "ancient_mana_upgrade_orb",
                List.of(
                        new ItemStack(ModItems.MYTHIC_INK.get(), 2),
                        new ItemStack(ModItems.ANCIENT_ORB.get(), 1),
                        new ItemStack(ItemRegistry.MANA_UPGRADE_ORB.get(), 3)
                ),
                new ItemStack(ModItems.ANCIENT_MANA_UPGRADE_ORB.get(), 6),
                "5:00",
                "Drop or Right-Click in Heated Cauldron • Click Floating Relic"
        ));

        // 4. Cursed Mana Orb x1 (5:00 heated): 2x Mythic Ink + 3x Mana Upgrade Orb + 3x Ancient Mana Upgrade Orb -> 1x Cursed Mana Orb
        recipes.add(new AncientCauldronJeiRecipe(
                "cursed_mana_upgrade_orb",
                List.of(
                        new ItemStack(ModItems.MYTHIC_INK.get(), 2),
                        new ItemStack(ItemRegistry.MANA_UPGRADE_ORB.get(), 3),
                        new ItemStack(ModItems.ANCIENT_MANA_UPGRADE_ORB.get(), 3)
                ),
                new ItemStack(ModItems.CURSED_MANA_UPGRADE_ORB.get(), 1),
                "5:00",
                "+10,000 Mana Upgrade (Ancient Spellbook) • Click Floating Relic"
        ));

        // 5. Ancient Shears x1 (5:00 heated): 2x Mythic Ink + 1x Shears + 1x Ancient Knowledge Fragment -> 1x Ancient Shears
        recipes.add(new AncientCauldronJeiRecipe(
                "ancient_shears",
                List.of(
                        new ItemStack(ModItems.MYTHIC_INK.get(), 2),
                        new ItemStack(Items.SHEARS, 1),
                        new ItemStack(ItemRegistry.LOST_KNOWLEDGE_FRAGMENT.get(), 1)
                ),
                new ItemStack(ModItems.ANCIENT_SHEARS.get(), 1),
                "5:00",
                "Harvests 1 Loot Drop per 5 In-Game Days from Aegis-Sealed Mobs"
        ));

        registration.addRecipes(AncientCauldronJeiCategory.RECIPE_TYPE, recipes);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(getCauldronCatalyst(), AncientCauldronJeiCategory.RECIPE_TYPE);
    }
}
