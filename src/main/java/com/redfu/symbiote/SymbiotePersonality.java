package com.redfu.symbiote;

import com.redfu.symbiote.audio.SymbioteSounds;
import com.redfu.symbiote.config.SymbioteConfig;
import com.redfu.symbiote.network.SymbioteNet;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import static com.redfu.symbiote.SymbioteMod.*;

final class SymbiotePersonality {
    private SymbiotePersonality() {}

    // ---------- Etapa 6: personalidade, overrides, falhas, rejeição e voz ----------
    public static final String[] DESIRE_PT = {"nenhum", "alimentar", "caçar", "explorar", "proteger", "descansar"};

    static void personality(ServerPlayer p) {
        SymbioteState s = get(p); if (!require(p, s)) return;
        String band = switch (s.hungerBand()) { case 0 -> "normal"; case 1 -> "bravo"; default -> "muito bravo"; };
        msg(p, "§5Simbionte Preto §7| estágio §f" + s.stage() + " §7| fusão de DNA §f" + s.dna() + "/100"
                + " §7| humor pela fome §f" + band);
        msg(p, "§7DNA sobe matando hostil e comendo carne (teto anti-farm); 55 libera estágio 2, 70 o 3, 100 transforma sempre.");
    }

    // ---------- Ficha 7: DNA (trust), recusa e chat por faixa ----------
    private static final java.util.Map<java.util.UUID, long[]> DNA_KILL_WINDOW = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, long[]> DNA_MEAT_WINDOW = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, Integer> LAST_BAND = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, Long> HUNGER_ZERO_SINCE = new java.util.HashMap<>();

    private static boolean dnaWindow(java.util.Map<java.util.UUID, long[]> windows,
                                     ServerPlayer p, int capPer10Min) {
        long[] w = windows.computeIfAbsent(p.getUUID(), id -> new long[]{tickCounter, 0});
        if (tickCounter - w[0] >= 12000) { w[0] = tickCounter; w[1] = 0; }
        if (w[1] >= capPer10Min) return false;
        w[1]++;
        return true;
    }

    /** Matar hostil: +1 DNA, teto +5 a cada 10 min (anti-farm). */
    static void gainDnaKill(ServerPlayer p, SymbioteState s) {
        int before = s.dna();
        if (s.dna() < 100 && dnaWindow(DNA_KILL_WINDOW, p, 5)) s.trust++;
        SymbioteConversation.dnaMilestone(p, s, before, s.dna());
    }

    /** Comer carne que sacia o simbionte: +1 DNA, teto +3 a cada 10 min. */
    static void gainDnaMeat(ServerPlayer p, SymbioteState s) {
        int before = s.dna();
        if (s.dna() < 100 && dnaWindow(DNA_MEAT_WINDOW, p, 3)) s.trust++;
        SymbioteConversation.dnaMilestone(p, s, before, s.dna());
    }

    static void chooseDesire(ServerPlayer p, SymbioteState s, boolean announce) {
        // Congelado (ficha 7): desejo nao e mais sistema jogavel.
        s.desire = 0;
    }

    static void personalityTick(ServerPlayer p) {
        SymbioteState s = get(p);
        if (!s.bonded() || s.strain != STRAIN_BLACK) return;
        // Chat sem spam: fala ao cruzar de faixa de fome (ficha 1/7).
        int band = s.hungerBand();
        Integer last = LAST_BAND.put(p.getUUID(), band);
        if (last != null && last != band) {
            SymbioteConversation.say(p, s, switch (band) {
                case 0 -> "idle_calm";
                case 1 -> "hungry_angry";
                default -> "hungry_furious";
            });
        }
        // Idle raro (fabric.81): ~1 tentativa a cada 8 min, anti-spam decide.
        if (p.getRandom().nextFloat() < 0.01f)
            SymbioteConversation.say(p, s, band == 0 ? "idle_calm" : "idle_hungry");
        // Fome 0 por 5 min seguidos: -2 DNA, repete a cada 5 min.
        // Nunca abaixo do DNA do estagio ja alcancado; DNA 100 nao pune.
        if (s.hunger == 0 && s.dna() < 100) {
            long since = HUNGER_ZERO_SINCE.computeIfAbsent(p.getUUID(), id -> tickCounter);
            if (tickCounter - since >= 6000) {
                int floor = s.stage() >= 3 ? 70 : s.stage() == 2 ? 55 : 0;
                s.trust = Math.max(floor, s.trust - 2);
                HUNGER_ZERO_SINCE.put(p.getUUID(), tickCounter);
                set(p, s);
                SymbioteConversation.say(p, s, "hungry_furious");
            }
        } else {
            HUNGER_ZERO_SINCE.remove(p.getUUID());
        }
    }

