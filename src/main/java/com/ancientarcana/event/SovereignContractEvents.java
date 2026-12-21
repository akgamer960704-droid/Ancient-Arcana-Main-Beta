package com.ancientarcana.event;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.aegis.AegisSealData;
import com.ancientarcana.contract.ContractSummonManager;
import com.ancientarcana.contract.ContractTrialManager;
import com.ancientarcana.util.AncientSpellHelper;
import com.ancientarcana.world.AnotherWorldDimensions;
import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MinecartItem;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class SovereignContractEvents {

    private static boolean isInStarryVoid(Entity entity) {
        return entity != null && entity.level().dimension().equals(AnotherWorldDimensions.STARRY_VOID_LEVEL);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ContractTrialManager.tickTrials(event.getServer());
    }

    /** Block ALL block placement inside the Starry Void Trial Dimension. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() != null && isInStarryVoid(event.getEntity())) {
            event.setCanceled(true);
            if (event.getEntity() instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.ancient_arcana.void_no_blocks").withStyle(ChatFormatting.RED), true);
            }
        }
    }

    /** Block boats, minecarts, and block-item placements inside the Starry Void Trial Dimension. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (!isInStarryVoid(player)) return;
        ItemStack stack = event.getItemStack();
        if (stack.getItem() instanceof BoatItem || stack.getItem() instanceof MinecartItem || stack.getItem() instanceof BlockItem) {
            event.setCanceled(true);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.ancient_arcana.void_no_blocks").withStyle(ChatFormatting.RED), true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!isInStarryVoid(player)) return;
        ItemStack stack = event.getItemStack();
        if (stack.getItem() instanceof BoatItem || stack.getItem() instanceof MinecartItem || stack.getItem() instanceof BlockItem) {
            event.setCanceled(true);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.ancient_arcana.void_no_blocks").withStyle(ChatFormatting.RED), true);
            }
        }
    }

    /**
     * Strict Starry Void Spell Bans:
     * Blocks Legendary, Mythic (Ancient/Fused), Eldritch, and ANY summon / undead / external-help spells!
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSpellPreCast(SpellPreCastEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isInStarryVoid(player) && !ContractTrialManager.isInTrial(player.getUUID())) return;

        AbstractSpell spell = SpellRegistry.getSpell(event.getSpellId());
        if (spell == null || spell == SpellRegistry.none()) return;

        int lvl = event.getSpellLevel();
        String idLower = spell.getSpellId().toLowerCase();
        boolean isMythic = AncientSpellHelper.isAncientSpell(spell) || AncientSpellHelper.isFusedSpell(spell);
        boolean isLegendary = spell.getRarity(lvl) == SpellRarity.LEGENDARY;
        boolean isEldritch = SchoolRegistry.ELDRITCH.isPresent() && SchoolRegistry.ELDRITCH.get().equals(spell.getSchoolType());
        boolean isSummonOrExternal = AncientSpellHelper.isContractSummonSpell(spell)
                || idLower.contains("summon")
                || idLower.contains("raise_dead")
                || idLower.contains("undead")
                || idLower.contains("familiar")
                || idLower.contains("vex")
                || idLower.contains("necromanc")
                || idLower.contains("minion")
                || idLower.contains("companion");

        if (isMythic || isLegendary || isEldritch || isSummonOrExternal) {
            event.setCanceled(true);
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.void_spell_banned").withStyle(ChatFormatting.RED),
                    true
            );
        }
    }

    /** Intercept fatal hits on BOTH trial mobs (clean 0% vanish) AND trial players (Cursed Wizard defeat rule)! */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) return;

        if (entity instanceof Mob mob) {
            ContractTrialManager.ActiveTrial trial = ContractTrialManager.getTrialByMob(mob.getUUID());
            if (trial != null) {
                if (trial.fadingOut) {
                    event.setAmount(0.0F);
                    event.setCanceled(true);
                    return;
                }
                if (mob.getHealth() - event.getAmount() <= 0.0F) {
                    event.setAmount(0.0F);
                    event.setCanceled(true);
                    ContractTrialManager.beginVictoryVanish((ServerLevel) mob.level(), trial, mob);
                }
                return;
            }
        }

        if (entity instanceof ServerPlayer player) {
            ContractTrialManager.ActiveTrial trial = ContractTrialManager.getTrial(player.getUUID());
            if (trial != null && !trial.fadingOut && player.getHealth() - event.getAmount() <= 0.0F) {
                event.setAmount(0.0F);
                event.setCanceled(true);
                ContractTrialManager.handlePlayerDefeat(player.server, player, trial);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) return;

        if (entity instanceof Mob mob) {
            ContractTrialManager.ActiveTrial trial = ContractTrialManager.getTrialByMob(mob.getUUID());
            if (trial != null) {
                event.setCanceled(true);
                ContractTrialManager.beginVictoryVanish((ServerLevel) mob.level(), trial, mob);
                return;
            }
        }
        if (entity instanceof ServerPlayer player) {
            ContractTrialManager.ActiveTrial trial = ContractTrialManager.getTrial(player.getUUID());
            if (trial != null) {
                event.setCanceled(true);
                ContractTrialManager.handlePlayerDefeat(player.server, player, trial);
            }
        }
    }

    /** Zero loot & zero XP from trial mobs AND summoned combat creatures. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDrops(LivingDropsEvent event) {
        if (ContractTrialManager.isTrialMob(event.getEntity()) || ContractSummonManager.isContractSummon(event.getEntity())) {
            event.getDrops().clear();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onXpDrop(LivingExperienceDropEvent event) {
        if (ContractTrialManager.isTrialMob(event.getEntity()) || ContractSummonManager.isContractSummon(event.getEntity())) {
            event.setDroppedExperience(0);
            event.setCanceled(true);
        }
    }

    /** Contract summons CANNOT break blocks! */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMobGriefing(EntityMobGriefingEvent event) {
        if (ContractSummonManager.isContractSummon(event.getEntity()) || ContractTrialManager.isTrialMob(event.getEntity())) {
            event.setResult(Event.Result.DENY);
        }
    }

    /** Summons NEVER target or attack their master or allies! */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSummonTargetChange(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !ContractSummonManager.isContractSummon(mob)) return;
        UUID owner = ContractSummonManager.getSummonOwner(mob);
        if (owner != null && ContractSummonManager.isMasterOrAlly(owner, event.getNewTarget())) {
            event.setNewTarget(null);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSummonAttack(LivingAttackEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof Mob mob && ContractSummonManager.isContractSummon(mob)) {
            UUID owner = ContractSummonManager.getSummonOwner(mob);
            if (owner != null && ContractSummonManager.isMasterOrAlly(owner, event.getEntity())) {
                event.setCanceled(true);
            }
        }
    }

    /** Tick boss summon expiration & follow/assist behavior + strip boss bars on Boss summons. */
    @SubscribeEvent
    public static void onSummonTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide) return;
        if (!ContractSummonManager.isContractSummon(mob)) return;

        long expire = ContractSummonManager.getSummonExpiryTick(mob);
        if (expire > 0L && mob.level().getGameTime() >= expire) {
            if (mob.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.END_ROD, mob.getX(), mob.getY() + mob.getBbHeight() * 0.5D, mob.getZ(),
                        20, mob.getBbWidth() * 0.4D, mob.getBbHeight() * 0.4D, mob.getBbWidth() * 0.4D, 0.03D);
            }
            AegisSealData.clearBossEvents(mob);
            mob.discard();
            return;
        }

        UUID owner = ContractSummonManager.getSummonOwner(mob);
        if (owner != null && mob.getTarget() != null && ContractSummonManager.isMasterOrAlly(owner, mob.getTarget())) {
            mob.setTarget(null);
        }

        if (mob.tickCount % 40 == 0 && mob.getPersistentData().getCompound(ContractSummonManager.NBT_SUMMON_ROOT).getBoolean("IsBossSummon")) {
            AegisSealData.clearBossEvents(mob);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            ContractTrialManager.ActiveTrial trial = ContractTrialManager.getTrial(sp.getUUID());
            if (trial != null) {
                ContractTrialManager.handlePlayerDefeat(sp.server, sp, trial);
            }
        }
    }
}
