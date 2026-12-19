package com.redfu.symbiote.client;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.instance.InstancedAnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.EasingType;
import com.geckolib.animation.object.PlayState;
import com.geckolib.constant.DataTickets;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoObjectRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.redfu.symbiote.entity.TendrilFxEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * fabric.32 (ordem do Davi): modelo antigo descartado. O render do jogador
 * é sempre a modelo final v009 (casca aprovada + procedural), qualquer que seja a linhagem salva
 * nas mecânicas (bond/fome/estágio continuam intactos no servidor).
 * GeckoLib 5.5.7 só lê assets/<ns>/geckolib/models|animations com
 * identificadores sem prefixo/sufixo; apontar para geo/*.geo.json fazia o
 * modelo não carregar (skin vazando + cubo roxo de fallback no print).
 * A pose do jogador (Punchy! Moves) entra via BoneUpdater somando a rotação
 * do PlayerModel pai nos bones do traje, sem sobrescrever a animação.
 */
final class GeckoSymbiote {
    static final String[] WEAPONS = {null, "garra", "espada", "martelo", "escudo"};

    private GeckoSymbiote() {}

    // ---------- animatables ----------
    static final class Suit implements GeoAnimatable {
        private final AnimatableInstanceCache cache = new InstancedAnimatableInstanceCache(this);
        boolean moving, roaring, whipping;
        float age;
        // fabric.56 (ordem do Davi): exportacao LIMPA do v103 ultimo modelo -- um
        // controller principal tocando os clips ORIGINAIS integrais separados 1 a 1 por estado
        // por estado, sem camadas fatiadas (fabric.49-55), sem clips
        // derivados alem dos 4 holds de morph (janela formada do
        // proprio clip; o original recolhe no fim do loop).
        // Expressao/aranha/tentaculos ja estao dentro dos clips
        // integrais (idle=aranha bravinho, andar normal=aranha
        // normal, rugido/louco=aranha furioso); os clips parciais
        // expressao_*/aranha_*/tentaculos_* sao exportados no asset
        // mas nao tocados sozinhos -- tocados no controller unico
        // eles zerariam o corpo para a pose de repouso.
        // Ataque lamina/martelo e defesa escudo do v103 mapeados 1 a 1.
        String clip = "animation.simbionte.idle_bravo_olhos_vivos_v002";
        boolean clipLoop = true;
        // fabric.72 (ordem do Davi): bater/nadar/pular e usar item
        // (pocao/comer) sao animacao do Minecraft mesmo -- pose
        // vanilla aplicada nos ossos (VanillaPose), sem clipe proprio.
        // Conexao (2026-12-17): nao e liga/desliga -- vanillaWeight
        // rampa 0->1 em 4 ticks ao entrar e 1->0 em 5 ao sair, e o
        // VanillaPose mistura a pose vanilla com o clipe base pelo
        // peso. vanillaPose = peso > 0 (a camada aplica enquanto a
        // rampa de saida ainda esta descendo, ja com o clipe novo).
        boolean vanillaPose;
        float vanillaWeight;
        // Conexao (2026-12-17): transicao por tipo de troca no
        // controller unico, sem refazer clipe. GeckoLib 5.5.7:
        // setTransitionTicks existe, mas checkControllerState captura
        // transitionTicks ANTES de chamar o handler -- setar dentro
        // do handler so valeria na proxima troca. Por isso a troca e
        // detectada aqui no update() (chamado pela camada antes do
        // render) e o valor e setado no controller guardado em
        // registerControllers, valendo ja para esta troca.
        private AnimationController<Suit> controller;
        private String lastClip;
        private boolean wasVanillaBranch;
        private float lastUpdateAge = -1f;
        private float easingUntilAge = -1f;
        // Fase do ciclo andar/correr preservada ao trocar
        // humor/velocidade: fracao do clipe velho aplicada no novo
        // via setAnimationTime no primeiro frame apos a troca (no
        // frame da troca initializeNewAnimation zera a timeline e
        // apagaria o ajuste; no frame seguinte o salto pula o resto
        // da transicao e cai na pose da mesma fase do passo).
        private double pendingPhaseTime = -1;
        private String pendingPhaseClip;
        private float pendingPhaseAge;
        private boolean wasArmor;
        private float transformUntil = -1, detransformUntil = -1;
        private float morphFormUntil = -1;
        private int lastMorph;
        private int lastWhip = -1, whipCycle;
        private boolean wasCrouching;
        private float crouchUntil = -1, crouchWalkUntil = -1;

