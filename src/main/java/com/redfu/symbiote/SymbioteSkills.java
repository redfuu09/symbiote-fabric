package com.redfu.symbiote;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.List;

import static com.redfu.symbiote.SymbioteMod.*;

/**
 * fabric.96: skill tree v003 aprovada pelo Davi. Cada nivel e um no
 * proprio em ramificacao longa (arrastavel tipo conquistas), tetos
 * BeyondEnchant + degrau especifico do simbionte, ON/OFF separado
 * em CADA no, moeda Essencia Simbiotica com custo gradual tipo
 * souls (+0,35% por no comprado; 234 nos, +1% viraria grind). Save antigo (.90-.95, 41 nos com
 * pips) migra preservando niveis/toggles e convertendo pontos
 * livres em essencia.
 */
public final class SymbioteSkills {
    private SymbioteSkills() {}

    public record Node(String id, int tree, int branch, String branchName,
                       String name, String desc, int level, int depth,
                       String prereq, String icon, int reqDna,
                       boolean capstone) {}

    public static final String[] TREES =
            {"Paxel", "Espada", "Maça", "Escudo", "Arco", "Elytra", "Armadura"};
    public static final int[] TREE_STAGE = {2, 3, 3, 2, 3, 4, 1};
    private static final String[] ROMAN =
            {"I","II","III","IV","V","VI","VII","VIII","IX","X"};

    private static final List<Node> BUILD = new ArrayList<>();
    private static int branchSeq = 0;

    /** Ramificacao de encantamento: base_1 .. base_max, um no/nivel. */
    private static void chain(int tree, String branch, String base, String name,
                              String desc, int max, String icon) {
        int b = branchSeq++;
        String prev = null;
        for (int lv = 1; lv <= max; lv++) {
            String id = base + "_" + lv;
            BUILD.add(new Node(id, tree, b, branch,
                    name + " " + ROMAN[lv - 1],
                    desc.replace("{n}", ROMAN[lv - 1]).replace("{v}", "" + lv),
                    lv, lv, prev, icon, lv >= 6 ? 70 : 0, false));
            prev = id;
        }
    }

    /** Ramificacao de skills especificas em sequencia. */
    private static void seq(int tree, String branch, String icon, String[][] items) {
        int b = branchSeq++;
        String prev = null;
        for (int i = 0; i < items.length; i++) {
            BUILD.add(new Node(items[i][0], tree, b, branch, items[i][1],
                    items[i][2], 1, i + 1, prev, icon,
                    i >= 2 ? 70 : 0, false));
            prev = items[i][0];
        }
    }

    private static void capstone(int tree, String id, String name, String desc,
                                 String icon, int dna) {
        BUILD.add(new Node(id, tree, branchSeq++, "Final", name, desc,
                1, 6, null, icon, dna, true));
    }

