package com.redfu.symbiote;

import com.redfu.symbiote.block.CapsuleBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;

/**
 * Fichas 2/9 (fabric.71): sem tela de escolha e sem sorteio de linhagem.
 * Meteoro/amostra/capsula nova entregam o Simbionte Preto em 100% das
 * vezes, comecando no estagio 1. Outros simbiontes so depois, por
 * experiencias no laboratorio (fora do Preto 100%).
 */
public final class SymbioteSelection {

    private SymbioteSelection() {}

    public static void openItem(ServerPlayer player, InteractionHand hand) {
        if (!player.getItemInHand(hand).is(SymbioteMod.DORMANT_ITEM)) return;
        if (!bondBlack(player)) return;
        if (!player.isCreative()) player.getItemInHand(hand).shrink(1);
    }

    public static void openBlock(ServerPlayer player, BlockPos pos) {
        if (!bondBlack(player)) return;
        player.level().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    public static void openCapsule(ServerPlayer player, CapsuleBlock.CapsuleBlockEntity capsule) {
        if (!capsule.unchosen) return;
        if (!bondBlack(player)) return;
        // fabric.76 (ordem do Davi): clicar com o direito na pedra
        // do meteoro captura igual chegar perto -- a pedra SOME.
        // Ela nao vira capsula vazia: ali nunca existiu capsula,
        // e uma pedra. Capsula e so o objeto de guardar/trocar.
        player.level().setBlock(capsule.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
    }

    /** Chegar perto da pedra do meteoro: o Preto pula no hospedeiro. */
    public static boolean jumpFromMeteor(ServerPlayer player, CapsuleBlock.CapsuleBlockEntity capsule) {
        if (!capsule.unchosen || SymbioteMod.get(player).bonded()) return false;
        if (!bondBlack(player)) return false;
        capsule.setStrain(-1, 10);
        player.level().setBlock(capsule.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        return true;
    }

    private static boolean bondBlack(ServerPlayer player) {
        if (SymbioteMod.get(player).bonded()) {
            SymbioteMod.msg(player, "§5Ja existe um simbionte em voce. Guarde-o na capsula antes.");
            return false;
        }
        boolean ok = SymbioteMod.bond(player, SymbioteMod.STRAIN_BLACK);
        if (ok) SymbioteMod.syncNow(player, SymbioteMod.get(player));
        return ok;
    }

    static void cancel(ServerPlayer player) {
        // Sem tela de escolha: nada para cancelar.
    }

    static void choose(ServerPlayer player, String name) {
        // Entrada antiga de tela de escolha: a fonte manda, sempre Preto.
        bondBlack(player);
    }

    /**
     * Ficha 6: pegar o casulo devolve o simbionte com o estado completo
     * guardado (mesma fome/estagio/DNA/habilidades), formas ativas recolhidas.
     * Retorna false se o jogador ja tem simbionte ou o estado nao le.
     */
    public static boolean restoreFromCocoon(ServerPlayer player, String encoded) {
        if (encoded == null || encoded.isBlank() || SymbioteMod.get(player).bonded()) return false;
        SymbioteState restored;
        try {
            restored = SymbioteState.decodeStrict(encoded);
        } catch (RuntimeException e) {
            System.getLogger(SymbioteSelection.class.getName()).log(System.Logger.Level.ERROR,
                    "Invalid symbiote state stored in death cocoon", e);
            return false;
        }
        if (!restored.bonded()) return false;
        restored.clearActiveForms();
        restored.cocoonDim = ""; restored.cocoonDna = -1; // resgatado: sentido desliga
        SymbioteMod.set(player, restored);
        SymbioteMod.syncNow(player, restored);
        return true;
    }
}
