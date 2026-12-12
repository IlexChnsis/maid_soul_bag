package com.maidsoulbag.network;

import com.maidsoulbag.MaidSoulBag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -&gt; client: a maid just cast a spell, so the client should play its casting animation for
 * a while.
 *
 * <p>Needed because the priest calls {@code AbstractSpell#onCast} directly. That path never fills
 * maidspell's {@code MagicCastingAnimateState} (it is fed from Iron's {@code SyncedSpellData}, which
 * only the player casting pipeline produces), so without this packet the client has no idea a cast
 * happened and plays no animation at all.</p>
 */
public record MaidCastPayload(int entityId, int durationTicks) implements CustomPacketPayload {
    public static final Type<MaidCastPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MaidSoulBag.MODID, "maid_cast"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MaidCastPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public MaidCastPayload decode(RegistryFriendlyByteBuf buf) {
                    return new MaidCastPayload(buf.readVarInt(), buf.readVarInt());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, MaidCastPayload payload) {
                    buf.writeVarInt(payload.entityId());
                    buf.writeVarInt(payload.durationTicks());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
