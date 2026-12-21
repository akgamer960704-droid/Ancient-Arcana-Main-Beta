package com.ancientarcana.item;

import com.ancientarcana.entity.AncientGrimoireEntity;
import com.ancientarcana.entity.CursedAncientGrimoireEntity;
import com.ancientarcana.registry.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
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

public class CursedAncientGrimoireItem extends Item {
    public static final int REQUIRED_MANA = 5000;
    public static final String NBT_UNLOCKED = "CursedGrimoireUnlocked";

    public CursedAncientGrimoireItem(Properties properties) {
        super(properties);
    }

    public static boolean isItemUnlocked(ItemStack stack) {
        if (stack.isEmpty() || !stack.hasTag()) return false;
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getBoolean(NBT_UNLOCKED);
    }

    public static void setItemUnlocked(ItemStack stack, boolean unlocked) {
        if (unlocked) {
            stack.getOrCreateTag().putBoolean(NBT_UNLOCKED, true);
        } else if (stack.hasTag()) {
            stack.getTag().remove(NBT_UNLOCKED);
        }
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
        if (!level.getEntitiesOfClass(AncientGrimoireEntity.class, checkBox).isEmpty()
                || !level.getEntitiesOfClass(CursedAncientGrimoireEntity.class, checkBox).isEmpty()) {
            return InteractionResult.FAIL;
        }

        if (level instanceof ServerLevel serverLevel) {
            ItemStack stack = context.getItemInHand();
            boolean unlocked = isItemUnlocked(stack);
            CursedAncientGrimoireEntity grimoire = new CursedAncientGrimoireEntity(ModEntities.CURSED_ANCIENT_GRIMOIRE.get(), serverLevel);
            grimoire.setPos(spawnPos.getX() + 0.5D, spawnPos.getY(), spawnPos.getZ() + 0.5D);
            float facingYaw = player != null ? Math.round(player.getYRot() / 90.0F) * 90.0F : 0.0F;
            grimoire.setPlacedYaw(facingYaw);
            grimoire.setUnlocked(unlocked);
            grimoire.setBookState(unlocked ? CursedAncientGrimoireEntity.STATE_CLOSED_UNLOCKED : CursedAncientGrimoireEntity.STATE_CLOSED_LOCKED);
            if (player != null) {
                grimoire.setOwnerUUID(player.getUUID());
            }
            serverLevel.addFreshEntity(grimoire);
            serverLevel.playSound(null, spawnPos, SoundEvents.BOOK_PUT, SoundSource.BLOCKS, 1.0F, 0.72F);

            if (player == null || !player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
