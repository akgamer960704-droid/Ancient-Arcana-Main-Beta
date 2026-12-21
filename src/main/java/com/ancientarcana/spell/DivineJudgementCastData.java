package com.ancientarcana.spell;

import io.redspace.ironsspellbooks.api.spells.ICastData;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class DivineJudgementCastData implements ICastData {
    private final Vec3 centerPos;
    private final float circleScale;
    private final double circleRadius;
    private UUID circleEntityUUID;
    private boolean casterSafelyPositioned = false;
    private boolean chantStarted = false;
    private boolean secondChantStarted = false;
    private boolean namePlayed = false;

    public DivineJudgementCastData(Vec3 centerPos, float circleScale, double circleRadius) {
        this.centerPos = centerPos;
        this.circleScale = circleScale;
        this.circleRadius = circleRadius;
    }

    public Vec3 getCenterPos() {
        return this.centerPos;
    }

    public float getCircleScale() {
        return this.circleScale;
    }

    public double getCircleRadius() {
        return this.circleRadius;
    }

    public UUID getCircleEntityUUID() {
        return this.circleEntityUUID;
    }

    public void setCircleEntityUUID(UUID uuid) {
        this.circleEntityUUID = uuid;
    }

    public boolean isCasterSafelyPositioned() {
        return this.casterSafelyPositioned;
    }

    public void markCasterSafelyPositioned() {
        this.casterSafelyPositioned = true;
    }

    public boolean isChantStarted() {
        return this.chantStarted;
    }

    public void markChantStarted() {
        this.chantStarted = true;
    }

    public boolean isSecondChantStarted() {
        return this.secondChantStarted;
    }

    public void markSecondChantStarted() {
        this.secondChantStarted = true;
    }

    public boolean isNamePlayed() {
        return this.namePlayed;
    }

    public void markNamePlayed() {
        this.namePlayed = true;
    }

    @Override
    public void reset() {
        this.circleEntityUUID = null;
        this.casterSafelyPositioned = false;
        this.chantStarted = false;
        this.secondChantStarted = false;
        this.namePlayed = false;
    }
}