    static boolean refused(ServerPlayer p, SymbioteState s) {
        return refused(p, s, "isso");
    }

    /**
     * Ficha 7: sem recusa por sorteio. A unica recusa e transformar
     * com fome <= 10 antes do DNA 100 (mesmo em perigo). Destransformar,
     * recolher morph, desligar escudo, comer e skills ja transformado
     * nunca sao recusados. DNA 100 transforma a qualquer momento.
     */
    static boolean refused(ServerPlayer p, SymbioteState s, String actionLabel) {
        if (!"transformar".equals(actionLabel)) return false;
        if (s.hunger > 10 || s.dna() >= 100) return false;
        s.refusals++; set(p, s);
        voiceLine(p, s, "refusal", true);
        msg(p, "§cEle se recusa a transformar: fome em 10% ou abaixo e DNA ainda nao fundido ("
                + s.dna() + "/100). Mate um mob ou coma carne e tente de novo.");
        particles(p, 20);
        return true;
    }

    static boolean overrideReady(ServerPlayer p) {
        return false; // congelado (ficha 7): sem override forcando armadura
    }

    static void applyOverride(ServerPlayer p, SymbioteState s, String category, int hungerCost) {
        // Congelado (ficha 7): codigo preservado no historico, sem entrada jogavel.
    }

    static void overrideTick(ServerPlayer p) {
        // Congelado (ficha 7): sem salvamento automatico, dominacao ou takeover.
    }

    static void forceOverride(ServerPlayer p) {
        msg(p, "§5Fora do kit do Preto: override congelado.");
    }

    static void rejectionEvent(ServerPlayer p, boolean forced) {
        // Congelado (ficha 7): sem crise de rejeicao punindo o jogador.
    }

    /** Conversa texto (fabric.81): chat so, sem voz/grunhido, sem HUD. */
    static void voiceLine(ServerPlayer p, SymbioteState s, String category, boolean force) {
        String cat = switch (category) {
            case "refusal" -> "refusal";
            case "sleep" -> "sleep";
            case "lowhealth" -> "lowhealth";
            case "creeper", "hostile", "bell" -> "danger";
            case "fire" -> "fire";
            case "drowning" -> "drowning";
            case "hungry" -> s.hungerBand() == 2 ? "hungry_furious"
                    : s.hungerBand() == 1 ? "hungry_angry" : "hungry_calm";
            case "devoted", "curiosity" -> "idle_calm";
            default -> s.hungerBand() == 0 ? "idle_calm" : "idle_hungry";
        };
        if (force) SymbioteConversation.marco(p, s, cat);
        else if (cat.equals("danger") || cat.equals("lowhealth")
                || cat.equals("fire") || cat.equals("drowning"))
            SymbioteConversation.priority(p, s, cat);
        else SymbioteConversation.say(p, s, cat);
    }

    static void sendEffect(ServerPlayer p, String effect) {
        try {
            if (ServerPlayNetworking.canSend(p, SymbioteNet.EffectPayload.TYPE))
                ServerPlayNetworking.send(p, new SymbioteNet.EffectPayload(effect));
        } catch (Exception ignored) {}
    }
}
