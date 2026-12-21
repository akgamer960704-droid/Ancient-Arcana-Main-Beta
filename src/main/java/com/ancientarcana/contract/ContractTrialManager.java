package com.ancientarcana.contract;

import com.ancientarcana.aegis.AegisSealData;
import com.ancientarcana.event.OverdrawEvents;
import com.ancientarcana.network.ModNetwork;
import com.ancientarcana.network.packet.SyncContractTrialPacket;
import com.ancientarcana.registry.ModBlocks;
import com.ancientarcana.registry.ModEffects;
import com.ancientarcana.util.AncientSpellHelper;
import com.ancientarcana.world.AnotherWorldDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Orchestrates Sovereign Contract 1v1 trials inside the 500x500x100 (auto-expanding) Starry Void Dimension.
 */
public final class ContractTrialManager {
    public static final int BASE_ARENA_HALF = 250; // 500x500 blocks
    public static final int ARENA_HEIGHT = 100;
    public static final int ARENA_FLOOR_Y = 64;
    public static final int VANISH_FADE_TICKS = 28; // 1.4s smooth opacity 0.50 -> 0.00 fade without red death

    private static final UUID TRIAL_HP_MOD = UUID.fromString("4f18e2aa-6c91-4d82-89b4-2139e0a44110");
    private static final UUID TRIAL_ATK_MOD = UUID.fromString("7a94c512-2d13-4c89-a2f8-891b33c61202");

    private static final AtomicInteger ARENA_SLOT_COUNTER = new AtomicInteger(0);
    private static final Map<UUID, ActiveTrial> ACTIVE_TRIALS = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> TRIAL_MOB_TO_PLAYER = new ConcurrentHashMap<>();

    public static final class ActiveTrial {
        public final UUID playerUuid;
        public final ResourceKey<Level> returnDimension;
        public final Vec3 returnPos;
        public final float returnYaw;
        public final float returnPitch;
        public final UUID originalOverworldMobUuid;
        public final ResourceLocation mobTypeId;
        public final AncientSpellHelper.MobTier tier;
        public final BlockPos arenaCenter;
        public final int arenaHalfSize;
        public final UUID trialMobUuid;
        public final int trialMobEntityId;
        public boolean fadingOut = false;
        public int fadeTicks = 0;

        public ActiveTrial(
                UUID playerUuid,
                ResourceKey<Level> returnDimension,
                Vec3 returnPos,
                float returnYaw,
                float returnPitch,
                UUID originalOverworldMobUuid,
                ResourceLocation mobTypeId,
                AncientSpellHelper.MobTier tier,
                BlockPos arenaCenter,
                int arenaHalfSize,
                UUID trialMobUuid,
                int trialMobEntityId) {
            this.playerUuid = playerUuid;
            this.returnDimension = returnDimension;
            this.returnPos = returnPos;
            this.returnYaw = returnYaw;
            this.returnPitch = returnPitch;
            this.originalOverworldMobUuid = originalOverworldMobUuid;
            this.mobTypeId = mobTypeId;
            this.tier = tier;
            this.arenaCenter = arenaCenter;
            this.arenaHalfSize = arenaHalfSize;
            this.trialMobUuid = trialMobUuid;
            this.trialMobEntityId = trialMobEntityId;
        }
    }

    private ContractTrialManager() {
    }

    public static boolean isInTrial(UUID playerUuid) {
        return playerUuid != null && ACTIVE_TRIALS.containsKey(playerUuid);
    }

    @Nullable
    public static ActiveTrial getTrial(UUID playerUuid) {
        return playerUuid != null ? ACTIVE_TRIALS.get(playerUuid) : null;
    }

    @Nullable
    public static ActiveTrial getTrialByMob(UUID mobUuid) {
        UUID pid = mobUuid != null ? TRIAL_MOB_TO_PLAYER.get(mobUuid) : null;
        return pid != null ? ACTIVE_TRIALS.get(pid) : null;
    }

    public static boolean isTrialMob(@Nullable Entity entity) {
        return entity != null && TRIAL_MOB_TO_PLAYER.containsKey(entity.getUUID());
    }