    static {
        // ---------- Paxel (E2) ----------
        chain(0,"Velocidade","paxel_efficiency","Eficiência Viva",
                "Quebra como Eficiência {n} (teto BeyondEnchant X).",10,"pickaxe");
        chain(0,"Drop","paxel_fortune","Fortuna Viva",
                "Fortuna {n} nos drops. Exclui Toque Suave.",5,"diamond");
        seq(0,"Coleta","chest",new String[][]{
            {"paxel_silk","Toque Suave","Bloco dropa ele mesmo. Exclui Fortuna."},
            {"paxel_area","Área 3x3","Quebra 3x3 na direção olhada. Fome baixa por bloco extra."},
            {"paxel_area5","Área 5x5","Área vira 5x5. Fome baixa por bloco extra."}});
        seq(0,"Veia","log",new String[][]{
            {"paxel_vein","Vein Miner I","Agachar e quebrar leva a veia/árvore até 64 blocos."},
            {"paxel_vein2","Vein Miner II","Vein Miner sobe pra 256 blocos."},
            {"paxel_autocollect","Auto-Coleta","Drop da paxel vai direto pro inventário."}});
        capstone(0,"paxel_devourer","Devorador de Montanha",
                "Área e Vein Miner sem custo de fome e quebra em dobro de velocidade em área.","mountain",85);
        // ---------- Espada (E3) ----------
        chain(1,"Dano","sword_edge","Afiação Viva",
                "Afiação {n} (teto BeyondEnchant VII).",7,"sword");
        chain(1,"Drop","sword_looting","Saque Vivo",
                "Saque {n} nos drops de mob.",5,"gold");
        seq(1,"Sangue","blood",new String[][]{
            {"sword_bleed","Sangramento I","Acerto sangra: 1 dano/s por 4s, acumula 3x."},
            {"sword_bleed2","Sangramento II","Sangramento dobra o dano por segundo."},
            {"sword_hunger","Aspecto de Fome","Matar com a espada devolve fome do simbionte."}});
        chain(1,"Multidão","sword_sweep","Varredura Viva",
                "Varredura {n} (teto BeyondEnchant X).",10,"sweep");
        chain(1,"Empurrão","sword_knockback","Repulsão Viva",
                "Repulsão {n} (VI: X joga o mob longe demais).",6,"wind");
        chain(1,"Chama","sword_fire","Aspecto Flamejante Vivo",
                "Aspecto Flamejante {n}, chama preta.",4,"fire");
        chain(1,"Flagelo","sword_smite","Flagelo Vivo",
                "Flagelo dos Mortos-Vivos {n}. Exclui Perdição.",10,"bone");
        chain(1,"Perdição","sword_bane","Perdição Viva",
                "Perdição dos Artrópodes {n}. Exclui Flagelo.",10,"spider");
        capstone(1,"sword_execution","Execução",
                "Mob abaixo de 25% de vida morre no acerto. Boss: dano extra.","skull",85);
        // ---------- Maça (E3) ----------
        seq(2,"Peso","mace",new String[][]{
            {"mace_weight","Peso Vivo I","Queda esmagadora bate +15%."},
            {"mace_weight2","Peso Vivo II","Queda esmagadora bate +30%."},
            {"mace_weight3","Peso Vivo III","Queda esmagadora bate +45%."}});
        chain(2,"Queda","mace_density","Densidade Viva",
                "Densidade {n}: cada bloco de queda conta mais.",5,"anvil");
        chain(2,"Armadura","mace_breach","Brecha Viva",
                "Brecha {n}: ignora parte da armadura do alvo.",5,"shield_break");
        seq(2,"Impacto","quake",new String[][]{
            {"mace_shockwave","Onda de Choque","Pouso esmagador empurra e machuca quem tá em volta."},
            {"mace_quake","Terremoto","Esmagar quebra blocos fracos em volta."}});
        chain(2,"Vento","mace_wind","Rajada de Vento Viva",
                "Rajada de Vento {n} no impacto.",5,"wind");
        capstone(2,"mace_meteor","Meteoro Pessoal",
                "Queda longa vira impacto em área grande. Custa fome.","meteor",85);
        // ---------- Escudo (E2) ----------
        seq(3,"Muralha","shield",new String[][]{
            {"shield_wall","Muralha Viva I","Empurrão menor defendendo."},
            {"shield_wall2","Muralha Viva II","Machado demora mais pra desabilitar."},
            {"shield_wall3","Muralha Viva III","Defesa quase imóvel, rearma rápido."}});
        chain(3,"Dentes","shield_thorns","Espinhos Vivos",
                "Espinhos {n}: quem bate no escudo toma dano dos dentes.",4,"thorns");
        seq(3,"Reflexo","arrow",new String[][]{
            {"shield_reflect","Reflexo","Projétil bloqueado volta pra quem atirou."},
            {"shield_tentacles","Parede de Tentáculos","Defendendo, tentáculos cobrem as costas."}});
        capstone(3,"shield_absolute","Casca Absoluta",
                "Defendendo, explosão/fogo/queda quase não machucam.","shell",85);
        // ---------- Arco (E3) ----------
        chain(4,"Força","bow_tension","Força Viva",
                "Força {n} (teto BeyondEnchant VII).",7,"bow");
        chain(4,"Impacto","bow_punch","Soco Vivo",
                "Soco {n} (VI: X joga longe demais).",6,"wind");
        chain(4,"Chama","bow_flame","Chama Viva",
                "Chama {n} nas flechas.",5,"fire");
        chain(4,"Perfuração","bow_pierce","Perfurante Vivo",
                "Perfurante {n} (teto BeyondEnchant X).",10,"arrow");
        seq(4,"Fome","teeth",new String[][]{
            {"bow_double","Flecha Dupla","2 flechas por tiro, custo de fome dobra."},
            {"bow_hungry","Flecha Faminta","Flecha que mata devolve fome."},
            {"bow_rain","Chuva de Dentes","Tiro pra cima vira chuva de flechas na área."}});
        capstone(4,"bow_devourer","Flecha Devoradora",
                "Flecha persegue o alvo e explode em gosma.","devourer",85);
        // ---------- Elytra (E4) ----------
        seq(5,"Planagem","feather",new String[][]{
            {"elytra_light","Asa Leve I","Plana mais longe, perde menos altura."},
            {"elytra_light2","Asa Leve II","Plana ainda mais longe."},
            {"elytra_light3","Asa Leve III","Quase não perde altura planando."}});
        seq(5,"Impulso","rocket",new String[][]{
            {"elytra_impulse","Impulso","Espaço planando dá impulso pra frente. Custa fome."},
            {"elytra_rocket","Foguete Vivo","Agachar+espaço planando: impulso forte pra cima."},
            {"elytra_maneuver","Manobra","Curva fechada sem perder velocidade, pouso suave."}});
        chain(5,"Segurança","elytra_feather","Peso Pena Vivo",
                "Peso Pena {n} (teto BeyondEnchant X): queda machuca menos.",10,"feather");
        capstone(5,"elytra_true_flight","Voo de Verdade",
                "Voar livre igual criativo enquanto tiver fome.","wings",100);
        // ---------- Armadura (E1+) ----------
        seq(6,"Pele","skin",new String[][]{
            {"armor_skin","Pele Grossa I","+3 armadura e +1,5 toughness por cima da equipada."},
            {"armor_skin2","Pele Grossa II","+6 armadura e +3 toughness no total."},
            {"armor_skin3","Pele Grossa III","+9 armadura e +4,5 toughness no total."},
            {"armor_casca","Casca Viva I","Pele corta 15% de todo dano, inclusive sônico."},
            {"armor_casca2","Casca Viva II","Pele corta 30% de todo dano, inclusive sônico."}});
        seq(6,"Cura","heart",new String[][]{
            {"armor_regen","Regeneração I","+1 coração a cada 3s fora de combate. Gasta fome."},
            {"armor_regen2","Regeneração II","+1 coração a cada 1,5s, também em combate."},
            {"armor_regen3","Regeneração III","+1 coração a cada 0,75s em combate. Absurda, mas gradual."}});
        seq(6,"Vida","heart_extra",new String[][]{
            {"armor_heart","Coração Extra I","+4 HP de teto simbionte. Enche no ritmo da regeneração."},
            {"armor_heart2","Coração Extra II","+8 HP de teto simbionte no total."},
            {"armor_heart3","Coração Extra III","+12 HP de teto simbionte no total."}});
        seq(6,"Corpo","thorns",new String[][]{
            {"armor_thorns","Espinhos do Corpo","Quem te bate toma dano dos dentes da pele."},
            {"armor_cold","Sangue Frio","Fogo/lava/veneno duram metade; queda machuca menos."},
            {"armor_strength","Força Viva","Força extra com a armadura ligada."}});
        chain(6,"Proteção","armor_protection","Proteção Viva",
                "Proteção {n} (teto BeyondEnchant V).",5,"armor");
        chain(6,"Fogo","armor_fireprot","Proteção ao Fogo Viva",
                "Proteção ao Fogo {n} (teto BeyondEnchant VII).",7,"fire");
        chain(6,"Explosão","armor_blastprot","Proteção a Explosão Viva",
                "Proteção a Explosão {n} (teto BeyondEnchant VII).",7,"tnt");
        chain(6,"Projétil","armor_projprot","Proteção a Projétil Viva",
                "Proteção a Projétil {n} (teto BeyondEnchant VII).",7,"arrow");
        chain(6,"Espinhos","armor_thorns_ench","Espinhos Vivos",
                "Espinhos {n} na pele (teto BeyondEnchant IV).",4,"thorns");
        chain(6,"Respiração","armor_respiration","Respiração Viva",
                "Respiração {n} debaixo d'água (teto BeyondEnchant VIII).",8,"bubble");
        chain(6,"Água","armor_aqua","Afinidade Aquática Viva",
                "Afinidade Aquática {n}: minera normal na água.",5,"water");
        chain(6,"Passo","armor_depth","Passo Profundo Vivo",
                "Passo Profundo {n}: anda normal na água.",3,"boots");
        chain(6,"Almas","armor_soul","Andar nas Almas Vivo",
                "Andar nas Almas {n} (teto BeyondEnchant VII).",7,"soul");
        chain(6,"Furtividade","armor_swift","Furtividade Viva",
                "Furtividade Rápida {n} agachado (teto BeyondEnchant VII).",7,"sneak");
        capstone(6,"armor_immortal","Imortal Faminto",
                "Dano fatal com fome 50+ consome fome e te salva, 1x/dia.","immortal",100);
    }

