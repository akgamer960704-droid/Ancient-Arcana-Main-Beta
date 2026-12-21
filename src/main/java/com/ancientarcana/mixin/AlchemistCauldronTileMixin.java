package com.ancientarcana.mixin;

import com.ancientarcana.entity.CauldronRitualResultEntity;
import com.ancientarcana.registry.ModFluids;
import com.ancientarcana.registry.ModItems;
import com.ancientarcana.util.IAlchemistCauldronExt;
import io.redspace.ironsspellbooks.block.alchemist_cauldron.AlchemistCauldronTile;
import io.redspace.ironsspellbooks.registries.FluidRegistry;
import io.redspace.ironsspellbooks.registries.ItemRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Extends Iron's Spells' Alchemist Cauldron with:
 *  1. Mythic Ink Brewing (2 min, heated): 1,000mB Legendary Ink + 1x Ancient Knowledge Fragment -> 250mB Mythic Ink.
 *  2. Ancient Cauldron Infusion (5 min = 6,000 ticks, heated):
 *     - Ancient Spellbook (1x): 500mB Mythic Ink (2 bottles) + 1x Ancient Codex + 1x Ancient Knowledge Fragment
 *     - Ancient Mana Upgrade Orb (6x): 500mB Mythic Ink (2 bottles) + 1x Ancient Orb + 3x Mana Upgrade Orb
 *     - Cursed Mana Orb (1x): 500mB Mythic Ink (2 bottles) + 3x Mana Upgrade Orb + 3x Ancient Mana Upgrade Orb
 *     Supports BOTH dropping ingredients/Mythic Ink into the cauldron AND right-clicking them in.
 *     Upon completion, spawns the finished relic levitating above the cauldron shining in golden rays until picked up!
 */
@Mixin(value = AlchemistCauldronTile.class, remap = false)
public abstract class AlchemistCauldronTileMixin implements IAlchemistCauldronExt {
    @Unique
    private static final int MYTHIC_BREW_DURATION_TICKS = 2400;     // 2 real-life minutes
    @Unique
    private static final int LEGENDARY_REQUIRED_MB = 1000;          // 4 bottles of Legendary Ink
    @Unique
    private static final int MYTHIC_OUTPUT_MB = 250;                // 1 bottle of Mythic Ink

    @Unique
    private static final int ANCIENT_RITUAL_DURATION_TICKS = 6000;  // 5 real-life minutes
    @Unique
    private static final int RITUAL_MYTHIC_INK_MB = 500;            // 2 bottles of Mythic Ink

    @Unique
    private static final String NBT_MYTHIC_BREW_TICKS = "AncientArcanaMythicBrewTicks";
    @Unique
    private static final String NBT_RITUAL_TICKS = "AncientArcanaRitualTicks";
    @Unique
    private static final String NBT_RITUAL_ITEMS = "AncientArcanaRitualItems";

    @Unique
    private static final DustParticleOptions INDIGO_DUST = new DustParticleOptions(new Vector3f(0.28F, 0.24F, 0.65F), 1.15F);
    @Unique
    private static final DustParticleOptions GOLD_DUST = new DustParticleOptions(new Vector3f(0.96F, 0.80F, 0.28F), 1.10F);
    @Unique
    private static final DustParticleOptions MAROON_DUST = new DustParticleOptions(new Vector3f(0.55F, 0.08F, 0.18F), 1.30F);
    @Unique
    private static final DustParticleOptions CURSED_VIOLET_DUST = new DustParticleOptions(new Vector3f(0.72F, 0.12F, 0.68F), 1.25F);

    @Shadow
    @Final
    public NonNullList<ItemStack> inputItems;

    @Shadow
    @Final
    private int[] cooktimes;

    @Shadow
    public AlchemistCauldronTile.AlchemistCauldronFluidHandler fluidInventory;

    @Unique
    private int ancientArcana$mythicBrewTicks = 0;

    @Unique
    private int ancientArcana$ritualTicks = 0;

    @Unique
    private final List<ItemStack> ancientArcana$ritualItems = new ArrayList<>();

    @Override
    public int ancientArcana$getMythicBrewTicks() {
        return this.ancientArcana$mythicBrewTicks;
    }

