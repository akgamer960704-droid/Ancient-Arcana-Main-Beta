package com.ancientarcana.client;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.item.AncientSpellBookItem;
import com.ancientarcana.item.MythicInkItem;
import com.ancientarcana.util.AncientSpellHelper;
import com.mojang.datafixers.util.Either;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.spells.SpellData;
import io.redspace.ironsspellbooks.item.Scroll;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Ensures every Ancient School spell (Disintegration, Ancient Forgemaster, etc.) and every Fused Spell
 * created by combining Legendary scrolls displays "(Mythic)" — including its enclosing parentheses/brackets —
 * in rich maroon (#B8294A) instead of gold "(Legendary)" across all Scrolls, Spellbooks, Arcane Anvil,
 * Inscription Table, Scroll Forge, and JEI tooltips.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class AncientRarityTooltipEvents {
    private static final Style MYTHIC_STYLE = Style.EMPTY.withColor(MythicInkItem.MAROON_TEXT_COLOR);
    private static final String ISS_LEGENDARY_KEY = "rarity.irons_spellbooks.legendary";
    private static final String MYTHIC_KEY = "rarity.ancient_arcana.mythic";
    private static final int GOLD_RGB = ChatFormatting.GOLD.getColor() != null ? ChatFormatting.GOLD.getColor() : 0xFFAA00;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!isAncientOrFusedStack(stack)) {
            return;
        }
        List<Component> tooltip = event.getToolTip();
        boolean isAncientScroll = stack.getItem() instanceof Scroll;

        for (int i = 0; i < tooltip.size(); i++) {
            Component line = tooltip.get(i);
            Component updated = replaceLegendaryWithMythic(line);
            if (isAncientScroll && i == 0) {
                updated = tintTitleMaroon(updated);
            }
            if (updated != line) {
                tooltip.set(i, updated);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGatherTooltipComponents(RenderTooltipEvent.GatherComponents event) {
        ItemStack stack = event.getItemStack();
        List<Either<FormattedText, TooltipComponent>> elements = event.getTooltipElements();

        boolean isAncientContext = !stack.isEmpty()
                ? isAncientOrFusedStack(stack)
                : isAncientSpellTooltipList(elements);
        if (!isAncientContext) {
            return;
        }

        boolean isAncientScroll = !stack.isEmpty() && stack.getItem() instanceof Scroll;
        for (int i = 0; i < elements.size(); i++) {
            Either<FormattedText, TooltipComponent> elem = elements.get(i);
            if (elem.left().isPresent() && elem.left().get() instanceof Component comp) {
                Component updated = replaceLegendaryWithMythic(comp);
                if (isAncientScroll && i == 0) {
                    updated = tintTitleMaroon(updated);
                }
                if (updated != comp) {
                    elements.set(i, Either.left(updated));
                }
            }
        }
    }

    private static boolean isAncientOrFusedStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.getItem() instanceof AncientSpellBookItem) {
            return true;
        }
        if (ISpellContainer.isSpellContainer(stack)) {
            ISpellContainer container = ISpellContainer.get(stack);
            for (var slot : container.getActiveSpells()) {
                SpellData data = slot.spellData();
                if (data != null && data != SpellData.EMPTY && AncientSpellHelper.isAncientSpell(data.getSpell())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isAncientSpellTooltipList(List<Either<FormattedText, TooltipComponent>> elements) {
        for (Either<FormattedText, TooltipComponent> elem : elements) {
            if (elem.left().isEmpty()) {
                continue;
            }
            FormattedText ft = elem.left().get();
            if (ft instanceof Component comp && containsAncientMarker(comp)) {
                return true;
            }
            String s = ft.getString().trim();
            if ("Ancient".equals(s) || "Ancient Arcana".equals(s) || s.startsWith("Fused:")) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAncientMarker(Component comp) {
        if (comp.getContents() instanceof TranslatableContents tc) {
            String key = tc.getKey();
            if ("school.ancient_arcana.ancient".equals(key)
                    || "ui.ancient_arcana.fused_components".equals(key)
                    || key.startsWith("spell.ancient_arcana.")) {
                return true;
            }
            for (Object arg : tc.getArgs()) {
                if (arg instanceof Component argComp && containsAncientMarker(argComp)) {
                    return true;
                }
            }
        }
        for (Component sibling : comp.getSiblings()) {
            if (containsAncientMarker(sibling)) {
                return true;
            }
        }
        return false;
    }

    private static Component tintTitleMaroon(Component title) {
        MutableComponent copy = title.copy();
        copy.setStyle(title.getStyle().withColor(MythicInkItem.MAROON_TEXT_COLOR));
        return copy;
    }

    private static boolean isGoldStyle(Style style) {
        if (style == null) {
            return false;
        }
        TextColor color = style.getColor();
        return color != null && color.getValue() == GOLD_RGB;
    }

    private static boolean isBracketWrapperText(String text) {
        String t = text.trim();
        return "(".equals(t) || ")".equals(t) || "[".equals(t) || "]".equals(t) || "()".equals(t) || "[]".equals(t);
    }

    /**
     * Recursively rewrites every Iron's Spells "Legendary" rarity component into "Mythic" in deep maroon (#B8294A),
     * AND also turns any enclosing gold parentheses/brackets (such as "Level 1 (Mythic)") into matching maroon.
     */
    private static Component replaceLegendaryWithMythic(Component comp) {
        boolean changed = false;
        boolean childContainsMythic = false;
        Style effectiveStyle = comp.getStyle();
        MutableComponent rebuilt;

        if (comp.getContents() instanceof TranslatableContents tc) {
            if (ISS_LEGENDARY_KEY.equals(tc.getKey())) {
                rebuilt = Component.translatable(MYTHIC_KEY).withStyle(effectiveStyle.withColor(MythicInkItem.MAROON_TEXT_COLOR));
                changed = true;
                childContainsMythic = true;
            } else {
                Object[] oldArgs = tc.getArgs();
                Object[] newArgs = new Object[oldArgs.length];
                boolean argsChanged = false;
                for (int i = 0; i < oldArgs.length; i++) {
                    Object arg = oldArgs[i];
                    if (arg instanceof Component argComp) {
                        Component newArg = replaceLegendaryWithMythic(argComp);
                        newArgs[i] = newArg;
                        if (newArg != argComp) {
                            argsChanged = true;
                            childContainsMythic = true;
                        }
                    } else {
                        newArgs[i] = arg;
                    }
                }
                if (argsChanged) {
                    Style parentStyle = isGoldStyle(effectiveStyle)
                            ? effectiveStyle.withColor(MythicInkItem.MAROON_TEXT_COLOR)
                            : effectiveStyle;
                    rebuilt = Component.translatable(tc.getKey(), newArgs).withStyle(parentStyle);
                    changed = true;
                } else {
                    rebuilt = comp.plainCopy().withStyle(effectiveStyle);
                }
            }
        } else if (comp.getContents() instanceof LiteralContents lc && lc.text().contains("Legendary")) {
            rebuilt = replaceLiteralLegendary(lc.text(), effectiveStyle);
            changed = true;
            childContainsMythic = true;
        } else {
            rebuilt = comp.plainCopy().withStyle(effectiveStyle);
        }

        List<Component> siblings = comp.getSiblings();
        if (!siblings.isEmpty()) {
            List<Component> rebuiltSibs = new ArrayList<>(siblings.size());
            boolean anySibChanged = false;
            for (Component sib : siblings) {
                Component newSib = replaceLegendaryWithMythic(sib);
                if (newSib != sib) {
                    anySibChanged = true;
                    childContainsMythic = true;
                }
                rebuiltSibs.add(newSib);
            }

            if (anySibChanged) {
                changed = true;
                // If this parent node is a gold bracket wrapper like Literal("(").withStyle(GOLD) wrapping [Mythic, ")"],
                // recolor the parent "(" AND any matching gold/uncolored bracket sibling ")" to maroon!
                if (isGoldStyle(effectiveStyle)
                        || (comp.getContents() instanceof LiteralContents lc && isBracketWrapperText(lc.text()))) {
                    rebuilt.setStyle(rebuilt.getStyle().withColor(MythicInkItem.MAROON_TEXT_COLOR));
                }
                for (int i = 0; i < rebuiltSibs.size(); i++) {
                    Component s = rebuiltSibs.get(i);
                    if (s.getContents() instanceof LiteralContents slc && isBracketWrapperText(slc.text())) {
                        if (isGoldStyle(s.getStyle()) || s.getStyle().getColor() == null) {
                            MutableComponent mc = s.copy();
                            mc.setStyle(s.getStyle().withColor(MythicInkItem.MAROON_TEXT_COLOR));
                            rebuiltSibs.set(i, mc);
                        }
                    }
                }
            }

            for (Component s : rebuiltSibs) {
                rebuilt.append(s);
            }
        }

        // Also handle case where a gold parent wraps a single bracketed translatable format like "(%s)"
        if (childContainsMythic && isGoldStyle(rebuilt.getStyle())) {
            rebuilt.setStyle(rebuilt.getStyle().withColor(MythicInkItem.MAROON_TEXT_COLOR));
            changed = true;
        }

        return changed ? rebuilt : comp;
    }

    private static MutableComponent replaceLiteralLegendary(String text, Style baseStyle) {
        Style wrapStyle = isGoldStyle(baseStyle) ? baseStyle.withColor(MythicInkItem.MAROON_TEXT_COLOR) : baseStyle;
        MutableComponent result = Component.empty();
        int idx = 0;
        while (idx < text.length()) {
            int hit = text.indexOf("Legendary", idx);
            if (hit < 0) {
                result.append(Component.literal(text.substring(idx)).withStyle(wrapStyle));
                break;
            }
            if (hit > idx) {
                result.append(Component.literal(text.substring(idx, hit)).withStyle(wrapStyle));
            }
            result.append(Component.translatable(MYTHIC_KEY).withStyle(MYTHIC_STYLE));
            idx = hit + "Legendary".length();
        }
        return result;
    }
}
