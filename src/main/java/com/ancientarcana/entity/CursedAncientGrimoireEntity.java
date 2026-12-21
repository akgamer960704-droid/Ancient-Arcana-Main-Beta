package com.ancientarcana.entity;

import com.ancientarcana.item.CursedAncientGrimoireItem;
import com.ancientarcana.registry.ModItems;
import com.ancientarcana.registry.ModSounds;
import com.ancientarcana.registry.ModSpells;
import com.ancientarcana.util.AncientSpellHelper;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import io.redspace.ironsspellbooks.setup.PacketDistributor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;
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
import java.util.List;
import java.util.UUID;

/**
 * Interactive 3D Cursed Ancient Grimoire entity (cursed_ancient_grimoire.bbmodel v7).
 * - Created by casting Veilbreaker on a placed, closed Ancient Grimoire.
 * - Starts locked with Demon Head Lock + 4 Corner Pillars + X-chains; unlocked with Cursed Key (4.2s unlock_open ritual).
 * - Spreads (20 pages = 10 spreads):
 *     Spread 0 (Pages 1-2): Divine Judgement
 *     Spread 1 (Pages 3-4): Another World
 *     Spreads 2-8 (Pages 5-18): Reserved for future Cursed spells
 *     Spread 9 (Pages 19-20): Ancient Forgemaster (sealed under X-chains, padlock & minecraft:alt runes until all other Cursed spells are learned)
 * - Learning requires >= 5,000 Max & Current Mana (bypassed in Creative).
 */
public class CursedAncientGrimoireEntity extends Entity implements GeoEntity {
    public static final int STATE_CLOSED_LOCKED = 0;
    public static final int STATE_UNLOCKING = 1;
    public static final int STATE_CLOSED_UNLOCKED = 2;
    public static final int STATE_OPENING = 3;
    public static final int STATE_CLOSING = 4;
    public static final int STATE_OPEN = 5;
    public static final int STATE_TURNING_NEXT = 6;
    public static final int STATE_TURNING_PREV = 7;
    public static final int STATE_DISINTEGRATING = 8;

    public static final int UNLOCK_DURATION_TICKS = 84;       // 4.2s Demon Key unlock_open ritual
    public static final int OPENING_DURATION_TICKS = 40;      // 2.0s open
    public static final int CLOSING_DURATION_TICKS = 37;      // 1.85s close
    public static final int PAGE_TURN_DURATION_TICKS = 10;    // 0.5s page turn
    public static final int DISINTEGRATE_DURATION_TICKS = 44; // 2.2s disintegrate_dust

    public static final int TOTAL_PAGES = 20;
    public static final int MAX_SPREAD_INDEX = (TOTAL_PAGES / 2) - 1;
    public static final int FORGEMASTER_SPREAD_INDEX = MAX_SPREAD_INDEX;