    public static final List<Node> NODES = List.copyOf(BUILD);

    public static int indexOf(String id) {
        for (int i = 0; i < NODES.size(); i++)
            if (NODES.get(i).id().equals(id)) return i;
        return -1;
    }

    // ---------- custo gradual tipo souls ----------
    private static final int[] DEPTH_COST = {12, 22, 38, 62, 95, 95, 95, 95, 95, 95};

    public static int boughtCount(String levels) {
        int n = 0;
        if (levels != null) for (int i = 0; i < Math.min(levels.length(), NODES.size()); i++)
            if (levels.charAt(i) == '1') n++;
        return n;
    }

    /** Custo: base profundidade x 1,0035^comprados (curva souls suave). */
    public static int costOf(Node node, String levels) {
        int base = node.capstone() ? 220
                : DEPTH_COST[Math.min(node.depth(), 10) - 1];
        return Math.max(1, (int) Math.round(
                base * Math.pow(1.0035, boughtCount(levels))));
    }

    // ---------- estado salvo (strings binarias por no) ----------
    static String blankLevels() { return "0".repeat(NODES.size()); }
    static String blankToggles() { return "0".repeat(NODES.size()); }

    static String normalize(String raw, boolean toggles) {
        StringBuilder out = new StringBuilder(NODES.size());
        for (int i = 0; i < NODES.size(); i++) {
            char c = raw != null && i < raw.length() ? raw.charAt(i) : '0';
            out.append(c == '1' ? '1' : '0');
        }
        return out.toString();
    }

