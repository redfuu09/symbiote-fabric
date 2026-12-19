package com.redfu.symbiote;

import com.redfu.symbiote.network.SymbioteNet;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import static com.redfu.symbiote.SymbioteMod.get;
import static com.redfu.symbiote.SymbioteMod.set;
import static com.redfu.symbiote.SymbioteMod.STATE;
import static com.redfu.symbiote.SymbioteMod.syncNow;

final class SymbioteNetworking {
    private SymbioteNetworking() {}

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(SymbioteNet.ActionPayload.TYPE, SymbioteNet.ActionPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SymbioteNet.StatePayload.TYPE, SymbioteNet.StatePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SymbioteNet.VoicePayload.TYPE, SymbioteNet.VoicePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SymbioteNet.EffectPayload.TYPE, SymbioteNet.EffectPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SymbioteNet.StrainChoicePayload.TYPE, SymbioteNet.StrainChoicePayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(SymbioteNet.ActionPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> SymbioteActionHandler.handle(player, payload.action()));
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.player;
            server.execute(() -> {
                String encoded = ((AttachmentTarget) player).getAttachedOrElse(STATE, "");
                if (!encoded.isBlank() && !encoded.startsWith("9;")) {
                    try {
                        SymbioteState previous = SymbioteState.decodeStrict(encoded);
                        SymbioteState migrated = SymbioteState.migrateLegacy(encoded);
                        set(player, migrated);
                        if (previous.strain == SymbioteMod.STRAIN_BLACK)
                            SymbioteMod.msg(player, "§5O vínculo Preto antigo foi removido; escolha um novo simbionte.");
                    } catch (RuntimeException e) {
                        System.getLogger(SymbioteNetworking.class.getName()).log(System.Logger.Level.ERROR,
                                "Could not migrate symbiote state for " + player.getUUID(), e);
                        SymbioteMod.msg(player, "§cNão foi possível migrar o estado do simbionte. Preserve seu backup.");
                    }
                }
                syncNow(player, get(player));
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            SymbioteSelection.cancel(handler.player);
            SymbioteAbilities.clearTendrilSequence(handler.player.getUUID());
            SymbioteCombat.clearManualTarget(handler.player.getUUID());
        });
    }
}