        void update(Player player, boolean armor, boolean moving, boolean roaring,
                    int whipVariant, int morph, int mood, boolean fury, int hunger,
                    boolean defending, boolean swinging, float age) {
            this.moving = moving; this.roaring = roaring;
            this.whipping = whipVariant >= 0; this.age = age;
            boolean dead = !player.isAlive();
            if (armor && !wasArmor && !dead) transformUntil = age + 22f; // 1.1s (4x, ordem Davi)
            if (!armor && wasArmor) detransformUntil = age + 44f; // 2.2s
            wasArmor = armor;
            // fabric.73 (ordem do Davi): sem animacao propria de dano.
            // Ela vencia o controller unico por 0.9s e congelava o
            // corpo em pose, bloqueando locomocao/morph/ataque.
            if (morph != lastMorph && morph > 0)
                morphFormUntil = age + (morph <= 2 ? 9f : 10f); // braco forma 4x, antes da retracao
            lastMorph = morph;
            if (whipVariant >= 0 && lastWhip < 0) whipCycle++;
            lastWhip = whipVariant;
            boolean crouching = player.isCrouching();
            if (crouching && !wasCrouching) {
                crouchUntil = age + 80f;      // agachar_transicao 4.0s
                crouchWalkUntil = age + 24f;  // andar_agachado 1.2s
            }
            wasCrouching = crouching;

            int level = fury || mood <= -50 ? 2
                    : mood < 0 || hunger < 35 ? 1 : 0;
            String[] walk = {"animation.simbionte.andar_normal_v002",
                    "animation.simbionte.andar_estressado_v002",
                    "animation.simbionte.andar_louco_puto_v002"};
            String[] run = {"animation.simbionte.correr_normal_v002",
                    "animation.simbionte.correr_estressado_v002",
                    "animation.simbionte.correr_louco_puto_v001"};
            String[] morphForm = {null,
                    "animation.simbionte.morph_garra_direita_v001",
                    "animation.simbionte.morph_lamina_direita_v001",
                    "animation.simbionte.morph_martelo_direita_v001",
                    "animation.simbionte.morph_escudo_esquerda_v001"};
            String[] morphHold = {null,
                    "animation.simbionte.morph_garra_direita_hold_v001",
                    "animation.simbionte.morph_lamina_direita_hold_v001",
                    "animation.simbionte.morph_martelo_direita_hold_v001",
                    "animation.simbionte.morph_escudo_esquerda_hold_v001"};

            // fabric.72: estados de animacao vanilla (Davi descartou
            // as proprias de bater/nadar/pular; pocao/comer nao tinha).
            // fabric.76 (ordem do Davi): voar e agachar tambem sao
            // Minecraft normal -- so andar e correr ficam simbioticos.
            // Clipe de voo v109 e andar de quatro saem da selecao.
            boolean vanillaState = armor && (swinging || player.isUsingItem()
                    || player.isSwimming() || (player.isInWater() && moving)
                    || player.getAbilities().flying || player.isFallFlying()
                    || player.isCrouching()
                    || (!player.onGround() && !player.isInWater()));
            boolean vanillaBranch = false;
            // Prioridade (controller unico): morte > transformacao >
            // destransformacao > rugido > ataque tentaculo >
            // morph > locomocao > idle. Com morph ativo o hold vence
            // a locomocao (tradeoff declarado do controller unico:
            // nos clips de locomocao o morph esta scale 0.001).
            if (dead && armor) {
                clip = "animation.simbionte.morte_gosma_v001"; clipLoop = false;
            } else if (age < transformUntil) {
                clip = "animation.simbionte.transformacao_gosma_capuz_v001"; clipLoop = false;
            } else if (age < detransformUntil) {
                clip = "animation.simbionte.destransformacao_gosma_v001"; clipLoop = false;
            } else if (armor && roaring) {
                clip = "animation.simbionte.modo_furia_rugido_v001"; clipLoop = false;
            } else if (armor && whipVariant == TendrilFxEntity.WHIP_WRAP) {
                String[] wrap = {"animation.simbionte.tentaculo_enrola_puxa_v001",
                        "animation.simbionte.tentaculo_enrola_puxa_top_left_v001",
                        "animation.simbionte.tentaculo_enrola_puxa_top_right_v001"};
                clip = wrap[whipCycle % wrap.length]; clipLoop = true;
            } else if (armor && whipVariant == TendrilFxEntity.WHIP_GROUND) {
                String[] ground = {"animation.simbionte.tentaculo_chao_onda_v002",
                        "animation.simbionte.tentaculo_chao_top_left_v001",
                        "animation.simbionte.tentaculo_chao_top_right_v001"};
                clip = ground[whipCycle % ground.length]; clipLoop = true;
            } else if (armor && whipVariant >= 0) {
                String[] pierce = {"animation.simbionte.tentaculo_perfuracao_v001",
                        "animation.simbionte.tentaculo_perfuracao_separada_v001",
                        "animation.simbionte.tentaculo_perfuracao_top_left_v001",
                        "animation.simbionte.tentaculo_perfuracao_top_right_v001",
                        "animation.simbionte.tentaculo_perfuracao_bottom_left_v001",
                        "animation.simbionte.tentaculo_perfuracao_bottom_right_v001"};
                clip = pierce[whipCycle % pierce.length]; clipLoop = true;
            } else if (armor && morph == 4 && defending) {
                clip = "animation.simbionte.defesa_escudo_v001"; clipLoop = true;
            } else if (vanillaState) {
                // Clipe base so mantem olhos/aranha/tentaculos/morph
                // vivos; tronco, cabeca e membros vem da pose vanilla
                // capturada (VanillaPose.apply no BoneUpdater), com
                // rampa de peso (ver fim do update).
                vanillaBranch = true;
                if (morph >= 1 && morph <= 4)
                    clip = age < morphFormUntil ? morphForm[morph] : morphHold[morph];
                else
                    clip = fury
                            ? "animation.simbionte.idle_furia_v001"
                            : "animation.simbionte.idle_bravo_olhos_vivos_v002";
                clipLoop = true;
            } else if (moving && player.isSprinting()) {
                clip = run[level]; clipLoop = true;
            } else if (moving) {
                clip = walk[level]; clipLoop = true;
            } else if (armor && morph >= 1 && morph <= 4) {
                // fabric.76: morph parado; andando/correndo a
                // locomocao simbiotica vence e a arma-item continua
                // na mao (sem corpo em pose com forma formada).
                clip = age < morphFormUntil ? morphForm[morph] : morphHold[morph];
                clipLoop = true;
            } else {
                // Davi 2026-12-16: idle e sempre o bravo com olhos vivos
                // (eye/brow animados), nunca o bravo normal/instavel
                // (eye/brow sem keyframes). fabric.64: idle de furia
                // v105 (guarda viva, 6 tentaculos mexendo) quando a
                // furia esta ativa e ele esta parado.
                clip = fury
                        ? "animation.simbionte.idle_furia_v001"
                        : "animation.simbionte.idle_bravo_olhos_vivos_v002";
                clipLoop = true;
            }

            // --- conexao: rampa da pose vanilla (passo 2) ---
            float dt = lastUpdateAge < 0f ? 0f : age - lastUpdateAge;
            lastUpdateAge = age;
            // Peso so sobe no branch vanilla de verdade: rugido,
            // morph, defesa, tentaculo, transformacao e morte vencem
            // a pose vanilla e cortam o peso na hora (sem blend por
            // cima da acao); a rampa de saida so acontece voltando
            // para idle/locomocao/agachar/voo.
            int cat = category(clip);
            // morph-hold e o proprio clipe base da pose vanilla:
            // sair do swing para ele rampa, nao corta.
            if (!vanillaBranch && cat >= 1 && cat <= 3
                    && !clip.contains("_hold")) {
                vanillaWeight = 0f;
            } else if (dt < 0f || dt > 20f) {
                vanillaWeight = vanillaBranch ? 1f : 0f; // salto de idade: sem rampa fantasma
            } else {
                float step = Math.min(dt, 2f) / (vanillaBranch ? 4f : 5f);
                vanillaWeight = vanillaBranch
                        ? Math.min(1f, vanillaWeight + step)
                        : Math.max(0f, vanillaWeight - step);
            }
            vanillaPose = vanillaWeight > 0.001f;

            // --- conexao: transicao por tipo de troca (passo 1) ---
            if (!clip.equals(lastClip)) {
                int ticks = transitionTicksFor(lastClip, clip,
                        wasVanillaBranch != vanillaBranch);
                if (controller != null) {
                    controller.setTransitionTicks(ticks);
                    // Easing suave so durante a janela de transicao:
                    // setOverrideEasingType tambem re-easa os keyframes
                    // do clipe (AnimationProcessor usa o override fora
                    // da transicao), entao ele e desligado no handler
                    // quando a janela acaba -- o clipe autorado nao muda.
                    controller.setOverrideEasingType(EasingType.EASE_IN_OUT_SINE);
                    easingUntilAge = age + ticks;
                    double oldLen = gaitLength(lastClip);
                    double newLen = gaitLength(clip);
                    if (oldLen > 0 && newLen > 0) {
                        double frac = controller.getCurrentAnimationTime() / oldLen;
                        frac = frac >= 1.0 ? 0.0 : Math.max(0.0, frac);
                        pendingPhaseTime = frac * newLen;
                        pendingPhaseClip = clip;
                        pendingPhaseAge = age;
                    } else {
                        pendingPhaseTime = -1;
                    }
                }
                lastClip = clip;
            }
            wasVanillaBranch = vanillaBranch;
        }