    @Override
    public void ancientArcana$setMythicBrewTicks(int ticks) {
        this.ancientArcana$mythicBrewTicks = ticks;
    }

    @Override
    public void ancientArcana$resetCookTime(int slot) {
        if (slot >= 0 && slot < this.cooktimes.length) {
            this.cooktimes[slot] = 0;
        }
    }

    @Override
    public List<ItemStack> ancientArcana$getRitualItems() {
        return this.ancientArcana$ritualItems;
    }

    @Override
    public int ancientArcana$getRitualTicks() {
        return this.ancientArcana$ritualTicks;
    }

    @Override
    public void ancientArcana$setRitualTicks(int ticks) {
        this.ancientArcana$ritualTicks = Math.max(0, ticks);
    }

    @Override
    public void ancientArcana$clearRitualItems() {
        this.ancientArcana$ritualItems.clear();
        this.ancientArcana$ritualTicks = 0;
    }

    @Override
    public int ancientArcana$getMythicInkMb() {
        int total = 0;
        int tanks = this.fluidInventory.getTanks();
        for (int i = 0; i < tanks; i++) {
            FluidStack fs = this.fluidInventory.getFluidInTank(i);
            if (!fs.isEmpty() && fs.getFluid() == ModFluids.MYTHIC_INK.get()) {
                total += fs.getAmount();
            }
        }
        return total;
    }

    @Override
    public boolean ancientArcana$hasHeat() {
        BlockEntity self = (BlockEntity) (Object) this;
        Level lvl = self.getLevel();
        return lvl != null && ancientArcana$hasHeatBelow(lvl, self.getBlockPos());
    }

    @Override
    public boolean ancientArcana$tryInsertRitualItem(ItemStack stack) {
        if (stack.isEmpty() || !ancientArcana$canAcceptRitualIngredient(stack.getItem())) {
            return false;
        }
        ItemStack single = stack.copy();
        single.setCount(1);
        this.ancientArcana$ritualItems.add(single);
        this.ancientArcana$ritualTicks = 0;
        ((BlockEntity) (Object) this).setChanged();
        return true;
    }

