package com.ancientarcana.spell;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.forgemaster.ForgemasterForgeManager;
import com.ancientarcana.forgemaster.ForgemasterMenu;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

import java.util.List;
import java.util.Optional;

@AutoSpellConfig
public class AncientForgemasterSpell extends AbstractSpell implements IAncientSpell {
    private static final ResourceLocation SPELL_ID = AncientArcana.id("ancient_forgemaster");
    private static final ResourceLocation SKETCH_ICON = AncientArcana.id("textures/gui/grimoire/ancient_forgemaster_sketch.png");

    public static final int FORGE_MANA_COST = 5000;
    public static final int FORGE_COOLDOWN_SECONDS = 600; // 10 real-time minutes (starts ONLY after claiming the fused scroll)

    private final DefaultConfig defaultConfig = new DefaultConfig()
            .setMinRarity(SpellRarity.LEGENDARY)
            .setSchoolResource(ModSchools.ANCIENT_RESOURCE)
            .setMaxLevel(1)
            .setCooldownSeconds(FORGE_COOLDOWN_SECONDS)
            .setAllowCrafting(true)
            .build();

    public AncientForgemasterSpell() {
        this.baseManaCost = FORGE_MANA_COST;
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
    public boolean isCursedGrimoireSpell() {
        return true;
    }

    @Override
    public boolean isForgemasterUltimate() {
        return true;
    }

    @Override
    public boolean usesVoiceChant() {
        return false;
    }

    @Override
    public ResourceLocation getGrimoireSketchIcon() {
        return SKETCH_ICON;
    }

    @Override
    public String getGrimoireSubtitle() {
        return "ANCIENT SCHOOL  \u2022  ULTIMATE SPELL FUSION";
    }

    @Override
    public String getGrimoireRightHeader() {
        return "ARCANE FUSION";
    }

    @Override
    public String getGrimoireCategory() {
        return "forgemaster";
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
                Component.translatable("ui.ancient_arcana.forgemaster_rule"),
                Component.translatable("ui.ancient_arcana.forgemaster_time", "1m")
        );
    }

    @Override
    public CastResult canBeCastedBy(int spellLevel, CastSource castSource, MagicData playerMagicData, Player player) {
        if (player != null && player.getAbilities().instabuild) {
            return new CastResult(CastResult.Type.SUCCESS);
        }
        if (player != null && !player.level().isClientSide && ForgemasterForgeManager.hasActiveOrReadyForge(player)) {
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
    public void castSpell(Level world, int spellLevel, ServerPlayer serverPlayer, CastSource castSource, boolean triggerCooldown) {
        NetworkHooks.openScreen(
                serverPlayer,
                new SimpleMenuProvider(
                        (containerId, playerInv, p) -> new ForgemasterMenu(containerId, playerInv, castSource),
                        Component.translatable("gui.ancient_arcana.forgemaster.title")
                ),
                buf -> buf.writeEnum(castSource)
        );
    }
}