    public static void startContractTrial(ServerLevel sourceLevel, ServerPlayer player, Mob sourceMob, AncientSpellHelper.MobTier tier) {
        MinecraftServer server = sourceLevel.getServer();
        ServerLevel voidLevel = server.getLevel(AnotherWorldDimensions.STARRY_VOID_LEVEL);
        if (voidLevel == null) {
            player.displayClientMessage(Component.literal("Starry Void Trial Dimension is not loaded.").withStyle(ChatFormatting.RED), true);
            OverdrawEvents.resumeOverdrawAfterTrial(player);
            return;
        }

        ResourceLocation mobId = ForgeRegistries.ENTITY_TYPES.getKey(sourceMob.getType());
        if (mobId == null) {
            OverdrawEvents.resumeOverdrawAfterTrial(player);
            return;
        }

        // Dynamic auto-expansion: 500x500 minimum, expands automatically if a colossal modded mob exceeds 500x500!
        float mobW = AncientSpellHelper.getEffectiveMobWidth(sourceMob);
        int arenaHalf = Math.max(BASE_ARENA_HALF, (int) Math.ceil(mobW * 0.75F) + 32);

        int slot = ARENA_SLOT_COUNTER.getAndIncrement();
        BlockPos arenaCenter = new BlockPos(slot * 2048, ARENA_FLOOR_Y, 0);

        // Build clean invisible barrier floor under the initial duel zone (and auto-support player/mob feet on tick)
        ensureFloorPatch(voidLevel, arenaCenter, 20);

        // Spawn 1.5x empowered 50% translucent trial copy inside the Starry Void
        EntityType<?> type = sourceMob.getType();
        Entity created = type.create(voidLevel);
        if (!(created instanceof Mob trialMob)) {
            OverdrawEvents.resumeOverdrawAfterTrial(player);
            return;
        }

        // Preserve equipment/weapons so mobs with weapon slots use them in battle!
        for (var slotEq : net.minecraft.world.entity.EquipmentSlot.values()) {
            ItemStack eq = sourceMob.getItemBySlot(slotEq);
            if (!eq.isEmpty()) {
                trialMob.setItemSlot(slotEq, eq.copy());
            }
        }

        double spawnOffset = Math.max(12.0D, mobW * 0.8D + 8.0D);
        trialMob.moveTo(arenaCenter.getX() + 0.5D, ARENA_FLOOR_Y + 1.0D, arenaCenter.getZ() + 0.5D - spawnOffset, 0.0F, 0.0F);
        empowerTrialMob(trialMob, tier);
        voidLevel.addFreshEntity(trialMob);

        // Freeze source Overworld mob quietly while the trial runs (will vanish on either victory or defeat)
        sourceMob.setNoAi(true);
        sourceMob.setInvulnerable(true);
        sourceMob.setGlowingTag(false);

        ActiveTrial trial = new ActiveTrial(
                player.getUUID(),
                sourceLevel.dimension(),
                player.position(),
                player.getYRot(),
                player.getXRot(),
                sourceMob.getUUID(),
                mobId,
                tier,
                arenaCenter,
                arenaHalf,
                trialMob.getUUID(),
                trialMob.getId()
        );
        ACTIVE_TRIALS.put(player.getUUID(), trial);
        TRIAL_MOB_TO_PLAYER.put(trialMob.getUUID(), player.getUUID());

        // Teleport ONLY the challenger (no tamed creatures or summons follow) into the Starry Void!
        player.stopRiding();
        player.teleportTo(voidLevel, arenaCenter.getX() + 0.5D, ARENA_FLOOR_Y + 1.0D, arenaCenter.getZ() + 0.5D + 8.0D, 180.0F, 0.0F);
        trialMob.setTarget(player);

        // Sync 50% translucency + subtle glow + Starry Void arena state to client
        ModNetwork.sendToPlayer(player, SyncContractTrialPacket.start(trialMob.getId(), 0.50F, arenaCenter, arenaHalf));
        voidLevel.playSound(null, player.blockPosition(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 1.0F, 0.85F);
        player.displayClientMessage(
                Component.translatable("message.ancient_arcana.contract_trial_begin", trialMob.getDisplayName())
                        .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD),
                true
        );
    }