    public static boolean bought(String levels, int idx) {
        return levels != null && idx >= 0 && idx < levels.length()
                && levels.charAt(idx) == '1';
    }

    public static boolean toggleOf(String toggles, int idx) {
        return toggles != null && idx >= 0 && idx < toggles.length()
                && toggles.charAt(idx) == '1';
    }

    private static String withBit(String raw, int idx, boolean on) {
        char[] chars = normalize(raw, false).toCharArray();
        chars[idx] = on ? '1' : '0';
        return new String(chars);
    }

    // Migracao .90-.95: 41 nos com pips -> nos por nivel.
    private static final String[][] OLD_MAP = {
        {"paxel_efficiency","2"},{"paxel_silk","1"},{"paxel_fortune","1"},
        {"paxel_area","1"},{"paxel_vein","1"},{"paxel_autocollect","1"},
        {"paxel_devourer","1"},{"sword_edge","2"},{"sword_bleed","1"},
        {"sword_looting","1"},{"sword_sweep","3"},{"sword_hunger","1"},
        {"sword_execution","1"},{"mace_weight","1"},{"mace_shockwave","1"},
        {"mace_breach","5"},{"mace_density","5"},{"mace_quake","1"},
        {"mace_meteor","1"},{"shield_wall","1"},{"shield_thorns","1"},
        {"shield_reflect","1"},{"shield_tentacles","1"},{"shield_absolute","1"},
        {"bow_tension","2"},{"bow_double","1"},{"bow_pierce","3"},
        {"bow_hungry","1"},{"bow_rain","1"},{"bow_devourer","1"},
        {"elytra_light","1"},{"elytra_impulse","1"},{"elytra_rocket","1"},
        {"elytra_maneuver","1"},{"elytra_true_flight","1"},{"armor_skin","1"},
        {"armor_regen","1"},{"armor_thorns","1"},{"armor_cold","1"},
        {"armor_heart","2"},{"armor_immortal","1"}};
    private static final int[] OLD_MAX =
        {3,1,3,1,1,1,1,3,1,3,1,1,1,3,1,1,1,1,1,3,1,1,1,1,3,1,1,1,1,1,3,1,1,1,1,3,3,1,1,1,1};
    private static final int[] OLD_COST =
        {1,2,1,2,2,1,3,1,2,1,2,2,3,1,2,2,2,2,3,1,2,2,2,3,1,2,2,2,2,3,1,2,2,2,3,1,1,2,2,2,3};

