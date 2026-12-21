package com.ancientarcana.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Implement on any custom Block or BlockEntity disguised as a normal Overworld block.
 * When caught inside Veilbreaker's 50x50 full-height radius, onVeilBroken() is invoked
 * so the block permanently transforms into its true self.
 */
public interface IVeilConcealedBlock {
    /** @return true while the block at this position is still disguised. */
    boolean isVeilConcealed(Level level, BlockPos pos, BlockState state);

    /** Called once when Veilbreaker exposes this block. Must reveal permanently. */
    void onVeilBroken(ServerLevel level, BlockPos pos, BlockState state, @Nullable Player caster);
}
