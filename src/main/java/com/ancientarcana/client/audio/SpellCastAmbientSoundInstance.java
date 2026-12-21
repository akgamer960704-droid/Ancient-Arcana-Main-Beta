package com.ancientarcana.client.audio;

import com.ancientarcana.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/**
 * Epic chant background music (spell_cast_bg.ogg) played during Ancient spell casting.
 * - Uses SoundSource.PLAYERS (same channel as the chant/name) and relative=true / Attenuation.NONE for the caster
 *   so it is always clearly audible throughout the entire 32-second incantation and cinematic camera orbit.
 */
public class SpellCastAmbientSoundInstance extends AbstractTickableSoundInstance {
    private static final float NORMAL_TARGET_VOLUME = 0.72F;
    private static final float DUCKED_TARGET_VOLUME = 0.58F;
    private static final float FADE_IN_STEP = 0.045F;
    private static final float FADE_OUT_STEP = 0.025F;

    private final Entity caster;
    private final boolean localCaster;
    private boolean ducked = false;
    private boolean fadingOut = false;

    public SpellCastAmbientSoundInstance(Entity caster) {
        super(ModSounds.SPELL_CAST_AMBIENT.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.caster = caster;
        Minecraft mc = Minecraft.getInstance();
        this.localCaster = (mc.player != null && caster != null && caster.getId() == mc.player.getId());
        this.looping = true;
        this.delay = 0;
        this.volume = 0.08F;
        this.pitch = 1.0F;
        if (this.localCaster) {
            this.relative = true;
            this.attenuation = Attenuation.NONE;
            this.x = 0.0D;
            this.y = 0.0D;
            this.z = 0.0D;
        } else {
            this.relative = false;
            this.attenuation = Attenuation.LINEAR;
            this.x = caster.getX();
            this.y = caster.getY() + 1.2D;
            this.z = caster.getZ();
        }
    }

    @Override
    public void tick() {
        if (this.caster == null || this.caster.isRemoved() || !this.caster.isAlive()) {
            this.fadingOut = true;
        } else if (!this.localCaster) {
            this.x = this.caster.getX();
            this.y = this.caster.getY() + 1.2D;
            this.z = this.caster.getZ();
        }

        if (this.fadingOut) {
            this.volume = Math.max(0.0F, this.volume - FADE_OUT_STEP);
            if (this.volume <= 0.005F) {
                this.stop();
            }
            return;
        }

        float target = this.ducked ? DUCKED_TARGET_VOLUME : NORMAL_TARGET_VOLUME;
        if (this.volume < target) {
            this.volume = Math.min(target, this.volume + FADE_IN_STEP);
        } else if (this.volume > target) {
            this.volume = Math.max(target, this.volume - FADE_OUT_STEP);
        }
    }

    public void setDucked(boolean ducked) {
        this.ducked = ducked;
    }

    public void beginFadeOut() {
        this.fadingOut = true;
    }

    public void forceStop() {
        this.stop();
    }
}
