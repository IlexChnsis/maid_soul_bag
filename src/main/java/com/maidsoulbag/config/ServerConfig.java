package com.maidsoulbag.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server side configuration for the priest job.
 *
 * <p>Server side because the decision is made on the server: the client never sees the other maids'
 * health when they are out of range, so the threshold has to travel with the authoritative side.</p>
 */
public final class ServerConfig {
    public static final ModConfigSpec SPEC;

    /**
     * A teammate below this fraction of its max health is treated as "needs healing", which makes the
     * priest heal even outside combat. Expressed as a percentage so it reads naturally in the config UI.
     */
    public static final ModConfigSpec.IntValue PRIEST_HEAL_THRESHOLD_PERCENT;

    /** Ticks between two casts by the same priest. */
    public static final ModConfigSpec.IntValue PRIEST_CAST_COOLDOWN_TICKS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Priest job: who gets healed, and how often.").push("priest");
        PRIEST_HEAL_THRESHOLD_PERCENT = builder
                .comment("A teammate below this percentage of max health is healed even outside combat.",
                        "Range 1-100. Default 75.")
                .defineInRange("heal_threshold_percent", 75, 1, 100);
        PRIEST_CAST_COOLDOWN_TICKS = builder
                .comment("Minimum ticks between two casts by the same priest (20 ticks = 1 second).",
                        "Range 10-1200. Default 120.")
                .defineInRange("cast_cooldown_ticks", 120, 10, 1200);
        builder.pop();
        SPEC = builder.build();
    }

    private ServerConfig() {
    }

    /** Configured heal threshold as a 0..1 fraction. */
    public static float healThreshold() {
        return PRIEST_HEAL_THRESHOLD_PERCENT.get() / 100.0F;
    }

    public static int castCooldown() {
        return PRIEST_CAST_COOLDOWN_TICKS.get();
    }
}
