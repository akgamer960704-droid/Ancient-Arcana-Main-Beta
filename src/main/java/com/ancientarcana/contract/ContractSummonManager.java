package com.ancientarcana.contract;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.aegis.AegisSealData;
import com.ancientarcana.config.AncientArcanaConfig;
import com.ancientarcana.spell.ContractSummonSpell;
import com.ancientarcana.util.AncientSpellHelper;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.spells.ISpellContainerMutable;
import io.redspace.ironsspellbooks.registries.ItemRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves and caches dynamic Legendary Contract Summon Spells deterministically:
 *   ancient_arcana:contract_summon/<tier>/<entity_ns>.<entity_path>
 * Uses NO double underscores ("__") so FusedSpellManager can fuse two Contract Summon Scrolls cleanly!
 */
public final class ContractSummonManager {
    public static final String PREFIX = "contract_summon/";
    public static final String NBT_SUMMON_ROOT = "AncientArcanaContractSummon";

    private static final Map<ResourceLocation, ContractSummonSpell> CACHE = new ConcurrentHashMap<>();
    // Tracks active summons per (ownerUuid + spellId) when limitActiveContractSummons config is enabled
    private static final Map<String, List<UUID>> ACTIVE_SUMMONS_BY_KEY = new ConcurrentHashMap<>();

    private ContractSummonManager() {
    }

    public static boolean isContractSummonResource(@Nullable ResourceLocation id) {
        return id != null
                && AncientArcana.MOD_ID.equals(id.getNamespace())
                && id.getPath().startsWith(PREFIX);
    }

    public static ResourceLocation buildSpellId(ResourceLocation mobId, AncientSpellHelper.MobTier tier) {
        String tierSlug = tier.name().toLowerCase(Locale.ROOT);
        String encoded = PREFIX + tierSlug + "/" + mobId.getNamespace() + "." + mobId.getPath();
        return AncientArcana.id(encoded);
    }

    @Nullable
    public static ContractSummonSpell getOrCreateSpell(ResourceLocation id) {
        if (!isContractSummonResource(id)) {
            return null;
        }
        ContractSummonSpell cached = CACHE.get(id);
        if (cached != null) {
            return cached;
        }
        String rest = id.getPath().substring(PREFIX.length());
        int slash = rest.indexOf('/');
        if (slash <= 0 || slash >= rest.length() - 1) {
            return null;
        }
        String tierStr = rest.substring(0, slash).toUpperCase(Locale.ROOT);
        String mobEncoded = rest.substring(slash + 1);
        int dot = mobEncoded.indexOf('.');
        if (dot <= 0 || dot >= mobEncoded.length() - 1) {
            return null;
        }
        AncientSpellHelper.MobTier tier;
        try {
            tier = AncientSpellHelper.MobTier.valueOf(tierStr);
        } catch (IllegalArgumentException ex) {
            return null;
        }
        ResourceLocation mobId = ResourceLocation.tryParse(mobEncoded.substring(0, dot) + ":" + mobEncoded.substring(dot + 1));
        if (mobId == null) {
            return null;
        }
        ContractSummonSpell spell = new ContractSummonSpell(id, mobId, tier);
        CACHE.put(id, spell);
        return spell;
    }

    public static ItemStack createContractScrollStack(ResourceLocation mobId, AncientSpellHelper.MobTier tier, int level) {
        ResourceLocation spellId = buildSpellId(mobId, tier);
        ContractSummonSpell spell = getOrCreateSpell(spellId);
        if (spell == null) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(ItemRegistry.SCROLL.get());
        ISpellContainerMutable mutable = ISpellContainer.create(1, true, false).mutableCopy();
        mutable.addSpellAtIndex(spell, Math.max(1, Math.min(level, spell.getContractMaxLevel())), 0, true);
        ISpellContainer.set(stack, mutable.toImmutable());
        return stack;
    }

    public static boolean isContractSummon(@Nullable Entity entity) {
        return entity != null && entity.getPersistentData().contains(NBT_SUMMON_ROOT)
                && entity.getPersistentData().getCompound(NBT_SUMMON_ROOT).getBoolean("IsSummon");
    }

    @Nullable
    public static UUID getSummonOwner(@Nullable Entity entity) {
        if (!isContractSummon(entity)) return null;
        CompoundTag root = entity.getPersistentData().getCompound(NBT_SUMMON_ROOT);
        return root.hasUUID("Owner") ? root.getUUID("Owner") : null;
    }

    public static long getSummonExpiryTick(Entity entity) {
        if (!isContractSummon(entity)) return -1L;
        CompoundTag root = entity.getPersistentData().getCompound(NBT_SUMMON_ROOT);
        return root.contains("ExpireTick") ? root.getLong("ExpireTick") : -1L;
    }

