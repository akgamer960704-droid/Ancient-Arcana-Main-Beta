package com.ancientarcana.entity;

import com.ancientarcana.domain.CursedDomainManager;
import com.ancientarcana.domain.CursedDomainSavedData;
import com.ancientarcana.registry.ModItems;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.CastType;
import io.redspace.ironsspellbooks.api.spells.SchoolType;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;
import io.redspace.ironsspellbooks.capabilities.magic.TargetEntityCastData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Cursed Wizard Mini-Boss (100 HP / 50 Hearts) — revealed by casting Veilbreaker on disguised village villagers.
 * Lifecycle:
 *   0. STATE_WANDERING (5 minutes = 6,000 ticks): Walks around passively; disappears if not right-clicked in time.
 *   1. STATE_DUEL: Right-clicking triggers a starry black Domain Expansion dome! Immune to ALL Iron's Spells &
 *      Ancient Arcana spells and summons. Casts 2 random max-level Legendary spells from each of the 9 schools
 *      (including Eldritch = 18 unique spells total): Spell 1 -> 5s cooldown -> Spell 2 -> 10s cooldown -> Next School.
 *   2. STATE_EXHAUSTED: After all 18 spells are spent, stops attacking completely so the player can finish it off.
 * Drops 1x Cursed Key 100% of the time upon death and cleanly dissolves the Domain Expansion.
 */
public class CursedWizardEntity extends PathfinderMob implements GeoEntity {
    public static final int STATE_WANDERING = 0;
    public static final int STATE_DUEL      = 1;
    public static final int STATE_EXHAUSTED = 2;

    public static final int WANDER_TIMEOUT_TICKS = 6000;      // 5 real-life minutes
    public static final int COOLDOWN_SAME_SCHOOL_TICKS = 100; // 5 seconds between spell 1 & spell 2 of same school
    public static final int COOLDOWN_NEXT_SCHOOL_TICKS = 200; // 10 seconds before moving to next school
    public static final int INITIAL_GRACE_TICKS = 50;         // 2.5 seconds after domain opens before first cast
    private static final int MAX_CONTINUOUS_CAST_TICKS = 55;  // Cap channeled spells to ~2.75s so cadence stays crisp

    private static final List<String> NINE_SCHOOL_PATHS = List.of(
            "fire", "ice", "lightning", "holy", "ender", "blood", "evocation", "nature", "eldritch"
    );

    // Non-offensive / self-utility / teleportation spells excluded so every one of the 18 casts fights the player!
    private static final Set<String> EXCLUDED_UTILITY_SPELLS = Set.of(
            "teleport", "recall", "portal", "frost_step", "blood_step", "burning_dash",
            "angel_wings", "oakskin", "fortify", "charge", "haste", "invisibility",
            "spectral_hammer", "summon_horse", "summon_vex", "summon_polar_bear", "raise_dead",
            "blessing_of_life", "heal", "greater_heal", "cloud_of_regeneration", "cleanse",
            "heartstop", "abyssal_shroud", "evasion", "counterspell", "shield", "echoing_strikes",
            "spider_aspect", "ascension", "pocket_dimension", "planar_sight", "slow", "root", "gust",
            "gluttony", "sacrifice", "frostbite", "heat_surge"
    );

