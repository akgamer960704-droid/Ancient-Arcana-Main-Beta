package com.ancientarcana.item;

import com.ancientarcana.entity.AncientGrimoireEntity;
import com.ancientarcana.registry.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public class AncientGrimoireItem extends Item {
    public static final int REQUIRED_MANA = 1000;

    public AncientGrimoireItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        BlockPos clickedPos = context.getClickedPos();
        Direction face = context.getClickedFace();
        BlockState clickedState = level.getBlockState(clickedPos);

        BlockPos supportPos = (face == Direction.UP) ? clickedPos : clickedPos.relative(face).below();
        BlockPos spawnPos = supportPos.above();
        BlockState supportState = level.getBlockState(supportPos);

        if (!supportState.isFaceSturdy(level, supportPos, Direction.UP) && !clickedState.isSolid()) {
            if (!level.isClientSide && player != null) {
                player.displayClientMessage(
                        Component.translatable("message.ancient_arcana.grimoire_place_solid").withStyle(ChatFormatting.RED),
                        true
                );
            }
            return InteractionResult.FAIL;
        }

        if (!level.getBlockState(spawnPos).canBeReplaced()) {
            return InteractionResult.FAIL;
        }

        AABB checkBox = new AABB(spawnPos).inflate(0.15D);
        if (!level.getEntitiesOfClass(AncientGrimoireEntity.class, checkBox).isEmpty()) {
            return InteractionResult.FAIL;
        }

        if (level instanceof ServerLevel serverLevel) {
            AncientGrimoireEntity grimoire = new AncientGrimoireEntity(ModEntities.ANCIENT_GRIMOIRE.get(), serverLevel);
            grimoire.setPos(spawnPos.getX() + 0.5D, spawnPos.getY(), spawnPos.getZ() + 0.5D);
            float facingYaw = player != null ? Math.round(player.getYRot() / 90.0F) * 90.0F : 0.0F;
            grimoire.setPlacedYaw(facingYaw);
            if (player != null) {
                grimoire.setOwnerUUID(player.getUUID());
            }

            serverLevel.addFreshEntity(grimoire);
            serverLevel.playSound(null, spawnPos, SoundEvents.BOOK_PUT, SoundSource.BLOCKS, 1.0F, 0.85F);

            ItemStack stack = context.getItemInHand();
            if (player == null || !player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }

        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
