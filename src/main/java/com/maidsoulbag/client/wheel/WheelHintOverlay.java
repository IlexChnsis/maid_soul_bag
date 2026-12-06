package com.maidsoulbag.client.wheel;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Small hint used by the wheel (e.g. "the maid is riding, cannot recall").
 * <p>
 * Shown through the vanilla action bar so every hint of this mod appears in the same place, with
 * the same look and duration, as the Create style hints.
 */
public final class WheelHintOverlay {
    private WheelHintOverlay() {
    }

    public static void show(Component text) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui != null) {
            minecraft.gui.setOverlayMessage(text, false);
        }
    }
}
