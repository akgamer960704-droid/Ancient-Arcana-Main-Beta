package com.ancientarcana.spell;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.aegis.AegisSealData;
import com.ancientarcana.entity.AegisSealCircleEntity;
import com.ancientarcana.event.OverdrawEvents;
import com.ancientarcana.registry.ModSchools;
import com.ancientarcana.util.AncientSpellHelper;
import com.ancientarcana.util.RealClockCooldownManager;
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
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import io.redspace.ironsspellbooks.player.ClientMagicData;
import io.redspace.ironsspellbooks.setup.PacketDistributor;
import net.minecraft.ChatFormatting;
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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.Optional;

/**
 * Aegis Seal — Mythic Pacifist Universal Taming Spell (Ancient Grimoire):
 * - Cooldown: 15 real-life minutes; blocks casting any Mythic spell while ritual or subjugation battle is active.
 * - Corrected Tiers:
 *     Neutral: 5,000 MP | 10s (200t)  |  0 XP | Instant tame
 *     Passive: 10,000 MP | 30s (600t) | 10 XP | Subjugation battle to 1 HP -> full heal & tame
 *     Hostile: 25,000 MP | 1m (1200t) | 50 XP | Subjugation battle to 1 HP -> full heal & tame
 *     Boss:    50,000 MP | 2.5m(3000t)|100 XP | Subjugation battle to 1 HP -> full heal, boss bar/music cleared, persistent
 */
@AutoSpellConfig
public class AegisSealSpell extends AbstractSpell implements IAncientSpell {
    private static final ResourceLocation SPELL_ID = AncientArcana.id("aegis_seal");
    private static final ResourceLocation SKETCH_ICON = AncientArcana.id("textures/gui/grimoire/aegis_seal_sketch.png");

