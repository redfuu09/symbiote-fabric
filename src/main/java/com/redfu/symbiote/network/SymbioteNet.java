package com.redfu.symbiote.network;

import com.redfu.symbiote.SymbioteMod;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Pacotes próprios da recriação (etapa 1 — fundação/rede). */
public final class SymbioteNet {
    private SymbioteNet() {}

    /** Cliente -> servidor: intenção de ação e seleção/uso de habilidade. */
    public record ActionPayload(String action) implements CustomPacketPayload {
        public static final Type<ActionPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SymbioteMod.MOD_ID, "action"));
        public static final StreamCodec<io.netty.buffer.ByteBuf, ActionPayload> CODEC =
                ByteBufCodecs.STRING_UTF8.map(ActionPayload::new, ActionPayload::action);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Servidor -> cliente: estado completo codificado (mesmo formato da persistência). */
    public record StatePayload(String encoded) implements CustomPacketPayload {
        public static final Type<StatePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SymbioteMod.MOD_ID, "state_sync"));
        public static final StreamCodec<io.netty.buffer.ByteBuf, StatePayload> CODEC =
                ByteBufCodecs.STRING_UTF8.map(StatePayload::new, StatePayload::encoded);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record StrainChoicePayload(String title) implements CustomPacketPayload {
        public static final Type<StrainChoicePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SymbioteMod.MOD_ID, "strain_choice"));
        public static final StreamCodec<io.netty.buffer.ByteBuf, StrainChoicePayload> CODEC =
                ByteBufCodecs.STRING_UTF8.map(StrainChoicePayload::new, StrainChoicePayload::title);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Servidor -> cliente: fala/legenda do simbionte. */
    public record VoicePayload(String text) implements CustomPacketPayload {
        public static final Type<VoicePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SymbioteMod.MOD_ID, "voice"));
        public static final StreamCodec<io.netty.buffer.ByteBuf, VoicePayload> CODEC =
                ByteBufCodecs.STRING_UTF8.map(VoicePayload::new, VoicePayload::text);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    /** Servidor -> cliente: efeito visual (override/brilho sculk/horror). */
    public record EffectPayload(String effect) implements CustomPacketPayload {
        public static final Type<EffectPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SymbioteMod.MOD_ID, "effect"));
        public static final StreamCodec<io.netty.buffer.ByteBuf, EffectPayload> CODEC =
                ByteBufCodecs.STRING_UTF8.map(EffectPayload::new, EffectPayload::effect);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
