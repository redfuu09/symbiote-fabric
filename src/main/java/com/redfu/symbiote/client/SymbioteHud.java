package com.redfu.symbiote.client;

import com.redfu.symbiote.config.SymbioteConfig;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;

/**
 * Etapa 4: HUD gráfica própria (substitui o aviso em actionbar).
 * Painel com linhagem/estágio (diamantes), barra de fome segmentada na cor
 * da linhagem, pips de humor, placa de legenda da voz e vinheta de controle
 * quando a armadura viva está ativa / humor hostil / fome crítica.
 * Preto padrão é a variante principal, como na prévia aprovada.
 */
public final class SymbioteHud implements HudElement {
    @Override
    public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.getDebugOverlay().showDebugScreen()) return;
        SymbioteConfig cfg = SymbioteConfig.INSTANCE;
        SymbioteUiState s = SymbioteUiState.parse(SymbioteClient.lastState);
        if (!s.bonded()) {
            // fabric.79: renasceu sem simbionte -- sentido pelo DNA
            // aponta o casulo ate recuperar (some ao vincular).
            if (s.hasCocoon) cocoonSense(g, mc, s);
            return;
        }

        // Sem barra de reserva: a fileira extra de 10 coxinhas
        // vazias lia a reserva neutralizada (sempre 0) e duplicava
        // a fome vanilla. Fica so a barra simbiose v004, sem numero.
        int subtitleAnchorY = g.guiHeight() - 49;
        if (mc.player.isEyeInFluid(FluidTags.WATER) || mc.player.getAirSupply() < mc.player.getMaxAirSupply())
            subtitleAnchorY -= 10;
        hungerBar(g, mc, s, cfg);
        // fabric.95: coracoes desenhados no elemento HEALTH_BAR
        // substituido (SymbioteClient), nao mais por cima do vanilla.
        if (cfg.hudVignette) vignette(g, s, cfg);
        if (cfg.hudSubtitle) subtitle(g, mc, s, subtitleAnchorY);
    }

    private void hungerBar(GuiGraphicsExtractor g, Minecraft mc, SymbioteUiState s, SymbioteConfig cfg) {
        // ficha4 v004: boca 81x11 (largura dos 10 coracoes) grudada
        // sobre a vida, sempre visivel com simbionte (transformado e
        // destransformado); criativo: sozinha no lugar da vida.
        // SEM numero: leitura so pelo preenchimento/comportamento.
        // Preenchimento CONTINUO: sprite do estado recortado na
        // largura exata da fome sobre o sprite vazio (21% != 25%).
        boolean creative = mc.player.isCreative();
        int w = 81, h = 11;
        int x = g.guiWidth() / 2 - 91;
        int y = creative ? g.guiHeight() - 39 : g.guiHeight() - 39 - h - 1;
        // fabric.76 (print do Davi): coracoes amarelos de absorcao
        // ocupam a fileira logo acima da vida, exatamente onde a
        // barra de fome grudava -- absorcao sobrescrevia a fome.
        // Com absorcao, a fome sobe uma fileira (10px) e a pilha
        // fica armadura > fome > absorcao > vida, tudo visivel.
        // A armadura acompanha em SymbioteClient (shift -22).
        // fabric.95: layout fixo -- vida 1 fileira, extra simbionte
        // 1 fileira acima (comprimidos xN), fome acima do extra.
        // A altura nunca cresce com HP alto.
        if (!creative && extraRowVisible(mc, s)) y -= 10;
        // fabric.79: slots Batidao/Puxao sairam da HUD (specialSlots
        // removido); furia fundida na mesma placa da fome v004.
        drawHungerBar(g, x, y, w, h, s.hunger, s.furyFraction());
    }

    /**
     * Barra de fome simbiose v004 em qualquer tamanho (HUD 81x11 e
     * painel do menu X reusam a MESMA barra, fabric.78).
     *
     * fabric.78 (bug 85/100 x barra): antes o sprite era o do ESTADO
     * mais proximo (85 desenhava o sprite 075, carne so ate 75% da
     * largura) recortado em fillW=85% -- dupla fracao, a carne
     * terminava em 75% com fome 85. Agora o preenchimento e sempre
     * o sprite 100 recortado no % real (carne termina exatamente
     * na fome). A lingua dos estados famintos (<=50) entra por cima
     * com o sprite do estado recortado no MESMO fillW: nesses
     * estados a carne do sprite vai alem do recorte, entao a borda
     * continua no % exato e a lingua aparece. Pulso <=30 e tremor
     * <=15 preservados.
     */
    static void drawHungerBar(GuiGraphicsExtractor g, int x, int y,
                              int w, int h, int hunger) {
        drawHungerBar(g, x, y, w, h, hunger, -1);
    }

    /** Idem, com canal de furia fundido (furyFrac 0..1 restante;
     *  -1 = sem furia, placa volta ao formato v004 puro). */
    static void drawHungerBar(GuiGraphicsExtractor g, int x, int y,
                              int w, int h, int hunger, double furyFrac) {
        int value = Math.max(0, Math.min(100, hunger));
        long now = System.currentTimeMillis();
        // mastiga mais rapido faminto; tremor no critico (<=15).
        long frameMs = value <= 15 ? 45 : value <= 30 ? 60
                : value <= 50 ? 75 : 95;
        int frame = (int) ((now / frameMs) % 28);
        int shake = value <= 15
                ? (int) Math.round(Math.sin(now / 35.0) * 1.5) : 0;
        // fundo vazio (boca oca) + carne do sprite 100 no % exato
        blitBar(g, "000", x + shake, y, frame, w, h, w);
        int fillW = Math.round(w * value / 100f);
        if (fillW > 0) {
            blitBar(g, "100", x + shake, y, frame, w, h, fillW);
            // lingua do estado faminto por cima, mesmo recorte
            if (value <= 50) {
                String state = value > 30 ? "050"
                        : value > 15 ? "030" : "015";
                blitBar(g, state, x + shake, y, frame, w, h, fillW);
            }
        }
        // pulso vermelho <=30 por cima da boca
        if (value <= 30 && value > 0) {
            int a = (int) (55 + 55 * Math.sin(now / 160.0));
            g.fill(x + shake, y, x + shake + w, y + h, (a << 24) | 0xFF2020);
        }
        if (furyFrac >= 0) drawFuryChannel(g, x + shake, y, w, h, furyFrac, now);
    }

    /**
     * fabric.79: barra de furia fundida v004 aprovada
     * (barra-furia-2026-12-17/PROJETO-barra-furia-fundida-v004.md).
     * Fome v004 intocada embaixo; canal fino de fogo menorzinho em
     * cima, fundido na mesma placa de gosma (so estende ~3px acima
     * da boca p/ nao cobrir a fileira de armadura), so com furia
     * ativa, esvaziando continuamente com o tempo restante.
     * Fogo: topo amarelo/laranja tremulando, meio vermelho vivo,
     * base vermelho fundo, faiscas e ponta incandescente.
     */
    private static void drawFuryChannel(GuiGraphicsExtractor g, int x, int y,
                                        int w, int h, double frac, long now) {
        int channelH = Math.max(3, h / 4);          // HUD 3px, menu 5px
        int plateH = channelH + 2;
        int plateY = y - plateH + 2;                // funde 2px na boca
        // placa de gosma expandida (mesmo orgao, nao barra solta)
        g.fill(x + 2, plateY, x + w - 2, plateY + plateH, 0xFF05070C);
        g.fill(x, plateY + 1, x + w, plateY + plateH - 1, 0xFF05070C);
        g.fill(x + 2, plateY, x + w - 2, plateY + 1, 0xFF3A1410);
        // canal interno: brasa apagada onde ja esvaziou
        int ix = x + 3, iw = w - 6, iy = plateY + 1;
        g.fill(ix, iy, ix + iw, iy + channelH, 0xFF2A0806);
        int fillW = (int) Math.round(iw * Math.max(0, Math.min(1, frac)));
        int frame = (int) ((now / 70) % 28);
        for (int i = 0; i < fillW; i++) {
            int flicker = (i * 7 + frame * 3) % 5;
            for (int row = 0; row < channelH; row++) {
                int c = row == 0
                        ? (flicker == 0 || flicker == 3 ? 0xFFFFD640 : 0xFFFF7A18)
                        : row == channelH - 1 ? 0xFF800C08 : 0xFFE22412;
                if (i % 8 == 7) c = 0xFF800C08; // sulco a cada coracao
                g.fill(ix + i, iy + row, ix + i + 1, iy + row + 1, c);
            }
            // faisca ocasional subindo do fogo
            if ((i * 11 + frame * 5) % 17 == 0)
                g.fill(ix + i, iy - 1, ix + i + 1, iy, 0xCCFFD640);
        }
        // ponta incandescente na borda do restante
        if (fillW > 0 && fillW < iw)
            g.fill(ix + fillW - 1, iy, ix + fillW, iy + channelH, 0xFFFFF3C4);
    }

    /** fabric.96: teto extra so do Coracao Extra comprado/ligado
     *  (I 4 / II 8 / III 12 HP); sem skill, sem fileira vazia. */
    static int heartCapHp(SymbioteUiState s) {
        int cap = 0;
        String[] ids = {"armor_heart", "armor_heart2", "armor_heart3"};
        for (int i = 0; i < ids.length; i++) {
            int idx = com.redfu.symbiote.SymbioteSkills.indexOf(ids[i]);
            if (com.redfu.symbiote.SymbioteSkills.bought(s.skillLevels, idx)
                    && com.redfu.symbiote.SymbioteSkills.toggleOf(s.skillToggles, idx))
                cap = 4 * (i + 1);
        }
        return cap;
    }

    /** fabric.95: fileira extra visivel com armadura ligada ou
     *  absorcao de outra fonte (maca dourada vira coracao simbionte). */
    static boolean extraRowVisible(Minecraft mc, SymbioteUiState s) {
        return mc.player != null && !mc.player.isCreative()
                && ((s.armor && heartCapHp(s) > 0)
                    || mc.player.getAbsorptionAmount() > 0f);
    }

    // Cores das camadas x1..x8 (x9+ arco-iris ciclando).
    private static final int[] LAYER_COLORS = {
            0xFFE0232A, 0xFFF57C16, 0xFFFACC15, 0xFF4ADE80,
            0xFF22D3EE, 0xFF60A5FA, 0xFFF5F5F4, 0xFFFFFFFF};

    /**
     * fabric.95 (opcao A aprovada pelo Davi): coracoes comprimidos
     * xN substituindo o desenho vanilla de vida+absorcao -- nunca
     * empilha fileira. Vida embaixo, extra simbionte (casca de
     * gosma + presas + nucleo na cor da camada) em cima, contador
     * xN a direita quando o teto passa de 1 camada (20 HP).
     * Sprites 9x9 nativos transparentes: sem quadradinho preto,
     * sem fileira amarela duplicando.
     */
    static void renderHearts(GuiGraphicsExtractor g, Minecraft mc,
                             SymbioteUiState s) {
        if (mc.player.isCreative() || mc.player.isSpectator()) return;
        int x0 = g.guiWidth() / 2 - 91;
        int lifeY = g.guiHeight() - 39;
        String tint = mc.player.hasEffect(net.minecraft.world.effect.MobEffects.POISON)
                ? "poison"
                : mc.player.hasEffect(net.minecraft.world.effect.MobEffects.WITHER)
                ? "wither"
                : mc.player.isFreezing() ? "frozen" : null;
        compressedRow(g, mc, x0, lifeY, mc.player.getHealth(),
                mc.player.getMaxHealth(), false, tint);
        if (extraRowVisible(mc, s)) {
            float extra = mc.player.getAbsorptionAmount();
            float cap = Math.max(s.armor ? heartCapHp(s) : 0,
                    (float) Math.ceil(extra));
            compressedRow(g, mc, x0, lifeY - 10, extra, cap, true, null);
        }
    }

    private static void compressedRow(GuiGraphicsExtractor g, Minecraft mc,
                                      int x0, int y, float hp, float maxHp,
                                      boolean symbiote, String tint) {
        int slots = Math.max(1, Math.min(10,
                (int) Math.ceil(Math.max(maxHp, hp) / 2f)));
        long now = System.currentTimeMillis();
        for (int i = 0; i < slots; i++) {
            int x = x0 + i * 8;
            float rem = hp - i * 2f;
            if (rem <= 0f) {
                blitHeart(g, symbiote ? "heart_symb_empty" : "heart_empty", x, y);
                continue;
            }
            int layer = (int) ((rem - 1f) / 20f);      // 0 = x1
            float inLayer = rem - layer * 20f;
            boolean full = inLayer >= 2f;
            // atras do topo parcial aparece a camada anterior cheia
            if (layer > 0 && !full)
                blitHeart(g, heartSprite(symbiote, tint, layer - 1, true, now), x, y);
            // onda de pulso correndo a fileira (sobe 1px, sem inchar)
            boolean pulse = full && Math.sin(now / 180.0 - i * 0.6) > 0.72;
            blitHeart(g, heartSprite(symbiote, tint, layer, full, now),
                    x, y - (pulse ? 1 : 0));
        }
        int layersCap = Math.max(1, (int) Math.ceil(maxHp / 20f));
        if (layersCap > 1) {
            String label = "x" + layersCap;
            int color = LAYER_COLORS[layerColorIndex(layersCap - 1, now)];
            g.text(mc.font, label, x0 + slots * 8 + 2, y + 1, color, true);
        }
    }

    private static int layerColorIndex(int layer, long now) {
        // x9+ arco-iris: cicla as 8 cores; contador continua exato
        return layer >= 8 ? (int) ((now / 150 + layer) % 8) : layer;
    }

    private static String heartSprite(boolean symbiote, String tint,
                                      int layer, boolean full, long now) {
        String state = full ? "full" : "half";
        if (!symbiote && tint != null) return "heart_" + tint + "_" + state;
        int idx = layerColorIndex(layer, now) + 1;
        return (symbiote ? "heart_symb_layer" : "heart_layer") + idx + "_" + state;
    }

    private static void blitHeart(GuiGraphicsExtractor g, String name,
                                  int x, int y) {
        g.blit(RenderPipelines.GUI_TEXTURED,
                Identifier.fromNamespaceAndPath("symbiote",
                        "textures/gui/" + name + ".png"),
                x, y, 0f, 0f, 9, 9, 9, 9, 9, 9);
    }

    /** Frame 88x17 do atlas recortado p/ w x h; drawW = recorte do
     *  preenchimento continuo (a carne termina no % exato). */
    private static void blitBar(GuiGraphicsExtractor g, String state, int x, int y,
                         int frame, int w, int h, int drawW) {
        g.blit(RenderPipelines.GUI_TEXTURED,
                Identifier.fromNamespaceAndPath("symbiote",
                        "textures/gui/hunger_simbiose_" + state + ".png"),
                x, y, frame * 88f, 0f, drawW, h,
                Math.round(88f * drawW / w), 17, 2464, 17);
    }

    /**
     * fabric.79: sentido simbionte pelo DNA p/ achar o casulo.
     * Sem simbionte (pos-respawn) e com casulo sincronizado
     * (SymbioteUiState idx58-62): pulso/veia/seta discreta na borda
     * da tela apontando a direcao do casulo -- na frente = topo,
     * atras = embaixo, lados = bordas laterais. Pulso mais rapido,
     * maior e mais forte perto do casulo e com DNA alto; some ao
     * recuperar (bonded) ou quando o server limpa o campo.
     * Outra dimensao: placa discreta no topo nomeando a dimensao.
     */
    private void cocoonSense(GuiGraphicsExtractor g, Minecraft mc, SymbioteUiState s) {
        long now = System.currentTimeMillis();
        String here = mc.player.level().dimension().identifier().toString();
        if (!here.equals(s.cocoonDim)) {
            String label = "Casulo: " + prettyDim(s.cocoonDim);
            int w = mc.font.width(label) + 18;
            int x = (g.guiWidth() - w) / 2, y = 14;
            int a = (int) (110 + 70 * (0.5 + 0.5 * Math.sin(now / 380.0)));
            g.fill(x, y, x + w, y + 15, 0xB005070C);
            g.outline(x, y, w, 15, (a << 24) | 0xB388FF);
            SymbioteUiState.diamond(g, x + 9, y + 7, 3, (a << 24) | 0xE9D5FF);
            g.text(mc.font, label, x + 16, y + 4, 0xFFE9D5FF, true);
            return;
        }
        double dx = s.cocoonX + 0.5 - mc.player.getX();
        double dy = s.cocoonY + 0.5 - mc.player.getY();
        double dz = s.cocoonZ + 0.5 - mc.player.getZ();
        double dist = Math.hypot(dx, dz);
        // yaw vanilla: 0=+Z, 90=-X; rel>0 = casulo a direita
        double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = Math.toRadians(wrapDeg(targetYaw - mc.player.getYRot()));
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        int rx = Math.max(40, cx - 26), ry = Math.max(40, cy - 26);
        int mx = cx + (int) Math.round(Math.sin(rel) * rx);
        int my = cy - (int) Math.round(Math.cos(rel) * ry);
        // forca: DNA guardado + proximidade (perto = bem mais forte)
        double dnaF = s.cocoonDna >= 0
                ? Math.max(0, Math.min(100, s.cocoonDna)) / 100.0 : 0.5;
        double near = Math.max(0, Math.min(1, 1 - dist / 160.0));
        double strength = Math.max(0.30, Math.min(1,
                0.30 + 0.35 * dnaF + 0.55 * near * near));
        long period = (long) (1700 - 1250 * near); // pulso acelera perto
        double pulse = 0.5 + 0.5 * Math.sin(now * 2 * Math.PI / period);
        int alpha = (int) (255 * strength * (0.45 + 0.55 * pulse));
        int r = 3 + (int) Math.round(4 * near);
        // veia: rastro de pontos da borda p/ dentro da tela
        double inX = -Math.sin(rel), inY = Math.cos(rel);
        for (int i = 1; i <= 4; i++) {
            int vx = mx + (int) Math.round(inX * i * 6);
            int vy = my + (int) Math.round(inY * i * 6);
            int va = (int) (alpha * (1 - i / 5.0));
            g.fill(vx - 1, vy - 1, vx + 1, vy + 1, (va << 24) | 0x8E5BD6);
        }
        // seta (chevron) apontando p/ fora, na direcao do casulo
        double outX = Math.sin(rel), outY = -Math.cos(rel);
        double sideX = Math.cos(rel), sideY = Math.sin(rel);
        int tipX = mx + (int) Math.round(outX * (r + 5));
        int tipY = my + (int) Math.round(outY * (r + 5));
        for (int arm = -1; arm <= 1; arm += 2)
            for (int i = 0; i <= r + 3; i++) {
                int px = tipX - (int) Math.round(outX * i)
                        + (int) Math.round(sideX * arm * i * 0.8);
                int py = tipY - (int) Math.round(outY * i)
                        + (int) Math.round(sideY * arm * i * 0.8);
                g.fill(px - 1, py - 1, px + 1, py + 1,
                        (alpha << 24) | 0xB388FF);
            }
        SymbioteUiState.diamond(g, mx, my, r, (alpha << 24) | 0xE9D5FF);
        // altura: triangulinho acima/abaixo quando bem fora do nivel
        if (Math.abs(dy) > 10) {
            int dirY = dy > 0 ? -1 : 1;
            for (int i = 0; i < 4; i++)
                g.fill(mx - (3 - i), my + dirY * (r + 4 + i),
                        mx + (4 - i), my + dirY * (r + 4 + i) + 1,
                        (alpha << 24) | 0xB388FF);
        }
        // distancia discreta junto ao marcador
        String label = "casulo " + Math.round(Math.hypot(dist, dy)) + "m";
        int lx = Math.max(4, Math.min(g.guiWidth() - mc.font.width(label) - 4,
                mx - mc.font.width(label) / 2));
        int ly = my < cy ? my + r + 8 : my - r - 16;
        g.text(mc.font, label, lx, ly, (alpha << 24) | 0xE9D5FF, true);
    }

    private static double wrapDeg(double deg) {
        deg %= 360;
        return deg > 180 ? deg - 360 : deg < -180 ? deg + 360 : deg;
    }

    private static String prettyDim(String dim) {
        return switch (dim) {
            case "minecraft:overworld" -> "Overworld";
            case "minecraft:the_nether" -> "Nether";
            case "minecraft:the_end" -> "End";
            default -> dim.contains(":")
                    ? dim.substring(dim.indexOf(':') + 1).replace('_', ' ')
                    : dim;
        };
    }

    private void subtitle(GuiGraphicsExtractor g, Minecraft mc, SymbioteUiState s, int subtitleAnchorY) {
        // fabric.81 (Davi): conversa so no chat do jogo; legenda HUD desligada
        // para nao poluir a tela nem duplicar a fala.
    }

    private void vignette(GuiGraphicsExtractor g, SymbioteUiState s, SymbioteConfig cfg) {
        double strength = 0;
        if (s.armor) strength = Math.max(strength, 0.55);
        if (s.mood <= -45) strength = Math.max(strength, 0.7);
        if (s.hunger <= 10) strength = Math.max(strength, 0.8);
        if (strength <= 0) return;
        int maxAlpha = (int) (strength * cfg.vignetteIntensity / 100.0 * 160);
        int w = g.guiWidth(), h = g.guiHeight(), edge = Math.max(24, Math.min(w, h) / 6);
        int rgb = s.accent() & 0x00FFFFFF;
        for (int i = 0; i < edge; i += 4) {
            int a = (int) (maxAlpha * (1.0 - (double) i / edge));
            int color = (a << 24) | rgb;
            g.fill(i, 0, i + 4, h, color);
            g.fill(w - i - 4, 0, w - i, h, color);
            g.fill(0, i, w, i + 4, color);
            g.fill(0, h - i - 4, w, h - i, color);
        }
    }
}
