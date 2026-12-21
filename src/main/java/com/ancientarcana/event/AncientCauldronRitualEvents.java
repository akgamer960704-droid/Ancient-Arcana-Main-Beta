package com.ancientarcana.event;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.util.IAlchemistCauldronExt;
import io.redspace.ironsspellbooks.block.alchemist_cauldron.AlchemistCauldronTile;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.List;

/**
 * Handles right-clicking ritual ingredients directly into an Alchemist Cauldron,
 * checking live 5-minute countdown status with an empty hand, Shift+Right-Click reclaiming,
 * and dropping stored ritual ingredients safely if the cauldron is broken.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class AncientCauldronRitualEvents {
    private static final int TOTAL_RITUAL_TICKS = 6000;
    private static final DustParticleOptions GOLD_SPARK = new DustParticleOptions(new Vector3f(0.96F, 0.80F, 0.28F), 1.1F);

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickCauldron(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof AlchemistCauldronTile cauldron) || !(cauldron instanceof IAlchemistCauldronExt ext)) {
            return;
        }

        Player player = event.getEntity();
        ItemStack held = event.getItemStack();

        // 1. Right-click with a valid ritual ingredient when cauldron holds Mythic Ink (or ritual items)
        if (!held.isEmpty() && ext.ancientArcana$getMythicInkMb() >= 250) {
            if (!level.isClientSide) {
                if (ext.ancientArcana$tryInsertRitualItem(held)) {
                    if (!player.getAbilities().instabuild) {
                        held.shrink(1);
                    }
                    cauldron.setChanged();
                    level.sendBlockUpdated(pos, level.getBlockState(pos), level.getBlockState(pos), 3);
                    level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.65F, 1.15F);
                    level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.75F, 1.05F);
                    if (level instanceof ServerLevel sl) {
                        sl.sendParticles(GOLD_SPARK, pos.getX() + 0.5D, pos.getY() + 0.92D, pos.getZ() + 0.5D,
                                10, 0.18D, 0.14D, 0.18D, 0.03D);
                    }
                    if (player instanceof ServerPlayer sp) {
                        sendStatusMessage(sp, ext);
                    }
                    event.setCanceled(true);
                    event.setCancellationResult(InteractionResult.CONSUME);
                }
            } else {
                // Let server handle insertion cleanly for Mythic-Ink cauldrons
                if (isPotentialRitualItem(held)) {
                    event.setCanceled(true);
                    event.setCancellationResult(InteractionResult.SUCCESS);
                }
            }
            return;
        }

        // 2. Empty-hand interactions when ritual items are already inside the cauldron
        if (held.isEmpty() && !ext.ancientArcana$getRitualItems().isEmpty()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
            if (level.isClientSide || !(player instanceof ServerPlayer sp)) {
                return;
            }
            if (player.isShiftKeyDown()) {
                ItemStack popped = ext.ancientArcana$popLastRitualItem();
                if (!popped.isEmpty()) {
                    if (!player.getInventory().add(popped)) {
                        player.drop(popped, false);
                    }
                    cauldron.setChanged();
                    level.sendBlockUpdated(pos, level.getBlockState(pos), level.getBlockState(pos), 3);
                    level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.7F, 1.0F);
                    sp.displayClientMessage(
                            Component.translatable("message.ancient_arcana.cauldron_removed", popped.getHoverName())
                                    .withStyle(ChatFormatting.YELLOW),
                            true
                    );
                }
            } else {
                sendStatusMessage(sp, ext);
            }
        }
    }

    private static boolean isPotentialRitualItem(ItemStack stack) {
        String id = stack.getItem().builtInRegistryHolder().key().location().toString();
        return id.equals("irons_spellbooks:netherite_spell_book")
                || id.equals("irons_spellbooks:lost_knowledge_fragment")
                || id.equals("irons_spellbooks:mana_upgrade_orb")
                || id.equals("ancient_arcana:ancient_orb")
                || id.equals("ancient_arcana:ancient_mana_upgrade_orb");
    }

    private static void sendStatusMessage(ServerPlayer player, IAlchemistCauldronExt ext) {
        if (ext.ancientArcana$isRitualActive()) {
            String name = ext.ancientArcana$getActiveRitualName();
            if (!ext.ancientArcana$hasHeat()) {
                player.displayClientMessage(
                        Component.translatable("message.ancient_arcana.cauldron_need_heat", name)
                                .withStyle(ChatFormatting.RED),
                        true
                );
                return;
            }
            int remSec = Math.max(1, (TOTAL_RITUAL_TICKS - ext.ancientArcana$getRitualTicks() + 19) / 20);
            int mins = remSec / 60;
            int secs = remSec % 60;
            String timeStr = String.format("%d:%02d", mins, secs);
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.cauldron_progress", name, timeStr)
                            .withStyle(ChatFormatting.GOLD),
                    true
            );
        } else {
            int inkMb = ext.ancientArcana$getMythicInkMb();
            int count = ext.ancientArcana$getRitualItems().size();
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.cauldron_staging", inkMb, count)
                            .withStyle(ChatFormatting.AQUA),
                    true
            );
        }
    }

    @SubscribeEvent
    public static void onBreakCauldron(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockPos pos = event.getPos();
        BlockEntity be = serverLevel.getBlockEntity(pos);
        if (be instanceof AlchemistCauldronTile && be instanceof IAlchemistCauldronExt ext) {
            List<ItemStack> stored = ext.ancientArcana$getRitualItems();
            for (ItemStack s : stored) {
                if (!s.isEmpty()) {
                    serverLevel.addFreshEntity(new ItemEntity(
                            serverLevel, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, s.copy()
                    ));
                }
            }
            ext.ancientArcana$clearRitualItems();
        }
    }
}
