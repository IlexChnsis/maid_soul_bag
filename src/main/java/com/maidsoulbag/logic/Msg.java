package com.maidsoulbag.logic;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Short on-screen hint shown right above the hot bar (the same channel Create uses for its
 * "select a second conveyor" style hints). Everything this mod wants to tell the player goes
 * through here instead of the chat, so the chat stays clean during fast bag actions.
 */
public final class Msg {
    /** Vanilla action bar keeps the text for 60 ticks (~3 s), matching Create's hints. */
    public static final int TICKS = 60;

    private Msg() {
    }

    public static void send(ServerPlayer player, Component text) {
        player.displayClientMessage(text, true);
    }
}
