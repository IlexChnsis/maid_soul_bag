package com.maidsoulbag.client;

import com.github.tartaricacid.touhoulittlemaid.api.animation.IMagicCastingAnimationProvider;
import com.github.tartaricacid.touhoulittlemaid.api.animation.IMagicCastingState;
import com.github.tartaricacid.touhoulittlemaid.api.entity.IMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.builder.AnimationBuilder;
import com.maidsoulbag.MaidSoulBag;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;

/**
 * Client-side memory of "this maid is casting right now", plus the animation provider that turns it
 * into a pose.
 *
 * <p>The priest casts by calling {@code onCast} directly, so nothing on the client knows a cast
 * happened. The server sends {@code MaidCastPayload} and this class remembers the deadline; the
 * provider then reports a CASTING phase while that deadline is in the future.</p>
 */
public final class PriestCastingAnimations implements IMagicCastingAnimationProvider {
    /** Animation played while casting; balances with the model's own iss animations. */
    private static final String CAST_ANIMATION = "iss:long_cast";
    /** Provider priority: above maidspell's default so our state wins while it is active. */
    private static final int PRIORITY = 100;

    /** Entity id -> client tick at which the cast animation should stop. */
    private static final Map<Integer, Long> ACTIVE = new HashMap<>();

    /** Marks the given maid as casting for {@code durationTicks}. */
    public static void begin(int entityId, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        long until = mc.level.getGameTime() + Math.max(1, durationTicks);
        ACTIVE.put(entityId, until);
    }

    /** Drops stale entries; called from the client tick. */
    public static void prune() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }
        long now = mc.level.getGameTime();
        ACTIVE.entrySet().removeIf(entry -> entry.getValue() <= now);
    }

    private static boolean isCasting(int entityId) {
        Long until = ACTIVE.get(entityId);
        if (until == null) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && until > mc.level.getGameTime();
    }

    @Override
    public IMagicCastingState getMagicCastingState(IMaid maid) {
        Entity entity = maid.asEntity();
        if (entity == null || !isCasting(entity.getId())) {
            return null;
        }
        return new State();
    }

    @Override
    public AnimationBuilder getAnimationBuilder(IMaid maid, IMagicCastingState state) {
        return new AnimationBuilder().loop(CAST_ANIMATION);
    }

    @Override
    public int getPriority() {
        return PRIORITY;
    }

    /** Minimal state object: we only ever need "is casting, and is it cancelled". */
    private static final class State implements IMagicCastingState {
        private boolean cancelled;

        @Override
        public CastingPhase getCurrentPhase() {
            return CastingPhase.CASTING;
        }

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

        @Override
        public void setCancelled(boolean cancelled) {
            this.cancelled = cancelled;
        }
    }
}
