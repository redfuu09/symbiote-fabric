package com.redfu.symbiote.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Etapa 4: leitura do estado sincronizado no cliente + desenho próprio
 * (painéis/barras por código, sem texturas copiadas) compartilhado entre
 * HUD, tela de status, config e menu radial.
 */
public final class SymbioteUiState {
    int strain = -1, bond, hunger = 70, trust = 50, mood;
    public boolean armor;
    int aggression = 50, curiosity = 50, jealousy = 30, protectiveness = 50;
    int instability, kills, feeds, deaths, directive;
    boolean arms;
    int morph, graftArm, graftClaw, graftPlate, molts;
    String[] armSlots = {"-", "-", "-", "-"};
    String[] equippedAbilities = {"", ""};
    boolean horror; int mantle, scenes; boolean cling;
    boolean shield; boolean elytra; // ficha5: liga/desliga proprio (encode idx55)
    boolean frenzyActive, roarActive;
    // fabric.79 (fatia B): campos NOVOS no fim do encode, apos o
    // shield (idx55). Parse tolerante: estado antigo sem eles nao
    // quebra (defaults abaixo). Formato esperado da fatia server:
    //   idx56 frenzyRemainTicks  int, ticks restantes de furia
    //                            (0 = sem furia; total novo 60s=1200)
    //   idx57 frenzyTotalTicks   int, duracao total da furia
    //   idx58 cocoonX            int, bloco X do casulo de morte
    //   idx59 cocoonY            int, bloco Y do casulo
    //   idx60 cocoonZ            int, bloco Z do casulo
    //   idx61 cocoonDim          string id da dimensao, ex.
    //                            "minecraft:overworld"; vazio = sem
    //                            casulo (sentido desligado)
    //   idx62 cocoonDna          int 0..100, DNA guardado no casulo
    //                            (forca do sentido; -1 = desconhecido)
    // O server deve preencher 58-62 no estado DESVINCULADO pos-morte
    // (strain=-1) enquanto o casulo existir, e limpar (dim vazia)
    // ao recuperar/destruir. 56/57 podem ir em todo sync; o client
    // interpola o restante pelo relogio entre syncs, entao nao
    // precisa sincronizar a cada tick -- mas 56 deve ser recalculado
    // (frenzyUntil - tickAtual) a cada encode, nunca valor velho.
    int frenzyRemainTicks = -1, frenzyTotalTicks = 0;
    boolean hasCocoon;
    int cocoonX, cocoonY, cocoonZ, cocoonDna = -1;
    String cocoonDim = "";
    // Interpolacao do restante de furia + fallback sem idx56/57:
    // conta 60s a partir da primeira observacao da furia ativa.
    private static String lastEncoded;
    private static long lastEncodedAt;
    private static long frenzyFirstSeenAt;
    private static final int FURY_FALLBACK_TOTAL_TICKS = 1200; // 60s
    int adaptation, stageLevel = 1, adaptFeeds, adaptConsumes;
    // fabric.90 idx65-68 skill trees; fabric.96: niveis/toggles sao
    // strings binarias um char por no do catalogo v003 (~238 nos),
    // idx69 essencia livre, idx70 essencia gasta (reset volta 80%),
    // idx71 instant mine por funcao da paxel (picareta/machado/pa/
    // enxada, '1' = quebra instantanea ligada). Parse tolerante:
    // estado antigo sem os campos cai nos defaults.
    String skillLevels = "", skillToggles = "";
    int skillMilestones;
    int essence, essenceSpent;
    String instantMine = "1111";

    boolean instantOn(int tool) {
        return tool < 0 || tool >= instantMine.length()
                || instantMine.charAt(tool) == '1';
    }

    static final String[] STRAIN_KEYS = {"shadow", "guardian", "predator", "royal", "sculk", "black"};
    /** Cor de acento por linhagem (preto padrão = branco sobre preto). */
    static final int[] STRAIN_COLORS = {0xFFB388FF, 0xFF4FD8C4, 0xFFFF5252, 0xFFFFCD3C, 0xFF4FE3FF, 0xFFFFFFFF};
    static final String[] ROMAN = {"0", "I", "II", "III", "IV"};

