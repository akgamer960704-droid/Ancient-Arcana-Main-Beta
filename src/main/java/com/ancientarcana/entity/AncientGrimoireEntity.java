package com.ancientarcana.entity;

import com.ancientarcana.item.AncientGrimoireItem;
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
 * Interactive 3D Ancient Grimoire entity placed directly on any solid block.
 * Unified 2-page spread layout (20 pages = 10 spreads):
 * - Spread 0 (Pages 1–2): Disintegration (Left: Title, Ancient School & Artwork | Right: Details, Lore & Learn)
 * - Spread 1 (Pages 3–4): Divine Judgement (Left: Title, Ancient School & Artwork | Right: Details, Lore & Learn)
 * - Spreads 2–8 (Pages 5–18): Reserved for future Ancient spells
 * - Spread 9 (Pages 19–20): Ancient Forgemaster (sealed under X-chains & padlock until all other Ancient spells are learned)
 */
public class AncientGrimoireEntity extends Entity implements GeoEntity {
    public static final int STATE_CLOSED = 0;
    public static final int STATE_OPENING = 1;
    public static final int STATE_OPEN = 2;
    public static final int STATE_TURNING_NEXT = 3;
    public static final int STATE_TURNING_PREV = 4;
    public static final int STATE_DISINTEGRATING = 5;

    public static final int OPENING_DURATION_TICKS = 40;      // 2.0s
    public static final int PAGE_TURN_DURATION_TICKS = 10;    // 0.5s snappy page turn
    public static final int DISINTEGRATE_DURATION_TICKS = 44; // 2.2s
    public static final int TOTAL_PAGES = 20;
    public static final int MAX_SPREAD_INDEX = (TOTAL_PAGES / 2) - 1; // Spreads 0..9 -> Pages 1-2 .. 19-20
    public static final int FORGEMASTER_SPREAD_INDEX = MAX_SPREAD_INDEX; // Spread 9 -> Pages 19-20
    public static final int FORGEMASTER_PAGE_NUMBER = 20;

