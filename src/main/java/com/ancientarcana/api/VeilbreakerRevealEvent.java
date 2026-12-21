package com.ancientarcana.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

/**
 * Fired on MinecraftForge.EVENT_BUS whenever Veilbreaker scans a target inside its 50x50 zone.
 * Listeners that reveal custom disguised entities or blocks should call markRevealed() so
 * Veilbreaker envelops the target in dark particles and applies the through-blocks glow.
 */
public abstract class VeilbreakerRevealEvent extends Event {
    private final ServerLevel level;
    @Nullable
    private final Player caster;
    private boolean revealed = false;

    protected VeilbreakerRevealEvent(ServerLevel level, @Nullable Player caster) {
        this.level = level;
        this.caster = caster;
    }

    public ServerLevel getLevel() {
        return this.level;
    }

    @Nullable
    public Player getCaster() {
        return this.caster;
    }

    public boolean isRevealed() {
        return this.revealed;
    }

    public void markRevealed() {
        this.revealed = true;
    }

    public static class EntityReveal extends VeilbreakerRevealEvent {
        private final Entity target;

        public EntityReveal(ServerLevel level, @Nullable Player caster, Entity target) {
            super(level, caster);
            this.target = target;
        }

        public Entity getTarget() {
            return this.target;
        }
    }

    public static class BlockReveal extends VeilbreakerRevealEvent {
        private final BlockPos pos;
        private final BlockState state;

        public BlockReveal(ServerLevel level, @Nullable Player caster, BlockPos pos, BlockState state) {
            super(level, caster);
            this.pos = pos;
            this.state = state;
        }

        public BlockPos getPos() {
            return this.pos;
        }

        public BlockState getState() {
            return this.state;
        }
    }
}