        /** Categoria do clipe pelo nome, so para escolher a transicao. */
        private static int category(String name) {
            if (name == null) return 0;
            if (name.contains("transformacao") || name.contains("destransformacao")) return 1;
            if (name.contains("morte")) return 2;
            if (name.contains("morph_") || name.contains("defesa_")
                    || name.contains("rugido") || name.contains("tentaculo_")) return 3; // acao
            if (name.contains("agachar") || name.contains("andar_agachado")) return 4; // agachar
            if (name.contains(".andar_") || name.contains(".correr_")) return 5; // locomocao
            if (name.contains("voando")) return 6;
            return 7; // idle e resto
        }

        /**
         * Ticks de crossfade por par de estados (pesquisa 2026-12-17):
         * idle/locomocao/agachar/voo 8; andar-correr e humor 6 (com
         * fase preservada a transicao e pulada na pratica);
         * morph/defesa/rugido/tentaculo 3, forma->hold 2;
         * transformacao/destransformacao 2 (o clipe ja e a transicao,
         * velocidade 4x intocada); entrar/sair da pose vanilla 4 no
         * clipe base (a rampa de peso faz a conexao do corpo).
         */
        private static int transitionTicksFor(String from, String to,
                                              boolean vanillaEdge) {
            if (vanillaEdge) return 4;
            int a = category(from), b = category(to);
            if (b == 1) return 2;
            if (a == 1) return 4;
            if (b == 2) return 3;
            if (a == 3 && b == 3) return 2; // forma->hold, defesa<->hold
            if (a == 3 || b == 3) return 3;
            if (a == 5 && b == 5) return 6;
            if (a == 7 && b == 7) return 6; // idle<->idle (humor/furia)
            return 8;
        }

