package com.ancientarcana.spell;

import com.ancientarcana.util.AncientSpellHelper;
import io.redspace.ironsspellbooks.api.spells.ICastData;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class SovereignContractCastData implements ICastData {
    private final UUID targetMobUuid;
    private final AncientSpellHelper.MobTier tier;
    private final int totalManaCost;
    private final int xpLevelCost;
    private final int castDurationTicks;
    @Nullable
    private UUID circleUuid;

    public SovereignContractCastData(UUID targetMobUuid, AncientSpellHelper.MobTier tier, int totalManaCost, int xpLevelCost, int castDurationTicks) {
        this.targetMobUuid = targetMobUuid;
        this.tier = tier;
        this.totalManaCost = totalManaCost;
        this.xpLevelCost = xpLevelCost;
        this.castDurationTicks = castDurationTicks;
    }

    public UUID getTargetMobUuid() {
        return targetMobUuid;
    }

    public AncientSpellHelper.MobTier getTier() {
        return tier;
    }

    public int getTotalManaCost() {
        return totalManaCost;
    }

    public int getXpLevelCost() {
        return xpLevelCost;
    }

    public int getCastDurationTicks() {
        return castDurationTicks;
    }

    @Nullable
    public UUID getCircleUuid() {
        return circleUuid;
    }

    public void setCircleUuid(@Nullable UUID circleUuid) {
        this.circleUuid = circleUuid;
    }

    @Override
    public void reset() {
        this.circleUuid = null;
    }
}
