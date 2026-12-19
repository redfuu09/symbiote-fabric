package com.redfu.symbiote.client;

import com.redfu.symbiote.SymbioteMod;
import com.redfu.symbiote.network.SymbioteNet;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityTypes;

import java.util.List;

public class SymbioteClient implements ClientModInitializer {
    /** Último estado sincronizado pelo servidor (base da HUD/telas da etapa 4). */
    public static volatile String lastState = "";
    public static volatile String lastVoice = "";
    public static volatile long lastVoiceAt = 0;
    public static volatile String lastEffect = "";
    /** Tecla do menu unico do simbionte (configurável, padrão X).
     *  fabric.78: tecla B (gestao) desabilitada -- tudo no X. */
    public static KeyMapping combatWheelKey;
    /** fabric.78: instante em que o menu fechou pelo X; o mesmo
     *  pressionamento nao pode reabrir via consumeClick no tick. */
    private static volatile long menuClosedByKeyAt = 0;
    public static void noteMenuClosedByKey() {
        menuClosedByKeyAt = System.currentTimeMillis();
    }
    /** Ultimo estado de defesa do escudo avisado ao servidor. */
    private static boolean shieldBlockSent = false;
    public static volatile long lastEffectAt = 0;
    // fabric.79 (Davi): barra lateral de slots Batidao/Puxao removida --
    // sem tecla F, sem Shift+scroll, sem campos de slot. A HUD
    // (SymbioteHud.specialSlots) e removida na fatia da HUD.

