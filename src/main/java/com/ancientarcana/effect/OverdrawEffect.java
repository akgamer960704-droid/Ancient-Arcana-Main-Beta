package com.ancientarcana.effect;

import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

import java.util.Collections;
import java.util.List;

/**
 * Passive Effect: Overdraw.
 * Triggered whenever a non-Creative player expends strictly more than 20K mana on a spell.
 * Compiles Slowness II, Resistance III, blocked mana regeneration, 0 hunger (no starvation, no eating),
 * fire & poison immunity, blocked heart regeneration, inverted controls, and blurry vision into
 * a single uncurable Passive Effect icon.
 */
public class OverdrawEffect extends MobEffect implements IPassiveEffect {
    private static final String SLOW_MOD_UUID = "b94c7120-5d8a-4e21-9b04-3f11a0841101";
    private static final String MANA_REGEN_MOD_UUID = "b94c7120-5d8a-4e21-9b04-3f11a0841102";

    public OverdrawEffect() {
        super(MobEffectCategory.NEUTRAL, 0x9E1E4A);
        // Slowness II (-30% total movement speed) compiled directly into Overdraw without a separate icon
        this.addAttributeModifier(
                Attributes.MOVEMENT_SPEED,
                SLOW_MOD_UUID,
                -0.30D,
                AttributeModifier.Operation.MULTIPLY_TOTAL
        );
        // Blocks Iron's Spells natural mana regeneration completely (-100% total)
        this.addAttributeModifier(
                AttributeRegistry.MANA_REGEN.get(),
                MANA_REGEN_MOD_UUID,
                -1.0D,
                AttributeModifier.Operation.MULTIPLY_TOTAL
        );
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return Collections.emptyList();
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return false;
    }
}
