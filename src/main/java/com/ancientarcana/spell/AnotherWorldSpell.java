package com.ancientarcana.spell;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.AnotherWorldCircleEntity;
import com.ancientarcana.entity.AnotherWorldGateEntity;
import com.ancientarcana.event.OverdrawEvents;
import com.ancientarcana.network.ModNetwork;
import com.ancientarcana.network.packet.PlayChantAudioPacket;
import com.ancientarcana.network.packet.SyncAnotherWorldTremorPacket;
import com.ancientarcana.network.packet.SyncCinematicCameraPacket;
import com.ancientarcana.registry.ModSchools;
import com.ancientarcana.util.RealClockCooldownManager;
import com.ancientarcana.util.RitualLockManager;
import com.ancientarcana.world.AnotherWorldDimensions;
import com.ancientarcana.world.AnotherWorldSavedData;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.AutoSpellConfig;
import io.redspace.ironsspellbooks.api.spells.CastResult;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.CastType;
import io.redspace.ironsspellbooks.api.spells.SpellAnimations;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;
import io.redspace.ironsspellbooks.api.util.AnimationHolder;
import io.redspace.ironsspellbooks.player.ClientMagicData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Optional;

/**
 * Another World — Cursed Ancient Grimoire Mythic Ritual:
 * - Stats: 500,000 Mana | 2.5 min (3,000 ticks) unstoppable cast | 10 real-life hour cooldown.
 * - Overworld-only (blocked inside Another World or overlapping any existing 100x100 sanctuary).
 * - Progressively flattens & clears a permanent 100x100 sanctuary with earthquake tremors,
 *   raises the permanent unbreakable Another World Gate (v3), and links it to a 10,000-block-isolated
 *   Superflat sanctuary inside ancient_arcana:another_world.
 */
@AutoSpellConfig
public class AnotherWorldSpell extends AbstractSpell implements IAncientSpell {
    private static final ResourceLocation SPELL_ID = AncientArcana.id("another_world");
    private static final ResourceLocation SKETCH_ICON = AncientArcana.id("textures/gui/grimoire/another_world_sketch.png");

