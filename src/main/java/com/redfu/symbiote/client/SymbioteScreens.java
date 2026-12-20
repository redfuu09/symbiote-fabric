package com.redfu.symbiote.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.redfu.symbiote.SymbioteSkills;
import com.redfu.symbiote.audio.SymbioteSounds;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * fabric.78 (ordem do Davi): menu UNICO no X -- clicar uma vez abre
 * e fica aberto, clicar numa forma seleciona e continua aberto.
 * fabric.97: menu X inteiro SO clique esquerdo (MOUSE_BUTTON_LEFT=1 no SDL da 26.3; fabric.96 comparava 0 do GLFW e engolia os dois botoes) (direito/meio nao
 * fazem nada dentro do menu); fecha com X/Esc. Tecla B desabilitada. Layout da previa
 * aprovada: rodinha a esquerda (paxel/espada/maca/escudo/nenhum/
 * furia, cara 3D no centro seguindo o mouse) e painel a direita com
 * estagio/DNA/evolucao/fome/humor/forma/escudo + botao Evoluir.
 * Transformacao segue no R e slots especiais no F.
 */
public final class SymbioteScreens {
    private SymbioteScreens() {}

    private static Component tr(String key) { return Component.translatable(key); }

    public static final class StrainChoice extends Screen {
        private boolean selected;

        public StrainChoice(String title) {
            super(Component.translatable(title));
        }

        @Override protected void init() {
            for (int i = 0; i < SymbioteUiState.STRAIN_KEYS.length; i++) {
                String strain = SymbioteUiState.STRAIN_KEYS[i];
                addRenderableWidget(Button.builder(tr("symbiote.strain." + strain), button -> {
                    selected = true;
                    SymbioteClient.sendAction("strain-select:" + strain);
                    onClose();
                }).bounds(width / 2 - 80, height / 2 - 64 + i * 22, 160, 20).build());
            }
        }

        @Override public void onClose() {
            if (!selected) SymbioteClient.sendAction("strain-cancel");
            super.onClose();
        }

        @Override public boolean isPauseScreen() { return false; }