    @Override
    public ItemStack ancientArcana$popLastRitualItem() {
        if (this.ancientArcana$ritualItems.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack removed = this.ancientArcana$ritualItems.remove(this.ancientArcana$ritualItems.size() - 1);
        this.ancientArcana$ritualTicks = 0;
        ((BlockEntity) (Object) this).setChanged();
        return removed;
    }

    @Override
    public String ancientArcana$getActiveRitualName() {
        int id = ancientArcana$matchCompletedRitualRecipe();
        return switch (id) {
            case 1 -> "Ancient Spellbook";
            case 2 -> "Ancient Mana Upgrade Orb (x6)";
            case 3 -> "Cursed Mana Orb";
            case 4 -> "Ancient Shears";
            default -> "";
        };
    }

    @Override
    public boolean ancientArcana$isRitualActive() {
        return ancientArcana$matchCompletedRitualRecipe() != 0
                && ancientArcana$getMythicInkMb() >= RITUAL_MYTHIC_INK_MB;
    }

    @Unique
    private int ancientArcana$countRitualItem(Item item) {
        int count = 0;
        for (ItemStack s : this.ancientArcana$ritualItems) {
            if (!s.isEmpty() && s.is(item)) {
                count += s.getCount();
            }
        }
        return count;
    }

    @Unique
    private boolean ancientArcana$canAcceptRitualIngredient(Item candidate) {
        Item codex = ItemRegistry.NETHERITE_SPELL_BOOK.get();
        Item frag = ItemRegistry.LOST_KNOWLEDGE_FRAGMENT.get();
        Item ancientOrb = ModItems.ANCIENT_ORB.get();
        Item manaOrb = ItemRegistry.MANA_UPGRADE_ORB.get();
        Item ancientManaOrb = ModItems.ANCIENT_MANA_UPGRADE_ORB.get();
        Item shears = Items.SHEARS;

        if (candidate != codex && candidate != frag && candidate != ancientOrb
                && candidate != manaOrb && candidate != ancientManaOrb && candidate != shears) {
            return false;
        }

        // Only accept ritual ingredients when cauldron has Mythic Ink fluid OR already holds ritual items
        if (ancientArcana$getMythicInkMb() < 250 && this.ancientArcana$ritualItems.isEmpty()) {
            return false;
        }

        int nCodex = ancientArcana$countRitualItem(codex);
        int nFrag = ancientArcana$countRitualItem(frag);
        int nAncientOrb = ancientArcana$countRitualItem(ancientOrb);
        int nManaOrb = ancientArcana$countRitualItem(manaOrb);
        int nAncientManaOrb = ancientArcana$countRitualItem(ancientManaOrb);
        int nShears = ancientArcana$countRitualItem(shears);

        int tCodex = nCodex + (candidate == codex ? 1 : 0);
        int tFrag = nFrag + (candidate == frag ? 1 : 0);
        int tAncientOrb = nAncientOrb + (candidate == ancientOrb ? 1 : 0);
        int tManaOrb = nManaOrb + (candidate == manaOrb ? 1 : 0);
        int tAncientManaOrb = nAncientManaOrb + (candidate == ancientManaOrb ? 1 : 0);
        int tShears = nShears + (candidate == shears ? 1 : 0);

        boolean fitsSpellbook = (tCodex <= 1 && tFrag <= 1 && tAncientOrb == 0 && tManaOrb == 0 && tAncientManaOrb == 0 && tShears == 0);
        boolean fitsAncientMana = (tCodex == 0 && tFrag == 0 && tAncientOrb <= 1 && tManaOrb <= 3 && tAncientManaOrb == 0 && tShears == 0);
        boolean fitsCursedMana = (tCodex == 0 && tFrag == 0 && tAncientOrb == 0 && tManaOrb <= 3 && tAncientManaOrb <= 3 && tShears == 0);
        boolean fitsAncientShears = (tCodex == 0 && tFrag <= 1 && tAncientOrb == 0 && tManaOrb == 0 && tAncientManaOrb == 0 && tShears <= 1);

        return fitsSpellbook || fitsAncientMana || fitsCursedMana || fitsAncientShears;
    }

    /**
     * Returns:
     *   1 -> 1x Ancient Spellbook (1x Ancient Codex + 1x Ancient Knowledge Fragment)
     *   2 -> 6x Ancient Mana Upgrade Orb (1x Ancient Orb + 3x Mana Upgrade Orb)
     *   3 -> 1x Cursed Mana Orb (3x Mana Upgrade Orb + 3x Ancient Mana Upgrade Orb)
     *   0 -> Incomplete / no match
     */
    @Unique
    private int ancientArcana$matchCompletedRitualRecipe() {
        int nCodex = ancientArcana$countRitualItem(ItemRegistry.NETHERITE_SPELL_BOOK.get());
        int nFrag = ancientArcana$countRitualItem(ItemRegistry.LOST_KNOWLEDGE_FRAGMENT.get());
        int nAncientOrb = ancientArcana$countRitualItem(ModItems.ANCIENT_ORB.get());
        int nManaOrb = ancientArcana$countRitualItem(ItemRegistry.MANA_UPGRADE_ORB.get());
        int nAncientManaOrb = ancientArcana$countRitualItem(ModItems.ANCIENT_MANA_UPGRADE_ORB.get());
        int nShears = ancientArcana$countRitualItem(Items.SHEARS);

        if (nCodex == 1 && nFrag == 1 && nAncientOrb == 0 && nManaOrb == 0 && nAncientManaOrb == 0 && nShears == 0) {
            return 1;
        }
        if (nCodex == 0 && nFrag == 0 && nAncientOrb == 1 && nManaOrb == 3 && nAncientManaOrb == 0 && nShears == 0) {
            return 2;
        }
        if (nCodex == 0 && nFrag == 0 && nAncientOrb == 0 && nManaOrb == 3 && nAncientManaOrb == 3 && nShears == 0) {
            return 3;
        }
        if (nCodex == 0 && nFrag == 1 && nAncientOrb == 0 && nManaOrb == 0 && nAncientManaOrb == 0 && nShears == 1) {
            return 4;
        }
        return 0;
    }

    @Inject(method = "isValidInput", at = @At("HEAD"), cancellable = true)
    private void ancientArcana$allowAncientKnowledgeFragment(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (stack.is(ItemRegistry.LOST_KNOWLEDGE_FRAGMENT.get())) {
            FluidStack legendaryRequired = new FluidStack(FluidRegistry.LEGENDARY_INK.get(), LEGENDARY_REQUIRED_MB);
            boolean hasLegendary = this.fluidInventory.contains(legendaryRequired, LEGENDARY_REQUIRED_MB);
            boolean alreadyHasFragment = false;
            for (ItemStack existing : this.inputItems) {
                if (existing.is(ItemRegistry.LOST_KNOWLEDGE_FRAGMENT.get())) {
                    alreadyHasFragment = true;
                    break;
                }
            }
            cir.setReturnValue(hasLegendary && !alreadyHasFragment);
        }
    }

    @Inject(method = "tryMeltInput", at = @At("HEAD"), cancellable = true)
    private void ancientArcana$preventEarlyFragmentMelt(ItemStack itemStack, CallbackInfo ci) {
        if (itemStack.is(ItemRegistry.LOST_KNOWLEDGE_FRAGMENT.get())) {
            ci.cancel();
        }
    }

    @Inject(method = "serverTick", at = @At("TAIL"))
    private static void ancientArcana$tickMythicAndAncientInfusion(
            Level level, BlockPos pos, BlockState state, AlchemistCauldronTile cauldron, CallbackInfo ci) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        AlchemistCauldronTileMixin self = (AlchemistCauldronTileMixin) (Object) cauldron;

        // 1. Existing Mythic Ink Brewing (2m, 1000mB Legendary Ink + 1x Lost Knowledge Fragment)
        ancientArcana$tickMythicInkBrew(serverLevel, pos, state, cauldron, self);

        // 2. Absorb dropped Mythic Ink bottles & ritual ingredients landing inside the cauldron basin
        if (level.getGameTime() % 5 == 0) {
            ancientArcana$absorbDroppedRitualItems(serverLevel, pos, state, cauldron, self);
        }

        // 3. Tick active 5-minute Ancient Cauldron Infusion Ritual (Ancient Spellbook / 6x Ancient Mana Orb / Cursed Mana Orb)
        ancientArcana$tickAncientRitualInfusion(serverLevel, pos, state, cauldron, self);
    }

