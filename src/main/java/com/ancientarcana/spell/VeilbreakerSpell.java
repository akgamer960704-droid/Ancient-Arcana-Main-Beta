package com.ancientarcana.spell;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.entity.VeilbreakerZoneEntity;
import com.ancientarcana.network.ModNetwork;
import com.ancientarcana.network.packet.PlayChantAudioPacket;
import com.ancientarcana.registry.ModSchools;
import com.ancientarcana.util.RealClockCooldownManager;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.AutoSpellConfig;
import io.redspace.ironsspellbooks.api.spells.CastResult;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.CastType;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;
import io.redspace.ironsspellbooks.player.ClientMagicData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/**
 * Veilbreaker — Ancient School Revelation Spell (Pages 5–6 of Ancient Grimoire).
 * - Cast Type: Instant
 * - Mana Cost: 5K MP (below 20K threshold -> does not trigger Overdraw)
 * - Cooldown: 15 real-life minutes persisted via RealClockCooldownManager (bypassed in Creative)
 * - Range: 50x50 circle (radius 25 blocks) centered on caster, spanning full world build height
 * - Duration: 30 seconds (subtle glowing outer border + X-ray glow on revealed hidden blocks/entities)
 */
@AutoSpellConfig
public class VeilbreakerSpell extends AbstractSpell implements IAncientSpell {
    private static final ResourceLocation SPELL_ID = AncientArcana.id("veilbreaker");
    private static final ResourceLocation SKETCH_ICON = AncientArcana.id("textures/gui/grimoire/veilbreaker_sketch.png");

    public static final int VEILBREAKER_MANA_COST = 5_000;        // 5K MP
    public static final int VEILBREAKER_COOLDOWN_SECONDS = 900;   // 15 real-life minutes

    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.LEGENDARY)
            .setSchoolResource(ModSchools.ANCIENT_RESOURCE)
            .setMaxLevel(1)
            .setCooldownSeconds(VEILBREAKER_COOLDOWN_SECONDS)
            .setAllowCrafting(true)
            .build();

    public VeilbreakerSpell() {
        this.baseManaCost = VEILBREAKER_MANA_COST;
        this.manaCostPerLevel = 0;
        this.baseSpellPower = 100;
        this.spellPowerPerLevel = 0;
        this.castTime = 0;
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
        return CastType.INSTANT;
    }

    @Override
    public boolean usesVoiceChant() {
        return false;
    }

    @Override
    public boolean usesCinematicCamera() {
        return false;
    }

    @Override
    public ResourceLocation getGrimoireSketchIcon() {
        return SKETCH_ICON;
    }

    @Override
    public String getGrimoireSubtitle() {
        return "ANCIENT SCHOOL  \u2022  MYTHIC REVELATION";
    }

    @Override
    public String getGrimoireRightHeader() {
        return "SHATTERED VEIL";
    }

    @Override
    public String getGrimoireCategory() {
        return "revelation";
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
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.empty();
    }

    @Override
    public Optional<SoundEvent> getCastFinishSound() {
        return Optional.empty();
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        return List.of(
                Component.translatable("ui.ancient_arcana.veilbreaker_range", "50x50"),
                Component.translatable("ui.ancient_arcana.veilbreaker_height"),
                Component.translatable("ui.ancient_arcana.veilbreaker_duration", "30s")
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
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel serverLevel) {
            VeilbreakerZoneEntity zone = new VeilbreakerZoneEntity(serverLevel, entity, entity.position());
            serverLevel.addFreshEntity(zone);

            // Start shared Ancient spell BG music for the 30-second gaze (NO camera hijack, NO borrowed voice chant!)
            ModNetwork.sendToTrackingAndSelf(entity, PlayChantAudioPacket.startAmbientOnly(entity.getId()));

            // Godly celestial sky-opening resonance
            serverLevel.playSound(null, entity.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.6F, 1.15F);
            serverLevel.playSound(null, entity.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.8F, 0.62F);
            serverLevel.playSound(null, entity.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.35F, 0.88F);

            if (entity instanceof ServerPlayer sp && !sp.getAbilities().instabuild) {
                RealClockCooldownManager.startCooldown(sp, this);
            }
        }
        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }
}