    boolean bonded() { return strain >= 0 && strain < STRAIN_KEYS.length; }
    int stage() { return Math.max(1, Math.min(4, stageLevel)); }
    /** ficha1: 0 normal 76-100, 1 bravo 51-75, 2 muito bravo 0-50. */
    int hungerBand() { return hunger >= 76 ? 0 : hunger >= 51 ? 1 : 2; }
    /** Escudo ligado; morph==4 = compatibilidade com estado antigo. */
    boolean shieldOn() { return shield || morph == 4; }
    int accent() { return bonded() ? STRAIN_COLORS[strain] : 0xFFFFFFFF; }

    public static SymbioteUiState parse(String encoded) {
        SymbioteUiState s = new SymbioteUiState();
        if (encoded == null || encoded.isBlank()) return s;
        // fabric.79: marca quando o estado sincronizado mudou, p/
        // interpolar o restante da furia entre syncs.
        if (!encoded.equals(lastEncoded)) {
            lastEncoded = encoded;
            lastEncodedAt = System.currentTimeMillis();
        }
        try {
            if (encoded.contains(";")) {
                String[] p = encoded.split(";");
                s.strain = num(p, 1); s.bond = num(p, 2); s.hunger = num(p, 3); s.trust = num(p, 4);
                s.armor = num(p, 5) == 1;
                s.mood = num(p, 7); s.aggression = num(p, 8); s.curiosity = num(p, 9);
                s.jealousy = num(p, 10); s.protectiveness = num(p, 11); s.instability = num(p, 12);
                s.kills = num(p, 13); s.feeds = num(p, 14); s.deaths = num(p, 15);
                if (p.length > 17) s.directive = num(p, 17);
                if (p.length > 18) s.arms = num(p, 18) == 1;
                if (p.length > 19) s.morph = num(p, 19);
                if (p.length > 20) s.graftArm = num(p, 20);
                if (p.length > 21) s.graftClaw = num(p, 21);
                if (p.length > 22) s.graftPlate = num(p, 22);
                if (p.length > 23) s.molts = num(p, 23);
                if (p.length > 24) {
                    String[] slots = p[24].split("\\|", -1);
                    for (int i = 0; i < 4 && i < slots.length; i++)
                        s.armSlots[i] = slots[i].isBlank() ? "-" : slots[i];
                }
                if (p.length > 38) s.horror = num(p, 38) == 1;
                if (p.length > 39) s.mantle = num(p, 39);
                if (p.length > 40) s.scenes = num(p, 40);
                if (p.length > 33) s.cling = num(p, 33) == 1;
                if (p.length > 41) s.equippedAbilities[0] = p[41];
                if (p.length > 42) s.equippedAbilities[1] = p[42];
                if (p.length > 43) s.frenzyActive = num(p, 43) == 1;
                if (p.length > 44) s.roarActive = num(p, 44) == 1;
                if (p.length > 48) { s.adaptation = num(p,45); s.stageLevel = num(p,46); s.adaptFeeds = num(p,47); s.adaptConsumes = num(p,48); }
                if (p.length > 55) s.shield = num(p, 55) == 1;
                else if (s.bonded()) { s.stageLevel = s.bond >= 300 ? 3 : 1; s.adaptation = s.bond >= 300 ? 360 : Math.min(119, s.bond); }
                // fabric.79: campos novos, parse defensivo um a um
                // (campo vazio/lixo nao derruba o estado inteiro).
                s.frenzyRemainTicks = numSafe(p, 56, -1);
                s.frenzyTotalTicks = numSafe(p, 57, 0);
                s.cocoonX = numSafe(p, 58, 0);
                s.cocoonY = numSafe(p, 59, 0);
                s.cocoonZ = numSafe(p, 60, 0);
                if (p.length > 61) s.cocoonDim = p[61].trim();
                s.cocoonDna = numSafe(p, 62, -1);
                s.hasCocoon = !s.cocoonDim.isEmpty();
                s.elytra = numSafe(p, 63, 0) == 1;
                if (p.length > 66) s.skillLevels = p[66].trim();
                if (p.length > 67) s.skillToggles = p[67].trim();
                s.skillMilestones = numSafe(p, 68, 0);
                s.essence = numSafe(p, 69, 0);
                s.essenceSpent = numSafe(p, 70, 0);
                if (p.length > 71 && !p[71].isBlank())
                    s.instantMine = (p[71].trim() + "1111").substring(0, 4);
            } else {
                String[] p = encoded.split(",");
                s.strain = num(p, 0); s.bond = num(p, 1); s.hunger = num(p, 2); s.trust = num(p, 3);
                s.armor = num(p, 4) == 1;
            }
        } catch (Exception ignored) {}
        return s;
    }

    private static int num(String[] p, int i) {
        return i < p.length ? Integer.parseInt(p[i]) : 0;
    }

