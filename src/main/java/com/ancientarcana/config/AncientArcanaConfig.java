package com.ancientarcana.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class AncientArcanaConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue LIMIT_ACTIVE_CONTRACT_SUMMONS;
    public static final ForgeConfigSpec.BooleanValue ALLOW_BOSS_SUMMON_FUSION;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.push("sovereign_contract");
        LIMIT_ACTIVE_CONTRACT_SUMMONS = builder
                .comment(
                        "When false (default), Contract Summon Scrolls allow summoning additional creatures each time the cooldown refreshes.",
                        "When true, recasting a Contract Summon Scroll despawns your previously summoned creatures from that scroll."
                )
                .define("limitActiveContractSummons", false);

        ALLOW_BOSS_SUMMON_FUSION = builder
                .comment(
                        "When true (default), max-level Boss Contract Summon Scrolls can be fused inside Ancient Forgemaster.",
                        "Set to false to prevent Boss Contract Summon Scrolls from being fused."
                )
                .define("allowBossSummonFusion", true);
        builder.pop();

        SPEC = builder.build();
    }

    private AncientArcanaConfig() {
    }

    public static boolean limitActiveContractSummons() {
        try {
            return LIMIT_ACTIVE_CONTRACT_SUMMONS.get();
        } catch (IllegalStateException ignored) {
            return false;
        }
    }

    public static boolean allowBossSummonFusion() {
        try {
            return ALLOW_BOSS_SUMMON_FUSION.get();
        } catch (IllegalStateException ignored) {
            return true;
        }
    }
}