    private static void empowerTrialMob(Mob mob, AncientSpellHelper.MobTier tier) {
        // 1.5x Health & 1.5x Attack Damage
        AttributeInstance maxHp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (maxHp != null) {
            maxHp.addPermanentModifier(new AttributeModifier(TRIAL_HP_MOD, "Contract Trial HP", 0.50D, AttributeModifier.Operation.MULTIPLY_TOTAL));
            mob.setHealth(mob.getMaxHealth());
        }
        AttributeInstance atk = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) {
            atk.addPermanentModifier(new AttributeModifier(TRIAL_ATK_MOD, "Contract Trial Attack", 0.50D, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }

        // Strip flee/panic AI & apply custom Rage effect so it NEVER runs away on low HP
        List<Goal> fleeGoals = new ArrayList<>();
        for (WrappedGoal wg : mob.goalSelector.getAvailableGoals()) {
            Goal g = wg.getGoal();
            if (g instanceof PanicGoal || g.getClass().getSimpleName().toLowerCase().contains("avoid")
                    || g.getClass().getSimpleName().toLowerCase().contains("flee")) {
                fleeGoals.add(g);
            }
        }
        for (Goal g : fleeGoals) {
            mob.goalSelector.removeGoal(g);
        }

        if (tier == AncientSpellHelper.MobTier.PASSIVE || tier == AncientSpellHelper.MobTier.NEUTRAL) {
            float baseRam = (tier == AncientSpellHelper.MobTier.NEUTRAL) ? 8.5F : 6.5F;
            mob.goalSelector.addGoal(1, new ContractRamAttackGoal(mob, 1.38D, baseRam));
        }

        mob.addEffect(new MobEffectInstance(ModEffects.CONTRACT_RAGE.get(), 20 * 60 * 60, 0, false, false, true));
        mob.setGlowingTag(true);
        mob.setPersistenceRequired();
    }

    /** Called when the trial mob reaches <= 0 HP: starts smooth 0% opacity vanish instead of vanilla red fall-over death! */
    public static void beginVictoryVanish(ServerLevel voidLevel, ActiveTrial trial, Mob trialMob) {
        if (trial.fadingOut) return;
        trial.fadingOut = true;
        trial.fadeTicks = 0;

        trialMob.setHealth(1.0F);
        trialMob.setNoAi(true);
        trialMob.setInvulnerable(true);
        trialMob.setDeltaMovement(Vec3.ZERO);
        trialMob.setGlowingTag(false); // Loses its glow as opacity fades to 0%
        trialMob.removeEffect(ModEffects.CONTRACT_RAGE.get());

        ServerPlayer player = voidLevel.getServer().getPlayerList().getPlayer(trial.playerUuid);
        if (player != null) {
            ModNetwork.sendToPlayer(player, SyncContractTrialPacket.fade(trial.trialMobEntityId, 0.50F, false));
        }
        voidLevel.playSound(null, trialMob.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2F, 1.25F);
    }

    /** Called when player takes a fatal hit in the trial: Cursed Wizard defeat rule (full heal, zero loss, mob vanishes). */
    public static void handlePlayerDefeat(MinecraftServer server, ServerPlayer player, ActiveTrial trial) {
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.clearFire();
        player.removeAllEffects();

        cleanupTrialAndReturn(server, player, trial, false);
        player.displayClientMessage(
                Component.translatable("message.ancient_arcana.contract_trial_defeat")
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                true
        );
    }

    public static void tickTrials(MinecraftServer server) {
        if (ACTIVE_TRIALS.isEmpty()) return;
        ServerLevel voidLevel = server.getLevel(AnotherWorldDimensions.STARRY_VOID_LEVEL);
        if (voidLevel == null) return;

        for (ActiveTrial trial : List.copyOf(ACTIVE_TRIALS.values())) {
            ServerPlayer player = server.getPlayerList().getPlayer(trial.playerUuid);
            Entity mobObj = voidLevel.getEntity(trial.trialMobUuid);

            if (player == null || !player.isAlive()) {
                cleanupTrialAndReturn(server, player, trial, false);
                continue;
            }

            // Ensure invisible solid floor under player & trial mob across the 500x500+ arena!
            ensureFloorPatch(voidLevel, player.blockPosition().atY(ARENA_FLOOR_Y), 3);
            if (mobObj instanceof Mob m) {
                ensureFloorPatch(voidLevel, m.blockPosition().atY(ARENA_FLOOR_Y), 3);
            }

            // Clamp player & mob strictly inside the dynamic arena bounds (500x500x100 or auto-expanded)
            clampInsideArena(player, trial);
            if (mobObj instanceof Mob trialMob) {
                clampInsideArena(trialMob, trial);

                if (trial.fadingOut) {
                    trial.fadeTicks++;
                    float alpha = Math.max(0.0F, 0.50F * (1.0F - (trial.fadeTicks / (float) VANISH_FADE_TICKS)));
                    ModNetwork.sendToPlayer(player, SyncContractTrialPacket.fade(trial.trialMobEntityId, alpha, false));
                    if (trial.fadeTicks % 4 == 0) {
                        voidLevel.sendParticles(ParticleTypes.END_ROD, trialMob.getX(), trialMob.getY() + trialMob.getBbHeight() * 0.5D, trialMob.getZ(),
                                8, trialMob.getBbWidth() * 0.4D, trialMob.getBbHeight() * 0.4D, trialMob.getBbWidth() * 0.4D, 0.02D);
                    }
                    if (trial.fadeTicks >= VANISH_FADE_TICKS) {
                        cleanupTrialAndReturn(server, player, trial, true);
                    }
                } else {
                    // Enforce Rage relentless targeting every 10 ticks
                    if (trialMob.tickCount % 10 == 0) {
                        trialMob.setTarget(player);
                        if (!trialMob.hasEffect(ModEffects.CONTRACT_RAGE.get())) {
                            trialMob.addEffect(new MobEffectInstance(ModEffects.CONTRACT_RAGE.get(), 20 * 60 * 60, 0, false, false, true));
                        }
                    }
                }
            } else if (!trial.fadingOut) {
                // Mob vanished unexpectedly -> complete victory safely
                cleanupTrialAndReturn(server, player, trial, true);
            }
        }
    }

    private static void clampInsideArena(Entity e, ActiveTrial trial) {
        double minX = trial.arenaCenter.getX() - trial.arenaHalfSize + 2.0D;
        double maxX = trial.arenaCenter.getX() + trial.arenaHalfSize - 2.0D;
        double minZ = trial.arenaCenter.getZ() - trial.arenaHalfSize + 2.0D;
        double maxZ = trial.arenaCenter.getZ() + trial.arenaHalfSize - 2.0D;
        double minY = ARENA_FLOOR_Y + 0.5D;
        double maxY = ARENA_FLOOR_Y + ARENA_HEIGHT - 2.0D;

        double nx = Math.max(minX, Math.min(maxX, e.getX()));
        double ny = Math.max(minY, Math.min(maxY, e.getY()));
        double nz = Math.max(minZ, Math.min(maxZ, e.getZ()));
        if (nx != e.getX() || ny != e.getY() || nz != e.getZ()) {
            e.teleportTo(nx, ny, nz);
            e.setDeltaMovement(Vec3.ZERO);
        }
    }

    private static void ensureFloorPatch(ServerLevel voidLevel, BlockPos centerFloor, int radius) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                pos.set(centerFloor.getX() + dx, ARENA_FLOOR_Y, centerFloor.getZ() + dz);
                if (voidLevel.getBlockState(pos).isAir()) {
                    voidLevel.setBlock(pos, ModBlocks.CURSED_DOMAIN_BARRIER.get().defaultBlockState(), 2);
                }
            }
        }
    }

    private static void cleanupTrialAndReturn(MinecraftServer server, @Nullable ServerPlayer player, ActiveTrial trial, boolean victory) {
        ACTIVE_TRIALS.remove(trial.playerUuid);
        TRIAL_MOB_TO_PLAYER.remove(trial.trialMobUuid);

        // Discard trial mob cleanly (0 drops, 0 XP)
        ServerLevel voidLevel = server.getLevel(AnotherWorldDimensions.STARRY_VOID_LEVEL);
        if (voidLevel != null) {
            Entity trialMob = voidLevel.getEntity(trial.trialMobUuid);
            if (trialMob != null) {
                if (trialMob instanceof Mob m) {
                    AegisSealData.clearBossEvents(m);
                }
                trialMob.discard();
            }
        }

        // Discard original Overworld mob on BOTH victory (absorbed into scroll) AND defeat (player must find a new mob)!
        ServerLevel returnLevel = server.getLevel(trial.returnDimension);
        if (returnLevel != null) {
            Entity orig = returnLevel.getEntity(trial.originalOverworldMobUuid);
            if (orig != null) {
                if (orig instanceof Mob m) {
                    AegisSealData.clearBossEvents(m);
                }
                orig.discard();
            }
        }

        if (player != null) {
            ModNetwork.sendToPlayer(player, SyncContractTrialPacket.end());
            if (returnLevel != null) {
                player.teleportTo(returnLevel, trial.returnPos.x, trial.returnPos.y, trial.returnPos.z, trial.returnYaw, trial.returnPitch);
            }
            if (victory) {
                ItemStack scroll = ContractSummonManager.createContractScrollStack(trial.mobTypeId, trial.tier, 1);
                if (!scroll.isEmpty()) {
                    if (!player.getInventory().add(scroll)) {
                        player.drop(scroll, false);
                    }
                    player.displayClientMessage(
                            Component.translatable("message.ancient_arcana.contract_scroll_claimed", scroll.getHoverName())
                                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD),
                            true
                    );
                }
            }
            // Start paused Overdraw now that the player has left the Starry Void arena!
            OverdrawEvents.resumeOverdrawAfterTrial(player);
        }
    }
}