    private static final RawAnimation ANIM_IDLE      = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_WALK      = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation ANIM_CAST      = RawAnimation.begin().thenLoop("cast");
    private static final RawAnimation ANIM_DOMAIN    = RawAnimation.begin().thenPlay("domain_expand");
    private static final RawAnimation ANIM_EXHAUSTED = RawAnimation.begin().thenLoop("exhausted");

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(CursedWizardEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_CASTING =
            SynchedEntityData.defineId(CursedWizardEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_DOMAIN_INTRO =
            SynchedEntityData.defineId(CursedWizardEntity.class, EntityDataSerializers.INT);

    private static final DustParticleOptions DARK_AURA = new DustParticleOptions(new Vector3f(0.06F, 0.02F, 0.11F), 1.35F);
    private static final DustParticleOptions CURSED_PURPLE = new DustParticleOptions(new Vector3f(0.68F, 0.12F, 0.64F), 1.25F);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    private int wanderTicks = 0;
    @Nullable
    private UUID duelistUUID;
    @Nullable
    private UUID domainId;

    // 18-spell schedule: 9 shuffled schools x 2 distinct max-level Legendary spells each
    private record ScheduledCast(String schoolPath, AbstractSpell spell, int spellLevel, int indexInSchool) {}
    private final List<ScheduledCast> spellQueue = new ArrayList<>();
    private int currentCastIndex = 0;
    private int cooldownTicks = INITIAL_GRACE_TICKS;

    // Active casting runtime state
    @Nullable
    private ScheduledCast activeCast = null;
    @Nullable
    private MagicData activeMagicData = null;
    private int activeCastElapsed = 0;
    private int activeCastDuration = 0;

    public CursedWizardEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.xpReward = 40;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 100.0D) // 50 hearts!
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.45D)
                .add(Attributes.FOLLOW_RANGE, 44.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.65D) {
            @Override
            public boolean canUse() {
                return CursedWizardEntity.this.getVillagerState() == STATE_WANDERING && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return CursedWizardEntity.this.getVillagerState() == STATE_WANDERING && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_STATE, STATE_WANDERING);
        this.entityData.define(DATA_CASTING, false);
        this.entityData.define(DATA_DOMAIN_INTRO, 0);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "cursed_wizard_controller", 4, this::animationPredicate));
    }

    private PlayState animationPredicate(AnimationState<CursedWizardEntity> state) {
        if (this.entityData.get(DATA_DOMAIN_INTRO) > 0) {
            state.getController().setAnimation(ANIM_DOMAIN);
            return PlayState.CONTINUE;
        }
        int curState = getVillagerState();
        if (curState == STATE_EXHAUSTED) {
            state.getController().setAnimation(ANIM_EXHAUSTED);
            return PlayState.CONTINUE;
        }
        if (this.entityData.get(DATA_CASTING)) {
            state.getController().setAnimation(ANIM_CAST);
            return PlayState.CONTINUE;
        }
        if (state.isMoving()) {
            state.getController().setAnimation(ANIM_WALK);
        } else {
            state.getController().setAnimation(ANIM_IDLE);
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    public int getVillagerState() {
        return this.entityData.get(DATA_STATE);
    }

    public void setVillagerState(int state) {
        this.entityData.set(DATA_STATE, state);
    }

    @Nullable
    public UUID getDomainId() {
        return this.domainId;
    }

    @Nullable
    public UUID getDuelistUUID() {
        return this.duelistUUID;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    /** Right-clicking while wandering opens the Domain Expansion duel! */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (getVillagerState() != STATE_WANDERING) {
            return InteractionResult.PASS;
        }
        if (this.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer && this.level() instanceof ServerLevel serverLevel) {
            UUID opened = CursedDomainManager.openDomain(serverLevel, serverPlayer, this);
            if (opened == null) {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.ancient_arcana.cursed_domain_busy").withStyle(ChatFormatting.RED),
                        true
                );
                return InteractionResult.FAIL;
            }
            beginDomainDuel(serverPlayer, opened);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    private void beginDomainDuel(ServerPlayer player, UUID openedDomainId) {
        this.duelistUUID = player.getUUID();
        this.domainId = openedDomainId;
        setVillagerState(STATE_DUEL);
        this.entityData.set(DATA_DOMAIN_INTRO, 32);
        this.entityData.set(DATA_CASTING, false);

        buildShuffledNineSchoolQueue();
        this.currentCastIndex = 0;
        this.cooldownTicks = INITIAL_GRACE_TICKS;
        this.activeCast = null;
        this.activeMagicData = null;

        player.displayClientMessage(
                Component.translatable("message.ancient_arcana.cursed_domain_enter").withStyle(ChatFormatting.DARK_PURPLE),
                true
        );
    }

    /**
     * Builds the exact 18-spell duel queue:
     * Shuffles all 9 Iron's Spells schools (including Eldritch), and selects 2 distinct random
     * max-level Legendary combat spells from each school with zero repeats!
     */
    private void buildShuffledNineSchoolQueue() {
        this.spellQueue.clear();
        List<AbstractSpell> allEnabled = SpellRegistry.getEnabledSpells();
        Map<String, List<AbstractSpell>> bySchoolHighTier = new HashMap<>();
        Map<String, List<AbstractSpell>> bySchoolAnyCombat = new HashMap<>();

        for (AbstractSpell spell : allEnabled) {
            if (spell == null || spell == SpellRegistry.none()) {
                continue;
            }
            ResourceLocation spellId = spell.getSpellResource();
            if (spellId == null || !"irons_spellbooks".equals(spellId.getNamespace())) {
                continue;
            }
            if (EXCLUDED_UTILITY_SPELLS.contains(spellId.getPath())) {
                continue;
            }
            SchoolType school = spell.getSchoolType();
            if (school == null || school.getId() == null) {
                continue;
            }
            String schoolPath = school.getId().getPath().toLowerCase(Locale.ROOT);
            if (!NINE_SCHOOL_PATHS.contains(schoolPath)) {
                continue;
            }

            int maxLvl = Math.max(1, spell.getMaxLevel());
            SpellRarity maxRarity = spell.getRarity(maxLvl);
            SpellRarity minRarity = spell.getRarity(1);

            bySchoolAnyCombat.computeIfAbsent(schoolPath, k -> new ArrayList<>()).add(spell);
            // Prefer spells that are Legendary at max level (and especially Epic/Legendary-class spells!)
            if (maxRarity == SpellRarity.LEGENDARY || minRarity == SpellRarity.LEGENDARY || minRarity == SpellRarity.EPIC) {
                bySchoolHighTier.computeIfAbsent(schoolPath, k -> new ArrayList<>()).add(spell);
            }
        }

        List<String> shuffledSchools = new ArrayList<>(NINE_SCHOOL_PATHS);
        Collections.shuffle(shuffledSchools);

        Set<ResourceLocation> usedSpells = new HashSet<>();
        for (String schoolPath : shuffledSchools) {
            List<AbstractSpell> primary = new ArrayList<>(bySchoolHighTier.getOrDefault(schoolPath, List.of()));
            List<AbstractSpell> fallback = new ArrayList<>(bySchoolAnyCombat.getOrDefault(schoolPath, List.of()));

            // Sort high-tier pool randomly while giving true high-rarity spells first pick
            List<AbstractSpell> legendaryClass = new ArrayList<>();
            List<AbstractSpell> otherLegendaryMax = new ArrayList<>();
            for (AbstractSpell s : primary) {
                SpellRarity minR = s.getRarity(1);
                if (minR == SpellRarity.LEGENDARY || minR == SpellRarity.EPIC || minR == SpellRarity.RARE) {
                    legendaryClass.add(s);
                } else {
                    otherLegendaryMax.add(s);
                }
            }
            Collections.shuffle(legendaryClass);
            Collections.shuffle(otherLegendaryMax);
            Collections.shuffle(fallback);

            List<AbstractSpell> combined = new ArrayList<>();
            combined.addAll(legendaryClass);
            combined.addAll(otherLegendaryMax);
            combined.addAll(fallback);

            int picked = 0;
            for (AbstractSpell candidate : combined) {
                if (picked >= 2) {
                    break;
                }
                if (usedSpells.add(candidate.getSpellResource())) {
                    this.spellQueue.add(new ScheduledCast(schoolPath, candidate, Math.max(1, candidate.getMaxLevel()), picked));
                    picked++;
                }
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        ServerLevel serverLevel = (ServerLevel) this.level();

        int intro = this.entityData.get(DATA_DOMAIN_INTRO);
        if (intro > 0) {
            this.entityData.set(DATA_DOMAIN_INTRO, intro - 1);
        }

        // Ambient dark cursed particles
        if (this.tickCount % 6 == 0) {
            serverLevel.sendParticles(DARK_AURA, getX(), getY() + 1.05D, getZ(), 2, 0.35D, 0.6D, 0.35D, 0.01D);
            if (getVillagerState() == STATE_DUEL && this.tickCount % 12 == 0) {
                serverLevel.sendParticles(CURSED_PURPLE, getX(), getY() + 1.4D, getZ(), 1, 0.30D, 0.4D, 0.30D, 0.02D);
            }
        }

        int state = getVillagerState();

        // 1. STATE_WANDERING: stroll around for 5 minutes (6,000 ticks), then vanish!
        if (state == STATE_WANDERING) {
            this.wanderTicks++;
            if (this.wanderTicks >= WANDER_TIMEOUT_TICKS) {
                vanishInDarkSmoke(serverLevel);
            }
            return;
        }

        // Keep active domain enforced (boundaries, Night Vision, evicting outsiders)
        if (this.domainId != null) {
            CursedDomainSavedData.DomainRecord rec = CursedDomainManager.findDomainById(serverLevel, this.domainId);
            if (rec == null) {
                vanishInDarkSmoke(serverLevel);
                return;
            }
            CursedDomainManager.tickDomain(serverLevel, rec, this);
        }

        ServerPlayer duelist = this.duelistUUID != null ? serverLevel.getServer().getPlayerList().getPlayer(this.duelistUUID) : null;
        if (duelist == null || duelist.isRemoved() || duelist.level() != serverLevel) {
            if (this.domainId != null) {
                CursedDomainManager.closeDomain(serverLevel, this.domainId, false);
                this.domainId = null;
            }
            this.discard();
            return;
        }

        // 2. STATE_EXHAUSTED: all 18 spells finished — stops attacking completely so the player can kill it!
        if (state == STATE_EXHAUSTED) {
            this.entityData.set(DATA_CASTING, false);
            this.getNavigation().stop();
            faceTarget(duelist);
            return;
        }

        // 3. STATE_DUEL: maintain spacing & execute the 18-spell 9-school cadence!
        faceTarget(duelist);
        maintainDuelSpacing(duelist);
        tickSpellDuelAI(serverLevel, duelist);
    }

    private void faceTarget(ServerPlayer target) {
        double dx = target.getX() - this.getX();
        double dy = (target.getY() + target.getEyeHeight() * 0.85D) - (this.getY() + this.getEyeHeight());
        double dz = target.getZ() - this.getZ();
        double horiz = Math.hypot(dx, dz);
        float yaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        float pitch = (float) (-(Mth.atan2(dy, horiz) * (180.0D / Math.PI)));
        this.setYRot(yaw);
        this.yRotO = yaw;
        this.setYHeadRot(yaw);
        this.yBodyRot = yaw;
        this.setXRot(Mth.clamp(pitch, -60.0F, 60.0F));
        this.xRotO = this.getXRot();
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
    }

    private void maintainDuelSpacing(ServerPlayer target) {
        if (this.activeCast != null) {
            this.getNavigation().stop();
            return;
        }
        double distSq = this.distanceToSqr(target);
        if (distSq < 36.0D) {
            // Back away slightly while cooling down
            Vec3 away = this.position().subtract(target.position()).multiply(1.0D, 0.0D, 1.0D);
            if (away.lengthSqr() > 0.01D) {
                Vec3 dest = this.position().add(away.normalize().scale(5.0D));
                this.getNavigation().moveTo(dest.x, dest.y, dest.z, 0.85D);
            }
        } else if (distSq > 196.0D) {
            this.getNavigation().moveTo(target, 0.90D);
        } else {
            this.getNavigation().stop();
        }
    }

    private void tickSpellDuelAI(ServerLevel serverLevel, ServerPlayer target) {
        // Tick active ongoing cast (Long or Continuous)
        if (this.activeCast != null && this.activeMagicData != null) {
            this.activeCastElapsed++;
            this.entityData.set(DATA_CASTING, true);
            refreshCastTarget(this.activeMagicData, target);

            AbstractSpell sp = this.activeCast.spell();
            int lvl = this.activeCast.spellLevel();
            try {
                sp.onServerCastTick(serverLevel, lvl, this, this.activeMagicData);
                if (sp.getCastType() == CastType.CONTINUOUS) {
                    if (this.activeCastElapsed % 8 == 0 && this.activeCastElapsed < this.activeCastDuration) {
                        sp.onCast(serverLevel, lvl, this, resolveMobCastSource(), this.activeMagicData);
                    }
                    if (this.activeCastElapsed >= this.activeCastDuration) {
                        sp.onServerCastComplete(serverLevel, lvl, this, this.activeMagicData, false);
                        finishActiveCast();
                    }
                } else {
                    if (this.activeCastElapsed >= this.activeCastDuration) {
                        sp.onCast(serverLevel, lvl, this, resolveMobCastSource(), this.activeMagicData);
                        sp.onServerCastComplete(serverLevel, lvl, this, this.activeMagicData, false);
                        finishActiveCast();
                    }
                }
            } catch (Throwable t) {
                // Never stall the 18-spell schedule if a modded/unusual spell throws
                finishActiveCast();
            }
            return;
        }

        // Finished all 18 spells -> become exhausted and stop attacking!
        if (this.currentCastIndex >= this.spellQueue.size()) {
            enterExhaustedState(serverLevel, target);
            return;
        }

        // Wait exact cooldown (5s between same-school spells, 10s between different schools!)
        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
            this.entityData.set(DATA_CASTING, false);
            return;
        }

        // Launch the next scheduled spell!
        ScheduledCast next = this.spellQueue.get(this.currentCastIndex);
        startScheduledSpell(serverLevel, target, next);
    }

    private void startScheduledSpell(ServerLevel serverLevel, ServerPlayer target, ScheduledCast sc) {
        AbstractSpell sp = sc.spell();
        int lvl = sc.spellLevel();
        MagicData md = new MagicData();
        refreshCastTarget(md, target);

        this.activeCast = sc;
        this.activeMagicData = md;
        this.activeCastElapsed = 0;

        String schoolTitle = Character.toUpperCase(sc.schoolPath().charAt(0)) + sc.schoolPath().substring(1);
        int totalSchools = Math.max(1, (this.spellQueue.size() + 1) / 2);
        int curSchool = Math.min(totalSchools, (this.currentCastIndex / 2) + 1);
        target.displayClientMessage(
                Component.translatable("message.ancient_arcana.cursed_cast",
                        curSchool, totalSchools, schoolTitle, sp.getDisplayName(target)).withStyle(ChatFormatting.LIGHT_PURPLE),
                true
        );

        serverLevel.playSound(null, this.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.1F, 0.78F);
        serverLevel.sendParticles(CURSED_PURPLE, getX(), getY() + 1.8D, getZ(), 16, 0.45D, 0.45D, 0.45D, 0.04D);

        try {
            sp.checkPreCastConditions(serverLevel, lvl, this, md);
            refreshCastTarget(md, target);
            sp.onServerPreCast(serverLevel, lvl, this, md);

            CastType ct = sp.getCastType();
            if (ct == CastType.INSTANT) {
                this.entityData.set(DATA_CASTING, true);
                sp.onCast(serverLevel, lvl, this, resolveMobCastSource(), md);
                sp.onServerCastComplete(serverLevel, lvl, this, md, false);
                finishActiveCast();
            } else if (ct == CastType.CONTINUOUS) {
                this.activeCastDuration = Math.min(MAX_CONTINUOUS_CAST_TICKS, Math.max(24, sp.getEffectiveCastTime(lvl, this)));
                this.entityData.set(DATA_CASTING, true);
                sp.onCast(serverLevel, lvl, this, resolveMobCastSource(), md);
            } else {
                this.activeCastDuration = Mth.clamp(sp.getEffectiveCastTime(lvl, this), 16, 60);
                this.entityData.set(DATA_CASTING, true);
            }
        } catch (Throwable t) {
            finishActiveCast();
        }
    }

    private void finishActiveCast() {
        int indexInSchool = this.activeCast != null ? this.activeCast.indexInSchool() : 0;
        this.activeCast = null;
        this.activeMagicData = null;
        this.activeCastElapsed = 0;
        this.activeCastDuration = 0;
        this.entityData.set(DATA_CASTING, false);

        this.currentCastIndex++;
        // Exact cooldown rules: 5s after 1st spell of a school, 10s after 2nd spell before next school!
        this.cooldownTicks = (indexInSchool == 0) ? COOLDOWN_SAME_SCHOOL_TICKS : COOLDOWN_NEXT_SCHOOL_TICKS;
    }

    private void enterExhaustedState(ServerLevel serverLevel, ServerPlayer target) {
        setVillagerState(STATE_EXHAUSTED);
        this.entityData.set(DATA_CASTING, false);
        target.displayClientMessage(
                Component.translatable("message.ancient_arcana.cursed_exhausted").withStyle(ChatFormatting.GOLD),
                true
        );
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.HOSTILE, 0.9F, 0.55F);
        serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.2D, getZ(), 24, 0.5D, 0.7D, 0.5D, 0.03D);
    }

    private static void refreshCastTarget(MagicData md, ServerPlayer target) {
        md.setAdditionalCastData(new TargetEntityCastData(target));
    }

    private static CastSource resolveMobCastSource() {
        try {
            return CastSource.valueOf("MOB");
        } catch (Throwable ignored) {
            return CastSource.SPELLBOOK;
        }
    }

    /**
     * Complete immunity to ALL spells and summons from Iron's Spells 'n Spellbooks & Ancient Arcana!
     * Melee weapons, bows, tridents, axes, etc. deal full normal damage.
     */
    public static boolean isSpellOrSummonDamage(DamageSource source) {
        if (source == null) {
            return false;
        }
        // 1. Check DamageType namespace or SpellDamageSource class
        if (source.getClass().getName().toLowerCase(Locale.ROOT).contains("spell")) {
            return true;
        }
        var keyOpt = source.typeHolder().unwrapKey();
        if (keyOpt.isPresent()) {
            String ns = keyOpt.get().location().getNamespace();
            if ("irons_spellbooks".equals(ns) || "ancient_arcana".equals(ns)) {
                return true;
            }
        }
        // 2. Check direct projectile/AOE entity namespace
        Entity direct = source.getDirectEntity();
        if (direct != null && isModdedMagicEntity(direct)) {
            return true;
        }
        // 3. Check attacker entity (blocks all Iron's Spells / Ancient Arcana summoned mobs!)
        Entity attacker = source.getEntity();
        if (attacker != null && isModdedMagicEntity(attacker)) {
            return true;
        }
        // 4. Block generic vanilla magic damage types (e.g., indirect magic from spells)
        if (source.is(DamageTypeTags.WITCH_RESISTANT_TO) && !(source.getDirectEntity() instanceof Player)) {
            return true;
        }
        return false;
    }

    public static boolean isModdedMagicEntity(Entity entity) {
        if (entity == null || entity instanceof Player || entity instanceof CursedWizardEntity) {
            return false;
        }
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (id != null && ("irons_spellbooks".equals(id.getNamespace()) || "ancient_arcana".equals(id.getNamespace()))) {
            return true;
        }
        for (Class<?> iface : entity.getClass().getInterfaces()) {
            if (iface.getName().toLowerCase(Locale.ROOT).contains("magicsummon")) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isSpellOrSummonDamage(source)) {
            if (this.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 1.2D, getZ(), 8, 0.35D, 0.5D, 0.35D, 0.02D);
                sl.playSound(null, this.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 0.7F, 0.55F);
            }
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        // 100% guaranteed Cursed Key drop!
        this.spawnAtLocation(new ItemStack(ModItems.CURSED_KEY.get(), 1));
    }

    @Override
    public void die(DamageSource cause) {
        super.die(cause);
        if (!this.level().isClientSide && this.level() instanceof ServerLevel serverLevel && this.domainId != null) {
            UUID idToClose = this.domainId;
            this.domainId = null;
            CursedDomainManager.closeDomain(serverLevel, idToClose, true);
        }
    }

    public void collapseFromPlayerDefeat(ServerLevel serverLevel) {
        if (this.domainId != null) {
            UUID idToClose = this.domainId;
            this.domainId = null;
            CursedDomainManager.closeDomain(serverLevel, idToClose, true);
        }
        vanishInDarkSmoke(serverLevel);
    }

    private void vanishInDarkSmoke(ServerLevel serverLevel) {
        serverLevel.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.0D, getZ(), 32, 0.5D, 0.8D, 0.5D, 0.05D);
        serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.0D, getZ(), 24, 0.5D, 0.8D, 0.5D, 0.03D);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 0.55F);
        this.discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("VillagerState", getVillagerState());
        tag.putInt("WanderTicks", this.wanderTicks);
        if (this.duelistUUID != null) {
            tag.putUUID("DuelistUUID", this.duelistUUID);
        }
        if (this.domainId != null) {
            tag.putUUID("DomainId", this.domainId);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setVillagerState(tag.getInt("VillagerState"));
        this.wanderTicks = tag.getInt("WanderTicks");
        if (tag.hasUUID("DuelistUUID")) {
            this.duelistUUID = tag.getUUID("DuelistUUID");
        }
        if (tag.hasUUID("DomainId")) {
            this.domainId = tag.getUUID("DomainId");
        }
    }
}
