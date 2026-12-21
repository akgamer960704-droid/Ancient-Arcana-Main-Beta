package com.ancientarcana.event;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.EldritchManuscriptEntity;
import com.ancientarcana.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Replaces Iron's Spells' flat 2D Eldritch Manuscript interaction with our placeable 3D Eldritch Manuscript entity.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class EldritchManuscriptEvents {

    private static boolean isEldritchManuscript(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
        return EldritchManuscriptEntity.ELDRITCH_MANUSCRIPT_ITEM_ID.equals(id);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack stack = event.getItemStack();
        if (!isEldritchManuscript(stack)) {
            return;
        }

        Level level = event.getLevel();
        Player player = event.getEntity();
        BlockPos clickedPos = event.getPos();
        Direction face = event.getFace() != null ? event.getFace() : Direction.UP;
        BlockState clickedState = level.getBlockState(clickedPos);

        BlockPos supportPos = (face == Direction.UP) ? clickedPos : clickedPos.relative(face).below();
        BlockPos spawnPos = supportPos.above();
        BlockState supportState = level.getBlockState(supportPos);

        event.setCanceled(true);

        if ((!supportState.isFaceSturdy(level, supportPos, Direction.UP) && !clickedState.isSolid())
                || !level.getBlockState(spawnPos).canBeReplaced()) {
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }

        AABB checkBox = new AABB(spawnPos).inflate(0.15D);
        if (!level.getEntitiesOfClass(EldritchManuscriptEntity.class, checkBox).isEmpty()) {
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }

        if (level instanceof ServerLevel serverLevel) {
            EldritchManuscriptEntity manuscript = new EldritchManuscriptEntity(ModEntities.ELDRITCH_MANUSCRIPT.get(), serverLevel);
            manuscript.setPos(spawnPos.getX() + 0.5D, spawnPos.getY(), spawnPos.getZ() + 0.5D);
            float facingYaw = player != null ? Math.round(player.getYRot() / 90.0F) * 90.0F : 0.0F;
            manuscript.setPlacedYaw(facingYaw);
            if (player != null) {
                manuscript.setOwnerUUID(player.getUUID());
            }

            serverLevel.addFreshEntity(manuscript);
            serverLevel.playSound(null, spawnPos, SoundEvents.BOOK_PUT, SoundSource.BLOCKS, 1.0F, 0.85F);
            serverLevel.playSound(null, spawnPos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.55F, 0.9F);

            if (player == null || !player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }

        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (isEldritchManuscript(event.getItemStack())) {
            // Suppress Iron's Spells' flat 2D screen when right-clicking in air
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.PASS);
        }
    }
}
