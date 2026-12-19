package com.redfu.symbiote.client;

import net.minecraft.world.entity.player.Player;
import java.util.Map;
import java.util.WeakHashMap;

final class ArmorTransition {
    // fabric.46 (design final v4 + transformacao A aprovados pelo
    // Davi): gosma sobe pernas -> tronco/bracos -> cabeca por ultimo
    // em ~1,8s; tentaculos e lingua surgem devagar depois do rosto.
    // O hospedeiro continua visivel sendo coberto e some so no fim;
    // ao destransformar ele volta imediatamente (armor=false).
    static final float DURATION = 88f; // fabric.47: clip de transformacao v103 (4.4s)
    static final float LEGS_DELAY = 0f;
    static final float TORSO_DELAY = 0.28f;
    static final float HEAD_DELAY = 0.58f;
    static final float TENTACLE_DELAY = 0.68f;
    // A lingua continua oculta ate o rosto fechar (cabeca por
    // ultimo) e emerge devagar, ritmo A aprovado.
    private static final float TONGUE_START = 0.78f;
    private static final float TONGUE_EMERGE_TICKS = 12f;
    // Ao destransformar recolhe rapido, antes de a casca abrir.
    private static final float TONGUE_RETRACT_TICKS = 4f;
    private static final Map<Player, ArmorTransition> TRANSITIONS = new WeakHashMap<>();
    private float progress;
    private float tongueReveal;
    private float lastAge;
    private boolean started;

    static ArmorTransition forPlayer(Player player) {
        return TRANSITIONS.computeIfAbsent(player, ignored -> new ArmorTransition());
    }

    static void remove(Player player) {
        TRANSITIONS.remove(player);
    }

    float update(float age, boolean active) {
        if (!started || age < lastAge) {
            // Primeira vez visto (join/respawn): se ja esta
            // transformado, nasce completo em vez de crescer de novo.
            progress = active ? 1f : 0f;
            tongueReveal = active ? 1f : 0f;
            lastAge = age;
            started = true;
            return progress;
        }
        float delta = Math.max(0, age - lastAge);
        lastAge = Math.max(lastAge, age);
        // fabric.48 (video do Davi): destransformar durava 88 ticks
        // no progresso mas o clip so 44 -- depois do clip a casca
        // continuava renderizando dentro do Steve. Recolhimento
        // casa com o clip: 44 ticks, progresso 0 = casca some.
        float duration = active ? DURATION : 44f;
        float direction = active ? 1f : -1f;
        progress = Math.clamp(progress + direction * delta / duration, 0f, 1f);
        if (active && progress >= TONGUE_START) {
            tongueReveal = Math.clamp(
                    tongueReveal + delta / TONGUE_EMERGE_TICKS, 0f, 1f);
        } else {
            // Destransformando (ou transformacao interrompida antes de o
            // rosto fechar): recolhe sem pop, mesmo se ja tinha emergido
            // parcialmente.
            tongueReveal = Math.clamp(
                    tongueReveal - delta / TONGUE_RETRACT_TICKS, 0f, 1f);
        }
        return progress;
    }

    /** 0 = lingua oculta dentro da boca; 1 = totalmente emergida. */
    float tongueReveal() {
        return tongueReveal;
    }

    static float part(float progress, float delay) {
        float value = Math.clamp((progress - delay) / (1f - delay), 0f, 1f);
        return value * value * (3f - 2f * value);
    }
}