    /** Returns true if candidate is the master or an ally (teammate, another summon of same master, or Aegis-Sealed mob). */
    public static boolean isMasterOrAlly(UUID masterUuid, @Nullable LivingEntity candidate) {
        if (candidate == null || masterUuid == null) return false;
        if (candidate.getUUID().equals(masterUuid)) return true;
        if (isContractSummon(candidate) && masterUuid.equals(getSummonOwner(candidate))) return true;
        if (AegisSealData.isSealed(candidate) && masterUuid.equals(AegisSealData.getOwnerUuid(candidate))) return true;
        if (candidate instanceof Player otherPlayer && candidate.level() instanceof ServerLevel sl) {
            Player master = sl.getServer().getPlayerList().getPlayer(masterUuid);
            if (master != null && master.isAlliedTo(otherPlayer)) {
                return true;
            }
        }
        return false;
    }

    public static void spawnContractSummons(
            ServerLevel level,
            LivingEntity caster,
            ResourceLocation spellId,
            ResourceLocation mobId,
            AncientSpellHelper.MobTier tier,
            int spellLevel) {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(mobId);
        if (type == null) {
            return;
        }

        // Optional server config toggle: replace prior active summons from this scroll when enabled
        String trackKey = caster.getUUID() + "|" + spellId;
        if (AncientArcanaConfig.limitActiveContractSummons()) {
            List<UUID> oldList = ACTIVE_SUMMONS_BY_KEY.remove(trackKey);
            if (oldList != null) {
                for (UUID oldId : oldList) {
                    Entity oldEnt = level.getEntity(oldId);
                    if (oldEnt != null && oldEnt.isAlive()) {
                        oldEnt.discard();
                    }
                }
            }
        }

        int count = (tier == AncientSpellHelper.MobTier.BOSS) ? 1 : Math.max(1, spellLevel);
        long bossLifespanTicks = switch (spellLevel) {
            case 1 -> 30L * 20L;    // 30 seconds
            case 2 -> 90L * 20L;    // 1.5 minutes
            default -> 180L * 20L;  // 3 minutes
        };

        List<UUID> spawnedIds = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Entity created = type.create(level);
            if (!(created instanceof Mob mob)) {
                continue;
            }

            double angle = (Math.PI * 2.0D * i) / Math.max(1, count);
            double dist = count == 1 ? 2.6D : (2.6D + Math.min(3.0D, count * 0.25D));
            double sx = caster.getX() + Math.cos(angle) * dist;
            double sz = caster.getZ() + Math.sin(angle) * dist;
            mob.moveTo(sx, caster.getY() + 0.1D, sz, caster.getYRot(), 0.0F);

            CompoundTag tag = new CompoundTag();
            tag.putBoolean("IsSummon", true);
            tag.putUUID("Owner", caster.getUUID());
            tag.putString("Tier", tier.name());
            tag.putString("SpellId", spellId.toString());
            if (tier == AncientSpellHelper.MobTier.BOSS) {
                tag.putLong("ExpireTick", level.getGameTime() + bossLifespanTicks);
                tag.putBoolean("IsBossSummon", true);
            }
            mob.getPersistentData().put(NBT_SUMMON_ROOT, tag);
            mob.setPersistenceRequired();

            configureSummonCombatAI(mob, caster.getUUID(), tier);
            if (tier == AncientSpellHelper.MobTier.BOSS) {
                AegisSealData.clearBossEvents(mob);
            }

            level.addFreshEntity(mob);
            spawnedIds.add(mob.getUUID());
        }

        if (!spawnedIds.isEmpty()) {
            ACTIVE_SUMMONS_BY_KEY.computeIfAbsent(trackKey, k -> new ArrayList<>()).addAll(spawnedIds);
        }
    }

    public static void configureSummonCombatAI(Mob mob, UUID masterUuid, AncientSpellHelper.MobTier tier) {
        // Strip panic/flee goals so Passive & Neutral summons fight bravely instead of running away
        List<Goal> toRemove = new ArrayList<>();
        for (WrappedGoal wg : mob.goalSelector.getAvailableGoals()) {
            Goal g = wg.getGoal();
            if (g instanceof PanicGoal || g.getClass().getSimpleName().toLowerCase().contains("avoid")) {
                toRemove.add(g);
            }
        }
        for (Goal g : toRemove) {
            mob.goalSelector.removeGoal(g);
        }

        // Strip old player-targeting goals so hostile/boss summons never hunt their master or allies
        AegisSealData.stripCombatTargets(mob);

        if (tier == AncientSpellHelper.MobTier.PASSIVE || tier == AncientSpellHelper.MobTier.NEUTRAL) {
            float baseRam = (tier == AncientSpellHelper.MobTier.NEUTRAL) ? 6.0F : 4.5F;
            mob.goalSelector.addGoal(1, new ContractRamAttackGoal(mob, 1.30D, baseRam));
        }

        // Target nearby hostile enemies (never master, teammates, other summons, or Aegis-Sealed mobs)
        mob.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(
                mob,
                LivingEntity.class,
                4,
                true,
                false,
                target -> target != null && target.isAlive()
                        && !isMasterOrAlly(masterUuid, target)
                        && (target instanceof Enemy || (target instanceof Mob m && m.getTarget() != null && m.getTarget().getUUID().equals(masterUuid)))
        ));
    }
}
