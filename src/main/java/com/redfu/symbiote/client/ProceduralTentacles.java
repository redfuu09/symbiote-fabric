package com.redfu.symbiote.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.redfu.symbiote.entity.TendrilFxEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * fabric.29 (híbrido aprovado pelo Davi): traje continua no GeckoLib com o
 * pacote dele; os 4 tentáculos das costas são procedurais (código próprio,
 * clean-room), no comportamento validado na prévia HTML:
 * formato de aranha, rota em 3 pernas (saída pra trás descolando das costas
 * -> portão externo fora da silhueta -> avanço ao alvo), superiores arqueando
 * altos/abertos por cima dos ombros nas diagonais, inferiores abrindo largos
 * pela lateral do quadril. Hitboxes de ombros, caixa torácica, cabeça e
 * quadril empurram a rota pra fora do corpo: nunca atravessa o peitoral.
 * Perseguem o inimigo que o jogador ataca igual laço (mira recalculada a
 * cada frame), intercalando pelo índice já existente: um perfura de cada
 * vez, os outros ficam apontados seguindo. Esticamento com teto de alcance
 * afinando igual gosma; longe demais, a ponta fica curta em vez de atravessar.
 *
 * Espaço local do corpo: origem nos pés, +x = direita do jogador,
 * +y = cima, +z = frente. Índices: 0 superior esquerdo, 1 superior direito,
 * 2 inferior esquerdo, 3 inferior direito (mesmo mapa da 1ª pessoa).
 */
final class ProceduralTentacles {
    private ProceduralTentacles() {}

    static final int SEGMENTS = 28;
    /** Alcance máximo da ponta a partir do portão (teto anti "PNG esticada"). */
    static final double MAX_REACH = 8.0;
    /** Comprimento nominal da rota; acima dele o tubo afina igual gosma. */
    static final double NOMINAL_LENGTH = 3.6;

    // caixas do corpo (meia-largura x, yMin, yMax, meia-profundidade z)
    private static final double[][] BODY_BOXES = {
            {0.34, 0.95, 1.50, 0.24}, // caixa torácica
            {0.32, 1.50, 1.92, 0.32}, // cabeça
            {0.34, 0.50, 0.95, 0.24}, // quadril/pernas
    };
    private static final double SHOULDER_X = 0.42, SHOULDER_Y = 1.42, SHOULDER_R = 0.27;
    private static final double PAD = 0.12; // fabric.44: raio do tubo incluido (capsula), superficie nao atravessa

    // fabric.42 (A Mantle vivo, aprovado pelo Davi): postura por
    // estado vivo + mood/fome sincronizados (jogador local; outros
    // jogadores usam postura neutra, sem vazar estado entre entidades).
    static double stateAmp = 1.0, stateSpeed = 1.0, stateDrag = 0.0, stateSpread = 1.0;

    static final class Posture {
        double amp = 1.0, speed = 0.85, drag = 0.0, spread = 1.0;
        boolean fury, roaring;
        int lastHurt;
    }

    private static final Map<UUID, Posture> POSTURES = new HashMap<>();