    @Unique
    private static void ancientArcana$absorbDroppedRitualItems(
            ServerLevel serverLevel, BlockPos pos, BlockState state,
            AlchemistCauldronTile cauldron, AlchemistCauldronTileMixin self) {
        AABB basin = new AABB(
                pos.getX() + 0.08D, pos.getY() + 0.25D, pos.getZ() + 0.08D,
                pos.getX() + 0.92D, pos.getY() + 1.25D, pos.getZ() + 0.92D
        );
        List<ItemEntity> dropped = serverLevel.getEntitiesOfClass(ItemEntity.class, basin,
                e -> e != null && e.isAlive() && !e.getItem().isEmpty());
        if (dropped.isEmpty()) {
            return;
        }

        boolean changed = false;
        for (ItemEntity itemEnt : dropped) {
            ItemStack stack = itemEnt.getItem();

            // Support dropping Mythic Ink bottles directly into the cauldron (250mB per bottle!)
            if (stack.is(ModItems.MYTHIC_INK.get())) {
                FluidStack toFill = new FluidStack(ModFluids.MYTHIC_INK.get(), MYTHIC_OUTPUT_MB);
                int sim = cauldron.fluidInventory.fill(toFill, IFluidHandler.FluidAction.SIMULATE);
                if (sim == MYTHIC_OUTPUT_MB) {
                    cauldron.fluidInventory.fill(toFill, IFluidHandler.FluidAction.EXECUTE);
                    stack.shrink(1);
                    if (stack.isEmpty()) {
                        itemEnt.discard();
                    } else {
                        itemEnt.setItem(stack);
                    }
                    // Pop out the empty glass bottle gently
                    ItemEntity emptyBottle = new ItemEntity(
                            serverLevel,
                            pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                            new ItemStack(Items.GLASS_BOTTLE)
                    );
                    emptyBottle.setDeltaMovement(
                            (serverLevel.random.nextDouble() - 0.5D) * 0.12D,
                            0.22D,
                            (serverLevel.random.nextDouble() - 0.5D) * 0.12D
                    );
                    serverLevel.addFreshEntity(emptyBottle);
                    serverLevel.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.85F, 0.95F);
                    serverLevel.sendParticles(MAROON_DUST, pos.getX() + 0.5D, pos.getY() + 0.88D, pos.getZ() + 0.5D,
                            8, 0.18D, 0.12D, 0.18D, 0.02D);
                    changed = true;
                }
                continue;
            }

            // Absorb valid solid ritual ingredients (Ancient Codex, Lost Knowledge Fragment, Ancient Orb, Mana Orb, Ancient Mana Orb)
            if (self.ancientArcana$tryInsertRitualItem(stack)) {
                stack.shrink(1);
                if (stack.isEmpty()) {
                    itemEnt.discard();
                } else {
                    itemEnt.setItem(stack);
                }
                serverLevel.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.65F, 1.15F);
                serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.75F, 1.05F);
                serverLevel.sendParticles(GOLD_DUST, pos.getX() + 0.5D, pos.getY() + 0.92D, pos.getZ() + 0.5D,
                        10, 0.18D, 0.14D, 0.18D, 0.03D);
                changed = true;
            }
        }

        if (changed) {
            cauldron.setChanged();
            serverLevel.sendBlockUpdated(pos, state, state, 3);
        }
    }

    @Unique
    private static void ancientArcana$tickAncientRitualInfusion(
            ServerLevel serverLevel, BlockPos pos, BlockState state,
            AlchemistCauldronTile cauldron, AlchemistCauldronTileMixin self) {
        int recipeId = self.ancientArcana$matchCompletedRitualRecipe();
        if (recipeId == 0 || self.ancientArcana$getMythicInkMb() < RITUAL_MYTHIC_INK_MB) {
            if (self.ancientArcana$ritualTicks != 0) {
                self.ancientArcana$ritualTicks = 0;
            }
            return;
        }

        // Requires active heat source beneath cauldron — pauses without losing progress if heat goes out!
        if (!ancientArcana$hasHeatBelow(serverLevel, pos)) {
            if (serverLevel.getGameTime() % 30 == 0) {
                serverLevel.sendParticles(
                        ParticleTypes.SMOKE,
                        pos.getX() + 0.5D, pos.getY() + 0.88D, pos.getZ() + 0.5D,
                        2, 0.16D, 0.06D, 0.16D, 0.01D
                );
            }
            return;
        }

        int ticks = self.ancientArcana$ritualTicks + 1;
        self.ancientArcana$ritualTicks = ticks;

        // Escalating active ritual infusion particles
        if (ticks % 4 == 0) {
            float progress = ticks / (float) ANCIENT_RITUAL_DURATION_TICKS;
            double cx = pos.getX() + 0.5D + (serverLevel.random.nextDouble() - 0.5D) * 0.45D;
            double cy = pos.getY() + 0.88D;
            double cz = pos.getZ() + 0.5D + (serverLevel.random.nextDouble() - 0.5D) * 0.45D;

            DustParticleOptions primary = (recipeId == 3)
                    ? CURSED_VIOLET_DUST
                    : (progress < 0.6F ? MAROON_DUST : GOLD_DUST);
            serverLevel.sendParticles(primary, cx, cy, cz, 2, 0.08D, 0.14D, 0.08D, 0.02D);
            if (ticks % 8 == 0) {
                serverLevel.sendParticles(GOLD_DUST, pos.getX() + 0.5D, cy + 0.12D, pos.getZ() + 0.5D,
                        2, 0.22D, 0.20D, 0.22D, 0.025D);
            }
            if (ticks % 16 == 0) {
                serverLevel.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5D, cy + 0.25D, pos.getZ() + 0.5D,
                        3, 0.24D, 0.28D, 0.24D, 0.05D);
            }
        }

        if (ticks % 80 == 0) {
            float pitch = 0.78F + (ticks / (float) ANCIENT_RITUAL_DURATION_TICKS) * 0.48F;
            serverLevel.playSound(null, pos, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.BLOCKS, 0.70F, pitch);
            if (ticks % 240 == 0) {
                serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.65F, pitch);
            }
        }

        // Complete at 5 real-life minutes (6,000 ticks): transform & float up shining in golden rays!
        if (ticks >= ANCIENT_RITUAL_DURATION_TICKS) {
            ItemStack result = switch (recipeId) {
                case 1 -> new ItemStack(ModItems.ANCIENT_SPELL_BOOK.get(), 1);
                case 2 -> new ItemStack(ModItems.ANCIENT_MANA_UPGRADE_ORB.get(), 6);
                case 3 -> new ItemStack(ModItems.CURSED_MANA_UPGRADE_ORB.get(), 1);
                case 4 -> new ItemStack(ModItems.ANCIENT_SHEARS.get(), 1);
                default -> ItemStack.EMPTY;
            };

            // Consume 500mB Mythic Ink + all ritual items
            cauldron.fluidInventory.drain(new FluidStack(ModFluids.MYTHIC_INK.get(), RITUAL_MYTHIC_INK_MB), IFluidHandler.FluidAction.EXECUTE);
            self.ancientArcana$clearRitualItems();

            cauldron.setChanged();
            serverLevel.sendBlockUpdated(pos, state, state, 3);

            if (!result.isEmpty()) {
                CauldronRitualResultEntity floatingRelic = new CauldronRitualResultEntity(
                        serverLevel,
                        pos.getX() + 0.5D,
                        pos.getY() + 0.65D,
                        pos.getZ() + 0.5D,
                        result
                );
                serverLevel.addFreshEntity(floatingRelic);
            }

            serverLevel.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 1.0F, 1.0F);
            serverLevel.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.15F, 1.15F);
            serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.1F, 0.90F);

            serverLevel.sendParticles(GOLD_DUST, pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                    36, 0.32D, 0.35D, 0.32D, 0.05D);
            serverLevel.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5D, pos.getY() + 1.10D, pos.getZ() + 0.5D,
                    24, 0.28D, 0.42D, 0.28D, 0.06D);
        }
    }

    @Unique
    private static void ancientArcana$tickMythicInkBrew(
            ServerLevel serverLevel, BlockPos pos, BlockState state,
            AlchemistCauldronTile cauldron, AlchemistCauldronTileMixin ext) {
        int fragmentSlot = -1;
        for (int i = 0; i < cauldron.inputItems.size(); i++) {
            ItemStack item = cauldron.inputItems.get(i);
            if (!item.isEmpty() && item.is(ItemRegistry.LOST_KNOWLEDGE_FRAGMENT.get())) {
                fragmentSlot = i;
                break;
            }
        }

        if (fragmentSlot == -1) {
            if (ext.ancientArcana$getMythicBrewTicks() != 0) {
                ext.ancientArcana$setMythicBrewTicks(0);
            }
            return;
        }

        ext.ancientArcana$resetCookTime(fragmentSlot);

        FluidStack legendaryInk = new FluidStack(FluidRegistry.LEGENDARY_INK.get(), LEGENDARY_REQUIRED_MB);
        if (!cauldron.fluidInventory.contains(legendaryInk, LEGENDARY_REQUIRED_MB)) {
            ext.ancientArcana$setMythicBrewTicks(0);
            return;
        }

        if (!ancientArcana$hasHeatBelow(serverLevel, pos)) {
            if (serverLevel.getGameTime() % 30 == 0) {
                serverLevel.sendParticles(
                        ParticleTypes.SMOKE,
                        pos.getX() + 0.5D,
                        pos.getY() + 0.85D,
                        pos.getZ() + 0.5D,
                        1, 0.15D, 0.05D, 0.15D, 0.01D
                );
            }
            return;
        }

        int ticks = ext.ancientArcana$getMythicBrewTicks() + 1;
        ext.ancientArcana$setMythicBrewTicks(ticks);

        if (ticks % 4 == 0) {
            float progress = ticks / (float) MYTHIC_BREW_DURATION_TICKS;
            double cx = pos.getX() + 0.5D + (serverLevel.random.nextDouble() - 0.5D) * 0.45D;
            double cy = pos.getY() + 0.85D;
            double cz = pos.getZ() + 0.5D + (serverLevel.random.nextDouble() - 0.5D) * 0.45D;

            DustParticleOptions primary = progress < 0.5F ? INDIGO_DUST : MAROON_DUST;
            serverLevel.sendParticles(primary, cx, cy, cz, 2, 0.08D, 0.12D, 0.08D, 0.02D);
            if (ticks % 8 == 0) {
                serverLevel.sendParticles(GOLD_DUST, pos.getX() + 0.5D, cy + 0.1D, pos.getZ() + 0.5D,
                        1, 0.2D, 0.18D, 0.2D, 0.02D);
            }
            if (ticks % 20 == 0) {
                serverLevel.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5D, cy + 0.2D, pos.getZ() + 0.5D,
                        2, 0.22D, 0.25D, 0.22D, 0.05D);
            }
        }

        if (ticks % 80 == 0) {
            serverLevel.playSound(null, pos, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.BLOCKS, 0.65F,
                    0.8F + (ticks / (float) MYTHIC_BREW_DURATION_TICKS) * 0.4F);
        }

        if (ticks >= MYTHIC_BREW_DURATION_TICKS) {
            cauldron.inputItems.get(fragmentSlot).shrink(1);
            cauldron.fluidInventory.drain(legendaryInk, IFluidHandler.FluidAction.EXECUTE);
            cauldron.fluidInventory.fill(new FluidStack(ModFluids.MYTHIC_INK.get(), MYTHIC_OUTPUT_MB), IFluidHandler.FluidAction.EXECUTE);
            ext.ancientArcana$setMythicBrewTicks(0);

            cauldron.setChanged();
            serverLevel.sendBlockUpdated(pos, state, state, 3);
            serverLevel.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1.0F, 0.85F);
            serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 0.75F);

            serverLevel.sendParticles(MAROON_DUST, pos.getX() + 0.5D, pos.getY() + 0.95D, pos.getZ() + 0.5D,
                    22, 0.25D, 0.2D, 0.25D, 0.04D);
            serverLevel.sendParticles(GOLD_DUST, pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D,
                    14, 0.25D, 0.25D, 0.25D, 0.04D);
        }
    }

    @Unique
    private static boolean ancientArcana$hasHeatBelow(Level level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        if (below.is(BlockTags.FIRE)) {
            return true;
        }
        if (below.is(BlockTags.CAMPFIRES)) {
            return !below.hasProperty(CampfireBlock.LIT) || below.getValue(CampfireBlock.LIT);
        }
        return below.is(Blocks.MAGMA_BLOCK) || below.is(Blocks.LAVA);
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"), remap = true)
    private void ancientArcana$saveMythicBrew(CompoundTag tag, CallbackInfo ci) {
        if (this.ancientArcana$mythicBrewTicks > 0) {
            tag.putInt(NBT_MYTHIC_BREW_TICKS, this.ancientArcana$mythicBrewTicks);
        }
        if (this.ancientArcana$ritualTicks > 0) {
            tag.putInt(NBT_RITUAL_TICKS, this.ancientArcana$ritualTicks);
        }
        if (!this.ancientArcana$ritualItems.isEmpty()) {
            ListTag list = new ListTag();
            for (ItemStack s : this.ancientArcana$ritualItems) {
                if (!s.isEmpty()) {
                    list.add(s.save(new CompoundTag()));
                }
            }
            tag.put(NBT_RITUAL_ITEMS, list);
        }
    }

    @Inject(method = "load", at = @At("TAIL"), remap = true)
    private void ancientArcana$loadMythicBrew(CompoundTag tag, CallbackInfo ci) {
        this.ancientArcana$mythicBrewTicks = tag.getInt(NBT_MYTHIC_BREW_TICKS);
        this.ancientArcana$ritualTicks = tag.getInt(NBT_RITUAL_TICKS);
        this.ancientArcana$ritualItems.clear();
        if (tag.contains(NBT_RITUAL_ITEMS, Tag.TAG_LIST)) {
            ListTag list = tag.getList(NBT_RITUAL_ITEMS, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                ItemStack s = ItemStack.of(list.getCompound(i));
                if (!s.isEmpty()) {
                    this.ancientArcana$ritualItems.add(s);
                }
            }
        }
    }
}
