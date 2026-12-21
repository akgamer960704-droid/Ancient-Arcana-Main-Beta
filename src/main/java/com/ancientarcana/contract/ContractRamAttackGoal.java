package com.ancientarcana.contract;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Grants Passive & Neutral mobs an aggressive ramming/charge attack (and weapon swing support
 * if they hold a weapon in their main hand) both during Sovereign Contract trials and once summoned.
 */
public class ContractRamAttackGoal extends Goal {
    private final Mob mob;
    private final double speedModifier;
    private final float baseRamDamage;
    private int attackCooldown = 0;
    private int lungeTicks = 0;

    public ContractRamAttackGoal(Mob mob, double speedModifier, float baseRamDamage) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.baseRamDamage = baseRamDamage;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.mob.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity target = this.mob.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public void tick() {
        LivingEntity target = this.mob.getTarget();
        if (target == null || !target.isAlive()) {
            return;
        }
        this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double distSq = this.mob.distanceToSqr(target);
        double reach = (this.mob.getBbWidth() * 1.45D) + target.getBbWidth() + 0.85D;

        if (this.mob.tickCount % 4 == 0) {
            this.mob.getNavigation().moveTo(target, this.speedModifier);
        }

        if (this.attackCooldown > 0) {
            this.attackCooldown--;
        }
        if (this.lungeTicks > 0) {
            this.lungeTicks--;
        }

        // Charge/ram burst when closing in at medium range (3..7 blocks)
        if (distSq > reach * reach && distSq < 49.0D && this.lungeTicks <= 0 && this.mob.onGround()) {
            Vec3 dir = target.position().subtract(this.mob.position()).normalize();
            this.mob.setDeltaMovement(dir.x * 0.52D, 0.22D, dir.z * 0.52D);
            this.mob.hurtMarked = true;
            this.lungeTicks = 28;
        }

        if (distSq <= reach * reach && this.attackCooldown <= 0) {
            this.attackCooldown = 20;
            this.mob.swing(InteractionHand.MAIN_HAND);

            // Compute damage: respect ATTACK_DAMAGE attribute + held weapon modifiers if present!
            float dmg = this.baseRamDamage;
            AttributeInstance atkAttr = this.mob.getAttribute(Attributes.ATTACK_DAMAGE);
            if (atkAttr != null && atkAttr.getValue() > 0.5D) {
                dmg = Math.max(dmg, (float) atkAttr.getValue());
            }
            ItemStack mainHand = this.mob.getItemBySlot(EquipmentSlot.MAINHAND);
            if (!mainHand.isEmpty()) {
                var mods = mainHand.getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_DAMAGE);
                double weaponBonus = 0.0D;
                for (var m : mods) {
                    weaponBonus += m.getAmount();
                }
                if (weaponBonus > 0.0D) {
                    dmg = Math.max(dmg, (float) (2.0D + weaponBonus));
                }
            }

            boolean hit = target.hurt(this.mob.damageSources().mobAttack(this.mob), dmg);
            if (hit) {
                Vec3 knock = target.position().subtract(this.mob.position()).normalize();
                target.push(knock.x * 0.48D, 0.25D, knock.z * 0.48D);
                target.hurtMarked = true;
                this.mob.level().playSound(null, this.mob.blockPosition(),
                        mainHand.isEmpty() ? SoundEvents.GOAT_RAM_IMPACT : SoundEvents.PLAYER_ATTACK_STRONG,
                        SoundSource.HOSTILE, 0.9F, 1.0F);
            }
        }
    }
}
