package com.ancientarcana.spell;

import io.redspace.ironsspellbooks.api.spells.ICastData;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class AnotherWorldCastData implements ICastData {
    private final BlockPos sanctuaryCenter;
    private final float facingYaw;
    @Nullable
    private UUID circleUuid;
    private int clearedRingIndex = 0;

    public AnotherWorldCastData(BlockPos sanctuaryCenter, float facingYaw) {
        this.sanctuaryCenter = sanctuaryCenter.immutable();
        this.facingYaw = facingYaw;
    }

    public BlockPos getSanctuaryCenter() {
        return sanctuaryCenter;
    }

    public float getFacingYaw() {
        return facingYaw;
    }

    @Nullable
    public UUID getCircleUuid() {
        return circleUuid;
    }

    public void setCircleUuid(@Nullable UUID circleUuid) {
        this.circleUuid = circleUuid;
    }

    public int getClearedRingIndex() {
        return clearedRingIndex;
    }

    public void setClearedRingIndex(int idx) {
        this.clearedRingIndex = idx;
    }

    @Override
    public void reset() {
        this.circleUuid = null;
        this.clearedRingIndex = 0;
    }
}