    private static int numSafe(String[] p, int i, int fallback) {
        if (i >= p.length || p[i].isBlank()) return fallback;
        try { return Integer.parseInt(p[i].trim()); }
        catch (NumberFormatException e) { return fallback; }
    }

    /** Ticks restantes de furia estimados agora (-1 = desconhecido).
     *  Com idx56: desconta o tempo desde o ultimo sync. Sem idx56
     *  (server antigo): conta 60s da primeira observacao ativa --
     *  aproximacao documentada, some quando a fatia server preencher. */
    int furyRemainTicksNow() {
        if (!frenzyActive) { frenzyFirstSeenAt = 0; return -1; }
        long now = System.currentTimeMillis();
        if (frenzyRemainTicks >= 0) {
            long elapsedTicks = Math.max(0, now - lastEncodedAt) / 50;
            return (int) Math.max(0, frenzyRemainTicks - elapsedTicks);
        }
        if (frenzyFirstSeenAt == 0) frenzyFirstSeenAt = now;
        long elapsedTicks = Math.max(0, now - frenzyFirstSeenAt) / 50;
        return (int) Math.max(0, FURY_FALLBACK_TOTAL_TICKS - elapsedTicks);
    }

    /** Fracao restante da furia 0..1, ou -1 sem furia ativa. */
    double furyFraction() {
        int remain = furyRemainTicksNow();
        if (remain < 0) return -1;
        int total = frenzyTotalTicks > 0 ? frenzyTotalTicks
                : FURY_FALLBACK_TOTAL_TICKS;
        return Math.max(0, Math.min(1, remain / (double) total));
    }

