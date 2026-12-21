package com.ancientarcana.spell;

import com.ancientarcana.contract.ContractSummonManager;
import com.ancientarcana.util.AncientSpellHelper;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.CastType;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Optional;

/**
 * Dynamic Legendary Summon Scroll spell dropped from defeating a creature inside Sovereign Contract's Starry Void.
 * - Upgradable in the Arcane Anvil with Legendary Ink.
 * - Equippable in ANY spellbook (normal Iron's Spells books or Ancient Spellbook).
 * - Can be fused inside Ancient Forgemaster (boss fusion controlled by allowBossSummonFusion config).
 */
public class ContractSummonSpell extends AbstractSpell implements IContractSummonInfo {
    private final ResourceLocation spellId;
    private final ResourceLocation mobId;
    private final AncientSpellHelper.MobTier tier;
    private final int maxLevel;
    private final DefaultConfig defaultConfig;

    public ContractSummonSpell(ResourceLocation spellId, ResourceLocation mobId, AncientSpellHelper.MobTier tier) {
        this.spellId = spellId;
        this.mobId = mobId;
        this.tier = tier;
        this.maxLevel = switch (tier) {
            case NEUTRAL -> 8;
            case PASSIVE -> 5;
            case HOSTILE -> 3;
            case BOSS -> 3;
        };

        int baseMana = switch (tier) {
            case NEUTRAL -> 100;
            case PASSIVE -> 200;
            case HOSTILE -> 300;
            case BOSS -> 500;
        };
        int cooldownSecs = switch (tier) {
            case NEUTRAL -> 120; // 2 min
            case PASSIVE -> 180; // 3 min
            case HOSTILE -> 300; // 5 min
            case BOSS -> 480;    // 8 min
        };
        int castTicks = switch (tier) {
            case NEUTRAL -> 30;  // 1.5s
            case PASSIVE -> 30;  // 1.5s
            case HOSTILE -> 40;  // 2.0s
            case BOSS -> 60;     // 3.0s
        };

        this.baseManaCost = baseMana;
        this.manaCostPerLevel = 50;
        this.baseSpellPower = 100;
        this.spellPowerPerLevel = 0;
        this.castTime = castTicks;

        this.defaultConfig = new DefaultConfig()
                .setMinRarity(SpellRarity.LEGENDARY)
                .setSchoolResource(SchoolRegistry.EVOCATION_RESOURCE)
                .setMaxLevel(this.maxLevel)
                .setCooldownSeconds(cooldownSecs)
                .setAllowCrafting(false)
                .build();
    }

    @Override
    public ResourceLocation getSpellResource() {
        return this.spellId;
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
    public int getMaxLevel() {
        return this.maxLevel;
    }

    @Override
    public int getMinLevel() {
        return 1;
    }

    @Override
    public SpellRarity getRarity(int level) {
        return SpellRarity.LEGENDARY;
    }

    @Override
    public int getManaCost(int level) {
        return this.baseManaCost + Math.max(0, level - 1) * this.manaCostPerLevel;
    }

    @Override
    public boolean allowLooting() {
        return false;
    }

    @Override
    public boolean allowCrafting() {
        return false;
    }

    @Override
    public ResourceLocation getContractMobId() {
        return this.mobId;
    }

    @Override
    public AncientSpellHelper.MobTier getContractTier() {
        return this.tier;
    }

    @Override
    public int getContractMaxLevel() {
        return this.maxLevel;
    }

    @Override
    public MutableComponent getDisplayName(Player player) {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(this.mobId);
        Component mobName = type != null ? type.getDescription() : Component.literal(this.mobId.getPath());
        return Component.translatable("spell.ancient_arcana.contract_summon_name", mobName);
    }

    @Override
    public List<MutableComponent> getUniqueInfo(int spellLevel, LivingEntity caster) {
        if (this.tier == AncientSpellHelper.MobTier.BOSS) {
            String dur = switch (spellLevel) {
                case 1 -> "30s";
                case 2 -> "1m 30s";
                default -> "3m";
            };
            return List.of(
                    Component.translatable("ui.ancient_arcana.contract_boss_count"),
                    Component.translatable("ui.ancient_arcana.contract_duration", dur)
            );
        }
        return List.of(
                Component.translatable("ui.ancient_arcana.contract_summon_count", spellLevel),
                Component.translatable("ui.ancient_arcana.contract_permanent")
        );
    }

    @Override
    public Optional<SoundEvent> getCastStartSound() {
        return Optional.of(SoundEvents.EVOKER_PREPARE_SUMMON);
    }

    @Override
    public Optional<SoundEvent> getCastFinishSound() {
        return Optional.of(SoundEvents.EVOKER_CAST_SPELL);
    }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource castSource, MagicData playerMagicData) {
        if (level instanceof ServerLevel serverLevel) {
            ContractSummonManager.spawnContractSummons(serverLevel, entity, this.spellId, this.mobId, this.tier, spellLevel);
        }
        super.onCast(level, spellLevel, entity, castSource, playerMagicData);
    }
}