    private static final RawAnimation ANIM_CLOSED_LOCKED = RawAnimation.begin().thenLoop("closed_locked");
    private static final RawAnimation ANIM_CLOSED_UNLOCKED = RawAnimation.begin().thenLoop("closed_unlocked");
    private static final RawAnimation ANIM_UNLOCK_OPEN = RawAnimation.begin().thenPlayAndHold("unlock_open");
    private static final RawAnimation ANIM_OPEN = RawAnimation.begin().thenPlayAndHold("open");
    private static final RawAnimation ANIM_CLOSE = RawAnimation.begin().thenPlayAndHold("close");
    private static final RawAnimation ANIM_OPEN_IDLE = RawAnimation.begin().thenLoop("open_idle");
    private static final RawAnimation ANIM_TURN_NEXT = RawAnimation.begin().thenPlay("page_turn_next");
    private static final RawAnimation ANIM_TURN_PREV = RawAnimation.begin().thenPlay("page_turn_prev");
    private static final RawAnimation ANIM_DISINTEGRATE = RawAnimation.begin().thenPlayAndHold("disintegrate_dust");

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(CursedAncientGrimoireEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
            SynchedEntityData.defineId(CursedAncientGrimoireEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SPREAD_INDEX =
            SynchedEntityData.defineId(CursedAncientGrimoireEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_PLACED_YAW =
            SynchedEntityData.defineId(CursedAncientGrimoireEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_UNLOCKED =
            SynchedEntityData.defineId(CursedAncientGrimoireEntity.class, EntityDataSerializers.BOOLEAN);

    private static final DustParticleOptions CRIMSON_DUST = new DustParticleOptions(new Vector3f(0.84F, 0.08F, 0.24F), 1.20F);
    private static final DustParticleOptions VIOLET_DUST = new DustParticleOptions(new Vector3f(0.68F, 0.14F, 0.88F), 1.15F);
    private static final DustParticleOptions OBSIDIAN_DUST = new DustParticleOptions(new Vector3f(0.10F, 0.05F, 0.16F), 1.30F);
    private static final DustParticleOptions GOLD_DUST = new DustParticleOptions(new Vector3f(0.92F, 0.72F, 0.22F), 1.05F);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private UUID ownerUUID;
    private int pendingPageDelta = 0;

    public CursedAncientGrimoireEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.blocksBuilding = true;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_STATE, STATE_CLOSED_LOCKED);
        this.entityData.define(DATA_STATE_TICKS, 0);
        this.entityData.define(DATA_SPREAD_INDEX, 0);
        this.entityData.define(DATA_PLACED_YAW, 0.0F);
        this.entityData.define(DATA_UNLOCKED, false);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "cursed_grimoire_controller", 2, this::animationPredicate));
    }

