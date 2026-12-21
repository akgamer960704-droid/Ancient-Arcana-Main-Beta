package com.ancientarcana.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Custom Rage status effect applied to Sovereign Contract trial mobs inside the Starry Void:
 * overrides flee-on-low-HP / panic AI so the creature relentlessly targets its challenger until defeated.
 */
public class ContractRageEffect extends MobEffect {
    public ContractRageEffect() {
        super(MobEffectCategory.NEUTRAL, 0xA84BF0);
        this.addAttributeModifier(
                Attributes.MOVEMENT_SPEED,
                "a8d6e12c-414b-4b72-9c9a-19b82a6f51d0",
                0.18D,
                AttributeModifier.Operation.MULTIPLY_TOTAL
        );
        this.addAttributeModifier(
                Attributes.FOLLOW_RANGE,
                "f2c5b809-8d31-42fa-b5aa-93e40120b7e1",
                96.0D,
                AttributeModifier.Operation.ADDITION
        );
    }
}
