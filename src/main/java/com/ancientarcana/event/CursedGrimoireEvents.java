package com.ancientarcana.event;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.api.VeilbreakerRevealEvent;
import com.ancientarcana.entity.AncientGrimoireEntity;
import com.ancientarcana.entity.CursedAncientGrimoireEntity;
import com.ancientarcana.registry.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * Casting Veilbreaker over a placed, closed Ancient Grimoire strips its outer veil and transforms it
 * into a locked Cursed Ancient Grimoire (which requires a Cursed Key from the Cursed Wizard to open).
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CursedGrimoireEvents {
    private static final DustParticleOptions CURSED_CRIMSON = new DustParticleOptions(new Vector3f(0.84F, 0.08F, 0.28F), 1.35F);
    private static final DustParticleOptions CURSED_VIOLET = new DustParticleOptions(new Vector3f(0.64F, 0.14F, 0.88F), 1.25F);

    @SubscribeEvent
    public static void onVeilbreakerRevealEntity(VeilbreakerRevealEvent.EntityReveal event) {
        if (!(event.getEntity() instanceof AncientGrimoireEntity grimoire)) {
            return;
        }
        if (grimoire.getBookState() != AncientGrimoireEntity.STATE_CLOSED || !grimoire.isAlive()) {
            return;
        }

        ServerLevel level = event.getLevel();
        CursedAncientGrimoireEntity cursed = new CursedAncientGrimoireEntity(ModEntities.CURSED_ANCIENT_GRIMOIRE.get(), level);
        cursed.setPos(grimoire.getX(), grimoire.getY(), grimoire.getZ());
        cursed.setPlacedYaw(grimoire.getPlacedYaw());
        cursed.setOwnerUUID(grimoire.getOwnerUUID());
        cursed.setUnlocked(false);
        cursed.setBookState(CursedAncientGrimoireEntity.STATE_CLOSED_LOCKED);

        grimoire.discard();
        level.addFreshEntity(cursed);

        level.sendParticles(CURSED_CRIMSON, cursed.getX(), cursed.getY() + 0.45D, cursed.getZ(), 28, 0.35D, 0.25D, 0.35D, 0.04D);
        level.sendParticles(CURSED_VIOLET, cursed.getX(), cursed.getY() + 0.45D, cursed.getZ(), 22, 0.35D, 0.25D, 0.35D, 0.04D);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, cursed.getX(), cursed.getY() + 0.50D, cursed.getZ(), 16, 0.28D, 0.22D, 0.28D, 0.03D);
        level.playSound(null, cursed.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.BLOCKS, 0.55F, 1.35F);
        level.playSound(null, cursed.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1.0F, 0.65F);

        if (event.getCaster() instanceof ServerPlayer sp) {
            sp.displayClientMessage(
                    Component.translatable("message.ancient_arcana.grimoire_cursed_transform")
                            .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD),
                    true
            );
        }
        event.setRevealed(true);
    }
}
