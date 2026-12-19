package com.redfu.symbiote;

import net.minecraft.server.level.ServerPlayer;

import static com.redfu.symbiote.SymbioteAbilities.*;
import static com.redfu.symbiote.SymbioteMod.*;

/**
 * Fichas 2/3 (fabric.71): so o kit fechado do Preto tem entrada jogavel.
 * Legado herdado (outras linhagens, enxerto, bracos extras, horror,
 * manto, diretriz, cenas, decreto, muda antiga e habilidades herdadas)
 * e rejeitado aqui; o codigo continua preservado nas classes.
 * Botao direito e 100% vanilla: context:secondary nao dispara especial
 * (escudo ligado defende igual escudo vanilla, sem especial no direito).
 * fabric.79 (Davi): barra lateral de slots Batidao/Puxao e tecla F
 * removidas; tentaculos so protegem o hospedeiro (SymbiotePlayerTicker
 * + SymbioteCombat). Acoes special:* antigas caem no congelado abaixo.
 */
final class SymbioteActionHandler {

    private SymbioteActionHandler() {}

    static void handle(ServerPlayer player, String action) {
        if (action.startsWith("skill:")) { SymbioteSkills.handle(player, action); return; }
        if (action.startsWith("strain-select:")) {
            // Sem escolha/sorteio: meteoro/amostra = Preto 100%.
            SymbioteSelection.choose(player, action.substring("strain-select:".length()));
            return;
        }
        if (action.equals("strain-cancel")) {
            SymbioteSelection.cancel(player);
            return;
        }
        if (action.equals("shield:block:1") || action.equals("shield:block:0")) {
            // Segurar/soltar o direito com escudo ligado: o servidor
            // decide o bloqueio no dano (tryShieldBlock). Desligado,
            // o cliente nem manda e o direito volta a ser so vanilla.
            setShieldBlocking(player, action.endsWith(":1"));
            return;
        }
        if (action.startsWith("context:primary:") || action.startsWith("context:secondary:")) {
            // Clique esquerdo = ataque vanilla (tentaculos ajudam no combate);
            // clique direito = so vanilla. Nenhum especial no mouse.
            return;
        }

        switch (action) {
            case "armor" -> armor(player);
            case "evolve" -> evolve(player);
            case "frenzy", "apex" -> frenzy(player); // furia/apice fundidos
            case "morph" -> cycleMorph(player);
            case "morph:0" -> setMorph(player, 0);
            case "morph:1" -> setMorph(player, 1);
            case "morph:2" -> setMorph(player, 2);
            case "morph:3" -> setMorph(player, 3);
            case "morph:4", "shield" -> toggleShield(player);
            case "morph:5" -> setMorph(player, 5);
            case "morph:6", "elytra" -> toggleElytra(player);
            default -> {
                // Congelado fora do jogador (ficha 2): radial/diretriz, arms,
                // armwall, graft:*, armslot:*, molt, horror, mantle*, scene:*,
                // decree, wall, lash, consume, burst, scream, charge, bloom,
                // sense, cling, feed (biomassa nao e comida) e qualquer outro.
                if (get(player).bonded())
                    msg(player, "§5Fora do kit do Preto: isso esta congelado.");
            }
        }
    }
}