    static void applyState(Player player, boolean fury, boolean roaring) {
        Posture posture = POSTURES.computeIfAbsent(player.getUUID(), u -> new Posture());
        posture.amp = 1.0; posture.speed = 0.85; posture.drag = 0.0; posture.spread = 1.0;
        posture.fury = fury; posture.roaring = roaring;
        if (player.isSwimming() || player.isInWater()) { posture.amp = 1.3; posture.speed = 0.6; posture.drag = -0.85; }
        else if (player.isSprinting()) { posture.amp = 1.2; posture.speed = 1.0; posture.drag = -0.45; }
        else if (player.getDeltaMovement().horizontalDistance() > 0.02) { posture.speed = 0.9; posture.drag = -0.18; }
        if (player.isCrouching()) { posture.amp = 0.85; posture.spread = 1.22; }
        // mood/fome do nucleo de personalidade (so o jogador local
        // tem o estado sincronizado no cliente)
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(player.getUUID())) {
            SymbioteUiState ui = SymbioteUiState.parse(SymbioteClient.lastState);
            if (ui.bonded()) {
                if (ui.hunger <= 15) { // faminto: coiled, pontas inquietas
                    posture.amp *= 1.35; posture.speed *= 1.3;
                    posture.spread *= 0.88; posture.drag += 0.16;
                } else if (ui.hunger >= 60 && ui.mood >= 25) { // contente
                    posture.amp *= 0.85; posture.speed *= 0.85; posture.spread *= 1.05;
                }
                if (ui.mood <= -45) { // irritado/ansioso: flare aberto
                    posture.amp *= 1.25; posture.spread *= 1.22;
                }
                if (ui.aggression >= 70) posture.speed *= 1.12;
                if (ui.curiosity >= 70) posture.amp *= 1.12;
            }
        }
        if (player.hurtTime > 0) { posture.amp = 1.7; posture.speed = 1.25; posture.spread *= 1.18; }
        if (roaring) { posture.amp = Math.max(posture.amp, 1.45); posture.spread *= 1.3; }
        if (!player.isAlive()) { posture.amp = 0.35; posture.speed = 0.3; posture.drag = -0.3; }
        if (fury) { posture.amp *= 1.35; posture.speed *= 1.2; posture.spread *= 1.12; }
        stateAmp = posture.amp; stateSpeed = posture.speed;
        stateDrag = posture.drag; stateSpread = posture.spread;
    }

    private static Posture postureOf(Player player) {
        Posture posture = POSTURES.get(player.getUUID());
        if (posture == null) { applyState(player, false, false); posture = POSTURES.get(player.getUUID()); }
        stateAmp = posture.amp; stateSpeed = posture.speed;
        stateDrag = posture.drag; stateSpread = posture.spread;
        return posture;
    }

    static boolean isTop(int index) { return index < 2 || index >= 4; }
    static double side(int index) { return index % 2 == 0 ? -1 : 1; }

    /** Raiz nas costas, nos pivôs do pacote (geo intocado, só referência). */
    static Vec3 base(int index) {
        if (index >= 4) return new Vec3(side(index) * 0.24, 1.22, -0.20);
        return isTop(index)
                ? new Vec3(side(index) * 0.20, 1.40, -0.20)
                : new Vec3(side(index) * 0.175, 1.05, -0.20);
    }

    /** Perna 1: saída pra trás e pra fora, descolando das costas. */
    static Vec3 exitPoint(int index) {
        Vec3 b = base(index);
        return new Vec3(b.x + side(index) * 0.30, b.y + (isTop(index) ? 0.22 : -0.05), -0.62);
    }

    /** Perna 2: portão externo fora da silhueta (ombro alto / quadril largo). */
    static Vec3 gatePoint(int index) {
        if (index >= 4) return new Vec3(side(index) * 0.96, 1.62, -0.10);
        return isTop(index)
                ? new Vec3(side(index) * 0.90, 1.92, -0.12)
                : new Vec3(side(index) * 0.98, 0.92, -0.08);
    }

    /** Ponta em repouso: mantle vivo (A) -- fareja com wander
     *  assimetrico por tentaculo, amplitude visivel (fabric.41 tinha
     *  0,06-0,07 de balanco e parecia estatua). Nunca espelhado:
     *  fase, frequencia e amplitude proprias por indice. */
    static Vec3 idleTip(int index, float age) {
        double[] ampVar = {0.85, 1.2, 1.0, 1.3, 0.95, 1.15};
        double var = ampVar[Math.min(index, ampVar.length - 1)];
        double t = age * stateSpeed;
        double sway = (Math.sin(t * 0.13 + index * 2.39) * 0.24
                + Math.sin(t * 0.041 + index * 5.1) * 0.16) * stateAmp * var;
        double bob = (Math.sin(t * 0.11 + index * 3.71) * 0.18
                + Math.sin(t * 0.053 + index * 1.3) * 0.11) * stateAmp * var;
        double sniff = Math.sin(t * 0.07 + index * 4.3) * 0.22 * stateAmp * var;
        if (index >= 4) return new Vec3(side(index) * 1.18 * stateSpread + sway * 0.4,
                1.62 + bob, 0.34 + sniff + stateDrag);
        return isTop(index)
                ? new Vec3(side(index) * 1.08 * stateSpread + sway * 0.4, 2.00 + bob, 0.42 + sniff + stateDrag)
                : new Vec3(side(index) * 1.14 * stateSpread + sway * 0.4, 0.66 + bob, 0.34 + sniff + stateDrag);
    }

    /**
     * Rota completa em espaço local. {@code targetLocal} pode ser null
     * (repouso). {@code progress} 0..1 é a extensão do ataque deste
     * tentáculo; {@code pointing} faz a ponta mirar o alvo sem perfurar
     * (os outros 3 enquanto um ataca).
     */
    static Vec3[] routePoints(int index, Vec3 targetLocal, float progress,
                              boolean pointing, float age) {
        Vec3 tip = idleTip(index, age);
        if (targetLocal != null && progress > 0f) {
            // a ponta viaja em arco por fora do corpo (nunca em linha reta
            // do repouso até o alvo cortando o peitoral)
            Vec3 capped = capReach(index, targetLocal);
            Vec3 arc = pushOutOfBody(tip.lerp(capped, 0.5)
                    .add(side(index) * 0.55, isTop(index) ? 0.45 : 0.05, -0.25));
            double u = progress;
            tip = tip.scale((1 - u) * (1 - u)).add(arc.scale(2 * (1 - u) * u))
                    .add(capped.scale(u * u));
            if (progress < 1f) tip = pushOutOfBody(tip);
        } else if (targetLocal != null && pointing) {
            Vec3 gate = gatePoint(index);
            Vec3 dir = targetLocal.subtract(gate);
            double len = dir.length();
            Vec3 aim = len < 1.0e-6 ? tip : gate.add(dir.scale(Math.min(1.15, len) / len));
            tip = tip.lerp(aim, 0.65);
        }
        Vec3[] control = {base(index), exitPoint(index), gatePoint(index), tip};
        Vec3[] points = new Vec3[SEGMENTS + 1];
        for (int s = 0; s <= SEGMENTS; s++) {
            double t = s / (double) SEGMENTS;
            points[s] = catmullRom(control, t);
        }
        // hitboxes: empurra a curva pra fora do corpo (raiz fica nas costas),
        // incluindo o meio de cada segmento pra corda não cortar a quina
        for (int s = 2; s <= SEGMENTS; s++) points[s] = pushOutOfBody(points[s]);
        for (int pass = 0; pass < 3; pass++) {
            for (int s = 2; s < SEGMENTS; s++) {
                Vec3 mid = points[s].lerp(points[s + 1], 0.5);
                Vec3 pushed = pushOutOfBody(mid);
                Vec3 delta = pushed.subtract(mid).scale(0.5);
                if (delta.lengthSqr() > 1.0e-10) {
                    points[s] = pushOutOfBody(points[s].add(delta));
                    if (s + 1 < SEGMENTS) points[s + 1] = pushOutOfBody(points[s + 1].add(delta));
                }
            }
        }
        points[SEGMENTS] = tip.lengthSqr() > 0 && progress >= 1f && targetLocal != null
                ? capReach(index, targetLocal) : points[SEGMENTS];
        // onda viajante base->ponta (receita procedural v004/v009)
        for (int s = 2; s < SEGMENTS; s++) {
            double u = s / (double) SEGMENTS;
            double wave = Math.sin(age * 0.19 * stateSpeed - u * 5.2 + index * 2.63)
                    * 0.095 * stateAmp * u;
            points[s] = pushOutOfBody(points[s].add(wave, wave * 0.6, 0));
        }
        return points;
    }

    /** Teto de alcance: longe demais a ponta fica curta, nunca atravessa. */
    static Vec3 capReach(int index, Vec3 targetLocal) {
        Vec3 gate = gatePoint(index);
        Vec3 dir = targetLocal.subtract(gate);
        double len = dir.length();
        if (len <= MAX_REACH) return targetLocal;
        return gate.add(dir.scale(MAX_REACH / len));
    }

    /** Afinamento de gosma conforme a rota estica (1 = normal). */
    static double radiusScale(Vec3[] points) {
        double length = 0;
        for (int s = 1; s < points.length; s++) length += points[s].distanceTo(points[s - 1]);
        if (length <= NOMINAL_LENGTH) return 1.0;
        return Math.max(0.58, Math.sqrt(NOMINAL_LENGTH / length));
    }

    /** Empurra um ponto pra fora das hitboxes do corpo (caixas + ombros).
     *  Iterativo: sair de uma caixa não pode jogar o ponto dentro de outra. */
    static Vec3 pushOutOfBody(Vec3 p) {
        Vec3 out = p;
        for (int pass = 0; pass < 4; pass++) out = pushOutOnce(out);
        return out;
    }

    private static boolean insideAnyHitbox(Vec3 p) {
        for (double[] box : BODY_BOXES)
            if (Math.abs(p.x) < box[0] + PAD && p.y > box[1] - PAD && p.y < box[2] + PAD
                    && Math.abs(p.z) < box[3] + PAD) return true;
        for (int s = -1; s <= 1; s += 2)
            if (p.distanceTo(new Vec3(s * SHOULDER_X, SHOULDER_Y, 0)) < SHOULDER_R + PAD)
                return true;
        return false;
    }

    private static Vec3 pushOutOnce(Vec3 p) {
        Vec3 out = p;
        for (double[] box : BODY_BOXES) {
            if (Math.abs(out.x) < box[0] + PAD && out.y > box[1] - PAD && out.y < box[2] + PAD
                    && Math.abs(out.z) < box[3] + PAD) {
                // menor saída que não caia dentro de outra hitbox (canto
                // entre caixa torácica e cabeça prendia o ponto)
                Vec3[] exits = {
                        new Vec3(Math.signum(out.x == 0 ? 1 : out.x) * (box[0] + PAD), out.y, out.z),
                        new Vec3(out.x, out.y, Math.signum(out.z == 0 ? -1 : out.z) * (box[3] + PAD)),
                        new Vec3(out.x, box[2] + PAD, out.z),
                        new Vec3(out.x, box[1] - PAD, out.z)};
                Vec3 best = null;
                for (Vec3 exit : exits)
                    if (!insideAnyHitbox(exit)
                            && (best == null || exit.distanceTo(out) < best.distanceTo(out)))
                        best = exit;
                if (best == null)
                    for (Vec3 exit : exits)
                        if (best == null || exit.distanceTo(out) < best.distanceTo(out)) best = exit;
                out = best;
            }
        }
        for (int s = -1; s <= 1; s += 2) {
            Vec3 center = new Vec3(s * SHOULDER_X, SHOULDER_Y, 0);
            Vec3 d = out.subtract(center);
            double dist = d.length();
            double minDist = SHOULDER_R + PAD;
            if (dist < minDist) {
                out = dist < 1.0e-6
                        ? center.add(s * minDist, 0, 0)
                        : center.add(d.scale(minDist / dist));
            }
        }
        return out;
    }

    private static Vec3 catmullRom(Vec3[] control, double t) {
        // 4 pontos de controle, 3 trechos; extremos duplicados nas pontas
        double scaled = t * (control.length - 1);
        int i = Math.min(control.length - 2, (int) Math.floor(scaled));
        double u = scaled - i;
        Vec3 p0 = control[Math.max(0, i - 1)];
        Vec3 p1 = control[i];
        Vec3 p2 = control[i + 1];
        Vec3 p3 = control[Math.min(control.length - 1, i + 2)];
        double u2 = u * u, u3 = u2 * u;
        return p1.scale(2)
                .add(p2.subtract(p0).scale(u))
                .add(p0.scale(2).subtract(p1.scale(5)).add(p2.scale(4)).subtract(p3).scale(u2))
                .add(p3.subtract(p0).add(p1.scale(3)).subtract(p2.scale(3)).scale(u3))
                .scale(0.5);
    }

    // ---------- fabric.42: spring/Verlet com memoria (Mantle vivo) ----------
    /**
     * Estado fisico por jogador/tentaculo: cada no tem posicao e
     * posicao anterior (velocidade implicita). A rota desejada
     * (routePoints) vira alvo de mola, nao desenho direto: giro,
     * corrida e golpe geram inercia, atraso base->ponta e chicote.
     * Base (no 0) sempre fixa no suit_torso (fabric.40 preservado).
     */
    static final class SimState {
        Vec3[] pos, prev;
        float lastAge = Float.NaN;
        boolean initialized;
        // fabric.44 Predador rapido: rigidez/amortecimento interpolados
        // entre fases (sem degrau = sem tranco), snap preservado.
        double stiffness = Double.NaN, damping = Double.NaN;
    }

    private static final Map<UUID, SimState[]> SIMS = new HashMap<>();

    private static SimState simOf(Player player, int index) {
        SimState[] sims = SIMS.computeIfAbsent(player.getUUID(), u -> new SimState[6]);
        if (sims[index] == null) sims[index] = new SimState();
        if (SIMS.size() > 64) { // nao acumula jogador que saiu
            SIMS.keySet().removeIf(u -> !u.equals(player.getUUID()));
            POSTURES.keySet().removeIf(u -> !u.equals(player.getUUID()));
        }
        return sims[index];
    }

    /**
     * Um passo de Verlet em direcao a rota desejada. {@code stiffness}
     * escala a mola (golpe = rigido e rapido; idle = solto e pesado).
     * Retorna os pontos simulados (copia). Base nunca sai do lugar.
     */
    static Vec3[] simulateStep(SimState sim, Vec3[] desired, double dtTicks,
                               double stiffness, double damping) {
        int n = desired.length;
        if (!sim.initialized || sim.pos == null || sim.pos.length != n
                || desired[n - 1].distanceTo(sim.pos[n - 1]) > 6.0) {
            sim.pos = desired.clone();
            sim.prev = desired.clone();
            sim.initialized = true;
            return sim.pos.clone();
        }
        double dt = Math.max(0.05, Math.min(2.0, dtTicks));
        int substeps = 2;
        double subDt = dt / substeps;
        for (int step = 0; step < substeps; step++) {
            Vec3[] next = new Vec3[n];
            next[0] = desired[0];
            for (int i = 1; i < n; i++) {
                double u = i / (double) (n - 1);
                // base rigida, ponta solta: atraso cresce pra ponta
                double k = stiffness * (0.62 - 0.40 * u) * subDt;
                Vec3 velocity = sim.pos[i].subtract(sim.prev[i]).scale(damping);
                Vec3 spring = desired[i].subtract(sim.pos[i]).scale(Math.min(1.0, k));
                Vec3 gravity = new Vec3(0, -0.0016 * u * subDt, 0);
                next[i] = sim.pos[i].add(velocity).add(spring).add(gravity);
            }
            // suavizacao por vizinhos: corda de gosma, nao poligonal
            for (int pass = 0; pass < 2; pass++) {
                Vec3[] smoothed = next.clone();
                for (int i = 2; i < n - 1; i++) {
                    Vec3 mid = next[i - 1].lerp(next[i + 1], 0.5);
                    smoothed[i] = next[i].lerp(mid, 0.18);
                }
                next = smoothed;
            }
            next[0] = desired[0];
            sim.prev = sim.pos;
            sim.pos = next;
        }
        return sim.pos.clone();
    }

    /** Impulso fisico (dano = tentaculos armam pra fora/cima). */
    private static void impulse(SimState sim, int index, Vec3 force) {
        if (!sim.initialized || sim.prev == null) return;
        for (int i = 2; i < sim.prev.length; i++) {
            double u = i / (double) (sim.prev.length - 1);
            sim.prev[i] = sim.prev[i].subtract(force.scale(u));
        }
    }

    /** Perfil de espessura de gosma: base grossa, meio cheio, ponta
     *  fina, com pulso viajando base->ponta. Valores relativos ao
     *  raio base (0,11). */
    static double[] radiusProfile(int index, float age, double stretchScale) {
        double[] profile = new double[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            double u = i / (double) SEGMENTS;
            double radius = 0.11 * Math.pow(1.0 - u, 0.72) + 0.015;
            double pulse = 1.0 + 0.13 * Math.sin(age * 0.22 - u * 6.0 + index * 2.1) * u;
            profile[i] = radius / 0.11 * pulse * stretchScale;
        }
        return profile;
    }

    // ---------- integracao fabric.40: base fixa no osso suit_torso ----------
    /**
     * A pose recebida e a matriz exata do osso "suit_torso" renderizado
     * (PerBoneRender do GeckoLib, mesmo caminho provado da lingua na
     * fabric.39). Nao ha transform proprio de torso vanilla, rotacao de
     * clip somada a mao nem coordenada de camera: em qualquer animacao
     * (locomocao, especial, Punchy, agachar/nadar/voar) a base nasce no
     * mesmo ponto das costas do modelo mestre e so a curva/onda
     * procedural se move a partir dela.
     *
     * Conversao do espaco local do corpo (pes, +x direita do jogador,
     * +y cima, +z frente) para o espaco local do osso suit_torso
     * (pivo geo [0,13,0] = 0.8125m; eixos geo: +x esquerda do jogador,
     * +y cima, -z frente, logo costas = +z). A base local z=-0.20 vira
     * z=+0.20, dentro da casca do torso (face das costas em +2.3/16),
     * entao o tubo emerge da gosma sem flutuar fora do corpo.
     */
    static Vec3 toTorsoBone(Vec3 bodyLocal) {
        return new Vec3(-bodyLocal.x, bodyLocal.y - 13.0 / 16.0, -bodyLocal.z);
    }

    static void submitAtTorso(Player player, float growth, float age,
                              TendrilFxEntity[] attacks, PoseStack pose,
                              SubmitNodeCollector collector, int light, boolean fury) {
        if (growth <= 0.001f) return;
        Posture posture = postureOf(player);
        float partialTick = age - (float) Math.floor(age);
        Vec3 feet = player.getPosition(partialTick);
        float yaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        double yawRad = Math.toRadians(yaw);
        Vec3 forward = new Vec3(-Math.sin(yawRad), 0, Math.cos(yawRad));
        Vec3 right = new Vec3(forward.z, 0, -forward.x).scale(-1);
        TendrilFxEntity anyAttack = null;
        for (TendrilFxEntity a : attacks) if (a != null) { anyAttack = a; break; }
        Vec3 targetLocal = null;
        boolean burst = false;
        if (anyAttack != null) {
            burst = anyAttack.mode() == TendrilFxEntity.MODE_BURST;
            targetLocal = worldToBody(targetWorld(anyAttack, partialTick), feet, right, forward);
        }
        // Ponta com intencao: sem golpe ativo, dois tentaculos
        // (alternando) encaram o mob vivo mais perto com linha de
        // visao; os outros farejam no idle. Nao perfura: so aponta.
        Vec3 mobLocal = null;
        if (anyAttack == null) {
            LivingEntity nearest = null;
            double best = 36.0; // 6 blocos
            for (LivingEntity candidate : player.level().getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(6),
                    e -> e != player && e.isAlive() && !(e instanceof Player)
                            && player.hasLineOfSight(e))) {
                double dist = candidate.distanceToSqr(player);
                if (dist < best) { best = dist; nearest = candidate; }
            }
            if (nearest != null)
                mobLocal = worldToBody(nearest.getPosition(partialTick)
                        .add(0, nearest.getBbHeight() * 0.6, 0), feet, right, forward);
        }
        int count = fury ? 6 : 4;
        for (int i = 0; i < attacks.length; i++)
            if (attacks[i] != null) count = Math.max(count, i + 1);
        boolean freshHurt = player.hurtTime > posture.lastHurt && player.hurtTime > 0;
        posture.lastHurt = player.hurtTime;
        // fabric.44: desenho adiado pra repulsao tentaculo x tentaculo
        Vec3[][] rendered = new Vec3[count][];
        Vec3[][] desiredAll = new Vec3[count][];
        Vec3[] targetsAll = new Vec3[count];
        float[] progresses = new float[count];
        TendrilFxEntity[] activesAll = new TendrilFxEntity[count];
        for (int i = 0; i < count; i++) {
            TendrilFxEntity active = i < attacks.length ? attacks[i] : null;
            float progress = 0f;
            boolean pointing = false;
            Vec3 target = targetLocal;
            double stiffness = 0.85; // idle: solto, pesado, com atraso
            double damping = 0.86;
            if (burst && anyAttack != null) {
                progress = TendrilFxRenderer.extendProgress(
                        anyAttack.tickCount + partialTick, anyAttack.mode());
                target = idleTip(i, age).scale(1.55).add(0, isTop(i) ? 0.35 : -0.1, 0.45);
                stiffness = 1.7; damping = 0.78;
            } else if (active != null) {
                float attackAge = active.tickCount + partialTick;
                int variant = active.whipVariant();
                progress = TendrilFxRenderer.extendProgress(attackAge, active.mode(), variant);
                target = worldToBody(targetWorld(active, partialTick), feet, right, forward);
                if (variant == TendrilFxEntity.WHIP_GROUND)
                    target = new Vec3(target.x, Math.max(0.05, target.y - 1.0), target.z);
                int anticipation = TendrilFxEntity.anticipationTicks(variant);
                int impact = TendrilFxEntity.impactTick(variant);
                if (variant == TendrilFxEntity.WHIP_MANUAL) {
                    // grab manual (yank/lash/manual): timing antigo intacto
                    if (attackAge < 2f) { stiffness = 1.15; damping = 0.72; }
                    else if (attackAge < TendrilFxEntity.IMPACT_TICK) { stiffness = 2.3; damping = 0.80; }
                    else if (attackAge < 12f) { stiffness = 2.6; damping = 0.70; }
                    else { stiffness = 1.25; damping = 0.84; }
                } else if (attackAge < anticipation) {
                    // antecipacao: enrola em S guardando forca; progresso
                    // continuo pequeno (fabric.44) casa a velocidade do estalo
                    pointing = true;
                    stiffness = 1.35; damping = 0.68;
                } else if (attackAge < impact) {
                    stiffness = 4.2; damping = 0.62; // estalo: mola nao amacia
                } else if (attackAge < impact + 2
                        || (variant == TendrilFxEntity.WHIP_WRAP && attackAge < 20)) {
                    stiffness = 5.0; damping = 0.45; // hitstop / aperto / puxao
                } else {
                    stiffness = 1.25; damping = 0.84; // recolhe em onda
                }
            } else if (targetLocal != null) {
                pointing = true;
                stiffness = 1.05;
            } else if (mobLocal != null && (i == 0 || i == 3 || (fury && i == 5))) {
                target = mobLocal;
                pointing = true;
                stiffness = 1.1; damping = 0.82;
            }
            Vec3[] desired = routePoints(i, target, progress, pointing, age + i * 3);
            Vec3 base = base(i);
            for (int sIdx = 0; sIdx < desired.length; sIdx++)
                desired[sIdx] = base.lerp(desired[sIdx], growth);
            if (active != null && !burst && active.whipVariant() != TendrilFxEntity.WHIP_MANUAL) {
                float attackAge = active.tickCount + partialTick;
                int variant = active.whipVariant();
                int anticipation = TendrilFxEntity.anticipationTicks(variant);
                if (attackAge < TendrilFxEntity.impactTick(variant)) {
                    // enrola em S e DESVANECE o recoil durante o estalo
                    // (sem teleporte do desired na fronteira da antecipacao)
                    double coil = attackAge < anticipation
                            ? Math.min(1.0, attackAge / anticipation)
                            : Math.max(0.0, 1.0 - progress);
                    Vec3 recoil = base.add(side(i) * 0.55,
                            (isTop(i) ? 0.75 : 0.25)
                                    + (variant == TendrilFxEntity.WHIP_GROUND ? 0.55 : 0),
                            -0.85);
                    for (int sIdx = desired.length / 2; sIdx < desired.length; sIdx++) {
                        double u = (sIdx - desired.length / 2.0) / (desired.length / 2.0);
                        desired[sIdx] = desired[sIdx].lerp(recoil, 0.55 * u * coil);
                    }
                    applySShape(desired, i, 0.42 * coil);
                }
                if (variant == TendrilFxEntity.WHIP_WRAP && attackAge >= anticipation + 3
                        && target != null) {
                    // soltura: wrap desvanece no recuo 20-24
                    double fade = attackAge < 20 ? 1.0
                            : Math.max(0.0, 1.0 - (attackAge - 20) / 4.0);
                    applyWrap(desired, target, attackAge, fade);
                }
            }
            applyHemisphereLane(desired, i, growth);
            SimState sim = simOf(player, i);
            if (freshHurt) impulse(sim, i, new Vec3(side(i) * 0.10, 0.12, -0.05));
            double dt = Float.isNaN(sim.lastAge) ? 1.0 : age - sim.lastAge;
            sim.lastAge = age;
            double blend = 1.0 - Math.exp(-Math.max(0.05, Math.min(2.0, dt)) * 1.15);
            if (Double.isNaN(sim.stiffness)) { sim.stiffness = stiffness; sim.damping = damping; }
            else {
                sim.stiffness += (stiffness - sim.stiffness) * blend;
                sim.damping += (damping - sim.damping) * blend;
            }
            Vec3[] local = simulateStep(sim, desired, dt, sim.stiffness, sim.damping);
            // fisica nao atravessa o corpo (base e ponta de impacto fora)
            for (int sIdx = 2; sIdx < local.length - 1; sIdx++)
                local[sIdx] = pushOutOfBody(local[sIdx]);
            applyHemisphereLane(local, i, growth); // lane vale no renderizado
            local[0] = base;
            if (active != null && !burst && active.whipVariant() != TendrilFxEntity.WHIP_MANUAL) {
                float attackAge = active.tickCount + partialTick;
                int variant = active.whipVariant();
                int impact = TendrilFxEntity.impactTick(variant);
                // ponta cravada no impacto: a fisica nao arredonda o frame
                if (attackAge >= impact && attackAge < impact + 2
                        || variant == TendrilFxEntity.WHIP_WRAP && attackAge >= impact && attackAge < 20) {
                    for (int sIdx = local.length - 7; sIdx < local.length; sIdx++) {
                        double u = (sIdx - (local.length - 7)) / 6.0;
                        local[sIdx] = local[sIdx].lerp(desired[sIdx], 0.55 + 0.45 * u);
                    }
                }
            }
            rendered[i] = local;
            desiredAll[i] = desired;
            targetsAll[i] = target;
            progresses[i] = progress;
            activesAll[i] = active;
        }
        repelTentacles(rendered);
        for (int i = 0; i < count; i++) {
            Vec3[] local = rendered[i];
            Vec3[] desired = desiredAll[i];
            Vec3 target = targetsAll[i];
            float progress = progresses[i];
            TendrilFxEntity active = activesAll[i];
            Vec3 base = base(i);
            Vec3[] posePoints = new Vec3[local.length];
            for (int sIdx = 0; sIdx < local.length; sIdx++)
                posePoints[sIdx] = toTorsoBone(local[sIdx]);
            TendrilFxRenderer.submitProceduralTube(pose, collector, light, posePoints,
                    radiusProfile(i, age, radiusScale(desired)),
                    0.11 * growth, new int[]{255, 255, 255}, false, 1.0);
            // fantasmas de motion blur so durante o estalo (3 ticks)
            if (active != null && !burst && active.whipVariant() != TendrilFxEntity.WHIP_MANUAL && progress > 0.15f && progress < 1f) {
                for (float ghostBack : new float[]{0.22f, 0.44f}) {
                    float ghostProgress = progress - ghostBack;
                    if (ghostProgress <= 0f) continue;
                    Vec3[] ghost = routePoints(i, target, ghostProgress, false, age + i * 3);
                    applySShape(ghost, i, 0.42 * (1.0 - ghostProgress));
                    applyHemisphereLane(ghost, i, growth);
                    Vec3[] ghostPose = new Vec3[ghost.length];
                    for (int sIdx = 0; sIdx < ghost.length; sIdx++)
                        ghostPose[sIdx] = toTorsoBone(base.lerp(ghost[sIdx], growth));
                    TendrilFxRenderer.submitProceduralTube(pose, collector, light, ghostPose,
                            radiusProfile(i, age, radiusScale(ghost) * 0.55),
                            0.06 * growth, new int[]{70, 70, 80}, false, 1.0);
                }
            }
        }
    }

    /** fabric.44 C Predador rapido: cada tentaculo preso ao seu
     *  hemisferio/lane ate perto da ponta (que pode cruzar pro alvo).
     *  Evita o leque cruzando a silhueta do personagem. */
    static void applyHemisphereLane(Vec3[] points, int index, double growth) {
        double side = side(index);
        for (int sIdx = 2; sIdx < points.length - 1; sIdx++) {
            double u = sIdx / (double) (points.length - 1);
            double lane = 0.34 * growth * Math.max(0.0, 1.0 - Math.max(0.0, u - 0.62) / 0.38);
            double signed = side * points[sIdx].x;
            if (signed < lane)
                points[sIdx] = pushOutOfBody(new Vec3(side * lane, points[sIdx].y, points[sIdx].z));
        }
    }

    /** Repulsao tentaculo x tentaculo: nos proximos se empurram pra
     *  fora um do outro (base e ponta de impacto intocadas). */
    static void repelTentacles(Vec3[][] all) {
        for (int pass = 0; pass < 2; pass++)
            for (int a = 0; a < all.length; a++)
                for (int b = a + 1; b < all.length; b++) {
                    if (all[a] == null || all[b] == null) continue;
                    int n = Math.min(all[a].length, all[b].length);
                    // nos cruzados (u diferente) tambem repelem
                    for (int sa = 4; sa < n - 3; sa += 2)
                        for (int sb = 4; sb < n - 3; sb += 2) {
                            Vec3 delta = all[b][sb].subtract(all[a][sa]);
                            double dist = delta.length();
                            double minDist = 0.26;
                            if (dist < minDist) {
                                Vec3 push = dist < 1.0e-6
                                        ? new Vec3(0.05, 0.03, 0)
                                        : delta.scale((minDist - dist) / dist * 0.35);
                                all[a][sa] = pushOutOfBody(all[a][sa].subtract(push));
                                all[b][sb] = pushOutOfBody(all[b][sb].add(push));
                            }
                        }
                }
        for (int i = 0; i < all.length; i++)
            if (all[i] != null) {
                applyHemisphereLane(all[i], i, 1.0);
                all[i][0] = base(i);
            }
    }

    /** Forma em S: curva dupla lateral/vertical com envelope no meio
     *  da corda; base e ponta ficam no lugar. */
    static void applySShape(Vec3[] points, int index, double amount) {
        if (amount <= 0.001) return;
        for (int sIdx = 2; sIdx < points.length - 1; sIdx++) {
            double u = sIdx / (double) (points.length - 1);
            double envelope = Math.sin(Math.PI * u);
            double wave = Math.sin(u * Math.PI * 2.0) * amount * envelope;
            points[sIdx] = pushOutOfBody(points[sIdx].add(
                    wave * side(index), Math.cos(u * Math.PI * 2.0) * amount * 0.55 * envelope, 0));
        }
    }

    /** B: ultimos trechos viram 3 voltas ao redor do alvo (helice),
     *  apertando conforme o golpe avanca. Segue o alvo no puxao. */
    static void applyWrap(Vec3[] points, Vec3 target, float attackAge, double fade) {
        double tighten = Math.min(1.0, Math.max(0.0, (attackAge - 8f) / 6f));
        double radius = 0.62 - 0.17 * tighten;
        for (int sIdx = 0; sIdx < points.length; sIdx++) {
            double u = sIdx / (double) (points.length - 1);
            if (u < 0.38) continue;
            double w = (u - 0.38) / 0.62;
            double angle = w * Math.PI * 6.0 + attackAge * 0.35;
            Vec3 helix = new Vec3(
                    target.x + Math.cos(angle) * radius,
                    target.y - 0.38 + w * 0.76,
                    target.z + Math.sin(angle) * radius);
            points[sIdx] = points[sIdx].lerp(helix, Math.min(1.0, w * 1.6) * fade);
        }
        points[points.length - 1] = points[points.length - 1].lerp(
                new Vec3(target.x + radius, target.y + 0.38, target.z), fade);
    }

    private static Vec3 targetWorld(TendrilFxEntity fx, float partialTick) {
        Entity target = fx.targetId() >= 0 ? fx.level().getEntity(fx.targetId()) : null;
        return target instanceof LivingEntity living
                ? living.getPosition(partialTick).add(0, living.getBbHeight() * 0.6, 0)
                : fx.targetPos();
    }

    private static Vec3 worldToBody(Vec3 world, Vec3 feet, Vec3 right, Vec3 forward) {
        Vec3 rel = world.subtract(feet);
        return new Vec3(rel.dot(right), rel.y, rel.dot(forward));
    }
}
