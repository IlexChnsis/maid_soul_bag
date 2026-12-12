package com.maidsoulbag.event;

import com.maidsoulbag.MaidSoulBag;
import com.maidsoulbag.logic.WheelService;
import com.maidsoulbag.network.BagActionPayload;
import com.maidsoulbag.network.RenameMaidPayload;
import com.maidsoulbag.network.WheelActionPayload;
import com.maidsoulbag.network.WheelEntryData;
import com.maidsoulbag.network.WheelRequestPayload;
import com.maidsoulbag.network.WheelStatePayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.List;

/**
 * Common (both sides) events: networking plus dropped bag protection.
 */
@EventBusSubscriber(modid = MaidSoulBag.MODID)
public final class CommonEvents {
    private CommonEvents() {
    }

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2");
        registrar.playToServer(BagActionPayload.TYPE, BagActionPayload.STREAM_CODEC, BagActionPayload::handle);

        // Wheel: list request (client -> server). Building the list walks every loaded entity of
        // every level, so a client spamming the request must not be able to force that per packet.
        registrar.playToServer(WheelRequestPayload.TYPE, WheelRequestPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        if (WheelService.throttle(player)) {
                            return;
                        }
                        List<WheelEntryData> entries = WheelService.buildState(player);
                        context.reply(new WheelStatePayload(entries, WheelService.emptyReason(player)));
                    }
                }));

        // Cast animation ping (server -> client): the priest casts via onCast, which never fills
        // maidspell's casting state, so the client is told explicitly to play the pose.
        registrar.playToClient(com.maidsoulbag.network.MaidCastPayload.TYPE,
                com.maidsoulbag.network.MaidCastPayload.STREAM_CODEC, (payload, context) ->
                        context.enqueueWork(() -> {
                            if (FMLEnvironment.dist == Dist.CLIENT) {
                                com.maidsoulbag.client.PriestCastingAnimations
                                        .begin(payload.entityId(), payload.durationTicks());
                            }
                        }));

        // ... and the answer (server -> client). The handler only ever runs on the physical client.
        registrar.playToClient(WheelStatePayload.TYPE, WheelStatePayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) {
                        com.maidsoulbag.client.wheel.WheelScreen.receive(payload);
                    }
                }));

        registrar.playToServer(WheelActionPayload.TYPE, WheelActionPayload.STREAM_CODEC, WheelActionPayload::handle);
        registrar.playToServer(RenameMaidPayload.TYPE, RenameMaidPayload.STREAM_CODEC, RenameMaidPayload::handle);
    }

    @SubscribeEvent
    public static void registerCommands(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("maidbag")
                .requires(source -> source.hasPermission(2))
                .then(net.minecraft.commands.Commands.literal("selftest")
                        .executes(context -> com.maidsoulbag.debug.SelfTest.run(context.getSource()))));
    }

    /** A dropped bag must never burn, despawn or be destroyed - it holds maids. */
    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (event.getEntity() instanceof ItemEntity item
                && item.getItem().is(MaidSoulBag.SOUL_BAG.get())) {
            item.setInvulnerable(true);
            item.setGlowingTag(true);
            item.setUnlimitedLifetime();
        }
    }
}