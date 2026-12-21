package com.ancientarcana.compat.jei;

import com.ancientarcana.AncientArcana;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Custom JEI Recipe Category for Ancient Arcana's Heated Alchemist Cauldron Infusions.
 */
public class AncientCauldronJeiCategory implements IRecipeCategory<AncientCauldronJeiRecipe> {
    public static final RecipeType<AncientCauldronJeiRecipe> RECIPE_TYPE =
            RecipeType.create(AncientArcana.MOD_ID, "ancient_cauldron_infusion", AncientCauldronJeiRecipe.class);

    private static final ResourceLocation BACKGROUND_TEXTURE =
            AncientArcana.id("textures/gui/jei_ancient_cauldron.png");
    private static final int WIDTH = 166;
    private static final int HEIGHT = 76;

    private final IDrawable background;
    private final IDrawable icon;
    private final Component title;

    public AncientCauldronJeiCategory(IGuiHelper guiHelper, ItemStack catalystStack) {
        this.background = guiHelper.drawableBuilder(BACKGROUND_TEXTURE, 0, 0, WIDTH, HEIGHT)
                .setTextureSize(WIDTH, HEIGHT)
                .build();
        this.icon = guiHelper.createDrawableItemStack(catalystStack);
        this.title = Component.translatable("jei.ancient_arcana.cauldron_infusion");
    }

    @Override
    public RecipeType<AncientCauldronJeiRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return this.title;
    }

    @Override
    public IDrawable getBackground() {
        return this.background;
    }

    @Override
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AncientCauldronJeiRecipe recipe, IFocusGroup focuses) {
        int[] inputX = {9, 31, 53};
        List<ItemStack> inputs = recipe.inputs();
        for (int i = 0; i < Math.min(inputs.size(), inputX.length); i++) {
            ItemStack in = inputs.get(i);
            if (!in.isEmpty()) {
                builder.addSlot(RecipeIngredientRole.INPUT, inputX[i], 21).addItemStack(in);
            }
        }
        builder.addSlot(RecipeIngredientRole.OUTPUT, 137, 21).addItemStack(recipe.output());
    }

    @Override
    public void draw(
            AncientCauldronJeiRecipe recipe,
            IRecipeSlotsView recipeSlotsView,
            GuiGraphics guiGraphics,
            double mouseX,
            double mouseY) {
        Font font = Minecraft.getInstance().font;

        // Time badge centered cleanly above the golden arrow
        String timeStr = recipe.durationText();
        int tw = font.width(timeStr);
        guiGraphics.drawString(font, timeStr, 114 - tw / 2, 12, 0xFFE699, false);

        // "Heat" label neatly below the cauldron flame
        String heatStr = "Heat";
        int hw = font.width(heatStr);
        guiGraphics.drawString(font, heatStr, 87 - hw / 2, 45, 0xFFA448, false);

        // Compact bottom hint line inside the lower bar
        String hint = recipe.footerHint();
        int hintW = font.width(hint);
        guiGraphics.pose().pushPose();
        float scale = hintW > 152 ? (152.0F / hintW) : 0.85F;
        float drawX = (WIDTH - hintW * scale) * 0.5F;
        guiGraphics.pose().translate(drawX, 62.0F, 0.0F);
        guiGraphics.pose().scale(scale, scale, 1.0F);
        guiGraphics.drawString(font, hint, 0, 0, 0xC8C0D8, false);
        guiGraphics.pose().popPose();
    }
}
