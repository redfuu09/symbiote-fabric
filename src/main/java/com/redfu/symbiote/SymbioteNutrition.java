package com.redfu.symbiote;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

/**
 * Ficha 1 + REVOGACAO do Davi em 2026-12-17 14:53-14:56 -03 (testando
 * em jogo, implementado-parcial aguardando teste, nao aprovado):
 *
 * 1. Com simbionte vinculado, carne/prato bom PODE ser comido mesmo
 *    com a fome vanilla do Steve cheia (20/20) - antes a ficha 1
 *    dizia "satisfeito nao come", e isso travava alimentar o
 *    simbionte. Vale carne crua, assada e prato bom, nao so cozida.
 *    Comida que nao e do simbionte (pao, cenoura...) continua
 *    seguindo a saciedade vanilla: barriga cheia, nao come.
 * 2. Comer com a fome vanilla cheia alimenta SO o simbionte: o
 *    FoodData.eat vanilla e pulado nesse caso (ver
 *    FoodPropertiesMixin), entao foodLevel/saturacao do jogador
 *    nao sobem nem da pra farmar saturacao comendo de barriga
 *    cheia. Com fome vanilla abaixo de 20, o eat vanilla roda
 *    normal (clamp 20 do proprio vanilla) e o simbionte ganha
 *    junto.
 * 3. Ganho na barra 0-100 aumentado (antes assada +3/crua +2/
 *    podre +1, invisivel comendo um pack): assada +8, crua +5,
 *    podre +3, ensopado de coelho +12, sopa de cogumelo/beterraba
 *    +6. ~13 carnes assadas enchem do zero; o dreno de uso
 *    continua maior que o ganho no uso continuo.
 * 4. Se o simbionte ja esta em 100, a liberacao nao vale: nao
 *    desperdica carne com os dois cheios.
 *
 * Biomassa nao e comida (+0). Nao existe reserva escondida: o
 * attachment antigo food_reserve fica registrado so para nao
 * quebrar save, sempre zerado, e a fileira extra de coxinhas do
 * HUD que lia essa reserva foi removida (SymbioteHud).
 */
public final class SymbioteNutrition {
    private static final AttachmentType<Integer> RESERVE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(SymbioteMod.MOD_ID, "food_reserve"),
            builder -> builder.persistent(Codec.INT).copyOnDeath()
                    .syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all()));

    private static final Set<String> COOKED_MEAT = Set.of(
            "minecraft:cooked_beef", "minecraft:cooked_porkchop", "minecraft:cooked_chicken",
            "minecraft:cooked_mutton", "minecraft:cooked_rabbit",
            "minecraft:cooked_cod", "minecraft:cooked_salmon");
    private static final Set<String> RAW_MEAT = Set.of(
            "minecraft:beef", "minecraft:porkchop", "minecraft:chicken",
            "minecraft:mutton", "minecraft:rabbit", "minecraft:cod", "minecraft:salmon",
            "minecraft:tropical_fish");

    private SymbioteNutrition() {}

    static void init() {}

    public static boolean available(Player player) {
        return !player.isSpectator() && SymbioteMod.get(player).bonded();
    }

    /** Regras puras, testaveis sem jogo (SymbioteNutritionTest). */
    static final class Rules {
        /** Ganho de fome do simbionte por item comido; 0 = nao e comida dele. */
        static int gainForId(String id) {
            if (COOKED_MEAT.contains(id)) return 8;
            if (RAW_MEAT.contains(id)) return 5;
            return switch (id) {
                case "minecraft:rabbit_stew" -> 12;      // prato bom com carne
                case "minecraft:mushroom_stew",
                     "minecraft:beetroot_soup" -> 6;     // prato bom (sopa/ensopado)
                case "minecraft:rotten_flesh" -> 3;
                default -> 0;
            };
        }

        /**
         * Liberar comer com a fome vanilla cheia so quando o item
         * numa das maos alimenta o simbionte e ele ainda aproveita
         * (fome < 100). O ganho de verdade usa o stack realmente
         * comido (onFoodConsumed), nao a mao chutada aqui.
         */
        static boolean canEatForSymbiote(boolean bonded, boolean spectator,
                                         int symbioteHunger, int mainHandGain, int offHandGain) {
            return bonded && !spectator && symbioteHunger < 100
                    && (mainHandGain > 0 || offHandGain > 0);
        }
    }

    static int gain(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        return Rules.gainForId(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    /**
     * Hook do Player.canEat (PlayerMixin): so vira false->true,
     * nunca bloqueia o que o vanilla ja liberava (fome do Steve
     * abaixo de cheia, comida always-eat etc.). Roda no cliente e
     * no servidor; o estado do simbionte e sincronizado por
     * attachment, entao os dois lados concordam.
     */
    public static boolean canEatForSymbiote(Player player) {
        SymbioteState s = SymbioteMod.get(player);
        return Rules.canEatForSymbiote(s.bonded(), player.isSpectator(), s.hunger,
                gain(player.getMainHandItem()), gain(player.getOffhandItem()));
    }

    /**
     * Com fome vanilla cheia, comer carne/prato bom alimenta so o
     * simbionte: pular o FoodData.eat vanilla mantem foodLevel e
     * saturacao exatamente como estavam (sem farm de saturacao).
     */
    public static boolean shouldSkipVanillaEat(ServerPlayer player, ItemStack stack,
                                               int vanillaFoodLevel) {
        return vanillaFoodLevel >= 20 && available(player) && gain(stack) > 0;
    }

    public static void onFoodConsumed(ServerPlayer player, ItemStack stack) {
        // Zera qualquer reserva antiga salva: ela nao alimenta mais nada.
        if (((AttachmentTarget) player).getAttachedOrElse(RESERVE, 0) != 0)
            ((AttachmentTarget) player).setAttached(RESERVE, 0);
        if (!available(player)) return;
        int gain = gain(stack);
        if (gain == 0) return;
        SymbioteState s = SymbioteMod.get(player);
        s.hunger = Math.min(100, s.hunger + gain);
        s.feeds++;
        if (s.adaptFeeds < 3) { s.adaptFeeds++; s.adaptation += 6; }
        SymbiotePersonality.gainDnaMeat(player, s);
        SymbioteMod.set(player, s);
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        SymbioteConversation.say(player, s,
                itemId.contains("rotten") ? "eat_rotten" : "eat_good");
    }

    /** Reserva neutralizada: nunca consome nem segura a fome vanilla. */
    public static boolean consumeReserve(ServerPlayer player) {
        return false;
    }
}
