package com.ancientarcana.spell;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.data.PlayerAncientData;
import com.ancientarcana.data.VoiceProfile;
import com.ancientarcana.entity.CursedWizardEntity;
import com.ancientarcana.entity.DisintegrationCircleEntity;
import com.ancientarcana.event.OverdrawEvents;
import com.ancientarcana.network.ModNetwork;
import com.ancientarcana.network.packet.PlayChantAudioPacket;
import com.ancientarcana.network.packet.SyncCinematicCameraPacket;
import com.ancientarcana.registry.ModEffects;
import com.ancientarcana.registry.ModSchools;
import com.ancientarcana.registry.ModSounds;
import com.ancientarcana.util.AncientSpellHelper;
import com.ancientarcana.util.RealClockCooldownManager;
import com.ancientarcana.util.RitualLockManager;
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
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.player.ClientMagicData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.Optional;

@AutoSpellConfig
public class DisintegrationSpell extends AbstractSpell implements IAncientSpell {
    private static final ResourceLocation SPELL_ID = AncientArcana.id("disintegration");
    private static final ResourceLocation SKETCH_ICON = AncientArcana.id("textures/gui/grimoire/disintegration_sketch.png");

    // 32.0s (640 ticks) total ritual synced to Male (29.88s + 1.49s) and Female (30.59s + 1.41s) clips
    public static final int RITUAL_CAST_TICKS = 640;
    public static final int DISINTEGRATION_MANA_COST = 50_000;       // 50K Mana
    public static final int DISINTEGRATION_COOLDOWN_SECONDS = 9000;  // 2.5 real-life hours
    private static final int MALE_NAME_TRIGGER_TICK = 602;
    private static final int FEMALE_NAME_TRIGGER_TICK = 610;
    private static final float TARGET_RANGE = 32.0F;
    private static final float MAX_TARGET_WIDTH = 5.0F;

    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.LEGENDARY)
            .setSchoolResource(ModSchools.ANCIENT_RESOURCE)
            .setMaxLevel(1)
            .setCooldownSeconds(DISINTEGRATION_COOLDOWN_SECONDS)
            .setAllowCrafting(true)
            .build();

    public DisintegrationSpell() {
        this.baseManaCost = DISINTEGRATION_MANA_COST;
        this.manaCostPerLevel = 0;
        this.baseSpellPower = 100;
        this.spellPowerPerLevel = 0;
        this.castTime = RITUAL_CAST_TICKS;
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
        return RITUAL_CAST_TICKS;
    }

    @Override
    public boolean isUnstoppableMythic() {
        return true;
    }

    @Override
    public boolean usesVoiceChant() {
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
        return "ANCIENT SCHOOL  \u2022  MYTHIC RITUAL";
    }

    @Override
    public String getGrimoireRightHeader() {
        return "SACRED PRISM";
    }

    @Override
    public String getGrimoireCategory() {
        return "annihilation";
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
        if (player == null) {
            return false;
        }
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
                Component.translatable("ui.ancient_arcana.circle_size", "5x5"),
                Component.translatable("ui.ancient_arcana.target_single"),
                Component.translatable("ui.ancient_arcana.ritual_duration", "32s")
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
        HitResult hit = Utils.raycastForEntity(level, entity, TARGET_RANGE, true, 0.35F);
        if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity target && target.isAlive()) {
            if (target instanceof CursedWizardEntity) {
                if (entity instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.ancient_arcana.cursed_wizard_spell_immune").withStyle(ChatFormatting.RED),
                            true
                    );
                }
                return false;
            }
            if (AncientSpellHelper.isBossEntity(target)) {
                if (entity instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.ancient_arcana.disintegration_no_boss").withStyle(ChatFormatting.RED),
                            true
                    );
                }
                return false;
            }
            if (target.getBbWidth() > MAX_TARGET_WIDTH) {
                if (entity instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.ancient_arcana.disintegration_too_large").withStyle(ChatFormatting.RED),
                            true
                    );
                }
                return false;
            }
            playerMagicData.setAdditionalCastData(new DisintegrationCastData(target));
            if (entity instanceof ServerPlayer serverPlayer) {
                Utils.sendTargetedNotification(serverPlayer, target, this);
            }
            return true;
        }

        if (entity instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.ancient_arcana.disintegration_no_target").withStyle(ChatFormatting.RED),
                    true
            );
        }
        return false;
    }

    @Override
    public void onServerPreCast(Level level, int spellLevel, LivingEntity entity, MagicData playerMagicData) {
        super.onServerPreCast(level, spellLevel, entity, playerMagicData);
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!(playerMagicData.getAdditionalCastData() instanceof DisintegrationCastData castData)) {
            return;
        }
        LivingEntity target = castData.getTarget(serverLevel);
        if (target == null || !target.isAlive()) {
            return;
        }

        if (entity instanceof ServerPlayer serverPlayer) {
            RitualLockManager.lockPlayer(serverPlayer);

            // Start voice chant at full max volume (1.0F) + shared chant background music
            VoiceProfile profile = PlayerAncientData.getVoiceProfile(serverPlayer);
            ResourceLocation chantId = (profile == VoiceProfile.FEMALE)
                    ? ModSounds.DISINTEGRATION_CHANT_FEMALE.getId()
                    : ModSounds.DISINTEGRATION_CHANT_MALE.getId();
            ModNetwork.sendToTrackingAndSelf(
                    serverPlayer,
                    PlayChantAudioPacket.playWithAmbient(serverPlayer.getId(), chantId, 1.0F)
            );

            if (this.usesCinematicCamera()) {
                ModNetwork.sendToPlayer(serverPlayer, SyncCinematicCameraPacket.start(target.getId(), RITUAL_CAST_TICKS));
            }
        }

        target.addEffect(new MobEffectInstance(ModEffects.SACRED_DAZE.get(), 40, 0, false, false, true));
        if (target instanceof ServerPlayer targetPlayer) {
            MagicData targetMagic = MagicData.getPlayerMagicData(targetPlayer);
            if (targetMagic != null && targetMagic.isCasting()) {
                Utils.serverSideCancelCast(targetPlayer, true);
            }
        }

        DisintegrationCircleEntity circle = new DisintegrationCircleEntity(serverLevel, entity, target, RITUAL_CAST_TICKS);
        serverLevel.addFreshEntity(circle);
        castData.setCircleEntityUUID(circle.getUUID());
    }

    @Override
    public void onServerCastTick(Level level, int spellLevel, LivingEntity entity, MagicData playerMagicData) {
        super.onServerCastTick(level, spellLevel, entity, playerMagicData);
        if (level.isClientSide || !(entity instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!(playerMagicData.getAdditionalCastData() instanceof DisintegrationCastData castData)) {
            return;
        }

        int elapsed = playerMagicData.getCastDuration() - playerMagicData.getCastDurationRemaining();
        VoiceProfile profile = PlayerAncientData.getVoiceProfile(serverPlayer);
        int nameTriggerTick = (profile == VoiceProfile.FEMALE) ? FEMALE_NAME_TRIGGER_TICK : MALE_NAME_TRIGGER_TICK;

        if (!castData.isNamePlayed() && elapsed >= nameTriggerTick) {
            castData.markNamePlayed();
            ResourceLocation nameId = (profile == VoiceProfile.FEMALE)
                    ? ModSounds.DISINTEGRATION_NAME_FEMALE.getId()
                    : ModSounds.DISINTEGRATION_NAME_MALE.getId();
            ModNetwork.sendToTrackingAndSelf(serverPlayer, PlayChantAudioPacket.playShout(serverPlayer.getId(), nameId, 1.0F));
        }
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel serverLevel
                && playerMagicData.getAdditionalCastData() instanceof DisintegrationCastData castData) {
            Entity circleObj = castData.getCircleEntityUUID() != null ? serverLevel.getEntity(castData.getCircleEntityUUID()) : null;
            if (circleObj instanceof DisintegrationCircleEntity circle) {
                circle.triggerExecution(serverLevel, entity);
            }
        }
        if (entity instanceof ServerPlayer serverPlayer) {
            ModNetwork.sendToPlayer(serverPlayer, PlayChantAudioPacket.impactBang(serverPlayer.getId()));
            if (this.usesCinematicCamera()) {
                ModNetwork.sendToPlayer(serverPlayer, SyncCinematicCameraPacket.impact());
            }
            if (!serverPlayer.getAbilities().instabuild) {
                RealClockCooldownManager.startCooldown(serverPlayer, this);
                OverdrawEvents.triggerFromManaCost(serverPlayer, this.getManaCost(spellLevel));
            }
        }
        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }

    @Override
    public void onServerCastComplete(Level level, int spellLevel, LivingEntity entity, MagicData playerMagicData, boolean cancelled) {
        if (entity instanceof ServerPlayer serverPlayer) {
            RitualLockManager.unlockPlayer(serverPlayer);
            if (cancelled) {
                ModNetwork.sendToTrackingAndSelf(serverPlayer, PlayChantAudioPacket.stop(serverPlayer.getId()));
                if (this.usesCinematicCamera()) {
                    ModNetwork.sendToPlayer(serverPlayer, SyncCinematicCameraPacket.stop());
                }
            } else {
                ModNetwork.sendToTrackingAndSelf(serverPlayer, PlayChantAudioPacket.fadeAmbientOnly(serverPlayer.getId()));
            }
        }
        if (cancelled && level instanceof ServerLevel serverLevel
                && playerMagicData.getAdditionalCastData() instanceof DisintegrationCastData castData) {
            Entity circleObj = castData.getCircleEntityUUID() != null ? serverLevel.getEntity(castData.getCircleEntityUUID()) : null;
            if (circleObj instanceof DisintegrationCircleEntity circle) {
                circle.abortRitual(serverLevel);
            }
        }
        super.onServerCastComplete(level, spellLevel, entity, playerMagicData, cancelled);
    }
}