    private PlayState animationPredicate(AnimationState<CursedAncientGrimoireEntity> state) {
        int bookState = getBookState();
        switch (bookState) {
            case STATE_CLOSED_LOCKED -> state.getController().setAnimation(ANIM_CLOSED_LOCKED);
            case STATE_UNLOCKING -> state.getController().setAnimation(ANIM_UNLOCK_OPEN);
            case STATE_CLOSED_UNLOCKED -> state.getController().setAnimation(ANIM_CLOSED_UNLOCKED);
            case STATE_OPENING -> state.getController().setAnimation(ANIM_OPEN);
            case STATE_CLOSING -> state.getController().setAnimation(ANIM_CLOSE);
            case STATE_OPEN -> state.getController().setAnimation(ANIM_OPEN_IDLE);
            case STATE_TURNING_NEXT -> state.getController().setAnimation(ANIM_TURN_NEXT);
            case STATE_TURNING_PREV -> state.getController().setAnimation(ANIM_TURN_PREV);
            case STATE_DISINTEGRATING -> state.getController().setAnimation(ANIM_DISINTEGRATE);
            default -> state.getController().setAnimation(isUnlocked() ? ANIM_CLOSED_UNLOCKED : ANIM_CLOSED_LOCKED);
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    public int getBookState() {
        return this.entityData.get(DATA_STATE);
    }

    public void setBookState(int state) {
        this.entityData.set(DATA_STATE, state);
        this.entityData.set(DATA_STATE_TICKS, 0);
    }

    public int getStateTicks() {
        return this.entityData.get(DATA_STATE_TICKS);
    }

    public int getSpreadIndex() {
        return this.entityData.get(DATA_SPREAD_INDEX);
    }

    public void setSpreadIndex(int index) {
        this.entityData.set(DATA_SPREAD_INDEX, Math.max(0, Math.min(getMaxSpreadIndex(), index)));
    }

    public int getMaxSpreadIndex() {
        return MAX_SPREAD_INDEX;
    }

    public float getPlacedYaw() {
        return this.entityData.get(DATA_PLACED_YAW);
    }

    public void setPlacedYaw(float yaw) {
        this.entityData.set(DATA_PLACED_YAW, yaw);
        this.setYRot(yaw);
        this.yRotO = yaw;
    }

    public boolean isUnlocked() {
        return this.entityData.get(DATA_UNLOCKED);
    }

    public void setUnlocked(boolean unlocked) {
        this.entityData.set(DATA_UNLOCKED, unlocked);
    }

    public void setOwnerUUID(@Nullable UUID uuid) {
        this.ownerUUID = uuid;
    }

    @Nullable
    public UUID getOwnerUUID() {
        return this.ownerUUID;
    }

    public boolean isPagesReadable() {
        int s = getBookState();
        return s == STATE_OPEN || s == STATE_TURNING_NEXT || s == STATE_TURNING_PREV || s == STATE_DISINTEGRATING;
    }

    @Nullable
    public static AbstractSpell resolveSpellForSpread(int spreadIndex) {
        if (spreadIndex == FORGEMASTER_SPREAD_INDEX) {
            return ModSpells.ANCIENT_FORGEMASTER.isPresent() ? ModSpells.ANCIENT_FORGEMASTER.get() : null;
        }
        if (spreadIndex < 0 || spreadIndex >= FORGEMASTER_SPREAD_INDEX) {
            return null;
        }
        List<AbstractSpell> cursedSpells = new ArrayList<>();
        for (AbstractSpell spell : AncientSpellHelper.getCursedGrimoireSpells()) {
            if (!AncientSpellHelper.isForgemasterSpell(spell)) {
                cursedSpells.add(spell);
            }
        }
        return (spreadIndex < cursedSpells.size()) ? cursedSpells.get(spreadIndex) : null;
    }

    @Nullable
    public static AbstractSpell resolveSpellForPage(int pageNumber) {
        if (pageNumber < 1 || pageNumber > TOTAL_PAGES) {
            return null;
        }
        return resolveSpellForSpread((pageNumber - 1) / 2);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        ServerLevel serverLevel = (ServerLevel) this.level();
        int state = getBookState();
        int ticks = getStateTicks() + 1;
        this.entityData.set(DATA_STATE_TICKS, ticks);

        if (state == STATE_UNLOCKING) {
            // Dramatic Demon Key & retracting X-chain unlock sequence (4.2s)
            if (ticks == 12) {
                serverLevel.playSound(null, blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1.0F, 0.72F);
            } else if (ticks == 34) {
                serverLevel.playSound(null, blockPosition(), SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 0.9F, 0.55F);
                serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 0.55D, getZ(), 14, 0.22D, 0.16D, 0.22D, 0.03D);
            } else if (ticks == 52) {
                serverLevel.playSound(null, blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 0.85F, 0.65F);
                serverLevel.sendParticles(CRIMSON_DUST, getX(), getY() + 0.55D, getZ(), 24, 0.30D, 0.22D, 0.30D, 0.04D);
                serverLevel.sendParticles(VIOLET_DUST, getX(), getY() + 0.55D, getZ(), 18, 0.28D, 0.20D, 0.28D, 0.04D);
            } else if (ticks == 66) {
                serverLevel.playSound(null, blockPosition(), ModSounds.GRIMOIRE_OPEN.get(), SoundSource.BLOCKS, 1.0F, 0.78F);
            }
            if (ticks % 4 == 0 && ticks < 74) {
                serverLevel.sendParticles(CRIMSON_DUST, getX(), getY() + 0.45D, getZ(), 3, 0.24D, 0.14D, 0.24D, 0.02D);
            }
            if (ticks >= UNLOCK_DURATION_TICKS) {
                setBookState(STATE_OPEN);
            }
        } else if (state == STATE_OPENING) {
            if (ticks >= OPENING_DURATION_TICKS) {
                setBookState(STATE_OPEN);
            }
        } else if (state == STATE_CLOSING) {
            if (ticks >= CLOSING_DURATION_TICKS) {
                setBookState(STATE_CLOSED_UNLOCKED);
            }
        } else if (state == STATE_TURNING_NEXT || state == STATE_TURNING_PREV) {
            if (ticks == PAGE_TURN_DURATION_TICKS / 2 && this.pendingPageDelta != 0) {
                setSpreadIndex(getSpreadIndex() + this.pendingPageDelta);
                this.pendingPageDelta = 0;
            }
            if (ticks >= PAGE_TURN_DURATION_TICKS) {
                if (this.pendingPageDelta != 0) {
                    setSpreadIndex(getSpreadIndex() + this.pendingPageDelta);
                    this.pendingPageDelta = 0;
                }
                setBookState(STATE_OPEN);
            }
        } else if (state == STATE_DISINTEGRATING) {
            if (ticks >= 16 && ticks <= 36) {
                serverLevel.sendParticles(OBSIDIAN_DUST, getX(), getY() + 0.38D, getZ(), 12, 0.30D, 0.24D, 0.30D, 0.02D);
                serverLevel.sendParticles(CRIMSON_DUST, getX(), getY() + 0.40D, getZ(), 9, 0.28D, 0.22D, 0.28D, 0.025D);
                serverLevel.sendParticles(VIOLET_DUST, getX(), getY() + 0.42D, getZ(), 7, 0.26D, 0.22D, 0.26D, 0.025D);
                serverLevel.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.40D, getZ(), 5, 0.22D, 0.20D, 0.22D, 0.015D);
                if (ticks % 2 == 0) {
                    serverLevel.sendParticles(GOLD_DUST, getX(), getY() + 0.44D, getZ(), 4, 0.24D, 0.20D, 0.24D, 0.02D);
                }
            } else if (ticks > 36) {
                serverLevel.sendParticles(OBSIDIAN_DUST, getX(), getY() + 0.48D, getZ(), 4, 0.34D, 0.26D, 0.34D, 0.018D);
                serverLevel.sendParticles(CRIMSON_DUST, getX(), getY() + 0.50D, getZ(), 3, 0.32D, 0.24D, 0.32D, 0.015D);
            }
            if (ticks >= DISINTEGRATE_DURATION_TICKS) {
                this.discard();
            }
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        int state = getBookState();
        if (state == STATE_DISINTEGRATING || state == STATE_UNLOCKING || state == STATE_OPENING || state == STATE_CLOSING) {
            return InteractionResult.CONSUME;
        }

        // 1. Locked Cursed Grimoire -> requires Cursed Key to unlock! (Shift+Right-Click still picks it up)
        if (state == STATE_CLOSED_LOCKED) {
            if (player.isShiftKeyDown()) {
                if (!this.level().isClientSide) {
                    pickupToPlayer(player);
                }
                return InteractionResult.sidedSuccess(this.level().isClientSide);
            }
            ItemStack held = player.getItemInHand(hand);
            if (held.is(ModItems.CURSED_KEY.get())) {
                if (!this.level().isClientSide) {
                    if (!player.getAbilities().instabuild) {
                        held.shrink(1);
                    }
                    setUnlocked(true);
                    setBookState(STATE_UNLOCKING);
                    this.level().playSound(null, blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.BLOCKS, 0.45F, 1.45F);
                    this.level().playSound(null, blockPosition(), SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 1.0F, 0.70F);
                }
                return InteractionResult.sidedSuccess(this.level().isClientSide);
            }
            if (!this.level().isClientSide) {
                this.level().playSound(null, blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.85F, 0.65F);
                player.displayClientMessage(
                        Component.translatable("message.ancient_arcana.cursed_grimoire_needs_key")
                                .withStyle(ChatFormatting.DARK_RED),
                        true
                );
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        // 2. Closed Unlocked Cursed Grimoire -> Shift+R-Click picks up, normal R-Click opens
        if (state == STATE_CLOSED_UNLOCKED) {
            if (!this.level().isClientSide) {
                if (player.isShiftKeyDown()) {
                    pickupToPlayer(player);
                } else {
                    setBookState(STATE_OPENING);
                    this.level().playSound(null, blockPosition(), ModSounds.GRIMOIRE_OPEN.get(), SoundSource.BLOCKS, 1.0F, 0.80F);
                }
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        // 3. Open Cursed Grimoire -> Shift+R-Click closes smoothly
        if (state == STATE_OPEN && player.isShiftKeyDown()) {
            if (!this.level().isClientSide) {
                setBookState(STATE_CLOSING);
                this.level().playSound(null, blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.9F, 0.68F);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        return InteractionResult.PASS;
    }

    private void pickupToPlayer(Player player) {
        ItemStack stack = new ItemStack(ModItems.CURSED_ANCIENT_GRIMOIRE.get());
        CursedAncientGrimoireItem.setItemUnlocked(stack, isUnlocked());
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        this.level().playSound(null, blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.7F, 0.85F);
        this.discard();
    }

    public void requestPageTurn(ServerPlayer player, int delta) {
        if (getBookState() != STATE_OPEN || player.distanceToSqr(this) > 49.0D) {
            return;
        }
        int dir = delta > 0 ? 1 : -1;
        int target = getSpreadIndex() + dir;
        if (target < 0 || target > getMaxSpreadIndex()) {
            return;
        }
        this.pendingPageDelta = dir;
        setBookState(dir > 0 ? STATE_TURNING_NEXT : STATE_TURNING_PREV);
        this.level().playSound(null, blockPosition(), ModSounds.GRIMOIRE_PAGE_TURN.get(), SoundSource.BLOCKS, 0.9F, 0.82F);
    }

    public void attemptLearnSpell(ServerPlayer player, String spellIdStr) {
        if (getBookState() != STATE_OPEN || player.distanceToSqr(this) > 49.0D) {
            return;
        }
        AbstractSpell spell = SpellRegistry.getSpell(spellIdStr);
        if (spell == null || spell == SpellRegistry.none() || !AncientSpellHelper.isCursedGrimoireSpell(spell)) {
            return;
        }

        if (AncientSpellHelper.isForgemasterSpell(spell)
                && !AncientSpellHelper.hasLearnedAllPrerequisiteCursedSpells(player)) {
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.forgemaster_locked_cursed").withStyle(ChatFormatting.DARK_RED),
                    true
            );
            return;
        }

        MagicData magicData = MagicData.getPlayerMagicData(player);
        if (magicData == null) {
            return;
        }
        if (magicData.getSyncedData().isSpellLearned(spell)) {
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.already_learned", spell.getDisplayName(player))
                            .withStyle(ChatFormatting.GOLD),
                    true
            );
            return;
        }

        if (!player.getAbilities().instabuild) {
            double maxMana = player.getAttributeValue(AttributeRegistry.MAX_MANA.get());
            float currentMana = magicData.getMana();
            if (maxMana < CursedAncientGrimoireItem.REQUIRED_MANA || currentMana < CursedAncientGrimoireItem.REQUIRED_MANA) {
                player.displayClientMessage(
                        Component.translatable("message.ancient_arcana.cursed_grimoire_requires_mana",
                                CursedAncientGrimoireItem.REQUIRED_MANA).withStyle(ChatFormatting.RED),
                        true
                );
                return;
            }
            magicData.setMana(Math.max(0.0F, currentMana - CursedAncientGrimoireItem.REQUIRED_MANA));
            PacketDistributor.sendToPlayer(player, new SyncManaPacket(magicData));
        }

        magicData.getSyncedData().learnSpell(spell);
        setBookState(STATE_DISINTEGRATING);

        ServerLevel serverLevel = player.serverLevel();
        serverLevel.playSound(null, blockPosition(), ModSounds.GRIMOIRE_DISINTEGRATE.get(), SoundSource.BLOCKS, 1.0F, 0.78F);
        serverLevel.playSound(null, player.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 0.45F, 1.35F);

        player.displayClientMessage(
                Component.translatable("message.ancient_arcana.spell_learned", spell.getDisplayName(player))
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD),
                true
        );
    }

    @Override
    public boolean isPickable() {
        return getBookState() != STATE_DISINTEGRATING;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setUnlocked(tag.getBoolean("Unlocked"));
        setBookState(tag.getInt("BookState"));
        setSpreadIndex(tag.getInt("SpreadIndex"));
        setPlacedYaw(tag.getFloat("PlacedYaw"));
        if (tag.hasUUID("Owner")) {
            this.ownerUUID = tag.getUUID("Owner");
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putBoolean("Unlocked", isUnlocked());
        tag.putInt("BookState", getBookState());
        tag.putInt("SpreadIndex", getSpreadIndex());
        tag.putFloat("PlacedYaw", getPlacedYaw());
        if (this.ownerUUID != null) {
            tag.putUUID("Owner", this.ownerUUID);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