    @Override public void onInitializeClient() {
        EntityRendererRegistry.register(SymbioteMod.TENDRIL_FX, TendrilFxRenderer::new);
        EntityRendererRegistry.register(SymbioteMod.INFECTED_ZOMBIE, SymbioteEntityRenderers.InfectedZombieRenderer::new);
        EntityRendererRegistry.register(SymbioteMod.WILD_HOST, SymbioteEntityRenderers.WildHostRenderer::new);
        EntityRendererRegistry.register(SymbioteMod.NAVIGATOR, SymbioteEntityRenderers.NavigatorRenderer::new);
        EntityRendererRegistry.register(SymbioteMod.METEOR_CAPSULE, CapsuleRenderer.MeteorRenderer::new);
        BlockEntityRendererRegistry.register(SymbioteMod.CAPSULE_TYPE, CapsuleRenderer::new);
        BlockEntityRendererRegistry.register(SymbioteMod.COCOON_TYPE, CocoonRenderer::new);
        // Etapa 3: camada da armadura viva sobre o jogador.
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (type == EntityTypes.PLAYER) {
                @SuppressWarnings("unchecked")
                RenderLayerParent<AvatarRenderState, PlayerModel> parent =
                        (RenderLayerParent<AvatarRenderState, PlayerModel>) renderer;
                helper.register(new SymbioteArmorLayer(parent));
                helper.register(new ExtraArmsLayer(parent));
            }
        });
        // fabric.63: /morphfp ajusta morph 1a pessoa dentro do jogo.
        MorphFpTuning.registerCommand();
        // Etapa 4: HUD gráfica própria após a hotbar vanilla.
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("symbiote", "hud"), new SymbioteHud());
        // ficha4: com simbionte, peitoralzinhos vanilla sobem pra cima
        // da barra de fome grudada sobre os coracoes (+12px).
        // fabric.76: com absorcao a fome sobe mais uma fileira
        // (SymbioteHud), entao a armadura sobe junto (+22px) --
        // pilha armadura > fome > absorcao > vida, sem sobrescrever.
        HudElementRegistry.replaceElement(VanillaHudElements.ARMOR_BAR, original ->
                (g, delta) -> {
                    SymbioteUiState ui = SymbioteUiState.parse(lastState);
                    if (ui.bonded()) {
                        var player = Minecraft.getInstance().player;
                        // fabric.95: layout fixo, extra comprimido
                        // ocupa no maximo 1 fileira acima da vida
                        float shift = SymbioteHud.extraRowVisible(
                                Minecraft.getInstance(), ui)
                                ? -22f : -12f;
                        g.pose().pushMatrix();
                        g.pose().translate(0f, shift);
                        original.extractRenderState(g, delta);
                        g.pose().popMatrix();
                    } else {
                        original.extractRenderState(g, delta);
                    }
                });

        // fabric.95 (opcao A): coracoes comprimidos xN no lugar do
        // desenho vanilla de vida+absorcao, so com simbionte ligado;
        // sem simbionte o vanilla desenha normal.
        HudElementRegistry.replaceElement(VanillaHudElements.HEALTH_BAR, original ->
                (g, delta) -> {
                    SymbioteUiState ui = SymbioteUiState.parse(lastState);
                    Minecraft mc = Minecraft.getInstance();
                    if (ui.bonded() && mc.player != null
                            && !mc.gui.hud.getDebugOverlay().showDebugScreen())
                        SymbioteHud.renderHearts(g, mc, ui);
                    else
                        original.extractRenderState(g, delta);
                });

        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("symbiote", "symbiote"));
        // fabric.17 (decisão do Davi): só transformação tem tecla própria;
        // todo o resto vive na rodinha. Ambas configuráveis nos controles.
        KeyMapping armor = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.symbiote.living_armor_toggle", 82, cat)); // R padrão
        // fabric.78 (ordem do Davi): B desabilitada, tudo no X --
        // rodinha de formas + painel de infos/evolucao num menu so.
        KeyMapping combatRadial = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.symbiote.combat_wheel", 88, cat)); // X padrão
        combatWheelKey = combatRadial;

        ClientPlayNetworking.registerGlobalReceiver(SymbioteNet.StatePayload.TYPE,
                (payload, context) -> updateState(payload.encoded()));
        ClientPlayNetworking.registerGlobalReceiver(SymbioteNet.StrainChoicePayload.TYPE,
                (payload, context) -> context.client().execute(() ->
                        context.client().setScreenAndShow(new SymbioteScreens.StrainChoice(payload.title()))));
        ClientPlayNetworking.registerGlobalReceiver(SymbioteNet.VoicePayload.TYPE,
                (payload, context) -> {
                    lastVoice = payload.text().startsWith("symbiote.voice.")
                            ? Component.translatable(payload.text()).getString() : payload.text();
                    lastVoiceAt = System.currentTimeMillis();
                });

        ClientPlayNetworking.registerGlobalReceiver(SymbioteNet.EffectPayload.TYPE,
                (payload, context) -> {
                    lastEffect = payload.effect();
                    lastEffectAt = System.currentTimeMillis();
                });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (armor.consumeClick()) sendAction("armor");
            // fabric.90 Impulso/Foguete Vivo: espaco planando
            // (agachar+espaco = foguete, servidor decide).
            if (client.player != null && client.gui.screen() == null
                    && client.player.isFallFlying()
                    && client.options.keyJump.consumeClick())
                sendAction("skill:boost");
            // Sem predicao local: furia/rugido visuais so ligam com
            // o estado sincronizado do servidor (sem fantasma pos-
            // respawn nem quando o servidor recusa a habilidade).
            // ficha3/5: botao direito 100% vanilla, EXCECAO so com
            // escudo ligado: segurar o direito defende igual escudo
            // do Minecraft. O cliente so avisa segurar/soltar (na
            // mudanca); quem bloqueia o dano e o servidor. Item em
            // qualquer mao = direito volta a ser do item/vanilla.
            boolean wantBlock = client.player != null
                    && client.gui.screen() == null
                    && client.options.keyUse.isDown()
                    && SymbioteUiState.parse(lastState).shieldOn()
                    // fabric.83: escudo virtual na 2a mao + arma virtual
                    // na principal tambem defende (antes exigia maos vazias
                    // e o bloqueio customizado nunca disparava).
                    && (client.player.getMainHandItem().isEmpty()
                        || client.player.getMainHandItem().is(
                            net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
                                net.minecraft.resources.Identifier.fromNamespaceAndPath("symbiote", "black_sword")))
                        || client.player.getMainHandItem().is(
                            net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
                                net.minecraft.resources.Identifier.fromNamespaceAndPath("symbiote", "black_paxel")))
                        || client.player.getMainHandItem().is(
                            net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
                                net.minecraft.resources.Identifier.fromNamespaceAndPath("symbiote", "black_mace"))))
                    && (client.player.getOffhandItem().isEmpty()
                        || client.player.getOffhandItem().is(
                            net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
                                net.minecraft.resources.Identifier.fromNamespaceAndPath("symbiote", "black_shield"))));
            // fabric.84: reenvia a cada 10 ticks segurando -- apos o
            // machado desabilitar, volta a defender sem soltar o botao.
            if (wantBlock != shieldBlockSent
                    || (wantBlock && client.player.tickCount % 10 == 0)) {
                shieldBlockSent = wantBlock;
                sendAction(wantBlock ? "shield:block:1" : "shield:block:0");
            }
            // fabric.78: clicar X UMA vez abre o menu e ele FICA
            // aberto (sem segurar, sem fechar ao soltar). Seleciona
            // com o mouse e continua aberto; fecha com X de novo,
            // Esc ou botao direito (tratado na tela). consumeClick
            // = um clique, um evento: segurar/repeat nao reabre.
            if (combatRadial.consumeClick() && client.player != null
                    && client.gui.screen() == null
                    && System.currentTimeMillis() - menuClosedByKeyAt > 150) {
                client.setScreenAndShow(new SymbioteScreens.Radial(
                        SymbioteScreens.PAGE_COMBAT));
            }
        });
    }

    public static void sendAction(String action) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && ClientPlayNetworking.canSend(SymbioteNet.ActionPayload.TYPE))
            ClientPlayNetworking.send(new SymbioteNet.ActionPayload(action));
    }

    private static void updateState(String encoded) {
        lastState = encoded;
        SymbioteUiState state = SymbioteUiState.parse(encoded);
    }
}