        /** Comprimento (s) dos ciclos andar/correr, do asset atual;
         *  0 fora da familia (sem preservacao de fase). */
        private static double gaitLength(String name) {
            if (name == null) return 0;
            return switch (name) {
                case "animation.simbionte.andar_normal_v002" -> 0.96;
                case "animation.simbionte.andar_estressado_v002" -> 0.80;
                case "animation.simbionte.andar_louco_puto_v002" -> 0.64;
                case "animation.simbionte.correr_normal_v002" -> 0.64;
                case "animation.simbionte.correr_estressado_v002" -> 0.56;
                case "animation.simbionte.correr_louco_puto_v001" -> 0.48;
                default -> 0;
            };
        }

        @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            // fabric.56: UM controller armor separado do Steve, clips originais do v103 na
            // velocidade autorada (sem clipSpeed). Conexao 2026-12-17:
            // transicao inicial 3, depois por tipo de troca via
            // setTransitionTicks no update() (ver campo controller).
            controller = new AnimationController<>("main", 3, test -> {
                if (easingUntilAge >= 0f && age >= easingUntilAge) {
                    test.controller().setOverrideEasingType(null);
                    easingUntilAge = -1f;
                }
                PlayState state = test.setAndContinue(clipLoop
                        ? RawAnimation.begin().thenLoop(clip)
                        : RawAnimation.begin().thenPlayAndHold(clip));
                // Fase do passo: no frame da troca animationPoint e
                // null (initializeNewAnimation roda depois do handler
                // e zera a timeline); no frame seguinte aplica a fase
                // e pula o resto da transicao para a pose equivalente.
                if (pendingPhaseTime >= 0 && clip.equals(pendingPhaseClip)
                        && test.controller().getCurrentAnimationPoint() != null) {
                    double t = pendingPhaseTime
                            + Math.max(0f, age - pendingPhaseAge) / 20.0;
                    double len = gaitLength(clip);
                    if (len > 0) t %= len;
                    test.controller().setAnimationTime(t);
                    pendingPhaseTime = -1;
                }
                return state;
            });
            controllers.add(controller);
        }

