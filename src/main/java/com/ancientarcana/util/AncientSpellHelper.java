package com.ancientarcana.util;

import com.ancientarcana.entity.CursedWizardEntity;
import com.ancientarcana.registry.ModSchools;
import com.ancientarcana.registry.ModSpells;
import com.ancientarcana.spell.IAncientSpell;
import com.ancientarcana.spell.IContractSummonInfo;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.capabilities.magic.SyncedSpellData;
import io.redspace.ironsspellbooks.player.ClientMagicData;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.Tags;
import net.minecraftforge.entity.PartEntity;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class AncientSpellHelper {

    public enum MobTier {
        NEUTRAL("Neutral"),
        PASSIVE("Passive"),
        HOSTILE("Hostile"),
        BOSS("Boss");

        private final String displayName;

        MobTier(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    public static boolean isContractSummonSpell(AbstractSpell spell) {
        return spell instanceof IContractSummonInfo;
    }

    public static boolean isAncientSpell(AbstractSpell spell) {
        if (spell == null || spell == SpellRegistry.none()) {
            return false;
        }
        // Unfused Contract Summon Spells are Legendary (not Mythic/Ancient-exclusive)
        if (spell instanceof IContractSummonInfo) {
            return false;
        }
        if (spell instanceof IAncientSpell) {
            return true;
        }
        return ModSchools.ANCIENT.isPresent() && ModSchools.ANCIENT.get().equals(spell.getSchoolType());
    }

    public static boolean isCursedGrimoireSpell(AbstractSpell spell) {
        return spell instanceof IAncientSpell ancient && ancient.isCursedGrimoireSpell();
    }

    public static boolean isUnstoppableSpell(AbstractSpell spell) {
        return spell instanceof IAncientSpell ancient && ancient.isUnstoppableMythic();
    }

    public static boolean isForgemasterSpell(AbstractSpell spell) {
        return spell instanceof IAncientSpell ancient && ancient.isForgemasterUltimate();
    }

    public static boolean isFusedSpell(AbstractSpell spell) {
        return spell instanceof IAncientSpell ancient && ancient.isFusedSpell();
    }

    public static boolean usesCinematicCamera(AbstractSpell spell) {
        return spell instanceof IAncientSpell ancient && ancient.usesCinematicCamera();
    }

    /** Formats numbers using K/M notation from 1,000 onward. */
    public static String formatCompactNumber(long value) {
        if (value >= 1_000_000L) {
            double m = value / 1_000_000.0D;
            return (Math.abs(m - Math.rint(m)) < 0.001D)
                    ? String.format(Locale.US, "%dM", Math.round(m))
                    : String.format(Locale.US, "%.1fM", m);
        }
        if (value >= 1_000L) {
            double k = value / 1_000.0D;
            return (Math.abs(k - Math.rint(k)) < 0.001D)
                    ? String.format(Locale.US, "%dK", Math.round(k))
                    : String.format(Locale.US, "%.1fK", k);
        }
        return Long.toString(value);
    }

    /** Formats real-world cooldown milliseconds cleanly (e.g. 2.5h, 5h, 15m). */
    public static String formatCooldownDuration(long ms) {
        if (ms <= 0L) {
            return "0s";
        }
        long totalSec = ms / 1000L;
        if (totalSec >= 3600L) {
            double hrs = totalSec / 3600.0D;
            if (Math.abs(hrs - Math.rint(hrs)) < 0.01D) {
                return String.format(Locale.US, "%dh", Math.round(hrs));
            }
            return String.format(Locale.US, "%.1fh", hrs);
        }
        if (totalSec >= 60L) {
            double mins = totalSec / 60.0D;
            if (Math.abs(mins - Math.rint(mins)) < 0.01D) {
                return String.format(Locale.US, "%dm", Math.round(mins));
            }
            return String.format(Locale.US, "%.1fm", mins);
        }
        return totalSec + "s";
    }

    private static int getAncientGrimoireSortOrder(AbstractSpell spell) {
        if (ModSpells.DISINTEGRATION.isPresent() && spell == ModSpells.DISINTEGRATION.get()) return 0;
        if (ModSpells.VEILBREAKER.isPresent() && spell == ModSpells.VEILBREAKER.get()) return 1;
        if (ModSpells.AEGIS_SEAL.isPresent() && spell == ModSpells.AEGIS_SEAL.get()) return 2;
        if (ModSpells.SOVEREIGN_CONTRACT.isPresent() && spell == ModSpells.SOVEREIGN_CONTRACT.get()) return 3;
        return 100;
    }

    private static int getCursedGrimoireSortOrder(AbstractSpell spell) {
        if (ModSpells.DIVINE_JUDGEMENT.isPresent() && spell == ModSpells.DIVINE_JUDGEMENT.get()) return 0;
        if (ModSpells.ANOTHER_WORLD.isPresent() && spell == ModSpells.ANOTHER_WORLD.get()) return 1;
        if (isForgemasterSpell(spell)) return 999;
        return 100;
    }

    /** Standard Ancient Grimoire spells: Disintegration, Veilbreaker, Aegis Seal, Sovereign Contract. */
    public static List<AbstractSpell> getAncientGrimoireSpells() {
        List<AbstractSpell> spells = new ArrayList<>();
        if (!ModSchools.ANCIENT.isPresent()) {
            return spells;
        }
        for (AbstractSpell spell : SpellRegistry.getEnabledSpells()) {
            if (isAncientSpell(spell) && !isFusedSpell(spell) && !isCursedGrimoireSpell(spell)) {
                spells.add(spell);
            }
        }
        spells.sort(Comparator
                .comparingInt(AncientSpellHelper::getAncientGrimoireSortOrder)
                .thenComparing(AbstractSpell::getSpellId));
        return spells;
    }

    /** Cursed Ancient Grimoire spells: Divine Judgement, Another World, Ancient Forgemaster (final sealed spread). */
    public static List<AbstractSpell> getCursedGrimoireSpells() {
        List<AbstractSpell> spells = new ArrayList<>();
        if (!ModSchools.ANCIENT.isPresent()) {
            return spells;
        }
        for (AbstractSpell spell : SpellRegistry.getEnabledSpells()) {
            if (isAncientSpell(spell) && !isFusedSpell(spell) && isCursedGrimoireSpell(spell)) {
                spells.add(spell);
            }
        }
        spells.sort(Comparator
                .comparingInt(AncientSpellHelper::getCursedGrimoireSortOrder)
                .thenComparing(AbstractSpell::getSpellId));
        return spells;
    }

    /** Backward-compatible accessor returning standard Ancient Grimoire spells. */
    public static List<AbstractSpell> getGrimoireSpells() {
        return getAncientGrimoireSpells();
    }

    public static List<AbstractSpell> getAllMythicGrimoireSpells() {
        List<AbstractSpell> all = new ArrayList<>();
        all.addAll(getAncientGrimoireSpells());
        all.addAll(getCursedGrimoireSpells());
        return all;
    }

    public static boolean isSpellLearned(Player player, AbstractSpell spell) {
        if (player == null || spell == null) {
            return false;
        }
        if (player.level().isClientSide) {
            SyncedSpellData synced = ClientMagicData.getSyncedSpellData(player);
            return synced != null && synced.isSpellLearned(spell);
        }
        MagicData magicData = MagicData.getPlayerMagicData(player);
        return magicData != null && magicData.getSyncedData().isSpellLearned(spell);
    }

    /** Forgemaster sits on the final page of the Cursed Ancient Grimoire and unlocks once all other Cursed spells are learned. */
    public static boolean hasLearnedAllPrerequisiteCursedSpells(Player player) {
        List<AbstractSpell> spells = getCursedGrimoireSpells();
        boolean foundAnyPrereq = false;
        for (AbstractSpell spell : spells) {
            if (isForgemasterSpell(spell)) {
                continue;
            }
            foundAnyPrereq = true;
            if (!isSpellLearned(player, spell)) {
                return false;
            }
        }
        return foundAnyPrereq;
    }

    public static boolean hasLearnedAllPrerequisiteAncientSpells(Player player) {
        return hasLearnedAllPrerequisiteCursedSpells(player);
    }

    private static final Map<Class<?>, Boolean> BOSS_CLASS_CACHE = new ConcurrentHashMap<>();

    /**
     * Detects vanilla and modded boss entities reliably (Forge BOSSES tag, vanilla bosses,
     * and any modded boss entity holding a BossEvent / ServerBossEvent boss bar).
     */
    public static boolean isBossEntity(LivingEntity entity) {
        if (entity == null || entity instanceof Player || entity instanceof CursedWizardEntity) {
            return false;
        }
        if (entity instanceof EnderDragon
                || entity instanceof WitherBoss
                || entity instanceof Warden
                || entity instanceof ElderGuardian) {
            return true;
        }
        if (entity.getType().is(Tags.EntityTypes.BOSSES)) {
            return true;
        }
        return BOSS_CLASS_CACHE.computeIfAbsent(entity.getClass(), cls -> {
            Class<?> cur = cls;
            while (cur != null && cur != Object.class) {
                for (Field f : cur.getDeclaredFields()) {
                    if (BossEvent.class.isAssignableFrom(f.getType())) {
                        return Boolean.TRUE;
                    }
                }
                cur = cur.getSuperclass();
            }
            return Boolean.FALSE;
        });
    }

    /**
     * Classifies any vanilla or modded LivingEntity into Boss / Neutral / Hostile / Passive
     * for Aegis Seal and Sovereign Contract tier rules.
     */
    public static MobTier classifyMobTier(LivingEntity entity) {
        if (entity == null) {
            return MobTier.PASSIVE;
        }
        if (isBossEntity(entity)) {
            return MobTier.BOSS;
        }
        // NeutralMob covers Wolves, Bees, Endermen, Polar Bears, Zombified Piglins, Iron Golems, Pandas, Dolphins, Llamas, etc.
        if (entity instanceof NeutralMob || entity instanceof IronGolem) {
            return MobTier.NEUTRAL;
        }
        if (entity instanceof Enemy) {
            return MobTier.HOSTILE;
        }
        if (entity instanceof Animal || entity instanceof WaterAnimal || entity instanceof AbstractVillager) {
            return MobTier.PASSIVE;
        }
        return entity.getType().getCategory().isFriendly() ? MobTier.PASSIVE : MobTier.HOSTILE;
    }

    /**
     * Computes full horizontal bounding width of a mob, including all sub-hitboxes for multi-part bosses
     * (e.g., Ender Dragon wings/head/tail or modded multi-part bosses).
     */
    public static float getEffectiveMobWidth(LivingEntity entity) {
        if (entity == null) {
            return 1.0F;
        }
        AABB box = entity.getBoundingBox();
        double minX = box.minX;
        double maxX = box.maxX;
        double minZ = box.minZ;
        double maxZ = box.maxZ;
        if (entity.isMultipartEntity()) {
            PartEntity<?>[] parts = entity.getParts();
            if (parts != null) {
                for (PartEntity<?> part : parts) {
                    if (part == null) continue;
                    AABB pb = part.getBoundingBox();
                    minX = Math.min(minX, pb.minX);
                    maxX = Math.max(maxX, pb.maxX);
                    minZ = Math.min(minZ, pb.minZ);
                    maxZ = Math.max(maxZ, pb.maxZ);
                }
            }
        }
        double span = Math.max(maxX - minX, maxZ - minZ);
        return (float) Math.max(entity.getBbWidth(), span);
    }

    /**
     * Computes contract_circle scale so the target mob fits cleanly inside the inner golden circle
     * (golden inner radius = 17.53u = ~1.096 blocks at scale 1.0 -> scale = max(0.75, mobWidth * 0.81)).
     */
    public static float computeContractCircleScale(LivingEntity entity) {
        float w = getEffectiveMobWidth(entity);
        return Math.max(0.75F, w * 0.81F);
    }

    /**
     * Computes aegis_seal_circle scale slightly wider than the mob's bounding box.
     */
    public static float computeAegisCircleScale(LivingEntity entity) {
        float w = getEffectiveMobWidth(entity);
        return Math.max(0.65F, w * 0.62F);
    }
}