    public record Migration(String levels, String toggles, int essence, int spent) {}

    /** Converte save antigo; niveis viram os primeiros nos da cadeia
     *  (com o multiplicador antigo: Eficiencia 3 antiga = VI nova),
     *  pontos livres viram essencia (20/ponto). */
    public static Migration migrateOld(String oldLevels, String oldToggles,
                                       int milestones) {
        char[] levels = blankLevels().toCharArray();
        char[] toggles = blankToggles().toCharArray();
        int spentPoints = 0;
        for (int i = 0; i < OLD_MAP.length; i++) {
            int lv = oldLevels != null && i < oldLevels.length()
                    && oldLevels.charAt(i) >= '0' && oldLevels.charAt(i) <= '9'
                    ? Math.min(oldLevels.charAt(i) - '0', OLD_MAX[i]) : 0;
            spentPoints += lv * OLD_COST[i];
            if (lv <= 0) continue;
            boolean on = oldToggles == null || i >= oldToggles.length()
                    || oldToggles.charAt(i) == '1';
            String base = OLD_MAP[i][0];
            int mult = Integer.parseInt(OLD_MAP[i][1]);
            // seq especificas: id exato; cadeias: base_1..base_(lv*mult)
            int exact = indexOf(base);
            if (exact >= 0 && mult == 1) {
                levels[exact] = '1'; toggles[exact] = on ? '1' : '0';
                // pre-requisitos da sequencia entram comprados ligados
                String pre = NODES.get(exact).prereq();
                while (pre != null) {
                    int pi = indexOf(pre);
                    levels[pi] = '1'; toggles[pi] = '1';
                    pre = NODES.get(pi).prereq();
                }
            } else {
                for (int k = 1; k <= lv * mult; k++) {
                    int idx = indexOf(base + "_" + k);
                    if (idx >= 0) { levels[idx] = '1'; toggles[idx] = on ? '1' : '0'; }
                }
            }
        }
        int earned = 0;
        if ((milestones & 1) != 0) earned += 4;
        if ((milestones & 2) != 0) earned += 6;
        if ((milestones & 4) != 0) earned += 6;
        if ((milestones & 8) != 0) earned += 4;
        if ((milestones & 16) != 0) earned += 8;
        int free = Math.max(0, earned - spentPoints);
        return new Migration(new String(levels), new String(toggles),
                free * 20, boughtCount(new String(levels)) * 30);
    }

    // ---------- leitura p/ efeitos ----------
    /** Nivel efetivo de uma cadeia: maior nivel comprado e ligado. */
    static int activeLevel(SymbioteState s, String base) {
        if (!s.bonded() || s.strain != STRAIN_BLACK) return 0;
        int best = 0;
        for (int i = 0; i < NODES.size(); i++) {
            Node n = NODES.get(i);
            if (n.id().startsWith(base + "_") && bought(s.skillLevels, i)
                    && toggleOf(s.skillToggles, i))
                best = Math.max(best, n.level());
        }
        return best;
    }

