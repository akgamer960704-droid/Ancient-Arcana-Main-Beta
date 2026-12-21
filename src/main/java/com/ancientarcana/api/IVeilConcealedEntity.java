package com.ancientarcana.api;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Implement on any custom entity disguised as an Overworld entity or object.
 * When caught inside Veilbreaker's 50x50 full-height radius, onVeilBroken() is invoked
 * so the entity permanently drops its disguise and reveals its true form.
 */
public interface IVeilConcealedEntity {
    /** @return true while this entity is still hidden under its disguise. */
    boolean isVeilConcealed();

    /** Called once when Veilbreaker shatters this entity's disguise. Must reveal permanently. */
    void onVeilBroken(ServerLevel level, @Nullable Player caster);

    /** @return true once this entity has been permanently revealed. */
    default boolean isVeilRevealed() {
        return !isVeilConcealed();
    }
}