    // ---------- desenho próprio ----------

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int accent) {
        // fabric.15: textura GUI própria como fundo do painel (HUD e telas)
        g.blit(RenderPipelines.GUI_TEXTURED,
                Identifier.fromNamespaceAndPath("symbiote", "textures/gui/panel_background.png"),
                x, y, 0f, 0f, w, h, 64, 64, 64, 64);
        g.fill(x, y, x + w, y + h, 0x660A0E18);
        g.outline(x, y, w, h, 0xFF3A4560);
        g.fill(x, y, x + w, y + 2, accent);
    }

    /** Barra segmentada (10 blocos) como na prévia aprovada. */
    static void segmentedBar(GuiGraphicsExtractor g, int x, int y, int w, int h, double frac, int color) {
        int segments = 10, gap = 1;
        int segW = Math.max(2, (w - gap * (segments - 1)) / segments);
        double filled = Math.max(0, Math.min(1, frac)) * segments;
        for (int i = 0; i < segments; i++) {
            int sx = x + i * (segW + gap);
            g.fill(sx, y, sx + segW, y + h, 0xFF232A3D);
            if (i < Math.floor(filled)) {
                g.fill(sx, y, sx + segW, y + h, color);
            } else if (i == (int) Math.floor(filled) && filled % 1 > 0) {
                g.fill(sx, y, sx + Math.max(1, (int) (segW * (filled % 1))), y + h, color);
            }
        }
    }

    /**
     * fabric.79: barra de DNA personalizada aprovada (projeto
     * barra-dna-2026-12-17/PROJETO-barra-dna-v001.md), desenhada
     * proceduralmente com fills -- nao ha sprite final. Mesmo tema
     * da fome v004: capsula de gosma preta, dentes molares brancos
     * em cima/embaixo, tentaculos enrolados nas pontas, veias
     * roxas pulsando; preenchimento CONTINUO roxo/violeta com
     * helice dupla brilhante ondulando dentro da parte cheia,
     * parte vazia = gosma escura. Marcos 55/70 = entalhe claro no
     * topo; 100 = brilho forte + tentaculos levantados.
     */
    static void dnaBar(GuiGraphicsExtractor g, int x, int y, int w, int h, int dna) {
        int value = Math.max(0, Math.min(100, dna));
        long now = System.currentTimeMillis();
        double pulse = 0.5 + 0.5 * Math.sin(now / 320.0);
        int cy = y + h / 2;
        // capsula de gosma (cantos cortados = arredondado pixel)
        g.fill(x + 3, y, x + w - 3, y + h, 0xFF05070C);
        g.fill(x, y + 3, x + w, y + h - 3, 0xFF05070C);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFF2A1B3D);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0xFF1B1229);
        // trilho interno: gosma escura na parte vazia
        int ix = x + 4, iw = w - 8, iy = y + 3, ih = h - 6;
        g.fill(ix, iy, ix + iw, iy + ih, 0xFF140E20);
        // preenchimento continuo violeta (gradiente por linhas)
        int fillW = Math.round(iw * value / 100f);
        int[] grad = {0xFFCE93FF, 0xFFB388FF, 0xFF8E5BD6, 0xFF6A3FB0, 0xFF4A2A80};
        for (int row = 0; row < ih && fillW > 0; row++) {
            int c = grad[Math.min(grad.length - 1, row * grad.length / Math.max(1, ih))];
            g.fill(ix, iy + row, ix + fillW, iy + row + 1, c);
        }
        // helice dupla ondulando dentro da parte cheia + degraus
        double amp = Math.max(1.5, ih / 2.0 - 1.5);
        double phase = now / 420.0;
        for (int px = 1; px < fillW - 1; px += 2) {
            double a = px * 0.32 - phase;
            int y1 = cy + (int) Math.round(Math.sin(a) * amp);
            int y2 = cy + (int) Math.round(Math.sin(a + Math.PI) * amp);
            if (px % 8 == 1) // degrau da helice
                g.fill(ix + px, Math.min(y1, y2), ix + px + 1,
                        Math.max(y1, y2) + 1, 0x66E9D5FF);
            g.fill(ix + px, y1, ix + px + 2, y1 + 2, 0xFFF3E8FF);
            g.fill(ix + px, y2, ix + px + 2, y2 + 2, 0xFFFF8AE2);
        }
        // brilhinhos deterministas na parte cheia
        for (int i = 0; i < fillW / 9; i++) {
            int sx = ix + (i * 37 + (int) (now / 700) * 13) % Math.max(1, fillW);
            int sy = iy + 1 + (i * 5) % Math.max(1, ih - 2);
            g.fill(sx, sy, sx + 1, sy + 1, 0xCCFFFFFF);
        }
        // ponta incandescente do preenchimento
        if (fillW > 0 && value < 100)
            g.fill(ix + fillW - 1, iy, ix + fillW, iy + ih,
                    (int) (140 + 90 * pulse) << 24 | 0xE9D5FF);
        // dentes molares brancos em cima e embaixo (sobre a capsula)
        for (int tx = x + 9; tx < x + w - 9; tx += 11) {
            g.fill(tx, y + 1, tx + 5, y + 4, 0xFFF5F2E8);
            g.fill(tx + 1, y + 4, tx + 2, y + 5, 0xFFF5F2E8);
            g.fill(tx + 3, y + 4, tx + 4, y + 5, 0xFFF5F2E8);
            g.fill(tx, y + h - 4, tx + 5, y + h - 1, 0xFFE8E2D2);
            g.fill(tx + 1, y + h - 5, tx + 2, y + h - 4, 0xFFE8E2D2);
            g.fill(tx + 3, y + h - 5, tx + 4, y + h - 4, 0xFFE8E2D2);
        }
        // marcos 55 (E2) e 70 (E3): entalhe claro no topo
        for (int mark : new int[]{55, 70}) {
            int mx = ix + Math.round(iw * mark / 100f);
            g.fill(mx, y, mx + 1, y + 3, 0xFFFFFFFF);
        }
        // tentaculos enrolados nas pontas, veia roxa pulsando;
        // em 100 levantam e a capsula brilha mais forte
        int lift = value >= 100 ? 3 : 0;
        int bob = (int) Math.round(Math.sin(now / 260.0) * 1.2);
        int vein = (int) (120 + 110 * pulse) << 24 | 0xB388FF;
        for (int side = 0; side < 2; side++) {
            int bx = side == 0 ? x + 2 : x + w - 3;
            int dir = side == 0 ? 1 : -1;
            for (int i = 0; i < 5; i++) {
                int px = bx + dir * (i % 3);
                int py = cy - lift + bob + (i < 3 ? i - 1 : 3 - i) * 2;
                g.fill(px - 1, py - 1, px + 2, py + 2, 0xFF05070C);
                g.fill(px, py, px + 1, py + 1, vein);
            }
        }
        if (value >= 100)
            g.outline(x + 1, y, w - 2, h,
                    (int) (90 + 90 * pulse) << 24 | 0xB388FF);
    }

    /** Diamante de estágio (losango desenhado linha a linha). */
    static void diamond(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    static void pip(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        diamond(g, cx, cy, r, color);
    }

    static void label(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        g.text(font, text, x, y, color, true);
    }
}
