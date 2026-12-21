package com.ancientarcana.entity;

import com.ancientarcana.registry.ModSounds;
import com.ancientarcana.util.AncientSpellHelper;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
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
import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;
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
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Interactive 3D Eldritch Manuscript entity replacing Iron's Spells' flat 2D Eldritch Manuscript screen:
 * - Placed closed & bound in sculk chains facing the player.
 * - Right-Click breaks the chains and unfurls the scroll onto an ancient spiral holding all registered
 *   Eldritch spells (base Iron's Spells + any third-party modded Eldritch spells).
 * - Clicking a spell icon triggers an Eldritch sculk particle shroud and switches the scroll to that
 *   spell's inscription, mana stats, description, and PRESS TO LEARN button.
 * - Shift + Right-Click rolls the scroll closed (reopening returns to the full spiral list);
 *   Shift + Right-Click while closed picks the Eldritch Manuscript item back up.
 * - Learning a spell rolls the scroll closed, shrouds it completely in dense Eldritch particles,
 *   vanishes invisibly inside the cloud, and dissolves the particles slowly with zero drops.
 */
public class EldritchManuscriptEntity extends Entity implements GeoEntity {
    public static final ResourceLocation ELDRITCH_SCHOOL_ID = new ResourceLocation("irons_spellbooks", "eldritch");
    public static final ResourceLocation ELDRITCH_MANUSCRIPT_ITEM_ID = new ResourceLocation("irons_spellbooks", "eldritch_manuscript");

    public static final int STATE_CLOSED = 0;
    public static final int STATE_OPENING = 1;
    public static final int STATE_OPEN = 2;
    public static final int STATE_REVEALING = 3;
    public static final int STATE_CLOSING = 4;
    public static final int STATE_DISINTEGRATING = 5;

    public static final int OPENING_DURATION_TICKS = 40;      // 2.0s (unchain -> minimize roll -> unfurl)
    public static final int REVEAL_DURATION_TICKS = 13;       // 0.65s
    public static final int CLOSING_DURATION_TICKS = 28;      // 1.4s (roll shut -> expand bundle -> chain lock)
    public static final int DISINTEGRATE_DURATION_TICKS = 44; // 2.2s
    public static final int VISIBLE_SPIRAL_SLOTS = 6;

    private static final RawAnimation ANIM_CLOSED = RawAnimation.begin().thenLoop("closed");
    private static final RawAnimation ANIM_OPEN = RawAnimation.begin().thenPlayAndHold("open");
    private static final RawAnimation ANIM_OPEN_IDLE = RawAnimation.begin().thenLoop("open_idle");
    private static final RawAnimation ANIM_REVEAL = RawAnimation.begin().thenPlay("reveal_spell");
    private static final RawAnimation ANIM_CLOSE = RawAnimation.begin().thenPlayAndHold("close");
    private static final RawAnimation ANIM_DISINTEGRATE = RawAnimation.begin().thenPlayAndHold("disintegrate_dust");

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(EldritchManuscriptEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
            SynchedEntityData.defineId(EldritchManuscriptEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_PLACED_YAW =
            SynchedEntityData.defineId(EldritchManuscriptEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_SCROLL_OFFSET =
            SynchedEntityData.defineId(EldritchManuscriptEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_SELECTED_SPELL =
            SynchedEntityData.defineId(EldritchManuscriptEntity.class, EntityDataSerializers.STRING);

    private static final DustParticleOptions SCULK_DARK_DUST = new DustParticleOptions(new Vector3f(0.06F, 0.11F, 0.18F), 1.45F);
    private static final DustParticleOptions SCULK_TEAL_DUST = new DustParticleOptions(new Vector3f(0.16F, 0.84F, 0.88F), 1.15F);
    private static final DustParticleOptions VOID_VIOLET_DUST = new DustParticleOptions(new Vector3f(0.24F, 0.14F, 0.42F), 1.30F);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private UUID ownerUUID;

    public EldritchManuscriptEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.blocksBuilding = true;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_STATE, STATE_CLOSED);
        this.entityData.define(DATA_STATE_TICKS, 0);
        this.entityData.define(DATA_PLACED_YAW, 0.0F);
        this.entityData.define(DATA_SCROLL_OFFSET, 0);
        this.entityData.define(DATA_SELECTED_SPELL, "");
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "eldritch_manuscript_controller", 2, this::animationPredicate));
    }

    private PlayState animationPredicate(AnimationState<EldritchManuscriptEntity> state) {
        switch (getScrollState()) {
            case STATE_CLOSED -> state.getController().setAnimation(ANIM_CLOSED);
            case STATE_OPENING -> state.getController().setAnimation(ANIM_OPEN);
            case STATE_OPEN -> state.getController().setAnimation(ANIM_OPEN_IDLE);
            case STATE_REVEALING -> state.getController().setAnimation(ANIM_REVEAL);
            case STATE_CLOSING -> state.getController().setAnimation(ANIM_CLOSE);
            case STATE_DISINTEGRATING -> state.getController().setAnimation(ANIM_DISINTEGRATE);
            default -> state.getController().setAnimation(ANIM_CLOSED);
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    public int getScrollState() {
        return this.entityData.get(DATA_STATE);
    }

    public void setScrollState(int state) {
        this.entityData.set(DATA_STATE, state);
        this.entityData.set(DATA_STATE_TICKS, 0);
    }

    public int getStateTicks() {
        return this.entityData.get(DATA_STATE_TICKS);
    }

    public float getPlacedYaw() {
        return this.entityData.get(DATA_PLACED_YAW);
    }

    public void setPlacedYaw(float yaw) {
        this.entityData.set(DATA_PLACED_YAW, yaw);
        this.setYRot(yaw);
        this.yRotO = yaw;
    }

    public int getScrollOffset() {
        return this.entityData.get(DATA_SCROLL_OFFSET);
    }

    public void setScrollOffset(int offset) {
        this.entityData.set(DATA_SCROLL_OFFSET, Math.max(0, offset));
    }

    public String getSelectedSpellId() {
        return this.entityData.get(DATA_SELECTED_SPELL);
    }

    public void setSelectedSpellId(String spellId) {
        this.entityData.set(DATA_SELECTED_SPELL, spellId != null ? spellId : "");
    }

    public boolean hasSelectedSpell() {
        return !getSelectedSpellId().isEmpty();
    }

    public void setOwnerUUID(@Nullable UUID uuid) {
        this.ownerUUID = uuid;
    }

    public boolean isSurfaceReadable() {
        int s = getScrollState();
        return s == STATE_OPEN || s == STATE_REVEALING;
    }

    /**
     * Dynamically discovers ALL enabled Eldritch spells registered in Iron's Spells and any third-party addons.
     */
    public static List<AbstractSpell> getAllEldritchSpells() {
        List<AbstractSpell> list = new ArrayList<>();
        for (AbstractSpell spell : SpellRegistry.getEnabledSpells()) {
            if (spell == null || spell == SpellRegistry.none() || AncientSpellHelper.isAncientSpell(spell)) {
                continue;
            }
            if (spell.getSchoolType() != null && ELDRITCH_SCHOOL_ID.equals(spell.getSchoolType().getId())) {
                list.add(spell);
            }
        }
        list.sort(Comparator.comparing(AbstractSpell::getSpellId));
        return list;
    }

    public int getTotalPages() {
        int total = getAllEldritchSpells().size();
        return Math.max(1, (total + VISIBLE_SPIRAL_SLOTS - 1) / VISIBLE_SPIRAL_SLOTS);
    }

    public boolean hasMultiplePages() {
        return getAllEldritchSpells().size() > VISIBLE_SPIRAL_SLOTS;
    }

    @Nullable
    public AbstractSpell getSpellAtSpiralSlot(int slotIndex) {
        List<AbstractSpell> all = getAllEldritchSpells();
        if (all.isEmpty() || slotIndex < 0 || slotIndex >= VISIBLE_SPIRAL_SLOTS) {
            return null;
        }
        int page = Math.floorMod(getScrollOffset(), getTotalPages());
        int idx = page * VISIBLE_SPIRAL_SLOTS + slotIndex;
        return (idx >= 0 && idx < all.size()) ? all.get(idx) : null;
    }

    @Nullable
    public AbstractSpell getSelectedSpell() {
        String id = getSelectedSpellId();
        if (id.isEmpty()) {
            return null;
        }
        AbstractSpell spell = SpellRegistry.getSpell(id);
        return (spell != null && spell != SpellRegistry.none()) ? spell : null;
    }

    @Override
    public boolean isPickable() {
        return getScrollState() != STATE_DISINTEGRATING;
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
        int state = getScrollState();
        if (state == STATE_DISINTEGRATING || state == STATE_CLOSING || state == STATE_OPENING) {
            return InteractionResult.PASS;
        }

        if (state == STATE_CLOSED) {
            if (!this.level().isClientSide) {
                if (player.isShiftKeyDown()) {
                    Item manuscriptItem = ForgeRegistries.ITEMS.getValue(ELDRITCH_MANUSCRIPT_ITEM_ID);
                    if (manuscriptItem != null && !player.getAbilities().instabuild) {
                        ItemStack stack = new ItemStack(manuscriptItem);
                        if (!player.getInventory().add(stack)) {
                            player.drop(stack, false);
                        }
                    }
                    this.level().playSound(null, this.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.7F, 1.0F);
                    this.discard();
                } else {
                    float openYaw = Math.round(player.getYRot() / 90.0F) * 90.0F;
                    setPlacedYaw(openYaw);
                    setSelectedSpellId("");
                    setScrollState(STATE_OPENING);
                    this.level().playSound(null, this.blockPosition(), ModSounds.GRIMOIRE_OPEN.get(), SoundSource.BLOCKS, 1.0F, 0.88F);
                    this.level().playSound(null, this.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 0.75F, 0.85F);
                    if (this.level() instanceof ServerLevel sl) {
                        sl.sendParticles(SCULK_TEAL_DUST, getX(), getY() + 0.35D, getZ(), 16, 0.32D, 0.18D, 0.32D, 0.02D);
                        sl.sendParticles(ParticleTypes.SCULK_SOUL, getX(), getY() + 0.35D, getZ(), 8, 0.25D, 0.18D, 0.25D, 0.03D);
                    }
                }
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        // Shift + Right-Click while open rolls the scroll closed so reopening returns to the full spiral list
        if ((state == STATE_OPEN || state == STATE_REVEALING) && player.isShiftKeyDown()) {
            if (!this.level().isClientSide) {
                setSelectedSpellId("");
                setScrollState(STATE_CLOSING);
                this.level().playSound(null, this.blockPosition(), SoundEvents.BOOK_PUT, SoundSource.BLOCKS, 0.9F, 0.82F);
                this.level().playSound(null, this.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.65F, 0.9F);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        return InteractionResult.PASS;
    }

    /** Cycles to the next/previous set of 6 Eldritch spells when the player presses the Center Eye (or scrolls). */
    public void adjustSpiralOffset(ServerPlayer player, int delta) {
        if (getScrollState() != STATE_OPEN || hasSelectedSpell() || player.distanceToSqr(this) > 64.0D || delta == 0) {
            return;
        }
        int pages = getTotalPages();
        if (pages <= 1) {
            return;
        }
        int next = Math.floorMod(getScrollOffset() + (delta > 0 ? 1 : -1), pages);
        setScrollOffset(next);
        this.level().playSound(null, this.blockPosition(), SoundEvents.SCULK_BLOCK_CHARGE, SoundSource.BLOCKS, 0.55F, 1.25F);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(SCULK_TEAL_DUST, getX(), getY() + 0.78D, getZ(), 14, 0.24D, 0.24D, 0.24D, 0.02D);
            sl.sendParticles(ParticleTypes.SCULK_CHARGE_POP, getX(), getY() + 0.78D, getZ(), 6, 0.20D, 0.20D, 0.20D, 0.02D);
        }
    }

    public void selectSpell(ServerPlayer player, String spellId) {
        if (getScrollState() != STATE_OPEN || hasSelectedSpell() || player.distanceToSqr(this) > 64.0D) {
            return;
        }
        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        if (spell == null || spell == SpellRegistry.none()
                || spell.getSchoolType() == null
                || !ELDRITCH_SCHOOL_ID.equals(spell.getSchoolType().getId())) {
            return;
        }
        setSelectedSpellId(spell.getSpellId());
        setScrollState(STATE_REVEALING);

        ServerLevel serverLevel = player.serverLevel();
        double cx = getX();
        double cy = getY() + 0.78D;
        double cz = getZ();
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.SCULK_CATALYST_BLOOM, SoundSource.BLOCKS, 0.95F, 1.05F);
        serverLevel.playSound(null, this.blockPosition(), SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.BLOCKS, 0.25F, 1.45F);
        // Eldritch particle shroud sweeping over the manuscript surface as the spell inscription reveals!
        serverLevel.sendParticles(SCULK_DARK_DUST, cx, cy, cz, 28, 0.36D, 0.42D, 0.36D, 0.02D);
        serverLevel.sendParticles(SCULK_TEAL_DUST, cx, cy, cz, 26, 0.38D, 0.44D, 0.38D, 0.03D);
        serverLevel.sendParticles(VOID_VIOLET_DUST, cx, cy, cz, 16, 0.34D, 0.40D, 0.34D, 0.02D);
        serverLevel.sendParticles(ParticleTypes.SCULK_SOUL, cx, cy, cz, 14, 0.34D, 0.38D, 0.34D, 0.03D);
        serverLevel.sendParticles(ParticleTypes.SCULK_CHARGE_POP, cx, cy, cz, 12, 0.32D, 0.38D, 0.32D, 0.02D);
    }

    public void attemptLearnSpell(ServerPlayer player, String spellId) {
        if (getScrollState() != STATE_OPEN || player.distanceToSqr(this) > 64.0D) {
            return;
        }
        if (!getSelectedSpellId().equals(spellId)) {
            return;
        }
        AbstractSpell spell = SpellRegistry.getSpell(spellId);
        if (spell == null || spell == SpellRegistry.none()
                || spell.getSchoolType() == null
                || !ELDRITCH_SCHOOL_ID.equals(spell.getSchoolType().getId())) {
            return;
        }

        MagicData magicData = MagicData.getPlayerMagicData(player);
        if (magicData.getSyncedData().isSpellLearned(spell)) {
            player.displayClientMessage(
                    Component.translatable("message.ancient_arcana.already_learned", spell.getDisplayName(player))
                            .withStyle(ChatFormatting.AQUA),
                    true
            );
            return;
        }

        // Learn the Eldritch spell via Iron's Spells' native synced learning data!
        magicData.getSyncedData().learnSpell(spell, true);

        setScrollState(STATE_DISINTEGRATING);
        ServerLevel serverLevel = player.serverLevel();
        serverLevel.playSound(null, this.blockPosition(), ModSounds.GRIMOIRE_DISINTEGRATE.get(), SoundSource.BLOCKS, 1.1F, 0.95F);
        player.displayClientMessage(
                Component.translatable("message.ancient_arcana.eldritch_learned", spell.getDisplayName(player))
                        .withStyle(ChatFormatting.AQUA),
                true
        );
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }

        int state = getScrollState();
        int ticks = getStateTicks() + 1;
        this.entityData.set(DATA_STATE_TICKS, ticks);
        ServerLevel serverLevel = (ServerLevel) this.level();

        if (state == STATE_OPENING) {
            if (ticks % 4 == 0) {
                serverLevel.sendParticles(SCULK_TEAL_DUST, getX(), getY() + 0.55D, getZ(), 3, 0.30D, 0.25D, 0.30D, 0.015D);
            }
            if (ticks >= OPENING_DURATION_TICKS) {
                setScrollState(STATE_OPEN);
            }
        } else if (state == STATE_REVEALING) {
            if (ticks <= 8 && ticks % 2 == 0) {
                serverLevel.sendParticles(SCULK_TEAL_DUST, getX(), getY() + 0.78D, getZ(), 8, 0.34D, 0.38D, 0.34D, 0.02D);
                serverLevel.sendParticles(SCULK_DARK_DUST, getX(), getY() + 0.78D, getZ(), 6, 0.32D, 0.36D, 0.32D, 0.015D);
            }
            if (ticks >= REVEAL_DURATION_TICKS) {
                setScrollState(STATE_OPEN);
            }
        } else if (state == STATE_CLOSING) {
            if (ticks >= CLOSING_DURATION_TICKS) {
                setScrollState(STATE_CLOSED);
            }
        } else if (state == STATE_DISINTEGRATING) {
            double cx = getX();
            double cy = getY() + 0.45D;
            double cz = getZ();
            if (ticks == 14) {
                level().playSound(null, this.blockPosition(), SoundEvents.BOOK_PUT, SoundSource.BLOCKS, 0.85F, 0.80F);
            }
            if (ticks <= 15) {
                // Phase 1 (0.0s..0.75s): Scroll rolls tightly closed while sculk wisps gather
                if (ticks % 2 == 0) {
                    serverLevel.sendParticles(SCULK_TEAL_DUST, cx, cy, cz, 4, 0.30D, 0.22D, 0.30D, 0.01D);
                    serverLevel.sendParticles(SCULK_DARK_DUST, cx, cy, cz, 4, 0.30D, 0.22D, 0.30D, 0.01D);
                }
            } else if (ticks <= 28) {
                // Phase 2 (0.80s..1.40s): Dense opaque Eldritch particle cloud completely conceals the closed scroll while it vanishes
                serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, cx, cy, cz, 10, 0.38D, 0.24D, 0.38D, 0.012D);
                serverLevel.sendParticles(ParticleTypes.SQUID_INK, cx, cy, cz, 10, 0.36D, 0.22D, 0.36D, 0.015D);
                serverLevel.sendParticles(SCULK_DARK_DUST, cx, cy, cz, 16, 0.40D, 0.24D, 0.40D, 0.015D);
                serverLevel.sendParticles(VOID_VIOLET_DUST, cx, cy, cz, 10, 0.38D, 0.24D, 0.38D, 0.015D);
                serverLevel.sendParticles(SCULK_TEAL_DUST, cx, cy, cz, 10, 0.36D, 0.24D, 0.36D, 0.02D);
                if (ticks % 2 == 0) {
                    serverLevel.sendParticles(ParticleTypes.SCULK_SOUL, cx, cy + 0.05D, cz, 4, 0.32D, 0.20D, 0.32D, 0.02D);
                }
            } else {
                // Phase 3 (1.45s..2.20s): Scroll is gone — particle cloud drifts & fades away slowly
                if (ticks % 3 == 0 && ticks <= 39) {
                    double fade = 1.0D - ((ticks - 28) / 14.0D);
                    int count = Math.max(1, (int) Math.round(5 * fade));
                    serverLevel.sendParticles(ParticleTypes.SMOKE, cx, cy + 0.10D, cz, count, 0.42D, 0.24D, 0.42D, 0.01D);
                    serverLevel.sendParticles(SCULK_TEAL_DUST, cx, cy + 0.14D, cz, Math.max(1, count - 1), 0.38D, 0.24D, 0.38D, 0.01D);
                }
            }
            if (ticks >= DISINTEGRATE_DURATION_TICKS) {
                this.discard();
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.entityData.set(DATA_STATE, tag.getInt("ScrollState"));
        this.entityData.set(DATA_STATE_TICKS, tag.getInt("StateTicks"));
        setPlacedYaw(tag.getFloat("PlacedYaw"));
        setScrollOffset(tag.getInt("ScrollOffset"));
        setSelectedSpellId(tag.getString("SelectedSpell"));
        if (tag.hasUUID("Owner")) {
            this.ownerUUID = tag.getUUID("Owner");
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("ScrollState", getScrollState());
        tag.putInt("StateTicks", getStateTicks());
        tag.putFloat("PlacedYaw", getPlacedYaw());
        tag.putInt("ScrollOffset", getScrollOffset());
        tag.putString("SelectedSpell", getSelectedSpellId());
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
}