    /** Skill especifica (ou qualquer nivel da cadeia) valendo agora.
     *  Capstone pede fome > 50, igual v001. */
    static boolean active(SymbioteState s, String id) {
        if (!s.bonded() || s.strain != STRAIN_BLACK) return false;
        int idx = indexOf(id);
        if (idx >= 0) {
            if (!bought(s.skillLevels, idx) || !toggleOf(s.skillToggles, idx))
                return false;
            return !NODES.get(idx).capstone() || s.hunger > 50;
        }
        return activeLevel(s, id) > 0;
    }

    static boolean branchComplete(String levels, int branch) {
        boolean any = false;
        for (int i = 0; i < NODES.size(); i++) {
            Node n = NODES.get(i);
            if (n.branch() != branch || n.capstone()) continue;
            any = true;
            if (!bought(levels, i)) return false;
        }
        return any;
    }

    static int branchesComplete(String levels, int tree) {
        java.util.Set<Integer> branches = new java.util.HashSet<>();
        for (Node n : NODES)
            if (n.tree() == tree && !n.capstone()) branches.add(n.branch());
        int done = 0;
        for (int b : branches) if (branchComplete(levels, b)) done++;
        return done;
    }

    // ---------- acoes do menu X (servidor valida tudo) ----------
    static void handle(ServerPlayer p, String action) {
        SymbioteState s = get(p);
        if (!s.bonded() || s.strain != STRAIN_BLACK) {
            msg(p, "§cSkills são do simbionte Preto vinculado.");
            return;
        }
        if (action.equals("skill:boost")) { SymbioteSkillEffects.boost(p); return; }
        if (action.equals("skill:reset")) {
            int refund = (int) Math.round(s.essenceSpent * 0.8);
            s.essence += refund;
            s.essenceSpent = 0;
            s.skillLevels = blankLevels();
            s.skillToggles = blankToggles();
            set(p, s); SymbioteWeapons.reconcile(p); syncNow(p, s);
            voice(p, "A essência volta quase toda. A gente escolhe de novo.");
            return;
        }
        if (action.startsWith("skill:instant:")) {
            int tool = action.charAt(action.length() - 1) - '0';
            if (tool < 0 || tool > 3) return;
            char[] bits = (s.instantMine + "1111").substring(0, 4).toCharArray();
            bits[tool] = bits[tool] == '1' ? '0' : '1';
            s.instantMine = new String(bits);
            set(p, s); syncNow(p, s);
            String[] names = {"picareta", "machado", "pá", "enxada"};
            msg(p, "§5Instant mine (" + names[tool] + ") §7"
                    + (bits[tool] == '1' ? "ligado" : "desligado") + ".");
            return;
        }
        // fabric.99: ON/OFF da fileira inteira num clique (pedido do
        // Davi: Fire Aspect tinha 5 selos p/ desligar um por um).
        // Se algum no comprado da ramificacao esta ligado, desliga
        // todos; se todos comprados estao desligados, liga todos.
        // ON/OFF individual continua existindo no selo de cada no.
        if (action.startsWith("skill:branch:")) {
            int branch;
            try {
                branch = Integer.parseInt(
                        action.substring("skill:branch:".length()));
            } catch (NumberFormatException e) { return; }
            boolean anyBought = false, anyOn = false;
            String branchName = null;
            for (int i = 0; i < NODES.size(); i++) {
                Node n = NODES.get(i);
                if (n.branch() != branch || n.capstone()) continue;
                branchName = n.branchName();
                if (bought(s.skillLevels, i)) {
                    anyBought = true;
                    if (toggleOf(s.skillToggles, i)) anyOn = true;
                }
            }
            if (!anyBought) {
                msg(p, "§cCompra uma skill da fileira antes de ligar/desligar.");
                return;
            }
            boolean on = !anyOn;
            String firstId = null;
            for (int i = 0; i < NODES.size(); i++) {
                Node n = NODES.get(i);
                if (n.branch() != branch || n.capstone()) continue;
                if (bought(s.skillLevels, i)) {
                    s.skillToggles = withBit(s.skillToggles, i, on);
                    if (firstId == null) firstId = n.id();
                }
            }
            if (on && firstId != null) excludeConflict(s, firstId);
            set(p, s); SymbioteWeapons.reconcile(p); syncNow(p, s);
            msg(p, "§5Fileira " + branchName + " §7"
                    + (on ? "ligada" : "desligada") + " inteira.");
            return;
        }
        boolean unlock = action.startsWith("skill:unlock:");
        boolean toggle = action.startsWith("skill:toggle:");
        if (!unlock && !toggle) return;
        String id = action.substring(action.lastIndexOf(':') + 1);
        int idx = indexOf(id);
        if (idx < 0) return;
        Node node = NODES.get(idx);
        if (toggle) {
            if (!bought(s.skillLevels, idx)) {
                msg(p, "§cCompra a skill antes de ligar/desligar.");
                return;
            }
            boolean on = !toggleOf(s.skillToggles, idx);
            s.skillToggles = withBit(s.skillToggles, idx, on);
            if (on) excludeConflict(s, id);
            set(p, s); SymbioteWeapons.reconcile(p); syncNow(p, s);
            msg(p, "§5" + node.name() + " §7" + (on ? "ligada" : "desligada") + ".");
            return;
        }
        if (bought(s.skillLevels, idx)) { msg(p, "§c" + node.name() + " já comprada."); return; }
        if (s.stage() < TREE_STAGE[node.tree()]) {
            msg(p, "§c" + node.name() + " exige estágio " + TREE_STAGE[node.tree()] + ".");
            return;
        }
        if (s.dna() < node.reqDna()) {
            msg(p, "§c" + node.name() + " exige DNA " + node.reqDna()
                    + " (atual " + s.dna() + ").");
            return;
        }
        if (node.prereq() != null && !bought(s.skillLevels, indexOf(node.prereq()))) {
            msg(p, "§cCompra " + NODES.get(indexOf(node.prereq())).name() + " antes.");
            return;
        }
        if (node.capstone() && branchesComplete(s.skillLevels, node.tree()) < 2) {
            msg(p, "§c" + node.name() + " exige fechar 2 ramificações da árvore.");
            return;
        }
        int cost = costOf(node, s.skillLevels);
        if (s.essence < cost) {
            msg(p, "§cEssência insuficiente: " + s.essence + ", custa " + cost
                    + ". Mata mob mais forte pra ganhar mais.");
            return;
        }
        s.essence -= cost;
        s.essenceSpent += cost;
        s.skillLevels = withBit(s.skillLevels, idx, true);
        s.skillToggles = withBit(s.skillToggles, idx, true);
        excludeConflict(s, id);
        set(p, s); SymbioteWeapons.reconcile(p); syncNow(p, s);
        voice(p, node.name() + " agora é nossa.");
        particles(p, 30);
    }