        @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    }

    static final class Weapon implements GeoAnimatable {
        private final AnimatableInstanceCache cache = new InstancedAnimatableInstanceCache(this);
        float materializeUntil = -1, age;
        boolean swinging, defending;
        private int lastMorph, morph;

        void update(int morph, boolean swinging, float age) {
            update(morph, swinging, false, age);
        }

        void update(int morph, boolean swinging, boolean defending, float age) {
            this.swinging = swinging; this.defending = defending; this.age = age; this.morph = morph;
            if (morph != lastMorph && morph > 0) materializeUntil = age + 20f; // morph 1.0s (4x)
            lastMorph = morph;
        }

        @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            controllers.add(new AnimationController<>("main", 3, test -> {
                String[] morphClips = {null, "animation.arma_simbionte.morph_garra_v002",
                        "animation.arma_simbionte.morph_lamina_v001",
                        "animation.arma_simbionte.morph_martelo_v001",
                        "animation.arma_simbionte.morph_escudo_v001"};
                if (defending && morph == 4)
                    return test.setAndContinue(RawAnimation.begin().thenLoop("animation.arma_simbionte.morph_escudo_defesa_v001"));
                if ((age < materializeUntil || swinging) && morph >= 1 && morph <= 4)
                    return test.setAndContinue(RawAnimation.begin().thenPlay(morphClips[morph]));
                return test.setAndContinue(RawAnimation.begin().thenLoop("animation.arma_simbionte.idle_pulse"));
            }));
        }

        @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    }

    private static final Map<UUID, Suit> SUITS = new HashMap<>();
    private static final Map<UUID, Weapon> WEAPON_ANIMS = new HashMap<>();
    static Suit suit(Player p) { return SUITS.computeIfAbsent(p.getUUID(), u -> new Suit()); }
    static Weapon weaponAnim(Player p) { return WEAPON_ANIMS.computeIfAbsent(p.getUUID(), u -> new Weapon()); }

    // ---------- modelos: só Preto v009 final, caminho real do GeckoLib 5 ----------
    private static GeoModel<Suit> suitModel() {
        return new GeoModel<>() {
            @Override public Identifier getModelResource(GeoRenderState s) {
                return Identifier.fromNamespaceAndPath("symbiote", "simbionte_preto");
            }
            @Override public Identifier getTextureResource(GeoRenderState s) {
                return Identifier.fromNamespaceAndPath("symbiote", "textures/entity/simbionte_preto.png");
            }
            @Override public Identifier getAnimationResource(Suit a) {
                return Identifier.fromNamespaceAndPath("symbiote", "simbionte");
            }
        };
    }

    private static GeoModel<Weapon> weaponModel(int morph) {
        String weapon = WEAPONS[morph]; // 1 garra, 2 lâmina, 3 martelo, 4 escudo
        return new GeoModel<>() {
            @Override public Identifier getModelResource(GeoRenderState s) {
                return Identifier.fromNamespaceAndPath("symbiote", weapon + "_simbionte");
            }
            @Override public Identifier getTextureResource(GeoRenderState s) {
                return Identifier.fromNamespaceAndPath("symbiote",
                        "textures/item/armas/" + weapon + "_simbionte_preto.png");
            }
            @Override public Identifier getAnimationResource(Weapon a) {
                return Identifier.fromNamespaceAndPath("symbiote", "arma_simbionte");
            }
        };
    }

    // ---------- renderers ----------
    /** Desfaz a transformação de modelo vanilla da camada (escala -1,-1,1 +
     *  translate -1.501) para o GeckoLib renderizar o geo no espaço da entidade. */
    private static class SuitRenderer extends GeoObjectRenderer<Suit, Player, GeoRenderState> {
        // fabric.39: lingua registrada aqui, NAO no BoneUpdater.
        // Defeito da fabric.38 (print do Davi, lingua invisivel):
        // timing circular -- o registro vivia dentro do BoneUpdater,
        // que so roda em renderPosed; submitPerBoneRenderTasks retorna
        // cedo se o mapa de tarefas esta vazio (e estava, nenhuma layer
        // registra tarefa), e o renderPosed do modelo e diferido no
        // submitCustomGeometry, depois do performRenderPass. Resultado:
        // addPerBoneRender nunca era iterado. O registro certo e
        // preApplyRenderLayers, que o GeckoLib chama antes dos dois
        // submits, pegando o osso direto do modelo
        // (info.model().getBone). A pose da tarefa continua sendo a
        // matriz exata da boca renderizada: base fixa no modelo 3D,
        // sem camera. (Causa corrigida na dupla validacao: BoneSnapshots
        // cria snapshot preguiçosamente pra qualquer osso do lookup,
        // tenha canal ou nao -- nao era ausencia de snapshot.)
        private Player tonguePlayer;
        private float tongueReveal;
        private int tongueLight;
        // fabric.40: tentaculos no mesmo PerBoneRender, osso suit_torso.
        private float tentacleGrowth;
        private float tentacleAge;
        private TendrilFxEntity[] tentacleAttacks;
        private boolean tentacleFury;
        // fabric.57: true so no render de 3a pessoa (pose da camada do
        // jogador); 1a pessoa monta a propria pose de camera e nao
        // herda a escala do AvatarRenderer.
        private boolean cancelAvatarScale;

        SuitRenderer() {
            super(suitModel());
            // fabric.56: sem camada emissiva derivada -- textura direta do v103, como no Blockbench.
        }

        @Override
        public void preApplyRenderLayers(RenderPassInfo<GeoRenderState> info,
                                         SubmitNodeCollector collector) {
            super.preApplyRenderLayers(info, collector);
            Player player = tonguePlayer;
            float reveal = tongueReveal;
            int light = tongueLight;
            float growth = tentacleGrowth;
            float tentAge = tentacleAge;
            TendrilFxEntity[] attacks = tentacleAttacks;
            boolean fury = tentacleFury;
            if (player == null) return;
            float age = suit(player).age;
            if (reveal > 0.01f)
                info.model().getBone("mouth").ifPresent(bone ->
                        info.addPerBoneRender(bone, (pass, mouthBone, boneCollector) ->
                                ProceduralTongue.submitAtMouth(player, reveal, age,
                                        pass.poseStack(), boneCollector, light)));
            // fabric.40 (print do Davi: bases flutuando acima das
            // costas/cabeca em algumas animacoes): tentaculos saem do
            // transform aproximado root+body vanilla+rotacao do clip
            // somada a mao e entram no PerBoneRender do osso
            // "suit_torso" -- matriz exata do torso renderizado, com
            // pose do Steve, clip personalizado, translacao e escala.
            // Base rigida nas costas independente da animacao; so a
            // curva/onda procedural se move a partir dela.
            if (growth > 0.001f && attacks != null)
                info.model().getBone("suit_torso").ifPresent(bone ->
                        info.addPerBoneRender(bone, (pass, torsoBone, boneCollector) ->
                                ProceduralTentacles.submitAtTorso(player, growth, tentAge,
                                        attacks, pass.poseStack(), boneCollector, light, fury)));
        }
        @Override public void adjustRenderPose(RenderPassInfo<GeoRenderState> info) {
            // fabric.57 (renderer proprio isolado, sem GeoArmorRenderer
            // e sem parent.root do Steve): a pose da camada chega como
            // anexo-do-jogador * scale(-1,-1,1) * 0.9375 *
            // translate(0,-1.501,0) (LivingEntityRenderer +
            // AvatarRenderer.scale). Desfazer os tres explicitamente
            // deixa o geo v103 em escala 1.0 exata (16px = 1 bloco,
            // sem deformacao nao-uniforme), pes (y=0 do geo) na origem
            // do jogador e frente -Z seguindo o bodyRot. Ate a .56 a
            // escala 0.9375 do Steve era herdada em silencio (a
            // "escala 1.0" da .56 era 0.9375 no jogo) e o root do
            // PlayerModel era somado por cima.
            PoseStack pose = info.poseStack();
            pose.translate(0f, 1.501f, 0f);
            pose.scale(-1f, -1f, 1f);
            if (cancelAvatarScale) {
                float inverse = 1f / 0.9375f; // uniforme, sem deformar
                pose.scale(inverse, inverse, inverse);
            }
        }
        @Override public void addRenderData(Suit animatable, Player player, GeoRenderState state, float partialTick) {
            state.addGeckolibData(DataTickets.TICK, (double) animatable.age);
            state.addGeckolibData(DataTickets.IS_MOVING, animatable.moving);
            state.addGeckolibData(DataTickets.VELOCITY, player.getDeltaMovement());
        }
    }

    private static class WeaponRenderer extends GeoObjectRenderer<Weapon, Player, GeoRenderState> {
        WeaponRenderer(int morph) { super(weaponModel(morph)); }
        @Override public void adjustRenderPose(RenderPassInfo<GeoRenderState> info) {
            // origem na mão (right_hand_socket); lâmina geo -y vira +y do modelo
            info.poseStack().scale(1f, -1f, 1f);
        }
        @Override public void addRenderData(Weapon animatable, Player player, GeoRenderState state, float partialTick) {
            state.addGeckolibData(DataTickets.TICK, (double) animatable.age);
            state.addGeckolibData(DataTickets.SWINGING_ARM, animatable.swinging);
        }
    }

    private static SuitRenderer suitRenderer;
    private static final WeaponRenderer[] WEAPON_RENDERERS = new WeaponRenderer[5];

    static void renderSuit(Player player, PoseStack pose, SubmitNodeCollector collector,
                           int light, float partialTick, float tongueReveal,
                           float tentacleGrowth, float tentacleAge,
                           TendrilFxEntity[] tentacleAttacks, boolean tentacleFury,
                           RenderPassInfo.BoneUpdater<GeoRenderState> boneUpdater) {
        if (suitRenderer == null) suitRenderer = new SuitRenderer();
        CameraRenderState camera = new CameraRenderState();
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.mainCamera().extractRenderState(camera, mc.getDeltaTracker());
        suitRenderer.tonguePlayer = player;
        suitRenderer.tongueReveal = tongueReveal;
        suitRenderer.tongueLight = light;
        suitRenderer.tentacleGrowth = tentacleGrowth;
        suitRenderer.tentacleAge = tentacleAge;
        suitRenderer.tentacleAttacks = tentacleAttacks;
        suitRenderer.tentacleFury = tentacleFury;
        suitRenderer.cancelAvatarScale = true; // fabric.57: 3a pessoa
        try {
            suitRenderer.performRenderPass(suit(player), player, pose, collector, camera,
                    light, partialTick, boneUpdater);
        } finally {
            suitRenderer.tonguePlayer = null;
            suitRenderer.tongueReveal = 0f;
            suitRenderer.tentacleGrowth = 0f;
            suitRenderer.tentacleAttacks = null;
            suitRenderer.cancelAvatarScale = false;
        }
    }

    private static Suit fpSuit;
    /** fabric.48 (ordem do Davi): 1a pessoa usa os tentaculos 3D do
     *  modelo Blockbench, nao os procedurais. Renderiza so o grupo
     *  tentacles_group do traje, com o clip do ataque vigente. */
    static void renderFirstPersonTentacles(Player player, PoseStack pose,
                                           SubmitNodeCollector collector, int light,
                                           float partialTick, String clip, float age) {
        if (suitRenderer == null) suitRenderer = new SuitRenderer();
        if (fpSuit == null) fpSuit = new Suit();
        fpSuit.clip = clip; fpSuit.clipLoop = true; fpSuit.age = age;
        fpSuit.moving = false;
        CameraRenderState camera = new CameraRenderState();
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.mainCamera().extractRenderState(camera, mc.getDeltaTracker());
        suitRenderer.tonguePlayer = null;
        suitRenderer.tentacleGrowth = 0f;
        suitRenderer.tentacleAttacks = null;
        suitRenderer.cancelAvatarScale = false; // fabric.57: 1a pessoa
        pose.pushPose();
        // fabric.51: enquadramento em espaco de camera. O antigo
        // translate(0,-1.35,+0.55) punha base e pontas ATRAS do plano
        // da camera (z positivo), por isso nao aparecia. Base do
        // tentaculo mapeada ~(-0,2; 0,1; 0,2): com este translate a
        // base fica abaixo/ao lado e as pontas avancam para -z.
        // fabric.76 (video do Davi): tentaculo de ataque em FP
        // menor e mais baixo/longe -- aparece atacando pelas
        // bordas sem cobrir a mira no centro da tela.
        pose.translate(0f, -0.82f, -0.62f);
        pose.scale(0.52f, 0.52f, 0.52f);
        try {
            suitRenderer.performRenderPass(fpSuit, player, pose, collector, camera,
                    light, partialTick, (infoPass, snapshots) -> {
                        // skipRender so esconde o osso; filhos precisam
                        // de skipChildrenRender (validacao fabric.48)
                        for (String bone : new String[]{"suit_torso", "body_root"})
                            snapshots.ifPresent(bone, s -> s.skipRender(true));
                        for (String bone : new String[]{"head_group",
                                "left_arm", "right_arm", "left_leg", "right_leg",
                                "spider_normal_group", "spider_bravinho_group",
                                "spider_furioso_group", "morph_garra_right_group",
                                "morph_lamina_right_group", "morph_martelo_right_group",
                                "morph_escudo_left_group"})
                            snapshots.ifPresent(bone, s -> s.skipRender(true).skipChildrenRender(true));
                    });
        } finally {
            pose.popPose();
        }
    }

    private static Suit fpMorphSuit;
    // ficha5: arma (direita) e escudo (esquerda) renderizam no mesmo
    // frame; forma/hold rastreados POR morph, nao um estado unico.
    private static final float[] fpMorphLastAge = new float[5];
    private static final float[] fpMorphFormUntil = new float[5];

    /**
     * fabric.51 (P0): morph em 1a pessoa e o morph v103 do corpo
     * (grupo morph_* + antebraco), nao a arma antiga fabric.44, e em
     * espaco de camera -- nao no transform da mao vanilla, que so
     * roda com a mao principal vazia (escudo na esquerda nunca
     * renderizava) e reaplicava espaco de 3a pessoa na mao.
     * Garra/lamina/martelo na direita da tela, escudo na esquerda.
     * A palma do geo (7,4; 12,4; 0)px mapeia pelo adjustRenderPose
     * para (-0,4625; 0,726; 0); escudo espelhado. O enquadramento
     * gira em torno da palma e poe a palma no canto inferior.
     */
    static void renderFirstPersonMorph(Player player, PoseStack pose,
                                       SubmitNodeCollector collector, int light,
                                       float partialTick, int morph, float age,
                                       float swing, boolean defending,
                                       boolean forceAnchor) {
        if (suitRenderer == null) suitRenderer = new SuitRenderer();
        if (fpMorphSuit == null) fpMorphSuit = new Suit();
        // sumiu por >2 ticks (deselecionou/item na mao): forma de novo
        if (age - fpMorphLastAge[morph] > 2f)
            fpMorphFormUntil[morph] = age + (morph <= 2 ? 9f : 10f); // braco forma 4x
        fpMorphLastAge[morph] = age;
        // fabric.56: 1a pessoa toca o clip original de forma e
        // depois o hold, no mesmo controller unico.
        String[] morphForm = {null,
                "animation.simbionte.morph_garra_direita_v001",
                "animation.simbionte.morph_lamina_direita_v001",
                "animation.simbionte.morph_martelo_direita_v001",
                "animation.simbionte.morph_escudo_esquerda_v001"};
        String[] morphHold = {null,
                "animation.simbionte.morph_garra_direita_hold_v001",
                "animation.simbionte.morph_lamina_direita_hold_v001",
                "animation.simbionte.morph_martelo_direita_hold_v001",
                "animation.simbionte.morph_escudo_esquerda_hold_v001"};
        fpMorphSuit.clip = age < fpMorphFormUntil[morph]
                ? morphForm[morph] : morphHold[morph];
        fpMorphSuit.clipLoop = true;
        fpMorphSuit.age = age;
        CameraRenderState camera = new CameraRenderState();
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.mainCamera().extractRenderState(camera, mc.getDeltaTracker());
        suitRenderer.tonguePlayer = null;
        suitRenderer.tentacleGrowth = 0f;
        suitRenderer.tentacleAttacks = null;
        suitRenderer.cancelAvatarScale = false; // fabric.57: 1a pessoa

        boolean shield = morph == 4;
        float side = shield ? -1f : 1f; // direita da tela = +x
        // fabric.60: geo v103 reexportado com espelho X nativo (.59):
        // palma direita geo x=-7.4 -> adjustRenderPose scale(-1) -> +0.4625;
        // escudo geo x=+7.4 -> -0.4625. O sinal antigo (pre-espelho)
        // deslocava o morph ~0.30 na tela: garra/lamina fora de leitura,
        // martelo no centro, escudo bloco preto.
        float palmX = shield ? 0.4625f : -0.4625f;
        float palmY = 0.726f;
        // fabric.63: enquadramento por morph ajustavel dentro do jogo
        // (/morphfp, MorphFpTuning) -- contramedida ao ciclo chute ->
        // jar -> print das .60-.62. Defesa do escudo sobe/amplia a
        // partir do ajuste vigente, sem constante paralela.
        MorphFpTuning.Params tune = MorphFpTuning.get(morph);
        float scale = tune.scale * (defending && shield ? 1.18f : 1f);
        float targetX = defending && shield ? tune.x * 0.60f : tune.x;
        float targetY = defending && shield ? tune.y + 0.28f : tune.y;
        float targetZ = defending && shield ? tune.z - 0.10f : tune.z;

        pose.pushPose();
        // fabric.72 (ordem do Davi): bater em 1a pessoa igual ao
        // Minecraft -- um arco so, o mesmo pra todo morph, sem
        // antecipacao/lag/squash/respiro proprios (a animacao de
        // bater criada ficou horrorosa e foi descartada). A curva
        // sin(sqrt(p)*pi) e a do swing vanilla.
        float p = Math.max(0f, Math.min(1f, swing));
        float s = (float) Math.sin(Math.sqrt(p) * Math.PI);
        pose.translate(-side * 0.10f * s, -0.07f * s, -0.12f * s);
        pose.rotateDegrees(Axis.YP, side * -22f * s);
        pose.rotateDegrees(Axis.ZP, side * -18f * s);
        pose.rotateDegrees(Axis.XP, -38f * s);
        // palma no alvo, giro em torno da palma, escala do modelo.
        // fabric.63: rotacao propria por morph (tune), nao mais o
        // -45/-25 unico da .62.
        pose.translate(targetX, targetY, targetZ);
        pose.rotateDegrees(Axis.YP, tune.rotY);
        pose.rotateDegrees(Axis.XP, tune.rotX);
        pose.rotateDegrees(Axis.ZP, tune.rotZ);
        pose.scale(scale, scale, scale);
        pose.translate(-palmX, -palmY, 0f);
        String activeGroup = switch (morph) {
            case 1 -> "morph_garra_right_group";
            case 2 -> "morph_lamina_right_group";
            case 3 -> "morph_martelo_right_group";
            default -> "morph_escudo_left_group";
        };
        // geo espelhado: morphs da direita penduram no left_forearm
        String forearmArm = shield ? "right_arm" : "left_arm";
        String forearm = shield ? "right_forearm" : "left_forearm";
        String otherArm = shield ? "left_arm" : "right_arm";
        try {
            suitRenderer.performRenderPass(fpMorphSuit, player, pose, collector,
                    camera, light, partialTick, (infoPass, snapshots) -> {
                        // fabric.63: antebraco VISIBLE como ancora
                        // ligando o morph ao canto da tela (gate .62:
                        // morph flutuando desconectado). A .60 ocultou
                        // porque em escala 0.45 virava blob; em 0.32-0.34
                        // com palma no canto ele ancora. Desligavel ao
                        // vivo: /morphfp set <morph> anchor 0.
                        for (String bone : new String[]{"root", "body_root",
                                "suit_torso", forearmArm})
                            snapshots.ifPresent(bone, b -> b.skipRender(true));
                        if (!tune.anchor && !forceAnchor)
                            snapshots.ifPresent(forearm, b -> b.skipRender(true));
                        for (String bone : new String[]{"head_group", otherArm,
                                "left_leg", "right_leg", "tentacles_group",
                                "spider_normal_group", "spider_bravinho_group",
                                "spider_furioso_group",
                                "morph_garra_right_group", "morph_lamina_right_group",
                                "morph_martelo_right_group", "morph_escudo_left_group"})
                            if (!bone.equals(activeGroup))
                                snapshots.ifPresent(bone,
                                        b -> b.skipRender(true).skipChildrenRender(true));
                    });
        } finally {
            pose.popPose();
        }
    }

    static void renderWeapon(Player player, int morph, PoseStack pose,
                             SubmitNodeCollector collector, int light, float partialTick) {
        if (WEAPON_RENDERERS[morph] == null)
            WEAPON_RENDERERS[morph] = new WeaponRenderer(morph);
        CameraRenderState camera = new CameraRenderState();
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.mainCamera().extractRenderState(camera, mc.getDeltaTracker());
        WEAPON_RENDERERS[morph].performRenderPass(weaponAnim(player), player, pose,
                collector, camera, light, partialTick);
        if (morph == 4) submitShieldSpikes(pose, collector, light, weaponAnim(player).age);
        else submitGooStrands(pose, collector, light, morph, weaponAnim(player).age);
    }

    /** fabric.44 escudo C espinhos (mao esquerda): espinhos pretos com
     *  ponta ossea ao redor do escudo, crescendo no pulso de defesa. */
    private static void submitShieldSpikes(PoseStack pose, SubmitNodeCollector collector,
                                           int light, float age) {
        double pulse = 1.0 + 0.10 * Math.sin(age * 0.22);
        for (int k = 0; k < 10; k++) {
            double a = k / 10.0 * Math.PI * 2 + 0.31;
            Vec3 base = new Vec3(Math.cos(a) * 0.40, Math.sin(a) * 0.47, 0.03);
            Vec3 mid = new Vec3(Math.cos(a) * 0.54 * pulse, Math.sin(a) * 0.62 * pulse, 0.05);
            Vec3 tip = new Vec3(Math.cos(a) * 0.68 * pulse, Math.sin(a) * 0.78 * pulse, 0.06);
            TendrilFxRenderer.submitProceduralTube(pose, collector, light,
                    new Vec3[]{base, mid}, new double[]{1.0, 0.55}, 0.045,
                    new int[]{16, 16, 20}, false, 1.0);
            TendrilFxRenderer.submitProceduralTube(pose, collector, light,
                    new Vec3[]{mid, tip}, new double[]{0.55, 0.05}, 0.045,
                    new int[]{225, 218, 198}, false, 1.0);
        }
    }

    /** fabric.44 morph A gosma organica (mao direita): fios de gosma
     *  vivos enrolando a base da arma, pulso viajando. */
    private static void submitGooStrands(PoseStack pose, SubmitNodeCollector collector,
                                         int light, int morph, float age) {
        double length = morph == 2 ? 0.85 : morph == 3 ? 0.45 : 0.55;
        for (int k = 0; k < 3; k++) {
            Vec3[] points = new Vec3[9];
            double[] radii = new double[9];
            for (int s = 0; s < points.length; s++) {
                double t = s / 8.0;
                double a = age * 0.16 + k * 2.1 + t * 5.2;
                double r = 0.13 * (1 - t * 0.45);
                points[s] = new Vec3(Math.cos(a) * r, 0.06 + t * length, Math.sin(a) * r);
                radii[s] = 1.0 - 0.65 * t;
            }
            TendrilFxRenderer.submitProceduralTube(pose, collector, light, points,
                    radii, 0.035, new int[]{14, 14, 18}, false, 1.0);
        }
    }
}