    public static final int ANOTHER_WORLD_MANA = 500_000;
    public static final int ANOTHER_WORLD_CAST_TICKS = 3_000;        // 2.5 real-life minutes
    public static final int ANOTHER_WORLD_COOLDOWN_SECONDS = 36_000; // 10 real-life hours

    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.LEGENDARY)
            .setSchoolResource(ModSchools.ANCIENT_RESOURCE)
            .setMaxLevel(1)
            .setCooldownSeconds(ANOTHER_WORLD_COOLDOWN_SECONDS)
            .setAllowCrafting(true)
            .build();

    public AnotherWorldSpell() {
        this.baseManaCost = ANOTHER_WORLD_MANA;
        this.manaCostPerLevel = 0;
        this.baseSpellPower = 100;
        this.spellPowerPerLevel = 0;
        this.castTime = ANOTHER_WORLD_CAST_TICKS;
    }

    @Override
    public ResourceLocation getSpellResource() {
        return SPELL_ID;
    }

    @Override
    public DefaultConfig getDefaultConfig() {
        return this.defaultConfig;
    }

    @Override
    public CastType getCastType() {
        return CastType.LONG;
    }

    @Override
    public int getEffectiveCastTime(int spellLevel, LivingEntity entity) {
        return ANOTHER_WORLD_CAST_TICKS;
    }

    @Override
    public boolean isCursedGrimoireSpell() {
        return true;
    }

    @Override
    public boolean isUnstoppableMythic() {
        return true;
    }

    @Override
    public boolean usesCinematicCamera() {
        return true;
    }

    @Override
    public ResourceLocation getGrimoireSketchIcon() {
        return SKETCH_ICON;
    }

    @Override
    public String getGrimoireSubtitle() {
        return "CURSED ARCANA  •  DIMENSIONAL GENESIS";
    }

    @Override
    public String getGrimoireRightHeader() {
        return "SANCTUARY RITE";
    }

    @Override
    public String getGrimoireCategory() {
        return "dimension";
    }

    @Override
    public boolean allowLooting() {
        return false;
    }

    @Override
    public boolean requiresLearning() {
        return true;
    }

    @Override
    public boolean canBeCraftedBy(Player player) {
        return isLearned(player);
    }

    @Override
    public boolean isLearned(Player player) {
        if (player == null) return false;
        if (player.level().isClientSide) {
            return ClientMagicData.getSyncedSpellData(player).isSpellLearned(this);
        }
        return MagicData.getPlayerMagicData(player).getSyncedData().isSpellLearned(this);
    }

    @Override
    public boolean canBeInterrupted(Player player) {
        return false;
    }

    @Override
    public boolean stopSoundOnCancel() {
        return false;
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.empty();
    }

    @Override
    public Optional<SoundEvent> getCastFinishSound() {
        return Optional.empty();
    }

    @Override
    public AnimationHolder getCastStartAnimation() {
        return SpellAnimations.ANIMATION_CONTINUOUS_OVERHEAD;
    }

    @Override
    public AnimationHolder getCastFinishAnimation() {
        return SpellAnimations.ANIMATION_LONG_CAST_FINISH;
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                Component.translatable("ui.ancient_arcana.sanctuary_size", "100x100"),
                Component.translatable("ui.ancient_arcana.ritual_duration", "2m 30s")
        );
    }

    @Override
    public CastResult canBeCastedBy(int spellLevel, CastSource castSource, MagicData playerMagicData, Player player) {
        if (player != null && player.getAbilities().instabuild) {
            return new CastResult(CastResult.Type.SUCCESS);
        }
        if (player != null && !player.level().isClientSide && RealClockCooldownManager.isOnCooldown(player, this)) {
            long rem = RealClockCooldownManager.getRemainingMs(player, this);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.translatable("message.ancient_arcana.real_cooldown",
                                getDisplayName(sp),
                                RealClockCooldownManager.formatRemaining(rem)).withStyle(ChatFormatting.RED),
                        true
                );
            }
            return new CastResult(CastResult.Type.FAILURE);
        }
        return super.canBeCastedBy(spellLevel, castSource, playerMagicData, player);
    }

    @Override
    public boolean checkPreCastConditions(Level level, int spellLevel, LivingEntity entity, MagicData playerMagicData) {
        if (!level.dimension().equals(Level.OVERWORLD)) {
            if (entity instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.translatable("message.ancient_arcana.another_world_overworld_only")
                                .withStyle(ChatFormatting.RED),
                        true
                );
            }
            return false;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return true;
        }
        float yaw = Math.round(entity.getYRot() / 90.0F) * 90.0F;
        double rad = Math.toRadians(yaw);
        BlockPos sanctuaryCenter = BlockPos.containing(
                entity.getX() - Math.sin(rad) * 14.0D,
                entity.getY(),
                entity.getZ() + Math.cos(rad) * 14.0D
        );

        AnotherWorldSavedData data = AnotherWorldSavedData.get(serverLevel.getServer());
        if (data.overlapsExistingOverworldSanctuary(sanctuaryCenter)) {
            if (entity instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.translatable("message.ancient_arcana.another_world_overlap")
                                .withStyle(ChatFormatting.RED),
                        true
                );
            }
            return false;
        }

        playerMagicData.setAdditionalCastData(new AnotherWorldCastData(sanctuaryCenter, yaw));
        return true;
    }

    @Override
    public void onServerPreCast(Level level, int spellLevel, LivingEntity entity, MagicData playerMagicData) {
        super.onServerPreCast(level, spellLevel, entity, playerMagicData);
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (!(playerMagicData.getAdditionalCastData() instanceof AnotherWorldCastData castData)) return;

        BlockPos center = castData.getSanctuaryCenter();
        AnotherWorldCircleEntity circle = new AnotherWorldCircleEntity(
                serverLevel, center.getX() + 0.5D, center.getY() + 0.05D, center.getZ() + 0.5D
        );
        serverLevel.addFreshEntity(circle);
        castData.setCircleUuid(circle.getUUID());

        serverLevel.playSound(null, center, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 3.0F, 0.72F);
        if (entity instanceof ServerPlayer sp) {
            RitualLockManager.lockPlayer(sp);
            ModNetwork.sendToTrackingAndSelf(sp, PlayChantAudioPacket.startAmbientOnly(sp.getId()));
            ModNetwork.sendToPlayer(sp, SyncCinematicCameraPacket.startScaled(circle.getId(), ANOTHER_WORLD_CAST_TICKS, 3.2F, 180));
            ModNetwork.sendToPlayer(sp, new SyncAnotherWorldTremorPacket(0.55F, 80));
        }
    }

    @Override
    public void onServerCastTick(Level level, int spellLevel, LivingEntity entity, MagicData playerMagicData) {
        super.onServerCastTick(level, spellLevel, entity, playerMagicData);
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (!(playerMagicData.getAdditionalCastData() instanceof AnotherWorldCastData castData)) return;

        int elapsed = playerMagicData.getCastDuration() - playerMagicData.getCastDurationRemaining();
        BlockPos center = castData.getSanctuaryCenter();

        // Progressively flatten & clear 100x100 sanctuary in concentric rings across ticks 100..2600 (lag-free!)
        if (elapsed >= 100 && elapsed % 45 == 0 && castData.getClearedRingIndex() <= AnotherWorldDimensions.SANCTUARY_HALF_SIZE) {
            int ring = castData.getClearedRingIndex();
            clearSanctuaryRing(serverLevel, center, ring);
            castData.setClearedRingIndex(ring + 1);
            if (entity instanceof ServerPlayer sp && ring % 4 == 0) {
                ModNetwork.sendToPlayer(sp, new SyncAnotherWorldTremorPacket(0.45F + (ring / 50.0F) * 0.75F, 48));
            }
        }

        // At 20 seconds remaining, ramp circle into portal_emerge surge
        if (elapsed == ANOTHER_WORLD_CAST_TICKS - 400 && castData.getCircleUuid() != null) {
            Entity cObj = serverLevel.getEntity(castData.getCircleUuid());
            if (cObj instanceof AnotherWorldCircleEntity circle) {
                circle.setPhase(AnotherWorldCircleEntity.PHASE_PORTAL_EMERGE);
            }
            if (entity instanceof ServerPlayer sp) {
                ModNetwork.sendToPlayer(sp, new SyncAnotherWorldTremorPacket(1.35F, 120));
            }
        }

        if (elapsed % 10 == 0) {
            serverLevel.sendParticles(ParticleTypes.END_ROD, center.getX() + 0.5D, center.getY() + 1.5D, center.getZ() + 0.5D,
                    14, 14.0D, 3.0D, 14.0D, 0.03D);
        }
    }

    private static void clearSanctuaryRing(ServerLevel level, BlockPos center, int r) {
        int cy = center.getY();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                int wx = center.getX() + dx;
                int wz = center.getZ() + dz;
                // Solid floor at cy - 1
                pos.set(wx, cy - 1, wz);
                BlockState floorState = level.getBlockState(pos);
                if (floorState.isAir() || !floorState.getFluidState().isEmpty()) {
                    level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                } else if (Math.abs(dx) <= 10 && Math.abs(dz) <= 10) {
                    level.setBlock(pos, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 2);
                }
                // Clear trees, hills, structures up to +24 above sanctuary floor (skip indestructible bedrock/barriers)
                for (int dy = 0; dy <= 24; dy++) {
                    pos.set(wx, cy + dy, wz);
                    BlockState st = level.getBlockState(pos);
                    if (!st.isAir() && st.getDestroySpeed(level, pos) >= 0.0F) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel serverLevel
                && playerMagicData.getAdditionalCastData() instanceof AnotherWorldCastData castData) {
            BlockPos center = castData.getSanctuaryCenter();
            // Finish any remaining clearing rings immediately
            for (int r = castData.getClearedRingIndex(); r <= AnotherWorldDimensions.SANCTUARY_HALF_SIZE; r++) {
                clearSanctuaryRing(serverLevel, center, r);
            }

            // Register permanent 100x100 Sanctuary + paired 10,000-block-isolated Another World dimension slot
            AnotherWorldSavedData data = AnotherWorldSavedData.get(serverLevel.getServer());
            AnotherWorldSavedData.PortalRecord rec = data.registerPortal(entity.getUUID(), center, castData.getFacingYaw());

            // Spawn permanent unbreakable Another World Gate in emerging animation (8.5s)
            AnotherWorldGateEntity gate = new AnotherWorldGateEntity(
                    serverLevel,
                    center.getX() + 0.5D,
                    center.getY(),
                    center.getZ() + 0.5D,
                    castData.getFacingYaw(),
                    entity.getUUID(),
                    rec.portalId,
                    true
            );
            serverLevel.addFreshEntity(gate);
            rec.overworldGateUuid = gate.getUUID();
            data.setDirty();

            // Pre-create counterpart gate inside ancient_arcana:another_world if dimension is loaded
            ServerLevel dimLevel = serverLevel.getServer().getLevel(AnotherWorldDimensions.ANOTHER_WORLD_LEVEL);
            if (dimLevel != null) {
                AnotherWorldGateEntity.ensureDimensionCounterpartGate(dimLevel, rec);
            }

            // Trigger circle vanish gracefully
            if (castData.getCircleUuid() != null) {
                Entity cObj = serverLevel.getEntity(castData.getCircleUuid());
                if (cObj instanceof AnotherWorldCircleEntity circle) {
                    circle.setPhase(AnotherWorldCircleEntity.PHASE_VANISH);
                }
            }

            if (entity instanceof ServerPlayer sp) {
                ModNetwork.sendToPlayer(sp, SyncCinematicCameraPacket.impact());
                ModNetwork.sendToPlayer(sp, new SyncAnotherWorldTremorPacket(2.0F, 90));
                if (!sp.getAbilities().instabuild) {
                    RealClockCooldownManager.startCooldown(sp, this);
                    OverdrawEvents.triggerFromManaCost(sp, this.getManaCost(spellLevel));
                }
                sp.displayClientMessage(
                        Component.translatable("message.ancient_arcana.another_world_created")
                                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                        true
                );
            }
        }
        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }

    @Override
    public void onServerCastComplete(Level level, int spellLevel, LivingEntity entity, MagicData playerMagicData, boolean cancelled) {
        if (entity instanceof ServerPlayer sp) {
            RitualLockManager.unlockPlayer(sp);
            if (cancelled) {
                ModNetwork.sendToTrackingAndSelf(sp, PlayChantAudioPacket.stop(sp.getId()));
                ModNetwork.sendToPlayer(sp, SyncCinematicCameraPacket.stop());
            } else {
                ModNetwork.sendToTrackingAndSelf(sp, PlayChantAudioPacket.fadeAmbientOnly(sp.getId()));
            }
        }
        if (cancelled && level instanceof ServerLevel serverLevel
                && playerMagicData.getAdditionalCastData() instanceof AnotherWorldCastData castData
                && castData.getCircleUuid() != null) {
            Entity cObj = serverLevel.getEntity(castData.getCircleUuid());
            if (cObj instanceof AnotherWorldCircleEntity circle) {
                circle.setPhase(AnotherWorldCircleEntity.PHASE_VANISH);
            }
        }
        super.onServerCastComplete(level, spellLevel, entity, playerMagicData, cancelled);
    }
}