    /** Conflitos igual encantamento vanilla: Toque Suave x Fortuna,
     *  Flagelo x Perdição. Ligar um desliga o outro (todos os niveis). */
    private static void excludeConflict(SymbioteState s, String id) {
        String[][] pairs = {{"paxel_silk", "paxel_fortune"},
                            {"sword_smite", "sword_bane"}};
        for (String[] pair : pairs) {
            String other = id.equals(pair[0]) || id.startsWith(pair[0] + "_")
                    ? pair[1]
                    : id.equals(pair[1]) || id.startsWith(pair[1] + "_")
                    ? pair[0] : null;
            if (other == null) continue;
            for (int i = 0; i < NODES.size(); i++)
                if (NODES.get(i).id().equals(other)
                        || NODES.get(i).id().startsWith(other + "_"))
                    s.skillToggles = withBit(s.skillToggles, i, false);
        }
    }

    // ---------- encantamentos vivos nas armas virtuais ----------
    static void applyEnchantments(ServerPlayer p, ItemStack stack, int morph) {
        SymbioteState s = get(p);
        ItemEnchantments.Mutable ench = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        switch (morph) {
            case 1 -> {
                int eff = activeLevel(s, "paxel_efficiency");
                if (eff > 0) ench.set(holder(p, Enchantments.EFFICIENCY), eff);
                if (active(s, "paxel_silk")) ench.set(holder(p, Enchantments.SILK_TOUCH), 1);
                int fort = activeLevel(s, "paxel_fortune");
                if (fort > 0 && !active(s, "paxel_silk"))
                    ench.set(holder(p, Enchantments.FORTUNE), fort);
            }
            case 2 -> {
                setIf(ench, p, Enchantments.SHARPNESS, activeLevel(s, "sword_edge"));
                setIf(ench, p, Enchantments.LOOTING, activeLevel(s, "sword_looting"));
                setIf(ench, p, Enchantments.SWEEPING_EDGE, activeLevel(s, "sword_sweep"));
                setIf(ench, p, Enchantments.KNOCKBACK, activeLevel(s, "sword_knockback"));
                setIf(ench, p, Enchantments.FIRE_ASPECT, activeLevel(s, "sword_fire"));
                setIf(ench, p, Enchantments.SMITE, activeLevel(s, "sword_smite"));
                setIf(ench, p, Enchantments.BANE_OF_ARTHROPODS, activeLevel(s, "sword_bane"));
            }
            case 3 -> {
                setIf(ench, p, Enchantments.BREACH, activeLevel(s, "mace_breach"));
                setIf(ench, p, Enchantments.DENSITY, activeLevel(s, "mace_density"));
                setIf(ench, p, Enchantments.WIND_BURST, activeLevel(s, "mace_wind"));
            }
            case 5 -> {
                setIf(ench, p, Enchantments.POWER, activeLevel(s, "bow_tension"));
                setIf(ench, p, Enchantments.PUNCH, activeLevel(s, "bow_punch"));
                setIf(ench, p, Enchantments.FLAME, activeLevel(s, "bow_flame"));
                setIf(ench, p, Enchantments.PIERCING, activeLevel(s, "bow_pierce"));
            }
            default -> { }
        }
        ItemEnchantments built = ench.toImmutable();
        if (built.isEmpty()) stack.remove(DataComponents.ENCHANTMENTS);
        else stack.set(DataComponents.ENCHANTMENTS, built);
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
        stack.set(DataComponents.TOOLTIP_DISPLAY,
                net.minecraft.world.item.component.TooltipDisplay.DEFAULT
                        .withHidden(DataComponents.ENCHANTMENTS, true));
    }