    private static final RawAnimation ANIM_CLOSED = RawAnimation.begin().thenLoop("closed");
    private static final RawAnimation ANIM_OPEN = RawAnimation.begin().thenPlayAndHold("open");
    private static final RawAnimation ANIM_OPEN_IDLE = RawAnimation.begin().thenLoop("open_idle");
    private static final RawAnimation ANIM_TURN_NEXT = RawAnimation.begin().thenPlay("page_turn_next");
    private static final RawAnimation ANIM_TURN_PREV = RawAnimation.begin().thenPlay("page_turn_prev");
    private static final RawAnimation ANIM_DISINTEGRATE = RawAnimation.begin().thenPlayAndHold("disintegrate_dust");

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(AncientGrimoireEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
            SynchedEntityData.defineId(AncientGrimoireEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SPREAD_INDEX =
            SynchedEntityData.defineId(AncientGrimoireEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_PLACED_YAW =
            SynchedEntityData.defineId(AncientGrimoireEntity.class, EntityDataSerializers.FLOAT);

    private static final DustParticleOptions PARCHMENT_DUST = new DustParticleOptions(new Vector3f(0.92F, 0.87F, 0.73F), 1.05F);
    private static final DustParticleOptions GOLD_DUST = new DustParticleOptions(new Vector3f(0.92F, 0.76F, 0.24F), 1.15F);
    private static final DustParticleOptions INDIGO_DUST = new DustParticleOptions(new Vector3f(0.26F, 0.22F, 0.68F), 1.25F);
    private static final DustParticleOptions CYAN_DUST = new DustParticleOptions(new Vector3f(0.45F, 0.90F, 1.0F), 1.0F);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private UUID ownerUUID;
    private int pendingPageDelta = 0;

    public AncientGrimoireEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.blocksBuilding = true;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_STATE, STATE_CLOSED);
        this.entityData.define(DATA_STATE_TICKS, 0);
        this.entityData.define(DATA_SPREAD_INDEX, 0);
        this.entityData.define(DATA_PLACED_YAW, 0.0F);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "grimoire_controller", 2, this::animationPredicate));
    }

    private PlayState animationPredicate(AnimationState<AncientGrimoireEntity> state) {
        int bookState = getBookState();
        switch (bookState) {
            case STATE_CLOSED -> state.getController().setAnimation(ANIM_CLOSED);
            case STATE_OPENING -> state.getController().setAnimation(ANIM_OPEN);
            case STATE_OPEN -> state.getController().setAnimation(ANIM_OPEN_IDLE);
            case STATE_TURNING_NEXT -> state.getController().setAnimation(ANIM_TURN_NEXT);
            case STATE_TURNING_PREV -> state.getController().setAnimation(ANIM_TURN_PREV);
            case STATE_DISINTEGRATING -> state.getController().setAnimation(ANIM_DISINTEGRATE);
            default -> state.getController().setAnimation(ANIM_CLOSED);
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

    /**
     * Resolves the Ancient spell assigned to a full 2-page spread (0..9):
     * - Spread 0 (Pages 1–2): Disintegration
     * - Spread 1 (Pages 3–4): Divine Judgement
     * - Spreads 2..8 (Pages 5–18): Future Ancient spells
     * - Spread 9 (Pages 19–20): Ancient Forgemaster
     */
    @Nullable
    public static AbstractSpell resolveSpellForSpread(int spreadIndex) {
        if (spreadIndex < 0 || spreadIndex > MAX_SPREAD_INDEX) {
            return null;
        }
        List<AbstractSpell> standardSpells = AncientSpellHelper.getAncientGrimoireSpells();
        return (spreadIndex < standardSpells.size()) ? standardSpells.get(spreadIndex) : null;
    }

    @Nullable
    public static AbstractSpell resolveSpellForPage(int pageNumber) {
        if (pageNumber < 1 || pageNumber > TOTAL_PAGES) {
            return null;
        }
        return resolveSpellForSpread((pageNumber - 1) / 2);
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
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.isCreativePlayer() && !source.equals(this.damageSources().fellOutOfWorld());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide) {
            return false;
        }
        if (source.isCreativePlayer()) {
            this.discard();
            return true;
        }
        return false;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        int state = getBookState();
        if (state == STATE_DISINTEGRATING) {
            return InteractionResult.PASS;
        }

        if (state == STATE_CLOSED) {
            if (!this.level().isClientSide) {
                if (player.isShiftKeyDown()) {
                    ItemStack book = new ItemStack(ModItems.ANCIENT_GRIMOIRE.get());
                    if (!player.getAbilities().instabuild) {
                        if (!player.getInventory().add(book)) {
                            player.drop(book, false);
                        }
                    }
                    this.level().playSound(null, this.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.7F, 1.0F);
                    this.discard();
                } else {
                    setBookState(STATE_OPENING);
                    this.level().playSound(null, this.blockPosition(), ModSounds.GRIMOIRE_OPEN.get(), SoundSource.BLOCKS, 1.0F, 0.95F);
                    if (this.level() instanceof ServerLevel sl) {
                        sl.sendParticles(GOLD_DUST, getX(), getY() + 0.35D, getZ(), 14, 0.25D, 0.15D, 0.25D, 0.02D);
                        sl.sendParticles(INDIGO_DUST, getX(), getY() + 0.35D, getZ(), 10, 0.25D, 0.15D, 0.25D, 0.02D);
                    }
                }
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        if (state == STATE_OPEN && player.isShiftKeyDown()) {
            if (!this.level().isClientSide) {
                setBookState(STATE_CLOSED);
                this.level().playSound(null, this.blockPosition(), SoundEvents.BOOK_PUT, SoundSource.BLOCKS, 0.9F, 0.85F);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        return InteractionResult.PASS;
    }

    public void requestPageTurn(ServerPlayer player, int delta) {
        if (getBookState() != STATE_OPEN || player.distanceToSqr(this) > 64.0D || delta == 0) {
            return;
        }
        int current = getSpreadIndex();
        int max = getMaxSpreadIndex();
        int target = Math.max(0, Math.min(max, current + delta));
        if (target == current) {
            return;
        }
        this.pendingPageDelta = target - current;
        if (this.pendingPageDelta > 0) {
            setBookState(STATE_TURNING_NEXT);
            this.level().playSound(null, this.blockPosition(), ModSounds.GRIMOIRE_PAGE_TURN.get(), SoundSource.BLOCKS, 0.9F, 1.0F);
        } else {
            setBookState(STATE_TURNING_PREV);
            this.level().playSound(null, this.blockPosition(), ModSounds.GRIMOIRE_PAGE_TURN.get(), SoundSource.BLOCKS, 0.9F, 0.95F);
        }
    }

    public void attemptLearnSpell(ServerPlayer player, String spellId) {
        if (getBookState() != STATE_OPEN || player.distanceToSqr(this) > 64.0D) {
            return;
        }

        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        if (spell == null || spell == SpellRegistry.none()
                || !AncientSpellHelper.isAncientSpell(spell)
                || AncientSpellHelper.isFusedSpell(spell)) {
            return;
        }

        if (AncientSpellHelper.isSpellLearned(player, spell)) {
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.already_learned", spell.getDisplayName(player))
                            .withStyle(ChatFormatting.GOLD),
                    true
            );
            return;
        }

        if (AncientSpellHelper.isForgemasterSpell(spell) && !AncientSpellHelper.hasLearnedAllPrerequisiteAncientSpells(player)) {
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.forgemaster_locked").withStyle(ChatFormatting.RED),
                    true
            );
            return;
        }

        double maxMana = player.getAttributeValue(AttributeRegistry.MAX_MANA.get());
        MagicData magicData = MagicData.getPlayerMagicData(player);
        if (!player.getAbilities().instabuild) {
            String reqStr = AncientSpellHelper.formatCompactNumber(AncientGrimoireItem.REQUIRED_MANA);
            if (maxMana < AncientGrimoireItem.REQUIRED_MANA) {
                player.displayClientMessage(
                        Component.translatable("message.ancient_arcana.grimoire_max_mana_required", reqStr)
                                .withStyle(ChatFormatting.RED),
                        true
                );
                return;
            }
            if (magicData.getMana() < AncientGrimoireItem.REQUIRED_MANA) {
                player.displayClientMessage(
                        Component.translatable("message.ancient_arcana.grimoire_mana_required", reqStr)
                                .withStyle(ChatFormatting.RED),
                        true
                );
                return;
            }
            magicData.setMana(Math.max(0.0F, magicData.getMana() - AncientGrimoireItem.REQUIRED_MANA));
            PacketDistributor.sendToPlayer(player, new SyncManaPacket(magicData));
        }

        magicData.getSyncedData().learnSpell(spell, true);

        setBookState(STATE_DISINTEGRATING);
        ServerLevel serverLevel = player.serverLevel();
        serverLevel.playSound(null, this.blockPosition(), ModSounds.GRIMOIRE_DISINTEGRATE.get(), SoundSource.BLOCKS, 1.1F, 1.0F);

        player.displayClientMessage(
                Component.translatable("message.ancient_arcana.spell_learned", spell.getDisplayName(player))
                        .withStyle(ChatFormatting.GOLD),
                true
        );
    }

    @Override
    public void tick() {
        super.tick();

        int state = getBookState();
        int ticks = getStateTicks() + 1;

        if (this.level().isClientSide) {
            return;
        }

        this.entityData.set(DATA_STATE_TICKS, ticks);
        ServerLevel serverLevel = (ServerLevel) this.level();

        if (state == STATE_OPENING) {
            if (ticks % 4 == 0) {
                serverLevel.sendParticles(GOLD_DUST, getX(), getY() + 0.35D, getZ(), 2, 0.3D, 0.2D, 0.3D, 0.01D);
            }
            if (ticks >= OPENING_DURATION_TICKS) {
                setBookState(STATE_OPEN);
            }
        } else if (state == STATE_TURNING_NEXT || state == STATE_TURNING_PREV) {
            if (ticks == PAGE_TURN_DURATION_TICKS / 2) {
                int delta = this.pendingPageDelta != 0 ? this.pendingPageDelta : (state == STATE_TURNING_NEXT ? 1 : -1);
                setSpreadIndex(getSpreadIndex() + delta);
                this.pendingPageDelta = 0;
            }
            if (ticks >= PAGE_TURN_DURATION_TICKS) {
                setBookState(STATE_OPEN);
            }
        } else if (state == STATE_DISINTEGRATING) {
            double cx = getX();
            double cy = getY() + 0.45D;
            double cz = getZ();
            if (ticks == 12) {
                level().playSound(null, this.blockPosition(), SoundEvents.BOOK_PUT, SoundSource.BLOCKS, 0.9F, 0.85F);
            }
            if (ticks <= 14) {
                if (ticks % 2 == 0) {
                    serverLevel.sendParticles(GOLD_DUST, cx, cy, cz, 4, 0.28D, 0.18D, 0.28D, 0.01D);
                    serverLevel.sendParticles(INDIGO_DUST, cx, cy, cz, 4, 0.28D, 0.18D, 0.28D, 0.01D);
                }
            } else if (ticks <= 28) {
                serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, cx, cy, cz, 10, 0.34D, 0.24D, 0.34D, 0.012D);
                serverLevel.sendParticles(ParticleTypes.SQUID_INK, cx, cy, cz, 8, 0.32D, 0.22D, 0.32D, 0.015D);
                serverLevel.sendParticles(INDIGO_DUST, cx, cy, cz, 14, 0.36D, 0.26D, 0.36D, 0.015D);
                serverLevel.sendParticles(PARCHMENT_DUST, cx, cy, cz, 10, 0.34D, 0.22D, 0.34D, 0.015D);
                serverLevel.sendParticles(GOLD_DUST, cx, cy, cz, 8, 0.32D, 0.24D, 0.32D, 0.02D);
                if (ticks == 25) {
                    serverLevel.sendParticles(CYAN_DUST, cx, cy + 0.05D, cz, 16, 0.36D, 0.26D, 0.36D, 0.03D);
                }
            } else {
                if (ticks % 3 == 0 && ticks <= 38) {
                    double fade = 1.0D - ((ticks - 28) / 14.0D);
                    int count = Math.max(1, (int) Math.round(5 * fade));
                    serverLevel.sendParticles(ParticleTypes.SMOKE, cx, cy + 0.12D, cz, count, 0.38D, 0.26D, 0.38D, 0.01D);
                    serverLevel.sendParticles(GOLD_DUST, cx, cy + 0.15D, cz, Math.max(1, count - 1), 0.36D, 0.25D, 0.36D, 0.01D);
                }
            }
            if (ticks >= DISINTEGRATE_DURATION_TICKS) {
                this.discard();
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.entityData.set(DATA_STATE, tag.getInt("BookState"));
        this.entityData.set(DATA_STATE_TICKS, tag.getInt("StateTicks"));
        this.entityData.set(DATA_SPREAD_INDEX, tag.getInt("SpreadIndex"));
        setPlacedYaw(tag.getFloat("PlacedYaw"));
        if (tag.hasUUID("Owner")) {
            this.ownerUUID = tag.getUUID("Owner");
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("BookState", getBookState());
        tag.putInt("StateTicks", getStateTicks());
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

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96.0D * 96.0D;
    }

    public List<AbstractSpell> getAllSpells() {
        return AncientSpellHelper.getGrimoireSpells();
    }
}
