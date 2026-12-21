package com.ancientarcana.event;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.api.VeilbreakerRevealEvent;
import com.ancientarcana.domain.CursedDomainManager;
import com.ancientarcana.domain.CursedDomainSavedData;
import com.ancientarcana.entity.CursedWizardEntity;
import com.ancientarcana.entity.VeilbreakerZoneEntity;
import com.ancientarcana.registry.ModBlocks;
import com.ancientarcana.registry.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * Handles the complete Cursed Wizard & Domain Expansion gameplay loop:
 *  - 25% of non-baby Villagers secretly spawn as disguised Cursed Wizards (retaining 100% vanilla skin/biome/trades/professions).
 *  - Veilbreaker shatters the disguise with dense black particles, transforming them into CursedWizardEntity.
 *  - Blocks Iron's Spells & Ancient Arcana spell damage, harmful spell debuffs, and summon targeting on Cursed Wizards.
 *  - Prevents breaking domain blocks or teleporting out of the black starry dome.
 *  - Intercepts player death inside the dome so the player loses NOTHING while the dome & Cursed Wizard disappear cleanly.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CursedWizardEvents {
    public static final String NBT_CURSED_CHECKED  = "AncientArcanaCursedChecked";
    public static final String NBT_CURSED_DISGUISE = "AncientArcanaCursedDisguise";

    private static final DustParticleOptions PITCH_BLACK_DUST = new DustParticleOptions(new Vector3f(0.03F, 0.01F, 0.05F), 2.0F);
    private static final DustParticleOptions CURSED_VIOLET    = new DustParticleOptions(new Vector3f(0.58F, 0.08F, 0.62F), 1.5F);

    /** 25% chance for any non-baby villager to secretly be a disguised Cursed Wizard! */
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof Villager villager)) {
            return;
        }
        if (villager.isBaby()) {
            return;
        }
        CompoundTag data = villager.getPersistentData();
        if (!data.getBoolean(NBT_CURSED_CHECKED)) {
            data.putBoolean(NBT_CURSED_CHECKED, true);
            if (villager.getRandom().nextFloat() < 0.25F) {
                data.putBoolean(NBT_CURSED_DISGUISE, true);
            }
        }
    }

    /** Veilbreaker reveals disguised Cursed Wizards in dense black particles and transforms them! */
    @SubscribeEvent
    public static void onVeilbreakerRevealEntity(VeilbreakerRevealEvent.EntityReveal event) {
        if (!(event.getTarget() instanceof Villager villager) || !villager.isAlive()) {
            return;
        }
        if (!villager.getPersistentData().getBoolean(NBT_CURSED_DISGUISE)) {
            return;
        }

        event.markRevealed();
        ServerLevel level = event.getLevel();

        CursedWizardEntity cursed = ModEntities.CURSED_WIZARD.get().create(level);
        if (cursed == null) {
            return;
        }
        cursed.moveTo(villager.getX(), villager.getY(), villager.getZ(), villager.getYRot(), villager.getXRot());
        cursed.setYHeadRot(villager.getYHeadRot());
        cursed.setVillagerState(CursedWizardEntity.STATE_WANDERING);
        // Mark as revealed so Veilbreaker immediately applies its through-blocks glow to the transformed mob!
        cursed.getPersistentData().putBoolean(VeilbreakerZoneEntity.NBT_REVEALED, true);

        // Dense black particles enveloping the villager during transformation!
        double cx = villager.getX();
        double cy = villager.getY() + 1.0D;
        double cz = villager.getZ();
        level.sendParticles(ParticleTypes.SQUID_INK, cx, cy, cz, 44, 0.55D, 0.85D, 0.55D, 0.05D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, cx, cy, cz, 32, 0.55D, 0.85D, 0.55D, 0.04D);
        level.sendParticles(PITCH_BLACK_DUST, cx, cy, cz, 42, 0.60D, 0.90D, 0.60D, 0.02D);
        level.sendParticles(CURSED_VIOLET, cx, cy, cz, 18, 0.50D, 0.80D, 0.50D, 0.03D);
        level.playSound(null, villager.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.HOSTILE, 0.95F, 0.65F);
        level.playSound(null, villager.blockPosition(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 1.1F, 0.60F);

        villager.discard();
        level.addFreshEntity(cursed);

        if (event.getCaster() instanceof ServerPlayer sp) {
            sp.displayClientMessage(
                    Component.translatable("message.ancient_arcana.cursed_wizard_revealed")
                            .withStyle(ChatFormatting.DARK_PURPLE),
                    true
            );
        }
    }

    /** Prevent Iron's Spells & Ancient Arcana summons from ever targeting or attacking the Cursed Wizard! */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSummonTargetChange(LivingChangeTargetEvent event) {
        if (event.getNewTarget() instanceof CursedWizardEntity
                && CursedWizardEntity.isModdedMagicEntity(event.getEntity())) {
            event.setCanceled(true);
            if (event.getEntity() instanceof Mob mob) {
                mob.setTarget(null);
            }
        }
    }

    /** Block ALL Iron's Spells & Ancient Arcana spell/summon attacks before damage calculation! */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof CursedWizardEntity
                && CursedWizardEntity.isSpellOrSummonDamage(event.getSource())) {
            event.setCanceled(true);
        }
    }

    /** Block harmful potion debuffs (from spells) on the Cursed Wizard so spell immunity cannot be bypassed! */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof CursedWizardEntity
                && event.getEffectInstance().getEffect().getCategory() == MobEffectCategory.HARMFUL) {
            event.setResult(Event.Result.DENY);
        }
    }

    /** Neither the player nor the Cursed Wizard can break the domain floor or dome! */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreakBlock(BlockEvent.BreakEvent event) {
        BlockState state = event.getState();
        if (state.is(ModBlocks.CURSED_DOMAIN_FLOOR.get()) || state.is(ModBlocks.CURSED_DOMAIN_BARRIER.get())) {
            event.setCanceled(true);
        }
    }

    /** Neither the player nor the Cursed Wizard can teleport outside the active dome! */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityTeleport(EntityTeleportEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Entity ent = event.getEntity();
        CursedDomainSavedData.DomainRecord rec = null;
        if (ent instanceof ServerPlayer sp) {
            rec = CursedDomainManager.findDomainForPlayer(serverLevel, sp.getUUID());
        } else if (ent instanceof CursedWizardEntity cv && cv.getDomainId() != null) {
            rec = CursedDomainManager.findDomainById(serverLevel, cv.getDomainId());
        }
        if (rec == null) {
            return;
        }
        double dx = event.getTargetX() - (rec.center.getX() + 0.5D);
        double dy = event.getTargetY() - (rec.center.getY() + 1.0D);
        double dz = event.getTargetZ() - (rec.center.getZ() + 0.5D);
        double maxR = rec.radius - 1.35D;
        if (dy < -0.2D || (dx * dx + dy * dy + dz * dz) > maxR * maxR) {
            event.setCanceled(true);
        }
    }

    /**
     * Player defeat inside Cursed Domain:
     * Intercepts death at HIGHEST priority -> player loses NOTHING (zero dropped items, zero XP loss,
     * zero Overdraw shatter), returns to full health as the dome & Cursed Wizard disappear!
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerDeathInDomain(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        CursedDomainSavedData.DomainRecord rec = CursedDomainManager.findDomainForPlayer(serverLevel, player.getUUID());
        if (rec == null) {
            return;
        }

        // Cancel death completely so the player loses NOTHING!
        event.setCanceled(true);
        player.setHealth(player.getMaxHealth());
        player.clearFire();
        player.fallDistance = 0.0F;
        player.getActiveEffects().stream()
                .filter(e -> e.getEffect().getCategory() == MobEffectCategory.HARMFUL)
                .map(e -> e.getEffect())
                .toList()
                .forEach(player::removeEffect);

        Entity v = serverLevel.getEntity(rec.villagerUUID);
        if (v instanceof CursedWizardEntity cv) {
            cv.collapseFromPlayerDefeat(serverLevel);
        } else {
            CursedDomainManager.closeDomain(serverLevel, rec.domainId, true);
        }

        player.displayClientMessage(
                Component.translatable("message.ancient_arcana.cursed_domain_defeat").withStyle(ChatFormatting.YELLOW),
                false
        );
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            CursedDomainManager.syncAllToPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            CursedDomainManager.restoreAllStaleDomains(level);
        }
    }
}
