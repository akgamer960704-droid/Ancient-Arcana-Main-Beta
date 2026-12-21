package com.ancientarcana.spell;

import net.minecraft.resources.ResourceLocation;

public interface IAncientSpell {
    /** True if this spell is an unstoppable long-chant Mythic ritual (locks caster in place, cannot be cancelled). */
    default boolean isUnstoppableMythic() {
        return false;
    }

    /** True if this spell is the final-spread ultimate unlocked only after learning all other Cursed Grimoire spells. */
    default boolean isForgemasterUltimate() {
        return false;
    }

    /** True if this spell belongs in the Cursed Ancient Grimoire rather than the standard Ancient Grimoire. */
    default boolean isCursedGrimoireSpell() {
        return false;
    }

    /** True if this spell was forged via Ancient Forgemaster (uses dynamic split icon & fused scroll, no voice chant). */
    default boolean isFusedSpell() {
        return false;
    }

    /** True if this spell uses separate Male/Female chant + spell-name voice clips. */
    default boolean usesVoiceChant() {
        return false;
    }

    /** Opt-in flag for the native Ancient Cinematic Camera (automatic F1 HUD hide + smooth choreographed angles). */
    default boolean usesCinematicCamera() {
        return false;
    }

    /** Returns the detailed transparent ink illustration rendered onto the left page of the 3D Grimoire. */
    ResourceLocation getGrimoireSketchIcon();

    /** Short subtitle shown beneath the Spell Name on the left Grimoire page. */
    default String getGrimoireSubtitle() {
        return isCursedGrimoireSpell()
                ? "CURSED ARCANA  \u2022  FORBIDDEN RITE"
                : "ANCIENT SCHOOL  \u2022  MYTHIC RITUAL";
    }

    /** Curved arcane banner header shown at the top of the right Grimoire details page. */
    default String getGrimoireRightHeader() {
        return isCursedGrimoireSpell() ? "FORBIDDEN RITE" : "ANCIENT RITE";
    }

    /** Display cast ticks for the Grimoire stats plaque (override if cast includes a pre-chant expansion phase). */
    default int getGrimoireDisplayCastTicks(int fallbackTicks) {
        return fallbackTicks;
    }

    /** Short category label for Grimoire ordering. */
    default String getGrimoireCategory() {
        return "annihilation";
    }
}