    private static void setIf(ItemEnchantments.Mutable ench, ServerPlayer p,
                              ResourceKey<Enchantment> key, int level) {
        if (level > 0) ench.set(holder(p, key), level);
    }

    static void applyShieldComponent(ServerPlayer p, ItemStack stack) {
        SymbioteState s = get(p);
        int wall = active(s, "shield_wall3") ? 3 : active(s, "shield_wall2") ? 2
                : active(s, "shield_wall") ? 1 : 0;
        boolean tentacles = active(s, "shield_tentacles");
        float delay = Math.max(0.05f, 0.25f - wall * 0.06f);
        float disableScale = Math.max(0.2f, 1.0f - wall * 0.25f);
        float angle = tentacles ? 180.0f : 90.0f + wall * 15.0f;
        stack.set(DataComponents.BLOCKS_ATTACKS,
                new net.minecraft.world.item.component.BlocksAttacks(
                        delay, disableScale,
                        java.util.List.of(new net.minecraft.world.item.component
                                .BlocksAttacks.DamageReduction(
                                angle, java.util.Optional.empty(), 0.0f, 1.0f)),
                        new net.minecraft.world.item.component.BlocksAttacks
                                .ItemDamageFunction(3.0f, 1.0f, 1.0f),
                        java.util.Optional.of(p.level().registryAccess()
                                .lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                                .getOrThrow(net.minecraft.tags.DamageTypeTags.BYPASSES_SHIELD)),
                        java.util.Optional.of(net.minecraft.sounds.SoundEvents.SHIELD_BLOCK),
                        java.util.Optional.of(net.minecraft.sounds.SoundEvents.SHIELD_BREAK)));
    }

    private static Holder<Enchantment> holder(ServerPlayer p, ResourceKey<Enchantment> key) {
        return p.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(key);
    }
}