        @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
            extractTransparentBackground(g);
            g.centeredText(font, title, width / 2, height / 2 - 84, 0xFFFFFFFF);
            super.extractRenderState(g, mouseX, mouseY, partial);
        }
    }

    private record Entry(String action, String labelKey, String descKey, int page) {
        static Entry act(String action, String labelKey) {
            return new Entry(action, labelKey, labelKey + ".desc", -1);
        }
        static Entry sub(String labelKey, int page) {
            return new Entry(null, labelKey, labelKey + ".desc", page);
        }
    }

    // fabric.45: rodinha principal ajustada (gestão) + rodinha de combate
    // separada (tecla própria configurável, padrão X). Páginas:
    static final int PAGE_MAIN = 0, PAGE_MORPH = 1, PAGE_COMBAT = 2,
            PAGE_FORM = 3, PAGE_GRAFT = 4, PAGE_DIRECTIVE = 5, PAGE_ABILITY = 6,
            PAGE_MORE_COMBAT = 7;

    private static final Entry[][] PAGES = {
        { // principal ajustada: só gestão do simbionte (combate saiu pra rodinha própria)
            Entry.sub("symbiote.wheel.abilities", PAGE_ABILITY),
            Entry.act("consume", "symbiote.ability.consume"),
            Entry.sub("symbiote.ability.morph", PAGE_MORPH),
            Entry.sub("symbiote.wheel.directive", PAGE_DIRECTIVE),
            Entry.sub("symbiote.wheel.graft", PAGE_GRAFT),
            Entry.sub("symbiote.wheel.form", PAGE_FORM),
            Entry.act("feed", "symbiote.ability.feed"),
        },
        { // morphs: garra/lâmina/martelo mão direita, escudo mão esquerda
            Entry.act("morph:1", "symbiote.morph.1"),
            Entry.act("morph:2", "symbiote.morph.2"),
            Entry.act("morph:3", "symbiote.morph.3"),
            Entry.act("shield", "symbiote.morph.4"),
            Entry.act("morph:5", "symbiote.morph.5"),
            Entry.act("elytra", "symbiote.morph.6"),
            Entry.act("morph:0", "symbiote.morph.0"),
        },
        { // rodinha X v003: so forma (garra topo, sentido horario)
            Entry.act("morph:1", "symbiote.morph.1"),
            Entry.act("morph:2", "symbiote.morph.2"),
            Entry.act("morph:3", "symbiote.morph.3"),
            Entry.act("shield", "symbiote.morph.4"),
            Entry.act("morph:0", "symbiote.morph.0"),
            Entry.act("frenzy", "symbiote.ability.frenzy"),
            Entry.act("morph:5", "symbiote.morph.5"),
            Entry.act("elytra", "symbiote.morph.6"),
        },
        { // forma: cenas scriptadas aposentadas; "Manto Vivo" virou Carapaça
            // (não confundir com o Mantle vivo dos tentáculos, fabric.42)
            Entry.act("horror", "symbiote.form.horror"),
            Entry.act("bloom", "symbiote.ability.bloom"),
            Entry.act("mantle", "symbiote.form.mantle"),
        },
        { // enxerto (parede de braços saiu junto dos braços extras da rodinha)
            Entry.act("graft:arm", "symbiote.graft.arm"),
            Entry.act("graft:claw", "symbiote.graft.claw"),
            Entry.act("graft:plate", "symbiote.graft.plate"),
            Entry.act("molt", "symbiote.ability.molt"),
        },
        { // diretriz
            Entry.act("radial:hunt", "symbiote.directive.1"),
            Entry.act("radial:protect", "symbiote.directive.2"),
            Entry.act("radial:hide", "symbiote.directive.3"),
            Entry.act("radial:none", "symbiote.radial.directive_none"),
        },
        { Entry.act("feed", "symbiote.ability.feed") },
        { // mais combate: o resto da luta (decreto só aparece na Realeza)
            Entry.act("burst", "symbiote.ability.burst"),
            Entry.act("charge", "symbiote.ability.charge"),
            Entry.act("slam", "symbiote.ability.slam"),
            Entry.act("cling", "symbiote.ability.cling"),
            Entry.act("sense", "symbiote.ability.sense"),
            Entry.act("decree", "symbiote.ability.decree"),
        },
    };

    public static final class Radial extends Screen {
        private final int homePage;
        private int page;
        private int selected = -1;
        private int lastSoundSegment = -2;
        /** fabric.78: X abre com um clique e fica aberto. So fecha
         *  num NOVO pressionamento do X: o repeat de segurar a tecla
         *  que abriu nao pode fechar -- exige soltar antes. */
        private boolean openingKeyReleased = false;
        private double mouseDx, mouseDy;
        private double mouseLocalX, mouseLocalY;

        public Radial() { this(PAGE_MAIN); }
        public Radial(int startPage) {
            super(tr(startPage == PAGE_COMBAT
                    ? "symbiote.screen.combat_wheel" : "symbiote.screen.radial"));
            this.homePage = startPage;
            this.page = startPage;
        }

        // fabric.78 layout da previa aprovada (coordenadas sem escala,
        // uiScale encolhe o conjunto): rodinha a ESQUERDA (paxel/
        // espada/maca/escudo/nenhum/furia, cara no centro), painel de
        // infos a DIREITA (estagio/DNA/evolucao/fome/humor/forma/
        // escudo + botao Evoluir clicavel).
        private static final int PANEL_W = 238, PANEL_H = 248;
        private int wheelCx() {
            return homePage == PAGE_COMBAT ? width / 2 - 128 : width / 2;
        }
        private int panelX() { return width / 2 + 8; }
        private int panelY() { return height / 2 - PANEL_H / 2; }
        /** Mouse da tela -> coordenadas do layout (antes do uiScale). */
        private double localX(double mouseX) {
            return width / 2.0 + (mouseX - width / 2.0) / uiScale();
        }
        private double localY(double mouseY) {
            return height / 2.0 + (mouseY - height / 2.0) / uiScale();
        }
        /** Retangulo do botao Evoluir no painel (layout sem escala). */
        private int[] evolveRect() {
            return new int[]{panelX() + 12, panelY() + 190, PANEL_W - 24, 20};
        }

        @Override public boolean isPauseScreen() { return false; }

        private SymbioteUiState state() { return SymbioteUiState.parse(SymbioteClient.lastState); }
        private Entry[] entries() {
            Entry[] all = PAGES[page];
            if (state().strain == 3) return all; // Realeza vê o decreto
            return java.util.Arrays.stream(all)
                    .filter(e -> !"decree".equals(e.action()))
                    .toArray(Entry[]::new);
        }

        private void goo(SoundEvent event, float pitch, float volume) {
            if (minecraft != null)
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
        }

        @Override protected void init() {
            goo(SymbioteSounds.TENDRIL_ERUPT, 0.9f, 0.4f);
            // fabric.91: chips FORMA/SKILLS como botoes REAIS (despacho
            // vanilla de clique via super.mouseClicked). Na .90 o
            // clique manual no chip nao abria a aba no PC do Davi
            // (video 2026-12-19: cursor dentro do chip, nada acontecia,
            // rodinha funcionava). Botao de verdade + clique manual
            // maior + soltar do mouse + Tab = quatro caminhos.
            if (homePage == PAGE_COMBAT) {
                for (int i = 0; i < 2; i++) {
                    int[] r = chipScreenRect(i);
                    addRenderableWidget(new ChipButton(i, r[0], r[1], r[2], r[3]));
                }
            }
        }

        /** Chip em coordenadas de TELA (GUI), a partir do layout
         *  escalado pelo uiScale -- onde o botao real mora. */
        private int[] chipScreenRect(int i) {
            float k = uiScale();
            int lx = ox() + 8 + i * 64, ly = oy() + 5;
            int sx = Math.round(width / 2f + (lx - width / 2f) * k);
            int sy = Math.round(height / 2f + (ly - height / 2f) * k);
            return new int[]{sx, sy, Math.max(24, Math.round(60 * k)),
                    Math.max(12, Math.round(18 * k))};
        }

        private long lastChipClickAt = 0;

        private void setSkillsMode(boolean skills) {
            skillsMode = skills;
            resetArm = false;
            lastChipClickAt = System.currentTimeMillis();
            goo(SymbioteSounds.VOICE_RISE, 1.0f, 0.3f);
        }

        /** Botao real do chip, desenhado igual ao chip aprovado
         *  (gosma preta, ativo vermelho, texto centralizado). */
        private final class ChipButton extends AbstractButton {
            private final int index;
            ChipButton(int index, int x, int y, int w, int h) {
                super(x, y, w, h, Component.literal(index == 1 ? "SKILLS" : "FORMA"));
                this.index = index;
            }
            @Override public void onPress(InputWithModifiers input) {
                setSkillsMode(index == 1);
            }
            @Override public void updateWidgetNarration(
                    net.minecraft.client.gui.narration.NarrationElementOutput narration) {
                narration.add(net.minecraft.client.gui.narration.NarratedElementType.TITLE,
                        getMessage());
            }
            @Override protected void extractContents(GuiGraphicsExtractor g,
                    int mouseX, int mouseY, float partial) {
                boolean on = (index == 1) == skillsMode;
                g.fill(getX(), getY(), getX() + width, getY() + height,
                        on ? 0xCCB02040 : isHovered ? 0xCC1A2233 : 0xB30A0D16);
                g.outline(getX(), getY(), width, height,
                        on || isFocused() ? 0xFFFFFFFF : 0xFF3A4560);
                g.centeredText(font, getMessage(), getX() + width / 2,
                        getY() + (height - 8) / 2,
                        on ? 0xFFFFFFFF : 0xFFB8C0D4);
            }
        }

        /** fabric.51: escala para a rodinha + paineis + rotulos
         *  caberem na tela (antes ~500x270 fixos, cortava nas bordas). */
        private float uiScale() {
            return (float) Math.clamp(
                    Math.min((width - 12) / 512.0, (height - 12) / 264.0),
                    0.45, 1.0);
        }

        private int segmentAt(double mouseX, double mouseY) {
            double dx = localX(mouseX) - wheelCx();
            double dy = localY(mouseY) - height / 2.0;
            double dist = Math.hypot(dx, dy);
            if (dist < 30 || dist > 92) return -1;
            double angle = Math.atan2(dy, dx) + Math.PI / 2;
            if (angle < 0) angle += Math.PI * 2;
            int n = entries().length;
            return (int) Math.floor((angle + Math.PI / n) / (Math.PI * 2) * n) % n;
        }

        private String lockedReason(Entry e, SymbioteUiState s) {
            if (e.action() == null) return null;
            return switch (e.action()) {
                case "morph:1", "shield" -> s.stage() < 2 ? "E2" : null;
                case "morph:2", "morph:3", "morph:5", "frenzy" -> s.stage() < 3 ? "E3"
                        : ("frenzy".equals(e.action()) && s.hunger < 12 ? "Fome 12" : null);
                case "elytra" -> s.stage() < 4 ? "E4" : null;
                default -> null;
            };
        }
        private boolean active(Entry e, SymbioteUiState s) {
            if (e.action() == null) return false;
            return switch (e.action()) {
                case "arms" -> s.arms;
                case "horror" -> s.horror;
                case "cling" -> s.cling;
                case "morph:0" -> s.morph == 0;
                case "morph:1" -> s.morph == 1;
                case "morph:2" -> s.morph == 2;
                case "morph:3" -> s.morph == 3;
                case "morph:5" -> s.morph == 5;
                case "elytra" -> s.elytra;
                case "shield" -> s.shieldOn();
                case "radial:hunt" -> s.directive == 1;
                case "radial:protect" -> s.directive == 2;
                case "radial:hide" -> s.directive == 3;
                case "radial:none" -> s.directive == 0;
                default -> false;
            };
        }

        /** fabric.78: clicar seleciona e o menu FICA ABERTO (forma,
         *  escudo e furia trocam na hora, painel atualiza com o
         *  estado sincronizado). Fecha so com X/Esc (fabric.96). */
        private void activate() {
            if (selected < 0) return; // clique fora da rodinha: nada
            Entry e = entries()[selected];
            if (homePage == PAGE_COMBAT && lockedReason(e, state()) != null) {
                // travado: som de recusa e continua aberto (o painel
                // mostra o motivo E2/E3/Fome na fatia selecionada)
                goo(SymbioteSounds.TENDRIL_RETRACT, 0.7f, 0.35f);
                return;
            }
            if (e.page() >= 0) {
                page = e.page();
                selected = -1;
                lastSoundSegment = -2;
                goo(SymbioteSounds.VOICE_RISE, 1.0f, 0.3f);
                return;
            }
            goo(SymbioteSounds.TENDRIL_GRIP, 1.0f, 0.45f);
            SymbioteClient.sendAction(e.action());
            if (homePage != PAGE_COMBAT) onClose();
        }

        /** Criterios reais de evolucao (espelho do servidor:
         *  SymbioteState.evolutionReady + fome>=50 no evolve). */
        private record EvoReq(String label, int value, int target) {}
        private EvoReq[] evolutionReqs(SymbioteUiState s) {
            if (s.stage() == 1) return new EvoReq[]{
                    new EvoReq(tr("symbiote.req.adaptation").getString(), s.adaptation, 120),
                    new EvoReq(tr("symbiote.req.feed").getString(), s.adaptFeeds, 3),
                    new EvoReq(tr("symbiote.req.kills").getString(), s.kills, 15),
                    new EvoReq("DNA", s.trust, 55)};
            if (s.stage() == 2) return new EvoReq[]{
                    new EvoReq(tr("symbiote.req.adaptation").getString(), s.adaptation, 360),
                    new EvoReq(tr("symbiote.req.consume").getString(), s.adaptConsumes, 5),
                    new EvoReq(tr("symbiote.req.kills").getString(), s.kills, 50),
                    new EvoReq("DNA", s.trust, 70)};
            if (s.stage() == 3) return new EvoReq[]{
                    new EvoReq(tr("symbiote.req.adaptation").getString(), s.adaptation, 720),
                    new EvoReq(tr("symbiote.req.consume").getString(), s.adaptConsumes, 10),
                    new EvoReq(tr("symbiote.req.kills").getString(), s.kills, 100),
                    new EvoReq("DNA", s.trust, 85)};
            return new EvoReq[0];
        }
        private boolean evolutionReady(SymbioteUiState s) {
            if (s.stage() >= 4) return false;
            for (EvoReq r : evolutionReqs(s))
                if (r.value() < r.target()) return false;
            return s.hunger >= 50; // confirmar a muda pede fome 50+
        }

        private void clickEvolve() {
            SymbioteUiState s = state();
            if (evolutionReady(s)) {
                goo(SymbioteSounds.VOICE_RISE, 1.0f, 0.45f);
                SymbioteClient.sendAction("evolve");
            } else {
                goo(SymbioteSounds.TENDRIL_RETRACT, 0.7f, 0.35f);
            }
            // fica aberto: o painel mostra o novo estagio ao sincronizar
        }

        /** A tecla que abriu o menu (X, configuravel). */
        private boolean openingKeyMatches(KeyEvent event) {
            var key = SymbioteClient.combatWheelKey;
            return key != null && key.matches(event);
        }

        @Override public boolean keyReleased(KeyEvent event) {
            // Soltar o X nao fecha mais (fabric.78): so arma o
            // fechamento pro proximo pressionamento.
            if (openingKeyMatches(event)) {
                openingKeyReleased = true;
                return true;
            }
            return super.keyReleased(event);
        }

        @Override public boolean keyPressed(KeyEvent event) {
            // fabric.91: Tab alterna FORMA/SKILLS (caminho sem mouse)
            if (homePage == PAGE_COMBAT && event.key() == InputConstants.KEY_TAB) {
                setSkillsMode(!skillsMode);
                return true;
            }
            if (openingKeyMatches(event)) {
                // Novo clique no X fecha; repeat de segurar a tecla
                // que abriu (antes de soltar) e engolido.
                if (openingKeyReleased) {
                    goo(SymbioteSounds.TENDRIL_RETRACT, 0.9f, 0.35f);
                    SymbioteClient.noteMenuClosedByKey();
                    onClose();
                }
                return true;
            }
            return super.keyPressed(event); // Esc fecha (padrao da tela)
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            // fabric.96 (ordem do Davi, skill tree v003): menu X
            // INTEIRO so clique ESQUERDO. Direito/meio dentro do menu
            // nao fazem NADA (nem volta, nem fecha, nem age em chip/
            // no/selo); fecha com X/Esc, Tab alterna FORMA/SKILLS.
            if (homePage == PAGE_COMBAT) {
                if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true; // engole, sem acao
                // fabric.91: despacho vanilla pros botoes reais dos chips
                if (super.mouseClicked(event, doubleClick)) return true;
                double lx = localX(event.x()), ly = localY(event.y());
                if (clickSkills(lx, ly)) return true;
                if (!skillsMode) {
                    int[] r = evolveRect();
                    if (lx >= r[0] && lx < r[0] + r[2]
                            && ly >= r[1] && ly < r[1] + r[3]) {
                        clickEvolve();
                        return true;
                    }
                    selected = segmentAt(event.x(), event.y());
                    activate();
                }
                return true;
            }
            // Rodinhas fora do menu X: comportamento antigo intacto.
            if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
                if (page != homePage) {
                    page = homePage;
                    goo(SymbioteSounds.TENDRIL_RETRACT, 1.0f, 0.3f);
                } else {
                    goo(SymbioteSounds.TENDRIL_RETRACT, 0.9f, 0.35f);
                    onClose();
                }
                return true;
            }
            selected = segmentAt(event.x(), event.y());
            activate();
            return true;
        }

        /** fabric.96: arrastar com o esquerdo puxa a skill tree
         *  (tipo conquistas). Arrastou de verdade = cancela o clique
         *  armado no no/selo. Direito/meio nao arrastam nada. */
        @Override public boolean mouseDragged(MouseButtonEvent event,
                                              double dragX, double dragY) {
            if (homePage != PAGE_COMBAT) return super.mouseDragged(event, dragX, dragY);
            if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
            if (skillsMode && dragArmed) {
                dragDist += Math.hypot(dragX, dragY);
                if (dragDist > 4) {
                    dragMoved = true;
                    pendingAction = null;
                }
                if (dragMoved) {
                    float k = uiScale();
                    panX[skillTree] += dragX / k;
                    panY[skillTree] += dragY / k;
                    clampPan(skillTree);
                }
            }
            return true;
        }

        /** fabric.96: rodinha do mouse = zoom da skill tree ancorado
         *  no cursor (ponto do mundo sob o mouse fica parado). */
        @Override public boolean mouseScrolled(double mouseX, double mouseY,
                                               double scrollX, double scrollY) {
            if (homePage != PAGE_COMBAT)
                return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
            if (skillsMode && scrollY != 0) {
                ensureView(skillTree);
                double lx = localX(mouseX), ly = localY(mouseY);
                int[] vp = viewportRect();
                if (inRect(lx, ly, vp)) {
                    double oldZ = zoom[skillTree];
                    double newZ = Math.clamp(oldZ * (scrollY > 0 ? 1.12 : 1 / 1.12),
                            0.4, 1.6);
                    double wx = (lx - vp[0] - panX[skillTree]) / oldZ;
                    double wy = (ly - vp[1] - panY[skillTree]) / oldZ;
                    zoom[skillTree] = newZ;
                    panX[skillTree] = lx - vp[0] - wx * newZ;
                    panY[skillTree] = ly - vp[1] - wy * newZ;
                    clampPan(skillTree);
                }
            }
            return true;
        }

        @Override public boolean mouseReleased(MouseButtonEvent event) {
            if (homePage != PAGE_COMBAT) return super.mouseReleased(event);
            if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true; // direito/meio: nada
            // Soltou sem arrastar: dispara o clique armado no canvas
            // (unlock no no / toggle no selo ON-OFF).
            if (skillsMode && dragArmed) {
                if (!dragMoved && pendingAction != null) {
                    SymbioteClient.sendAction(pendingAction);
                    goo(SymbioteSounds.TENDRIL_GRIP,
                            pendingAction.startsWith("skill:unlock:") ? 1.1f : 1.0f,
                            0.45f);
                }
                dragArmed = false;
                dragMoved = false;
                pendingAction = null;
                return true;
            }
            // fabric.91: se o pressionar nao chegou no chip, o soltar
            // em cima dele ainda troca de aba (idempotente).
            if (System.currentTimeMillis() - lastChipClickAt > 350) {
                double lx = localX(event.x()), ly = localY(event.y());
                for (int i = 0; i < 2; i++) {
                    int[] chip = {ox() + i * 70, oy() - 2, 70, 30};
                    if (inRect(lx, ly, chip)) {
                        setSkillsMode(i == 1);
                        return true;
                    }
                }
            }
            return true;
        }

        @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
            extractTransparentBackground(g);
            int cx = width / 2, cy = height / 2;
            SymbioteUiState s = state();
            selected = homePage == PAGE_COMBAT && skillsMode ? -1
                    : segmentAt(mouseX, mouseY);
            mouseLocalX = localX(mouseX);
            mouseLocalY = localY(mouseY);
            mouseDx = Math.max(-1, Math.min(1, (mouseLocalX - wheelCx()) / 90.0));
            mouseDy = Math.max(-1, Math.min(1, (mouseLocalY - cy) / 90.0));
            if (selected != lastSoundSegment) {
                if (selected >= 0 && lastSoundSegment != -2)
                    goo(SymbioteSounds.TENDRIL_EXTEND, 0.75f + selected * 0.04f, 0.28f);
                lastSoundSegment = selected;
            }
            long now = System.currentTimeMillis();
            float k = uiScale();
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().scale(k, k);
            g.pose().translate(-cx, -cy);
            if (homePage == PAGE_COMBAT && skillsMode) {
                drawSkills(g, s, now);
                drawChips(g, s);
            } else if (homePage == PAGE_COMBAT) {
                drawChips(g, s);
                // fabric.78 previa: rodinha esquerda + painel direito.
                // Painel primeiro; rotulos da rodinha por cima da borda.
                drawInfoPanel(g, s);
                drawWheel(g, wheelCx(), cy, s, now);
                drawCenterFace(g, wheelCx(), cy, s, now);
                g.centeredText(font, tr("symbiote.panel.hint"),
                        wheelCx(), cy + 116, 0xFF8A93A8);
            } else {
                // fabric.52: paineis primeiro; rotulos das fatias laterais
                // desenham por cima da borda do painel (antes o painel
                // cobria "Hammer"/"yank" no print maximizado)
                drawSidePanels(g, cx, cy, s);
                drawWheel(g, cx, cy, s, now);
                drawCenterFace(g, cx, cy, s, now);
            }
            g.pose().popMatrix();
            super.extractRenderState(g, mouseX, mouseY, partial);
        }

        private void drawWheel(GuiGraphicsExtractor g, int cx, int cy, SymbioteUiState s, long now) {
            Entry[] entries = entries();
            int n = entries.length;
            // Fatias escuras translúcidas arredondadas; seleção azul; ativo verde.
            for (int i = 0; i < n; i++) {
                double mid = -Math.PI / 2 + i * Math.PI * 2 / n;
                double half = Math.PI / n - 0.035;
                boolean locked = homePage == PAGE_COMBAT && lockedReason(entries[i], s) != null;
                int color = locked ? 0xB33A3A42
                        : i == selected ? 0xCCB02040
                        : active(entries[i], s) ? 0xB3143A22 : 0xB30A0D16;
                for (double a = mid - half; a <= mid + half; a += 0.045) {
                    double edge = 1 - Math.abs(a - mid) / half;
                    int rOut = 78 + (int) (edge * 6); // borda arredondada
                    for (int r = 34; r <= rOut; r += 4) {
                        int px = cx + (int) (Math.cos(a) * r);
                        int py = cy + (int) (Math.sin(a) * r);
                        g.fill(px - 2, py - 2, px + 3, py + 3, color);
                    }
                }
                // Ícone da fatia (forma geométrica própria) + rótulo fora.
                int ix = cx + (int) (Math.cos(mid) * 58);
                int iy = cy + (int) (Math.sin(mid) * 58);
                if (homePage == PAGE_COMBAT) drawWheelIcon(g, ix, iy, i, locked, i == selected);
                else drawIcon(g, ix, iy, i, i == selected ? 0xFFFFFFFF
                        : active(entries[i], s) ? 0xFF7DFF9A : 0xFFB8C0D4);
                String label = tr(entries[i].labelKey()).getString();
                if (homePage == PAGE_COMBAT) // rotulo curto: nao invade o painel
                    label = label.replace(" (direita)", "").replace(" (esquerda)", "")
                            .replace(" (right)", "").replace(" (left)", "");
                label += locked ? " (" + lockedReason(entries[i], s) + ")" : "";
                int lx = cx + (int) (Math.cos(mid) * 100) - font.width(label) / 2;
                int ly = cy + (int) (Math.sin(mid) * 100) - 4;
                g.text(font, label, lx, ly,
                        i == selected ? 0xFFFFFFFF : 0xFFB8C0D4, true);
            }
            // Gosma escorrendo da borda inferior da roda.
            for (int d = 0; d < 7; d++) {
                double a = Math.PI / 2 + (d - 3) * 0.22;
                int bx = cx + (int) (Math.cos(a) * 80);
                int by = cy + (int) (Math.sin(a) * 80);
                int len = 4 + (int) ((now / 90 + d * 37) % 14);
                g.fill(bx, by, bx + 3, by + len, 0xE605070C);
                g.fill(bx, by + len, bx + 3, by + len + 3, 0xE605070C);
            }
            // Anel interno na cor da linhagem.
            for (double a = 0; a < Math.PI * 2; a += 0.06) {
                int px = cx + (int) (Math.cos(a) * 32);
                int py = cy + (int) (Math.sin(a) * 32);
                g.fill(px, py, px + 2, py + 2, s.accent());
            }
        }

        /** fabric.67: icones pixel aprovados da rodinha (atlas 3x2, 64x64:
         *  garra/lamina/martelo/escudo/nenhum/furia-apice, ordem das fatias X). */
        private static final Identifier WHEEL_ICONS = Identifier.fromNamespaceAndPath(
                "symbiote", "textures/gui/wheel_icons.png");
        private void drawWheelIcon(GuiGraphicsExtractor g, int x, int y, int i,
                                   boolean locked, boolean sel) {
            int size = sel ? 38 : 32;
            if (locked) { // fundo cinza atras: fatia travada le apagada
                g.fill(x - size/2, y - size/2, x + size/2, y + size/2, 0x8C3A3A42);
            }
            g.blit(RenderPipelines.GUI_TEXTURED, WHEEL_ICONS,
                    x - size / 2, y - size / 2,
                    (i % 3) * 64f, (i / 3) * 64f,
                    size, size, 64, 64, 192, 192);
        }

        private void drawIcon(GuiGraphicsExtractor g, int x, int y, int kind, int color) {
            switch (kind % 4) {
                case 0 -> SymbioteUiState.diamond(g, x, y, 5, color);
                case 1 -> { g.fill(x - 4, y - 4, x + 5, y + 5, color);
                            g.fill(x - 2, y - 2, x + 3, y + 3, 0xFF0A0D16); }
                case 2 -> { for (int i = 0; i < 5; i++) g.fill(x - i, y - 4 + i, x + i + 1, y - 3 + i, color); }
                default -> { g.fill(x - 1, y - 6, x + 2, y + 7, color);
                             g.fill(x - 6, y - 1, x + 7, y + 2, color); }
            }
        }

        /** fabric.66: cara 3D real do Preto v109 no centro (pedido do Davi).
         *  Atlas renderizado dos cubos+textura reais da cabeca do .bbmodel
         *  (build-wheel-head-atlas.py): 9 yaw x 5 pitch x 6 expressoes.
         *  O olhar segue o mouse (yaw +-24, pitch +-15, igual a previa v003
         *  aprovada) e a expressao muda por forma selecionada. */
        private static final Identifier HEAD_3D = Identifier.fromNamespaceAndPath(
                "symbiote", "textures/gui/wheel_head_3d.png");
        private void drawCenterFace(GuiGraphicsExtractor g, int cx, int cy, SymbioteUiState s, long now) {
            // expressao: ordem das fatias X = garra/lamina/martelo/escudo/nenhum/furia
            int expr;
            if (homePage == PAGE_COMBAT && selected >= 0) expr = Math.min(selected, 5);
            else if (s.horror || s.frenzyActive) expr = 5;
            else if (!s.bonded() || s.hunger >= 60) expr = 4;
            else if (s.hunger >= 35) expr = 1;
            else if (s.hunger >= 15) expr = 0;
            else expr = 5;
            // halo da linhagem + buraco preto (centro maior: proporcao v003)
            int halo = s.accent();
            int pulse = (int) (Math.sin(now / 230.0) * 1.5);
            for (int dy = -33; dy <= 33; dy++) {
                int outer = (int) Math.sqrt(Math.max(0, (33 + pulse) * (33 + pulse) - dy * dy));
                int inner = (int) Math.sqrt(Math.max(0, 31 * 31 - dy * dy));
                if (outer > inner) {
                    g.fill(cx - outer, cy + dy, cx - inner, cy + dy + 1, halo);
                    g.fill(cx + inner, cy + dy, cx + outer, cy + dy + 1, halo);
                }
                int half = (int) Math.sqrt(Math.max(0, 31 * 31 - dy * dy));
                g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, 0xF205070C);
            }
            // olhar segue o mouse: quantiza p/ a grade do atlas
            int yawIdx = (int) Math.round((mouseDx * 24 + 24) / 6.0);
            int pitchIdx = (int) Math.round((mouseDy * 15 + 15) / 7.5);
            yawIdx = Math.max(0, Math.min(8, yawIdx));
            pitchIdx = Math.max(0, Math.min(4, pitchIdx));
            int size = 52; // cabeca ~75% do diametro do centro (v003)
            g.blit(RenderPipelines.GUI_TEXTURED, HEAD_3D,
                    cx - size / 2, cy - size / 2,
                    yawIdx * 96f, (expr * 5 + pitchIdx) * 96f,
                    size, size, 96, 96, 864, 2880);
            // gosma escorrendo do queixo
            for (int d = -1; d <= 1; d++) {
                int len = 3 + (int) ((now / 110 + (d + 1) * 29) % 10);
                g.fill(cx + d * 12, cy + 29, cx + d * 12 + 3, cy + 29 + len, 0xF205070C);
            }
        }

        private void roundedPanel(GuiGraphicsExtractor g, int x, int y, int w, int h, int accent) {
            g.fill(x + 4, y, x + w - 4, y + h, 0xD90A0D16);
            g.fill(x, y + 4, x + w, y + h - 4, 0xD90A0D16);
            g.outline(x + 4, y, w - 8, h, 0xFF3A4560);
            g.outline(x, y + 4, w, h - 8, 0xFF3A4560);
            g.fill(x + 4, y, x + w - 4, y + 2, accent);
        }

        /** fabric.78: painel direito com TODAS as infos (antes B):
         *  estagio, DNA, evolucao falta/pronto, fome numerica + barra
         *  sprite do HUD, humor, forma atual e escudo. */
        private void drawInfoPanel(GuiGraphicsExtractor g, SymbioteUiState s) {
            int x = panelX(), y = panelY(), w = PANEL_W, h = PANEL_H;
            roundedPanel(g, x, y, w, h, s.accent());
            int tx = x + 12, tw = w - 24;
            if (!s.bonded()) {
                // fabric.84: pos-morte mostra DNA do casulo, nao "sem vinculo"
                if (s.hasCocoon) g.text(font, Component.translatable(
                        "symbiote.panel.cocoon_waiting", s.cocoonDna), tx, y + 12, 0xFFB8C0D4, true);
                else g.text(font, tr("symbiote.screen.no_bond"), tx, y + 12, 0xFFB8C0D4, true);
                return;
            }
            String name = tr("symbiote.strain." + SymbioteUiState.STRAIN_KEYS[s.strain])
                    .getString().toUpperCase();
            g.text(font, name + "  •  " + Component.translatable("symbiote.panel.stage",
                            SymbioteUiState.ROMAN[s.stage()]).getString()
                    + "  •  " + tr(s.armor ? "symbiote.panel.transformed" : "symbiote.panel.human").getString(),
                    tx, y + 10, 0xFFFFFFFF, true);
            String forma = (s.morph >= 1 && s.morph <= 3) || s.morph == 5
                    ? tr("symbiote.morph." + s.morph).getString()
                            .replace(" (direita)", "").replace(" (right)", "")
                    : tr("symbiote.panel.none").getString();
            int furyRemain = s.furyRemainTicksNow();
            g.text(font, Component.translatable("symbiote.panel.form", forma,
                            tr(s.shieldOn() ? "symbiote.panel.on" : "symbiote.panel.off").getString()).getString()
                    + (s.frenzyActive ? "   " + tr("symbiote.panel.fury").getString()
                            + (furyRemain >= 0
                                    ? " " + (furyRemain + 19) / 20 + "s" : "")
                            : ""),
                    tx, y + 24, 0xFFB8C0D4, true);
            // DNA (trust sincronizado): barra personalizada aprovada
            // v001 (capsula gosma/dentes/tentaculos, helice roxa,
            // preenchimento continuo) substituindo blocos roxos.
            int dna = Math.max(0, Math.min(100, s.trust));
            g.text(font, "DNA " + dna + "/100", tx, y + 38, 0xFFB8C0D4, true);
            SymbioteUiState.dnaBar(g, tx, y + 50, tw, 16, dna);
            // Fome numerica + a MESMA barra sprite do HUD/personagem
            String humor = tr(switch (s.hungerBand()) {
                case 0 -> "symbiote.mood.calm";
                case 1 -> "symbiote.mood.angry";
                default -> "symbiote.mood.furious";
            }).getString();
            g.text(font, Component.translatable("symbiote.panel.hunger_mood", s.hunger, humor).getString(),
                    tx, y + 70, s.hunger <= 15 ? 0xFFFF5252 : 0xFFB8C0D4, true);
            // mesma placa da HUD, com canal de furia fundido v004
            SymbioteHud.drawHungerBar(g, tx, y + 84, 162, 22, s.hunger,
                    s.furyFraction());
            // Evolucao: falta/pronto item a item
            if (s.stage() >= 4) {
                g.text(font, tr("symbiote.panel.evo_complete"),
                        tx, y + 112, 0xFF7DFF9A, true);
            } else {
                g.text(font, Component.translatable("symbiote.panel.evo_to",
                        SymbioteUiState.ROMAN[s.stage() + 1]).getString(),
                        tx, y + 112, 0xFFFFFFFF, true);
                int ly = y + 126;
                for (EvoReq r : evolutionReqs(s)) {
                    boolean ok = r.value() >= r.target();
                    g.fill(tx, ly + 1, tx + 6, ly + 7,
                            ok ? 0xFF43A047 : 0xFFB02040);
                    g.text(font, r.label() + " " + Math.min(r.value(), r.target())
                            + "/" + r.target() + "  " + (ok
                                    ? tr("symbiote.panel.ready").getString()
                                    : Component.translatable("symbiote.panel.missing",
                                            r.target() - r.value()).getString()),
                            tx + 11, ly, ok ? 0xFF7DFF9A : 0xFFB8C0D4, true);
                    ly += 12;
                }
                boolean hungerOk = s.hunger >= 50;
                g.fill(tx, ly + 1, tx + 6, ly + 7,
                        hungerOk ? 0xFF43A047 : 0xFFB02040);
                g.text(font, Component.translatable("symbiote.panel.hunger_confirm", s.hunger).getString()
                        + "  " + (hungerOk ? tr("symbiote.panel.ready").getString()
                                : Component.translatable("symbiote.panel.missing", 50 - s.hunger).getString()),
                        tx + 11, ly, hungerOk ? 0xFF7DFF9A : 0xFFB8C0D4, true);
            }
            // Botao Evoluir clicavel (fica aberto apos clicar)
            int[] r = evolveRect();
            boolean ready = evolutionReady(s);
            boolean hover = mouseLocalX >= r[0] && mouseLocalX < r[0] + r[2]
                    && mouseLocalY >= r[1] && mouseLocalY < r[1] + r[3];
            g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3],
                    ready ? (hover ? 0xFF2E7D32 : 0xFF1B4D22) : 0xFF232A3D);
            g.outline(r[0], r[1], r[2], r[3],
                    ready ? 0xFF7DFF9A : 0xFF3A4560);
            String btn = s.stage() >= 4 ? tr("symbiote.panel.evo_complete").getString()
                    : ready ? Component.translatable("symbiote.panel.evolve_to",
                            SymbioteUiState.ROMAN[s.stage() + 1]).getString()
                    : tr("symbiote.panel.evolve_missing").getString();
            g.centeredText(font, btn, r[0] + r[2] / 2, r[1] + 6,
                    ready ? 0xFFFFFFFF : 0xFF8A93A8);
            // Fatia sob o mouse: nome + motivo/ativo
            if (selected >= 0) {
                Entry e = entries()[selected];
                String lock = lockedReason(e, s);
                String line = tr(e.labelKey()).getString()
                        + (lock != null ? "  (" + Component.translatable("symbiote.panel.locked", lock).getString() + ")"
                           : active(e, s) ? "  (" + tr("symbiote.panel.active").getString() + ")" : "");
                g.text(font, line, tx, y + 218, 0xFFFFFFFF, true);
                String desc = tr(e.descKey()).getString();
                int lineY = y + 230;
                for (String part : wrap(desc, tw)) {
                    if (lineY > y + h - 12) break;
                    g.text(font, part, tx, lineY, 0xFF8A93A8, true);
                    lineY += 11;
                }
            } else {
                g.text(font, tr("symbiote.panel.hover"),
                        tx, y + 218, 0xFF8A93A8, true);
            }
        }

        // ---------- fabric.96 aba SKILLS (skill tree v003 aprovada) ----------
        // Arvore arrastavel tipo conquistas: segurar o esquerdo no
        // fundo puxa, rodinha do mouse da zoom ancorado no cursor.
        // Cada nivel e um no redondo (gosma escura, dentes brancos,
        // design da rodinha, zero roxo) ligado ao pre-requisito por
        // tentaculo; capstone dourado. No comprado ganha selo ON
        // verde / OFF vermelho embaixo: esquerdo no selo liga/
        // desliga SO aquela skill, esquerdo no no nao comprado
        // desbloqueia (servidor valida essencia/estagio/DNA/pre-req).
        // Clique no canvas so dispara ao SOLTAR sem arrastar, pra
        // arrastar comecando em cima de um no nao comprar sem querer.
        private boolean skillsMode = false;
        private int skillTree = 0;
        private boolean resetArm = false;
        private final double[] panX = new double[7];
        private final double[] panY = new double[7];
        private final double[] zoom = new double[7];
        private final boolean[] viewInit = new boolean[7];
        private boolean dragArmed = false, dragMoved = false;
        private double dragDist = 0;
        private String pendingAction = null;

        private static final int COL_W = 54, ROW_H = 42;
        // Layout em coordenadas de mundo (antes de pan/zoom), calculado
        // uma vez do catalogo: x pela profundidade, y pela ramificacao
        // (ordem de aparicao na arvore); capstone uma coluna depois da
        // ramificacao mais longa, na fileira do meio.
        private static final int[] NODE_WX, NODE_WY, PREREQ_IDX;
        private static final int[] TREE_ROWS = new int[7];
        private static final int[] TREE_WORLD_W = new int[7];
        private static final int[] TREE_WORLD_H = new int[7];
        static {
            int n = SymbioteSkills.NODES.size();
            NODE_WX = new int[n]; NODE_WY = new int[n]; PREREQ_IDX = new int[n];
            int[] maxDepth = new int[7];
            java.util.List<java.util.List<Integer>> branchRows = new java.util.ArrayList<>();
            for (int t = 0; t < 7; t++) branchRows.add(new java.util.ArrayList<>());
            for (int i = 0; i < n; i++) {
                var node = SymbioteSkills.NODES.get(i);
                PREREQ_IDX[i] = node.prereq() == null ? -1
                        : SymbioteSkills.indexOf(node.prereq());
                if (node.capstone()) continue;
                maxDepth[node.tree()] = Math.max(maxDepth[node.tree()], node.depth());
                var rows = branchRows.get(node.tree());
                if (!rows.contains(node.branch())) rows.add(node.branch());
                NODE_WX[i] = (node.depth() - 1) * COL_W;
                NODE_WY[i] = rows.indexOf(node.branch()) * ROW_H;
            }
            for (int t = 0; t < 7; t++) {
                TREE_ROWS[t] = branchRows.get(t).size();
                TREE_WORLD_W[t] = (maxDepth[t] + 1) * COL_W;
                TREE_WORLD_H[t] = Math.max(1, TREE_ROWS[t] - 1) * ROW_H;
            }
            for (int i = 0; i < n; i++) {
                var node = SymbioteSkills.NODES.get(i);
                if (!node.capstone()) continue;
                NODE_WX[i] = maxDepth[node.tree()] * COL_W;
                NODE_WY[i] = TREE_WORLD_H[node.tree()] / 2;
            }
        }

        private int ox() { return width / 2 - 256; }
        private int oy() { return height / 2 - 132; }
        /** Janela da arvore (canvas arrastavel) no layout sem escala. */
        private int[] viewportRect() { return new int[]{ox() + 104, oy() + 50, 392, 152}; }
        private int[] treeBtnRect(int t) { return new int[]{ox() + 12, oy() + 36 + t * 27, 86, 24}; }
        private int[] instantRect(int i) {
            int[] vp = viewportRect();
            return new int[]{vp[0] + i * 99, oy() + 206, 95, 18};
        }
        private int[] resetRect() { return new int[]{ox() + 306, oy() + 228, 190, 20}; }

        private boolean inRect(double lx, double ly, int[] r) {
            return lx >= r[0] && lx < r[0] + r[2] && ly >= r[1] && ly < r[1] + r[3];
        }

        private void ensureView(int tree) {
            if (viewInit[tree]) return;
            viewInit[tree] = true;
            int[] vp = viewportRect();
            // Zoom inicial mostra a arvore quase toda sem ficar
            // ilegivel: arvore alta (Armadura, 14 fileiras) comeca
            // mais longe, curta (Paxel) mais perto.
            zoom[tree] = Math.clamp(
                    vp[3] / (double) Math.max(1, TREE_WORLD_H[tree] + ROW_H) * 1.7,
                    0.55, 0.9);
            panX[tree] = 46;
            // Arvore mais alta que a janela comeca pelo topo (primeiras
            // ramificacoes visiveis); curta comeca centralizada.
            panY[tree] = TREE_WORLD_H[tree] * zoom[tree] <= vp[3]
                    ? (vp[3] - TREE_WORLD_H[tree] * zoom[tree]) / 2.0 : 34;
            clampPan(tree);
        }

        private void clampPan(int tree) {
            int[] vp = viewportRect();
            double z = zoom[tree];
            double loX = vp[2] - 70 - TREE_WORLD_W[tree] * z, hiX = 70;
            panX[tree] = loX > hiX ? (vp[2] - TREE_WORLD_W[tree] * z) / 2.0
                    : Math.clamp(panX[tree], loX, hiX);
            double loY = vp[3] - 46 - TREE_WORLD_H[tree] * z, hiY = 46;
            panY[tree] = loY > hiY ? (vp[3] - TREE_WORLD_H[tree] * z) / 2.0
                    : Math.clamp(panY[tree], loY, hiY);
        }

        private double[] nodeCenter(int idx) {
            int[] vp = viewportRect();
            double z = zoom[skillTree];
            return new double[]{vp[0] + panX[skillTree] + NODE_WX[idx] * z,
                    vp[1] + panY[skillTree] + NODE_WY[idx] * z};
        }

        private int nodeRadius(int idx) {
            var node = SymbioteSkills.NODES.get(idx);
            return Math.max(8, (int) Math.round(
                    (node.capstone() ? 18 : 15) * zoom[skillTree]));
        }

        private int[] seloRect(int idx) {
            double[] c = nodeCenter(idx);
            return new int[]{(int) Math.round(c[0]) - 12,
                    (int) Math.round(c[1]) + nodeRadius(idx) + 3, 24, 11};
        }

        // fabric.99: botao ON/OFF da fileira inteira (pedido do Davi:
        // desligar Fire Aspect exigia 5 cliques, um por nivel). Pilula
        // acima do primeiro no da ramificacao, no lugar do rotulo
        // solto: "Chama ON"/"Chama OFF", esquerdo alterna TODOS os
        // nos comprados da fileira. Selo individual continua igual.
        // Estado: -1 nada comprado, 0 tudo OFF, 1 algo ON.
        private int branchState(SymbioteUiState s, int branch) {
            boolean anyBought = false;
            for (int i = 0; i < SymbioteSkills.NODES.size(); i++) {
                var n = SymbioteSkills.NODES.get(i);
                if (n.branch() != branch || n.capstone()) continue;
                if (SymbioteSkills.bought(s.skillLevels, i)) {
                    anyBought = true;
                    if (SymbioteSkills.toggleOf(s.skillToggles, i)) return 1;
                }
            }
            return anyBought ? 0 : -1;
        }

        private String branchPillText(SymbioteUiState s, int idx) {
            var node = SymbioteSkills.NODES.get(idx);
            return node.branchName()
                    + (branchState(s, node.branch()) == 1 ? " ON" : " OFF");
        }

        private int[] branchPillRect(SymbioteUiState s, int idx) {
            double[] c = nodeCenter(idx);
            int w = font.width(branchPillText(s, idx)) + 10;
            return new int[]{(int) Math.round(c[0]) - w / 2,
                    (int) Math.round(c[1]) - nodeRadius(idx) - 16, w, 12};
        }

        /** Ramificacoes fechadas da arvore (espelho local: o metodo
         *  do servidor e package-private, cliente nao alcanca). */
        private int branchesComplete(String levels, int tree) {
            java.util.List<Integer> branches = new java.util.ArrayList<>();
            for (var node : SymbioteSkills.NODES)
                if (node.tree() == tree && !node.capstone()
                        && !branches.contains(node.branch()))
                    branches.add(node.branch());
            int done = 0;
            for (int b : branches) {
                boolean all = true;
                for (int i = 0; i < SymbioteSkills.NODES.size(); i++) {
                    var node = SymbioteSkills.NODES.get(i);
                    if (node.tree() == tree && node.branch() == b
                            && !SymbioteSkills.bought(levels, i)) { all = false; break; }
                }
                if (all) done++;
            }
            return done;
        }

        private record SkillInfo(boolean bought, boolean on, boolean stageOk,
                                 boolean dnaOk, boolean prereqOk, boolean capOk,
                                 boolean afford, int cost, int branches) {
            boolean unlockable() {
                return !bought && stageOk && dnaOk && prereqOk && capOk && afford;
            }
        }

        private SkillInfo skillInfo(SymbioteUiState s, int idx) {
            var node = SymbioteSkills.NODES.get(idx);
            int cost = SymbioteSkills.costOf(node, s.skillLevels);
            int branches = node.capstone()
                    ? branchesComplete(s.skillLevels, node.tree()) : 0;
            return new SkillInfo(
                    SymbioteSkills.bought(s.skillLevels, idx),
                    SymbioteSkills.toggleOf(s.skillToggles, idx),
                    s.stage() >= SymbioteSkills.TREE_STAGE[node.tree()],
                    s.trust >= node.reqDna(),
                    PREREQ_IDX[idx] < 0
                            || SymbioteSkills.bought(s.skillLevels, PREREQ_IDX[idx]),
                    !node.capstone() || branches >= 2,
                    s.essence >= cost, cost, branches);
        }

        // Icone do no: string do catalogo -> item vanilla. ItemStack
        // em cache (criar por frame x nos visiveis e desperdicio);
        // icone desconhecido cai na letra do nome (fallback).
        private static final java.util.Map<String, ItemStack> ICON_CACHE =
                new java.util.HashMap<>();

        private static Item iconItem(String icon) {
            return switch (icon) {
                case "pickaxe" -> Items.NETHERITE_PICKAXE;
                case "diamond" -> Items.DIAMOND;
                case "chest" -> Items.CHEST;
                case "log" -> Items.OAK_LOG;
                case "mountain" -> Items.OBSIDIAN;
                case "sword" -> Items.NETHERITE_SWORD;
                case "gold" -> Items.GOLDEN_APPLE;
                case "blood" -> Items.REDSTONE;
                case "sweep" -> Items.GOLDEN_SWORD;
                case "wind" -> Items.WIND_CHARGE;
                case "fire" -> Items.BLAZE_POWDER;
                case "bone" -> Items.BONE;
                case "spider" -> Items.SPIDER_EYE;
                case "skull" -> Items.WITHER_SKELETON_SKULL;
                case "mace" -> Items.MACE;
                case "anvil" -> Items.ANVIL;
                case "shield_break" -> Items.IRON_AXE;
                case "quake" -> Items.TNT;
                case "meteor" -> Items.FIRE_CHARGE;
                case "shield" -> Items.SHIELD;
                case "arrow" -> Items.ARROW;
                case "shell" -> Items.TURTLE_HELMET;
                case "bow" -> Items.BOW;
                case "teeth" -> Items.QUARTZ;
                case "devourer" -> Items.ENDER_EYE;
                case "feather" -> Items.FEATHER;
                case "rocket" -> Items.FIREWORK_ROCKET;
                case "wings" -> Items.ELYTRA;
                case "skin" -> Items.LEATHER;
                case "heart" -> Items.APPLE;
                case "heart_extra" -> Items.GOLDEN_APPLE;
                case "thorns" -> Items.CACTUS;
                case "armor" -> Items.NETHERITE_CHESTPLATE;
                case "bubble" -> Items.HEART_OF_THE_SEA;
                case "water" -> Items.WATER_BUCKET;
                case "boots" -> Items.NETHERITE_BOOTS;
                case "soul" -> Items.SOUL_SAND;
                case "sneak" -> Items.RABBIT_FOOT;
                case "tnt" -> Items.TNT;
                case "immortal" -> Items.TOTEM_OF_UNDYING;
                default -> null;
            };
        }

        private static ItemStack iconStack(String icon) {
            if (!ICON_CACHE.containsKey(icon)) {
                Item item = iconItem(icon);
                ICON_CACHE.put(icon, item == null ? null : new ItemStack(item));
            }
            return ICON_CACHE.get(icon);
        }

        private static final Item[] TREE_ICONS = {Items.NETHERITE_PICKAXE,
                Items.NETHERITE_SWORD, Items.MACE, Items.SHIELD, Items.BOW,
                Items.ELYTRA, Items.NETHERITE_CHESTPLATE};
        private static final Item[] INSTANT_ICONS = {Items.NETHERITE_PICKAXE,
                Items.NETHERITE_AXE, Items.NETHERITE_SHOVEL, Items.NETHERITE_HOE};
        private static final String[] INSTANT_NAMES =
                {"Picareta", "Machado", "Pá", "Enxada"};

        private void drawChips(GuiGraphicsExtractor g, SymbioteUiState s) {
            // fabric.91: os chips em si sao botoes reais (ChipButton,
            // desenhados pelo super no fim); aqui so pontos/dica.
            if (!skillsMode)
                g.text(font, "Tab: skills", ox() + 140, oy() + 10,
                        0xFF8A93A8, true);
            if (skillsMode) {
                String pts = "Essência Simbiótica: " + s.essence + " livre"
                        + (s.essenceSpent > 0 ? "  •  gasta " + s.essenceSpent : "");
                g.text(font, pts, ox() + 500 - font.width(pts), oy() + 10,
                        0xFFFFD54F, true);
            }
        }

        /** Circulo de gosma com dentes brancos em volta (rodinha). */
        private void gooCircle(GuiGraphicsExtractor g, int cx, int cy, int r,
                               int fill, int ring, int teeth) {
            for (int dy = -r; dy <= r; dy++) {
                int half = (int) Math.sqrt(Math.max(0, r * r - dy * dy));
                g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, ring);
            }
            int ir = Math.max(1, r - 2);
            for (int dy = -ir; dy <= ir; dy++) {
                int half = (int) Math.sqrt(Math.max(0, ir * ir - dy * dy));
                g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, fill);
            }
            int ts = Math.max(2, r / 5);
            for (int k = 0; k < 10; k++) {
                double a = k * Math.PI * 2 / 10 + 0.31;
                int tx = cx + (int) Math.round(Math.cos(a) * (r + 1));
                int ty = cy + (int) Math.round(Math.sin(a) * (r + 1));
                g.fill(tx - ts / 2, ty - ts / 2, tx - ts / 2 + ts,
                        ty - ts / 2 + ts, teeth);
            }
        }

        /** Tentaculo ligando pre-requisito -> no (curva com barriga). */
        private void drawTentacle(GuiGraphicsExtractor g, double[] a, double[] b,
                                  int body, int vein, int[] vp) {
            double mx = (a[0] + b[0]) / 2, my = (a[1] + b[1]) / 2
                    + Math.min(16, Math.abs(b[0] - a[0]) * 0.18);
            int steps = 20;
            for (int i = 0; i <= steps; i++) {
                double t = i / (double) steps, u = 1 - t;
                int px = (int) Math.round(u * u * a[0] + 2 * u * t * mx + t * t * b[0]);
                int py = (int) Math.round(u * u * a[1] + 2 * u * t * my + t * t * b[1]);
                if (px < vp[0] - 4 || px > vp[0] + vp[2] + 4
                        || py < vp[1] - 4 || py > vp[1] + vp[3] + 4) continue;
                int thick = 1 + (int) Math.round(Math.sin(t * Math.PI) * 1.6);
                g.fill(px - thick, py - thick, px + thick + 1, py + thick + 1, body);
                if (i % 3 == 0) g.fill(px, py, px + 1, py + 1, vein);
            }
        }

        private boolean nearViewport(double[] c, int[] vp, int margin) {
            return c[0] >= vp[0] - margin && c[0] <= vp[0] + vp[2] + margin
                    && c[1] >= vp[1] - margin && c[1] <= vp[1] + vp[3] + margin;
        }

        private void drawSkills(GuiGraphicsExtractor g, SymbioteUiState s, long now) {
            ensureView(skillTree);
            roundedPanel(g, ox() + 6, oy() + 28, 500, 230, 0xFFB02040);
            int[] vp = viewportRect();
            // Fundo do canvas: gosma escura + pontinhos que andam com
            // o pan (sensacao de arrastar igual conquistas).
            g.fill(vp[0], vp[1], vp[0] + vp[2], vp[1] + vp[3], 0xE605070C);
            double z = zoom[skillTree];
            int dotGapX = Math.max(14, (int) (COL_W * z));
            int dotGapY = Math.max(12, (int) (ROW_H * z));
            int offX = (int) Math.floorMod(Math.round(panX[skillTree]), dotGapX);
            int offY = (int) Math.floorMod(Math.round(panY[skillTree]), dotGapY);
            for (int dx = vp[0] + offX; dx < vp[0] + vp[2]; dx += dotGapX)
                for (int dy = vp[1] + offY; dy < vp[1] + vp[3]; dy += dotGapY)
                    g.fill(dx, dy, dx + 2, dy + 2, 0xFF141A28);

            // Tentaculos primeiro (nos desenham por cima das pontas).
            for (int i = 0; i < SymbioteSkills.NODES.size(); i++) {
                var node = SymbioteSkills.NODES.get(i);
                if (node.tree() != skillTree) continue;
                double[] c = nodeCenter(i);
                if (node.capstone()) {
                    // Sem pre-requisito: fio dourado pontilhado vindo
                    // da esquerda sugere o no final da arvore.
                    if (!nearViewport(c, vp, 70)) continue;
                    for (int px = (int) c[0] - (int) (COL_W * z); px < c[0] - 14; px += 6)
                        if (px > vp[0] && px < vp[0] + vp[2])
                            g.fill(px, (int) c[1] - 1, px + 3, (int) c[1] + 1, 0xFF8A6D1F);
                    continue;
                }
                if (PREREQ_IDX[i] < 0) continue;
                double[] a = nodeCenter(PREREQ_IDX[i]);
                if (!nearViewport(a, vp, 80) && !nearViewport(c, vp, 80)) continue;
                SkillInfo info = skillInfo(s, i);
                boolean chainOn = info.bought() && info.on();
                drawTentacle(g, a, c,
                        chainOn ? 0xFF12281A : 0xFF0D1017,
                        chainOn ? 0xFF7DFF9A
                                : info.prereqOk() ? 0xFF5A6478 : 0xFF2A3040, vp);
            }

            // Nos + selos; hover vira tooltip no fim.
            int hover = -1;
            for (int i = 0; i < SymbioteSkills.NODES.size(); i++) {
                var node = SymbioteSkills.NODES.get(i);
                if (node.tree() != skillTree) continue;
                double[] c = nodeCenter(i);
                if (!nearViewport(c, vp, 34)) continue;
                int cx = (int) Math.round(c[0]), cy = (int) Math.round(c[1]);
                int r = nodeRadius(i);
                SkillInfo info = skillInfo(s, i);
                boolean isHover = inRect(mouseLocalX, mouseLocalY, vp)
                        && Math.hypot(mouseLocalX - c[0], mouseLocalY - c[1])
                                <= Math.max(r, 11);
                if (isHover) hover = i;
                boolean locked = !info.stageOk() || !info.dnaOk() || !info.prereqOk()
                        || !info.capOk();
                int ring = node.capstone() ? 0xFFFFD54F
                        : info.bought() && info.on() ? 0xFF43A047
                        : info.bought() ? 0xFF7A2A2A
                        : info.unlockable() ? ((now / 400) % 2 == 0
                                ? 0xFFFFFFFF : 0xFFB8C0D4)
                        : locked ? 0xFF2E3444 : 0xFF5A6478;
                if (isHover) ring = 0xFFFFFFFF;
                int teeth = node.capstone() ? 0xFFFFD54F
                        : locked && !info.bought() ? 0xFF6A7285 : 0xFFF5F2E8;
                gooCircle(g, cx, cy, r, 0xF205070C, ring, teeth);
                // Icone vanilla no centro, escalado com o zoom.
                ItemStack stack = iconStack(node.icon());
                if (stack != null) {
                    float iconScale = (float) Math.clamp(r * 1.15 / 16.0, 0.5, 1.6);
                    g.pose().pushMatrix();
                    g.pose().translate(cx, cy);
                    g.pose().scale(iconScale, iconScale);
                    g.item(stack, -8, -8);
                    g.pose().popMatrix();
                } else {
                    g.centeredText(font, node.name().substring(0, 1),
                            cx, cy - 4, 0xFFFFFFFF);
                }
                if (locked && !info.bought()) { // veu escuro = travado
                    int ir = Math.max(1, r - 2);
                    for (int dy = -ir; dy <= ir; dy += 2) {
                        int half = (int) Math.sqrt(Math.max(0, ir * ir - dy * dy));
                        g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1,
                                0x8C05070C);
                    }
                }
                if (node.level() > 1) { // selinho do nivel da cadeia
                    int bx = cx + r - 3, by = cy - r + 3;
                    gooCircle(g, bx, by, 6, 0xFF0A0D16, 0xFF5A6478, 0xFF0A0D16);
                    g.centeredText(font, "" + node.level(), bx, by - 4, 0xFFFFFFFF);
                }
                if (node.prereq() == null && z >= 0.55) {
                    if (node.capstone()) {
                        if (cy - r - 13 > vp[1])
                            g.centeredText(font, "FINAL", cx, cy - r - 13,
                                    0xFFFFD54F);
                    } else if (branchState(s, node.branch()) >= 0) {
                        // fabric.99: pilula clicavel da fileira inteira
                        int[] pr = branchPillRect(s, i);
                        if (pr[1] > vp[1]) {
                            boolean on = branchState(s, node.branch()) == 1;
                            boolean hoverPill = inRect(mouseLocalX, mouseLocalY, pr);
                            g.fill(pr[0], pr[1], pr[0] + pr[2], pr[1] + pr[3],
                                    on ? (hoverPill ? 0xFF2E7D32 : 0xFF1B4D22)
                                            : (hoverPill ? 0xFF6D2424 : 0xFF4D1B1B));
                            g.outline(pr[0], pr[1], pr[2], pr[3],
                                    on ? 0xFF7DFF9A : 0xFFFF5252);
                            g.centeredText(font, branchPillText(s, i),
                                    pr[0] + pr[2] / 2, pr[1] + 2, 0xFFFFFFFF);
                        }
                    } else if (cy - r - 13 > vp[1]) {
                        g.centeredText(font, node.branchName(), cx, cy - r - 13,
                                0xFF8A93A8);
                    }
                }
                if (info.bought()) { // selo ON/OFF clicavel embaixo
                    int[] sr = seloRect(i);
                    g.fill(sr[0], sr[1], sr[0] + sr[2], sr[1] + sr[3],
                            info.on() ? 0xFF1B4D22 : 0xFF4D1B1B);
                    g.outline(sr[0], sr[1], sr[2], sr[3],
                            info.on() ? 0xFF7DFF9A : 0xFFFF5252);
                    g.centeredText(font, info.on() ? "ON" : "OFF",
                            sr[0] + sr[2] / 2, sr[1] + 2, 0xFFFFFFFF);
                }
            }

            // Mascara: coluna/cabecalho/rodape redesenham por cima do
            // canvas (no na borda nao vaza pra fora da janela).
            g.fill(ox() + 8, oy() + 30, vp[0] - 2, oy() + 256, 0xF20A0D16);
            g.fill(vp[0] - 2, oy() + 30, ox() + 504, vp[1] - 2, 0xF20A0D16);
            g.fill(vp[0] - 2, vp[1] + vp[3] + 2, ox() + 504, oy() + 256, 0xF20A0D16);
            g.outline(vp[0], vp[1], vp[2], vp[3], 0xFF3A4560);

            drawSkillHeader(g, s, vp);
            drawTreeColumn(g, s);
            drawSkillFooter(g, s, vp);
            if (hover >= 0) drawSkillTooltip(g, s, hover);
        }

        private void drawSkillHeader(GuiGraphicsExtractor g, SymbioteUiState s, int[] vp) {
            String title = SymbioteSkills.TREES[skillTree].toUpperCase()
                    + "  •  E" + SymbioteSkills.TREE_STAGE[skillTree] + "+";
            g.text(font, title, vp[0], oy() + 36, 0xFFFFFFFF, true);
            int bought = 0, total = 0;
            for (int i = 0; i < SymbioteSkills.NODES.size(); i++) {
                if (SymbioteSkills.NODES.get(i).tree() != skillTree) continue;
                total++;
                if (SymbioteSkills.bought(s.skillLevels, i)) bought++;
            }
            String right = "compradas " + bought + "/" + total
                    + "  •  ramificações fechadas "
                    + branchesComplete(s.skillLevels, skillTree) + "/2 p/ final";
            g.text(font, right, vp[0] + vp[2] - font.width(right), oy() + 36,
                    0xFF8A93A8, true);
        }

        private void drawTreeColumn(GuiGraphicsExtractor g, SymbioteUiState s) {
            for (int t = 0; t < 7; t++) {
                int[] r = treeBtnRect(t);
                boolean on = t == skillTree;
                boolean lockedTree = s.stage() < SymbioteSkills.TREE_STAGE[t];
                boolean hover = inRect(mouseLocalX, mouseLocalY, r);
                g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3],
                        on ? 0xCCB02040 : lockedTree ? 0xB33A3A42
                                : hover ? 0xCC1A2233 : 0xB30A0D16);
                g.outline(r[0], r[1], r[2], r[3],
                        on ? 0xFFFFFFFF : 0xFF3A4560);
                g.item(new ItemStack(TREE_ICONS[t]), r[0] + 3, r[1] + 4);
                int bought = 0, total = 0;
                for (int i = 0; i < SymbioteSkills.NODES.size(); i++) {
                    if (SymbioteSkills.NODES.get(i).tree() != t) continue;
                    total++;
                    if (SymbioteSkills.bought(s.skillLevels, i)) bought++;
                }
                g.text(font, SymbioteSkills.TREES[t], r[0] + 22, r[1] + 3,
                        on ? 0xFFFFFFFF : 0xFFB8C0D4, true);
                g.text(font, lockedTree
                                ? "E" + SymbioteSkills.TREE_STAGE[t] + " travada"
                                : bought + "/" + total,
                        r[0] + 22, r[1] + 14, 0xFF8A93A8, true);
            }
            g.text(font, "zoom " + Math.round(zoom[skillTree] * 100) + "%",
                    ox() + 12, oy() + 232, 0xFF8A93A8, true);
        }

        private void drawSkillFooter(GuiGraphicsExtractor g, SymbioteUiState s, int[] vp) {
            if (skillTree == 0) {
                // Quebra instantanea por funcao da paxel (fabric.96):
                // botao separado por ferramenta, estado salvo no server.
                for (int i = 0; i < 4; i++) {
                    int[] r = instantRect(i);
                    boolean on = s.instantOn(i);
                    boolean hover = inRect(mouseLocalX, mouseLocalY, r);
                    g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3],
                            on ? (hover ? 0xFF2E7D32 : 0xFF1B4D22)
                                    : (hover ? 0xFF6D2424 : 0xFF4D1B1B));
                    g.outline(r[0], r[1], r[2], r[3],
                            on ? 0xFF7DFF9A : 0xFFFF5252);
                    g.item(new ItemStack(INSTANT_ICONS[i]), r[0] + 3, r[1] + 1);
                    g.text(font, INSTANT_NAMES[i] + (on ? " ON" : " OFF"),
                            r[0] + 22, r[1] + 5, 0xFFFFFFFF, true);
                }
            } else {
                g.text(font, "Quebra instantânea (picareta/machado/pá/enxada): aba Paxel",
                        vp[0], oy() + 211, 0xFF8A93A8, true);
            }
            g.text(font, "Arrasta • rodinha zoom", vp[0], oy() + 234,
                    0xFF8A93A8, true);
            int[] rr = resetRect();
            int refund = (int) Math.round(s.essenceSpent * 0.8);
            boolean hover = inRect(mouseLocalX, mouseLocalY, rr);
            g.fill(rr[0], rr[1], rr[0] + rr[2], rr[1] + rr[3],
                    resetArm ? 0xFF4D1B1B : hover ? 0xCC1A2233 : 0xB30A0D16);
            g.outline(rr[0], rr[1], rr[2], rr[3],
                    resetArm ? 0xFFFF5252 : 0xFF3A4560);
            g.centeredText(font, resetArm
                            ? "Certeza? Clique de novo"
                            : "Refazer skills (volta 80%: " + refund + ")",
                    rr[0] + rr[2] / 2, rr[1] + 6,
                    s.essenceSpent > 0 ? 0xFFB8C0D4 : 0xFF5A6478);
        }

        private void drawSkillTooltip(GuiGraphicsExtractor g, SymbioteUiState s, int idx) {
            var node = SymbioteSkills.NODES.get(idx);
            SkillInfo info = skillInfo(s, idx);
            java.util.List<String[]> lines = new java.util.ArrayList<>();
            lines.add(new String[]{node.name() + (node.capstone() ? "  •  FINAL" : ""),
                    node.capstone() ? "gold" : "white"});
            lines.add(new String[]{SymbioteSkills.TREES[node.tree()] + " • "
                    + node.branchName(), "gray"});
            for (String part : wrap(node.desc(), 196))
                lines.add(new String[]{part, "light"});
            if (info.bought()) {
                lines.add(new String[]{"Comprada • estado: "
                        + (info.on() ? "ON (ligada)" : "OFF (desligada)"),
                        info.on() ? "green" : "red"});
                if (node.capstone() && info.on() && s.hunger <= 50)
                    lines.add(new String[]{"Suspensa: fome muito brava (coma!)", "red"});
                lines.add(new String[]{"Clique esquerdo no selo "
                        + (info.on() ? "ON" : "OFF") + " p/ "
                        + (info.on() ? "desligar" : "ligar") + " só ela", "gray"});
                if (!node.capstone())
                    lines.add(new String[]{"Pilula " + node.branchName()
                            + " ON/OFF acima do 1º nó: fileira inteira",
                            "gray"});
            } else {
                lines.add(new String[]{"Custo: " + info.cost()
                        + " de essência (livre: " + s.essence + ")",
                        info.afford() ? "gold" : "red"});
                StringBuilder req = new StringBuilder("Requisito: E"
                        + SymbioteSkills.TREE_STAGE[node.tree()]);
                if (node.reqDna() > 0)
                    req.append(" + DNA ").append(node.reqDna())
                            .append(" (atual ").append(s.trust).append(")");
                if (PREREQ_IDX[idx] >= 0)
                    req.append(" + ").append(
                            SymbioteSkills.NODES.get(PREREQ_IDX[idx]).name());
                if (node.capstone())
                    req.append(" + fechar 2 ramificações (atual ")
                            .append(info.branches()).append(")");
                for (String part : wrap(req.toString(), 196))
                    lines.add(new String[]{part,
                            info.stageOk() && info.dnaOk() && info.prereqOk()
                                    && info.capOk() ? "gray" : "red"});
                lines.add(new String[]{info.unlockable()
                                ? "Clique esquerdo no nó: desbloquear"
                                : !info.afford() && info.stageOk() && info.dnaOk()
                                        && info.prereqOk() && info.capOk()
                                        ? "Essência insuficiente (mata mob mais forte)"
                                        : "Travada: cumpre o requisito acima",
                        info.unlockable() ? "green" : "red"});
            }
            int w = 212, h = lines.size() * 11 + 10;
            int tx = (int) mouseLocalX + 14, ty = (int) mouseLocalY + 12;
            if (tx + w > ox() + 506) tx = (int) mouseLocalX - w - 10;
            tx = Math.max(ox() + 8, tx);
            ty = Math.clamp(ty, oy() + 30, Math.max(oy() + 30, oy() + 258 - h));
            g.fill(tx, ty, tx + w, ty + h, 0xF20A0D16);
            g.outline(tx, ty, w, h, node.capstone() ? 0xFFFFD54F
                    : info.bought() ? (info.on() ? 0xFF43A047 : 0xFF7A2A2A)
                    : info.unlockable() ? 0xFFFFFFFF : 0xFF3A4560);
            int ly = ty + 5;
            for (String[] line : lines) {
                int color = switch (line[1]) {
                    case "gold" -> 0xFFFFD54F;
                    case "green" -> 0xFF7DFF9A;
                    case "red" -> 0xFFFF5252;
                    case "gray" -> 0xFF8A93A8;
                    case "light" -> 0xFFB8C0D4;
                    default -> 0xFFFFFFFF;
                };
                g.text(font, line[0], tx + 8, ly, color, true);
                ly += 11;
            }
        }

        /** fabric.96: SO clique esquerdo age no menu X (o mouseClicked
         *  engole direito/meio antes de chegar aqui). Retorna true se
         *  consumiu; na FORMA fora dos chips retorna false p/ rodinha. */
        private boolean clickSkills(double lx, double ly) {
            // Chips FORMA/SKILLS (fabric.91: area maior que o desenho,
            // metade esquerda = FORMA, metade direita = SKILLS)
            for (int i = 0; i < 2; i++) {
                int[] chip = {ox() + i * 70, oy() - 2, 70, 30};
                if (inRect(lx, ly, chip)) {
                    setSkillsMode(i == 1);
                    return true;
                }
            }
            if (!skillsMode) return false;
            ensureView(skillTree);
            for (int t = 0; t < 7; t++) {
                if (inRect(lx, ly, treeBtnRect(t))) {
                    skillTree = t;
                    resetArm = false;
                    ensureView(t);
                    goo(SymbioteSounds.TENDRIL_EXTEND, 0.9f, 0.3f);
                    return true;
                }
            }
            if (skillTree == 0) {
                for (int i = 0; i < 4; i++) {
                    if (inRect(lx, ly, instantRect(i))) {
                        SymbioteClient.sendAction("skill:instant:" + i);
                        goo(SymbioteSounds.TENDRIL_GRIP, 1.0f, 0.4f);
                        return true;
                    }
                }
            }
            if (inRect(lx, ly, resetRect())) {
                SymbioteUiState s = state();
                if (s.essenceSpent <= 0) {
                    goo(SymbioteSounds.TENDRIL_RETRACT, 0.7f, 0.35f);
                } else if (resetArm) {
                    SymbioteClient.sendAction("skill:reset");
                    resetArm = false;
                    goo(SymbioteSounds.VOICE_RISE, 0.9f, 0.45f);
                } else {
                    resetArm = true;
                    goo(SymbioteSounds.TENDRIL_RETRACT, 0.8f, 0.35f);
                }
                return true;
            }
            int[] vp = viewportRect();
            if (inRect(lx, ly, vp)) {
                // Arma arrasto/clique: a acao so dispara ao soltar sem
                // arrastar (mouseReleased); arrastar puxa a arvore.
                dragArmed = true;
                dragMoved = false;
                dragDist = 0;
                pendingAction = null;
                SymbioteUiState s = state();
                // fabric.99: pilula da fileira antes dos selos/nos
                for (int i = 0; i < SymbioteSkills.NODES.size(); i++) {
                    var node = SymbioteSkills.NODES.get(i);
                    if (node.tree() != skillTree || node.capstone()
                            || node.prereq() != null) continue;
                    if (branchState(s, node.branch()) >= 0
                            && inRect(lx, ly, branchPillRect(s, i))) {
                        pendingAction = "skill:branch:" + node.branch();
                        return true;
                    }
                }
                for (int i = 0; i < SymbioteSkills.NODES.size(); i++) {
                    var node = SymbioteSkills.NODES.get(i);
                    if (node.tree() != skillTree) continue;
                    if (SymbioteSkills.bought(s.skillLevels, i)
                            && inRect(lx, ly, seloRect(i))) {
                        pendingAction = "skill:toggle:" + node.id();
                        return true;
                    }
                }
                for (int i = 0; i < SymbioteSkills.NODES.size(); i++) {
                    var node = SymbioteSkills.NODES.get(i);
                    if (node.tree() != skillTree) continue;
                    double[] c = nodeCenter(i);
                    if (Math.hypot(lx - c[0], ly - c[1])
                            <= Math.max(nodeRadius(i), 11)) {
                        if (!SymbioteSkills.bought(s.skillLevels, i))
                            pendingAction = "skill:unlock:" + node.id();
                        return true;
                    }
                }
                return true;
            }
            return true; // esquerdo na aba nao vaza pra rodinha
        }

        private void drawSidePanels(GuiGraphicsExtractor g, int cx, int cy, SymbioteUiState s) {
            float k = uiScale();
            int halfW = (int) ((width / 2.0) / k), halfH = (int) ((height / 2.0) / k);
            int pw = Math.max(92, Math.min(132, halfW - 126)), ph = 96;
            int lx = Math.max(cx - halfW + 4, cx - 118 - pw), ly = cy - ph / 2;
            int rx = Math.min(cx + halfW - pw - 4, cx + 118), ry = ly;
            // Esquerda: status (substitui o HUD antigo).
            roundedPanel(g, lx, ly, pw, ph, s.accent());
            if (!s.bonded()) {
                g.text(font, tr("symbiote.screen.no_bond"), lx + 10, ly + 12, 0xFFB8C0D4, true);
            } else {
                String name = tr("symbiote.strain." + SymbioteUiState.STRAIN_KEYS[s.strain])
                        .getString().toUpperCase();
                g.text(font, name, lx + 10, ly + 10, 0xFFFFFFFF, true);
                g.text(font, tr("symbiote.hud.stage").getString() + " "
                        + SymbioteUiState.ROMAN[s.stage()], lx + 10, ly + 23, 0xFFB8C0D4, true);
                g.text(font, tr("symbiote.hud.hunger").getString() + " " + s.hunger + "/100",
                        lx + 10, ly + 38, s.hunger <= 15 ? 0xFFFF5252 : 0xFFB8C0D4, true);
                SymbioteUiState.segmentedBar(g, lx + 10, ly + 50, pw - 20, 7,
                        s.hunger / 100.0, s.hunger <= 15 ? 0xFFFF5252 : s.accent());
                g.text(font, tr("symbiote.hud.mood").getString() + " " + s.mood,
                        lx + 10, ly + 64, 0xFFB8C0D4, true);
                String directive = s.directive > 0
                        ? tr("symbiote.directive." + s.directive).getString()
                        : tr("symbiote.radial.directive_none").getString();
                g.text(font, directive, lx + 10, ly + 78, 0xFF8A93A8, true);
            }
            // Direita: função selecionada.
            roundedPanel(g, rx, ry, pw, ph, 0xFF1D5FD6);
            if (selected >= 0) {
                Entry e = entries()[selected];
                g.text(font, tr(e.labelKey()), rx + 10, ry + 10, 0xFFFFFFFF, true);
                String desc = tr(e.descKey()).getString();
                int lineY = ry + 26;
                for (String line : wrap(desc, pw - 20)) {
                    g.text(font, line, rx + 10, lineY, 0xFFB8C0D4, true);
                    lineY += 11;
                    if (lineY > ry + ph - 12) break;
                }
                if (active(e, s))
                    g.text(font, tr("symbiote.wheel.active"), rx + 10, ry + ph - 16, 0xFF7DFF9A, true);
            } else {
                g.text(font, tr("symbiote.wheel.hint"), rx + 10, ry + 12, 0xFFB8C0D4, true);
            }
            g.centeredText(font, title, cx, cy - 122, 0xFFFFFFFF);
        }

        private java.util.List<String> wrap(String text, int maxWidth) {
            java.util.List<String> lines = new java.util.ArrayList<>();
            StringBuilder cur = new StringBuilder();
            for (String word : text.split(" ")) {
                String trial = cur.isEmpty() ? word : cur + " " + word;
                if (font.width(trial) > maxWidth && !cur.isEmpty()) {
                    lines.add(cur.toString());
                    cur = new StringBuilder(word);
                } else {
                    cur = new StringBuilder(trial);
                }
            }
            if (!cur.isEmpty()) lines.add(cur.toString());
            return lines;
        }
    }
}
