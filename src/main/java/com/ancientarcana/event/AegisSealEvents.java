package com.ancientarcana.event;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.aegis.AegisSealData;
import com.ancientarcana.entity.AegisSealCircleEntity;
import com.ancientarcana.item.AncientShearsItem;
import com.ancientarcana.network.ModNetwork;
import com.ancientarcana.network.packet.SyncShearsAnimPacket;
import com.ancientarcana.registry.ModItems;
import com.ancientarcana.util.AncientSpellHelper;
import com.ancientarcana.util.RealClockCooldownManager;
import io.redspace.ironsspellbooks.item.weapons.StaffItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class AegisSealEvents {

    /** Subjugation 1 HP clamp: mob cannot die during subjugation; dropping to <= 1 HP completes pacifist taming! */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Mob mob) || entity.level().isClientSide) return;
        if (!AegisSealData.isSubjugating(mob)) return;

        if (mob.getHealth() - event.getAmount() <= 1.0F) {
            event.setAmount(0.0F);
            event.setCanceled(true);
            mob.setHealth(1.0F);
            completeSubjugationTame((ServerLevel) mob.level(), mob);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide) return;
        if (!AegisSealData.isSubjugating(mob)) return;
        event.setCanceled(true);
        mob.setHealth(1.0F);
        completeSubjugationTame((ServerLevel) mob.level(), mob);
    }

    private static void completeSubjugationTame(ServerLevel level, Mob mob) {
        UUID ownerUuid = AegisSealData.getSubjugatorUuid(mob);
        UUID circleUuid = AegisSealData.getCircleUuid(mob);
        boolean isBoss = AncientSpellHelper.isBossEntity(mob);

        ServerPlayer owner = ownerUuid != null ? level.getServer().getPlayerList().getPlayer(ownerUuid) : null;
        if (ownerUuid != null) {
            RealClockCooldownManager.setMythicLocked(ownerUuid, false);
        }

        if (circleUuid != null) {
            Entity cObj = level.getEntity(circleUuid);
            if (cObj instanceof AegisSealCircleEntity circle) {
                circle.setPhase(AegisSealCircleEntity.PHASE_COMPLETE);
            }
        }

        if (owner != null) {
            AegisSealData.finalizePacifistTame(mob, owner, isBoss);
            level.sendParticles(ParticleTypes.END_ROD, mob.getX(), mob.getY() + mob.getBbHeight() * 0.5D, mob.getZ(),
                    36, mob.getBbWidth() * 0.6D, mob.getBbHeight() * 0.5D, mob.getBbWidth() * 0.6D, 0.06D);
            level.playSound(null, mob.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.1F, 1.05F);
            owner.displayClientMessage(
                    Component.translatable("message.ancient_arcana.aegis_tamed", mob.getDisplayName())
                            .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                    true
            );
            if (isBoss) {
                // Stop active boss music on all nearby clients
                AABB near = mob.getBoundingBox().inflate(96.0D);
                for (ServerPlayer sp : level.getEntitiesOfClass(ServerPlayer.class, near)) {
                    ModNetwork.sendToPlayer(sp, SyncShearsAnimPacket.stopBossMusic());
                }
            }
        } else {
            AegisSealData.clearSubjugation(mob);
        }
    }

    /** Strict pacifism: Aegis-Sealed mobs NEVER acquire any combat target. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Mob mob && AegisSealData.isSealed(mob)) {
            event.setNewTarget(null);
            event.setCanceled(true);
        }
    }

    /** Strict pacifism: Aegis-Sealed mobs NEVER deal attack damage (and owner cannot accidentally hurt them). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof Mob mob && AegisSealData.isSealed(mob)) {
            event.setCanceled(true);
            return;
        }
        if (event.getEntity() instanceof Mob target && AegisSealData.isSealed(target) && attacker instanceof Player p) {
            UUID owner = AegisSealData.getOwnerUuid(target);
            if (owner != null && owner.equals(p.getUUID()) && !p.isShiftKeyDown()) {
                event.setCanceled(true);
            }
        }
    }

    /** Command AI loop: Sit/Stay, Wander (10x10 strict zone), Follow + continuous pacifism enforcement. */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Mob mob) || mob.level().isClientSide) return;
        if (!AegisSealData.isSealed(mob)) return;

        // Enforce pacifism & boss-bar suppression continuously
        if (mob.getTarget() != null) {
            mob.setTarget(null);
        }
        if (mob.tickCount % 40 == 0 && mob.getPersistentData().getCompound(AegisSealData.ROOT_TAG).getBoolean("WasBoss")) {
            AegisSealData.clearBossEvents(mob);
        }

        // Skip navigation overrides while being ridden by a player
        if (mob.isVehicle()) return;

        int mode = AegisSealData.getCommandMode(mob);
        Vec3 anchor = AegisSealData.getAnchorPos(mob);

        if (mode == AegisSealData.MODE_STAY) {
            mob.getNavigation().stop();
            mob.setDeltaMovement(0.0D, mob.getDeltaMovement().y, 0.0D);
        } else if (mode == AegisSealData.MODE_WANDER) {
            // Strict 10x10 area centered on anchorPos (±5 blocks X & Z)
            double dx = mob.getX() - anchor.x;
            double dz = mob.getZ() - anchor.z;
            if (Math.abs(dx) > 5.0D || Math.abs(dz) > 5.0D) {
                mob.getNavigation().moveTo(anchor.x, anchor.y, anchor.z, 1.05D);
            } else if (mob.tickCount % 70 == 0 && mob.getNavigation().isDone() && mob.getRandom().nextFloat() < 0.45F) {
                double rx = anchor.x + (mob.getRandom().nextDouble() * 8.4D - 4.2D);
                double rz = anchor.z + (mob.getRandom().nextDouble() * 8.4D - 4.2D);
                mob.getNavigation().moveTo(rx, anchor.y, rz, 0.85D);
            }
        } else if (mode == AegisSealData.MODE_FOLLOW) {
            UUID ownerUuid = AegisSealData.getOwnerUuid(mob);
            if (ownerUuid != null && mob.level() instanceof ServerLevel sl) {
                ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(ownerUuid);
                if (owner != null && owner.level() == mob.level()) {
                    double distSq = mob.distanceToSqr(owner);
                    if (distSq > 28.0D * 28.0D) {
                        mob.teleportTo(owner.getX() + 1.5D, owner.getY(), owner.getZ() + 1.5D);
                    } else if (distSq > 4.5D * 4.5D && mob.tickCount % 10 == 0) {
                        mob.getNavigation().moveTo(owner, 1.2D);
                    } else if (distSq <= 3.0D * 3.0D) {
                        mob.getNavigation().stop();
                    }
                }
            }
        }
    }

    /**
     * Right-click interactions on Aegis-Sealed mobs:
     * 1. Ancient Shears -> Harvest 1 random native loot drop once per 5 in-game days + two-handed snip anim!
     * 2. Any Magical Staff -> Cycle Sit/Stay, Wander (10x10), Follow!
     * 3. Empty Hand -> Mount rideable sealed mobs!
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(event.getTarget() instanceof Mob mob) || !AegisSealData.isSealed(mob)) return;

        Player player = event.getEntity();
        UUID owner = AegisSealData.getOwnerUuid(mob);
        if (owner != null && !owner.equals(player.getUUID()) && !player.getAbilities().instabuild) {
            return;
        }

        ItemStack held = player.getMainHandItem();

        // 1. Ancient Shears — 5-day cooldown single random loot drop harvest
        if (held.is(ModItems.ANCIENT_SHEARS.get())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
            if (player.level() instanceof ServerLevel serverLevel && player instanceof ServerPlayer sp) {
                handleAncientShearsHarvest(serverLevel, sp, mob, held);
            }
            return;
        }

        // 2. Any Magical Staff (Iron's Spells StaffItem or modded magical staff/wand) -> cycle command mode
        if (isMagicalStaff(held)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
            if (!player.level().isClientSide && player instanceof ServerPlayer sp) {
                int nextMode = (AegisSealData.getCommandMode(mob) + 1) % 3;
                AegisSealData.setCommandMode(mob, nextMode, mob.position());
                sp.displayClientMessage(
                        Component.translatable("message.ancient_arcana.aegis_command_mode",
                                mob.getDisplayName(), AegisSealData.getCommandModeName(nextMode))
                                .withStyle(ChatFormatting.AQUA),
                        true
                );
                mob.level().playSound(null, mob.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 1.25F);
            }
            return;
        }

        // 3. Empty-hand right-click -> mount any rideable sealed mob
        if (held.isEmpty() && !player.isShiftKeyDown() && isRideableMob(mob)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
            if (!player.level().isClientSide) {
                player.startRiding(mob, true);
            }
        }
    }

    private static void handleAncientShearsHarvest(ServerLevel level, ServerPlayer player, Mob mob, ItemStack shearsStack) {
        long worldTick = level.getGameTime();
        long remTicks = AegisSealData.getRemainingShearCooldownTicks(mob, worldTick);
        if (remTicks > 0L && !player.getAbilities().instabuild) {
            double remDays = Math.ceil((remTicks / 24000.0D) * 10.0D) / 10.0D;
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.shears_cooldown",
                            mob.getDisplayName(), String.valueOf(remDays))
                            .withStyle(ChatFormatting.RED),
                    true
            );
            return;
        }

        // Play synchronized GeckoLib 3D shears snip + two-handed PlayerAnimator snip!
        if (shearsStack.getItem() instanceof AncientShearsItem shearsItem) {
            shearsItem.triggerSnipAnimation(level, player, shearsStack);
        }
        ModNetwork.sendToTrackingAndSelf(player, SyncShearsAnimPacket.snip(player.getId()));
        level.playSound(null, mob.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1.1F, 0.85F);
        level.playSound(null, mob.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 1.20F);
        level.sendParticles(ParticleTypes.CRIMSON_SPORE, mob.getX(), mob.getY() + mob.getBbHeight() * 0.6D, mob.getZ(),
                18, 0.4D, 0.4D, 0.4D, 0.04D);

        // Roll the mob's native entity loot table and spawn strictly 1 random loot item
        ResourceLocation tableId = mob.getLootTable();
        LootTable table = level.getServer().getLootData().getLootTable(tableId);
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.THIS_ENTITY, mob)
                .withParameter(LootContextParams.ORIGIN, mob.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(player))
                .withParameter(LootContextParams.KILLER_ENTITY, player)
                .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player)
                .withLuck(player.getLuck())
                .create(LootContextParamSets.ENTITY);

        List<ItemStack> drops = table.getRandomItems(params);
        if (drops.isEmpty()) {
            // Re-roll up to 6 times for rare-drop mobs so a 5-day shear feels rewarding
            for (int i = 0; i < 6 && drops.isEmpty(); i++) {
                drops = table.getRandomItems(params);
            }
        }

        if (!drops.isEmpty()) {
            ItemStack chosen = drops.get(level.random.nextInt(drops.size())).copy();
            chosen.setCount(1);
            ItemEntity dropEnt = new ItemEntity(level, mob.getX(), mob.getY() + mob.getBbHeight() * 0.5D, mob.getZ(), chosen);
            dropEnt.setDeltaMovement(0.0D, 0.24D, 0.0D);
            level.addFreshEntity(dropEnt);
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.shears_harvested", chosen.getHoverName())
                            .withStyle(ChatFormatting.LIGHT_PURPLE),
                    true
            );
        } else {
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.shears_no_loot", mob.getDisplayName())
                            .withStyle(ChatFormatting.GRAY),
                    true
            );
        }

        if (!player.getAbilities().instabuild) {
            AegisSealData.markSheared(mob, worldTick);
        }
    }

    private static boolean isMagicalStaff(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.getItem() instanceof StaffItem) return true;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id != null) {
            String path = id.getPath().toLowerCase();
            if (path.contains("staff") || path.contains("wand") || path.contains("scepter") || path.contains("sceptre")) {
                return true;
            }
        }
        String cls = stack.getItem().getClass().getSimpleName().toLowerCase();
        return cls.contains("staff") || cls.contains("wand") || cls.contains("scepter");
    }

    private static boolean isRideableMob(Mob mob) {
        if (mob instanceof AbstractHorse || mob instanceof Saddleable) {
            return true;
        }
        String cls = mob.getClass().getSimpleName().toLowerCase();
        return cls.contains("dragon") || cls.contains("mount") || cls.contains("horse") || cls.contains("griffin") || cls.contains("wyvern");
    }
}