    public static final int BASE_MANA = 5_000;
    public static final int COOLDOWN_SECONDS = 900; // 15 minutes
    private static final float TARGET_RANGE = 28.0F;

    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.LEGENDARY)
            .setSchoolResource(ModSchools.ANCIENT_RESOURCE)
            .setMaxLevel(1)
            .setCooldownSeconds(COOLDOWN_SECONDS)
            .setAllowCrafting(true)
            .build();

    public AegisSealSpell() {
        this.baseManaCost = BASE_MANA;
        this.manaCostPerLevel = 0;
        this.baseSpellPower = 100;
        this.spellPowerPerLevel = 0;
        this.castTime = 200; // Neutral default; dynamically overridden per target tier
    }

    public static int getTierManaCost(AncientSpellHelper.MobTier tier) {
        return switch (tier) {
            case NEUTRAL -> 5_000;
            case PASSIVE -> 10_000;
            case HOSTILE -> 25_000;
            case BOSS -> 50_000;
        };
    }

    public static int getTierCastTicks(AncientSpellHelper.MobTier tier) {
        return switch (tier) {
            case NEUTRAL -> 200;    // 10s
            case PASSIVE -> 600;    // 30s
            case HOSTILE -> 1200;   // 1 min
            case BOSS -> 3000;      // 2.5 min
        };
    }

    public static int getTierXpCost(AncientSpellHelper.MobTier tier) {
        return switch (tier) {
            case NEUTRAL -> 0;
            case PASSIVE -> 10;
            case HOSTILE -> 50;
            case BOSS -> 100;
        };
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
        if (entity != null && !entity.level().isClientSide) {
            MagicData md = MagicData.getPlayerMagicData(entity);
            if (md != null && md.getAdditionalCastData() instanceof AegisSealCastData data) {
                return data.getCastDurationTicks();
            }
        }
        return super.getEffectiveCastTime(spellLevel, entity);
    }

    @Override
    public boolean isUnstoppableMythic() {
        return false; // Allows normal movement/dodging if needed; Mythic lockout is enforced separately
    }

    @Override
    public ResourceLocation getGrimoireSketchIcon() {
        return SKETCH_ICON;
    }

    @Override
    public String getGrimoireSubtitle() {
        return "ANCIENT SCHOOL  •  PACIFIST BINDING";
    }

    @Override
    public String getGrimoireRightHeader() {
        return "AEGIS BINDING";
    }

    @Override
    public String getGrimoireCategory() {
        return "binding";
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
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.BEACON_ACTIVATE);
    }

    @Override
    public Optional<SoundEvent> getCastFinishSound() {
        return Optional.of(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE);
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
                Component.translatable("ui.ancient_arcana.aegis_tiers_1"),
                Component.translatable("ui.ancient_arcana.aegis_tiers_2")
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
        if (!(hit instanceof EntityHitResult entityHit) || !(entityHit.getEntity() instanceof Mob target) || !target.isAlive()) {
            if (entity instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.ancient_arcana.aegis_requires_mob").withStyle(ChatFormatting.RED), true);
            }
            return false;
        }
        if (AegisSealData.isSealed(target)) {
            if (entity instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.ancient_arcana.aegis_already_sealed").withStyle(ChatFormatting.GOLD), true);
            }
            return false;
        }

        AncientSpellHelper.MobTier tier = AncientSpellHelper.classifyMobTier(target);
        int reqMana = getTierManaCost(tier);
        int reqXp = getTierXpCost(tier);
        int castTicks = getTierCastTicks(tier);

        if (entity instanceof ServerPlayer sp && !sp.getAbilities().instabuild) {
            if (playerMagicData.getMana() < reqMana) {
                sp.displayClientMessage(
                        Component.translatable("message.ancient_arcana.tier_mana_required",
                                tier.getDisplayName(), AncientSpellHelper.formatCompactNumber(reqMana))
                                .withStyle(ChatFormatting.RED),
                        true
                );
                return false;
            }
            if (sp.experienceLevel < reqXp) {
                sp.displayClientMessage(
                        Component.translatable("message.ancient_arcana.tier_xp_required",
                                tier.getDisplayName(), reqXp)
                                .withStyle(ChatFormatting.RED),
                        true
                );
                return false;
            }
        }

        playerMagicData.setAdditionalCastData(new AegisSealCastData(target.getUUID(), tier, reqMana, reqXp, castTicks));
        return true;
    }

    @Override
    public void onServerPreCast(Level level, int spellLevel, LivingEntity entity, MagicData playerMagicData) {
        super.onServerPreCast(level, spellLevel, entity, playerMagicData);
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (!(playerMagicData.getAdditionalCastData() instanceof AegisSealCastData data)) return;

        Entity tObj = serverLevel.getEntity(data.getTargetMobUuid());
        if (!(tObj instanceof Mob target)) return;

        float scale = AncientSpellHelper.computeAegisCircleScale(target);
        AegisSealCircleEntity circle = new AegisSealCircleEntity(
                serverLevel, target.getX(), target.getY() + 0.04D, target.getZ(), scale, target.getUUID()
        );
        serverLevel.addFreshEntity(circle);
        data.setCircleUuid(circle.getUUID());
        target.setGlowingTag(true);

        if (entity instanceof ServerPlayer sp) {
            RealClockCooldownManager.setMythicLocked(sp.getUUID(), true);
            sp.displayClientMessage(
                    Component.translatable("message.ancient_arcana.aegis_channeling",
                            target.getDisplayName(), data.getTier().getDisplayName()).withStyle(ChatFormatting.AQUA),
                    true
            );
        }
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel serverLevel
                && entity instanceof ServerPlayer sp
                && playerMagicData.getAdditionalCastData() instanceof AegisSealCastData data) {
            Entity tObj = serverLevel.getEntity(data.getTargetMobUuid());
            Entity cObj = data.getCircleUuid() != null ? serverLevel.getEntity(data.getCircleUuid()) : null;

            // Deduct remaining tier mana above BASE_MANA & XP levels in Survival
            if (!sp.getAbilities().instabuild) {
                int extraMana = Math.max(0, data.getTotalManaCost() - BASE_MANA);
                if (extraMana > 0) {
                    playerMagicData.setMana(Math.max(0.0F, playerMagicData.getMana() - extraMana));
                    PacketDistributor.sendToPlayer(sp, new SyncManaPacket(playerMagicData));
                }
                if (data.getXpLevelCost() > 0) {
                    sp.giveExperienceLevels(-data.getXpLevelCost());
                }
                RealClockCooldownManager.startCooldown(sp, this);
                if (data.getTotalManaCost() > OverdrawEvents.OVERDRAW_MANA_THRESHOLD) {
                    OverdrawEvents.triggerFromManaCost(sp, data.getTotalManaCost());
                }
            }

            if (tObj instanceof Mob target && target.isAlive()) {
                if (data.getTier() == AncientSpellHelper.MobTier.NEUTRAL) {
                    // Neutral tier: Instant pacifist tame on cast completion!
                    AegisSealData.finalizePacifistTame(target, sp, false);
                    if (cObj instanceof AegisSealCircleEntity circle) {
                        circle.setPhase(AegisSealCircleEntity.PHASE_COMPLETE);
                    }
                    RealClockCooldownManager.setMythicLocked(sp.getUUID(), false);
                    serverLevel.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + 1.0D, target.getZ(), 28, 0.5D, 0.7D, 0.5D, 0.05D);
                    serverLevel.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2F, 1.1F);
                    sp.displayClientMessage(
                            Component.translatable("message.ancient_arcana.aegis_tamed", target.getDisplayName())
                                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                            true
                    );
                } else {
                    // Passive, Hostile, Boss: Begin subjugation battle (clamp at 1 HP -> full heal & tame)
                    AegisSealData.beginSubjugation(target, sp.getUUID(), data.getCircleUuid());
                    if (cObj instanceof AegisSealCircleEntity circle) {
                        circle.setPhase(AegisSealCircleEntity.PHASE_SUBJUGATION);
                    }
                    // Keep Mythic lockout active until subjugation completes!
                    RealClockCooldownManager.setMythicLocked(sp.getUUID(), true);
                    sp.displayClientMessage(
                            Component.translatable("message.ancient_arcana.aegis_subjugate_prompt", target.getDisplayName())
                                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD),
                            true
                    );
                }
            } else {
                if (cObj instanceof AegisSealCircleEntity circle) {
                    circle.setPhase(AegisSealCircleEntity.PHASE_COMPLETE);
                }
                RealClockCooldownManager.setMythicLocked(sp.getUUID(), false);
            }
        }
        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }

    @Override
    public void onServerCastComplete(Level level, int spellLevel, LivingEntity entity, MagicData playerMagicData, boolean cancelled) {
        if (cancelled && level instanceof ServerLevel serverLevel
                && playerMagicData.getAdditionalCastData() instanceof AegisSealCastData data) {
            Entity tObj = serverLevel.getEntity(data.getTargetMobUuid());
            if (tObj instanceof Mob target) {
                target.setGlowingTag(false);
            }
            if (data.getCircleUuid() != null) {
                Entity cObj = serverLevel.getEntity(data.getCircleUuid());
                if (cObj instanceof AegisSealCircleEntity circle) {
                    circle.setPhase(AegisSealCircleEntity.PHASE_COMPLETE);
                }
            }
            if (entity instanceof ServerPlayer sp) {
                RealClockCooldownManager.setMythicLocked(sp.getUUID(), false);
            }
        }
        super.onServerCastComplete(level, spellLevel, entity, playerMagicData, cancelled);
    }
}
