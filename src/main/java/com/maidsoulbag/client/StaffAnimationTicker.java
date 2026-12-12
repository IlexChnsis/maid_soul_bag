package com.maidsoulbag.client;

import com.maidsoulbag.MaidSoulBag;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Keeps the staff-hold animation installed. The animation/condition tables are rebuilt on every
 * resource reload, so this re-runs (cheaply, a few times a second) instead of hooking one rebuild.
 */
@EventBusSubscriber(modid = MaidSoulBag.MODID, value = Dist.CLIENT)
public final class StaffAnimationTicker {
    /** Re-check twice a second; install() short-circuits once everything is in place. */
    private static final int INTERVAL = 10;

    private static int ticker;

    private StaffAnimationTicker() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (++ticker < INTERVAL) {
            return;
        }
        ticker = 0;
        try {
            StaffHoldAnimation.ensureInstalled();
            PriestCastingAnimations.prune();
        } catch (RuntimeException e) {
            MaidSoulBag.LOGGER.debug("[MaidSoulBag] staff animation pass failed: {}", e.toString());
        }
    }
}
