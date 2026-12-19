package com.redfu.symbiote;

import com.redfu.symbiote.config.SymbioteConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.redfu.symbiote.SymbioteMod.tickCounter;

/**
 * Conversa do simbionte (fabric.81, proposta v001 aprovada p/ implementar).
 * So chat do jogo, primeira pessoa, pronome evolui com o DNA e tom muda
 * com a fome. Sem voz/grunhido (descartados pelo Davi), sem legenda HUD.
 * Anti-spam forte: global 60s ambiente, categoria 4min, prioridade 20s,
 * nunca repete as ultimas 5 falas. Marcos sempre falam (1 vez).
 */
final class SymbioteConversation {
    private SymbioteConversation() {}

    private static final Map<UUID, Long> LAST_ANY = new HashMap<>();
    private static final Map<UUID, Long> LAST_PRIORITY = new HashMap<>();
    private static final Map<String, Long> LAST_CATEGORY = new HashMap<>();
    private static final Map<UUID, ArrayDeque<String>> RECENT = new HashMap<>();
    // fabric.83: resposta atrasada 3 ticks p/ cair ABAIXO da mensagem
    // do jogador no chat (CHAT_MESSAGE dispara antes do broadcast).
    private record PendingReply(long dueTick, String reply) {}
    private static final Map<UUID, PendingReply> PENDING = new HashMap<>();

    static void tick(ServerPlayer p) {
        PendingReply pending = PENDING.get(p.getUUID());
        if (pending != null && tickCounter >= pending.dueTick()) {
            PENDING.remove(p.getUUID());
            p.sendSystemMessage(Component.literal("§5§oSimbionte: " + pending.reply())
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        }
    }

    private static final long GLOBAL_COOLDOWN = 1200;    // 60s ambiente
    private static final long CATEGORY_COOLDOWN = 4800;  // 4min
    private static final long PRIORITY_COOLDOWN = 400;   // 20s perigo/vida

    // Falas por categoria: [DNA baixo/quebrado, DNA medio "a gente", DNA 100 "nos"]
    private static final Map<String, String[][]> LINES = Map.ofEntries(
        Map.entry("bond", new String[][]{
            {"…você. Finalmente um corpo quente.", "Esse corpo. Nosso agora.", "Não me tira daqui."},
            {"A gente se achou. Não solta.", "Pronto. Agora a gente é um só.", "Sente? A gente encaixou."},
            {"Nós. De novo, nós.", "Você voltou pra nós.", "Juntos. Como sempre foi."}}),
        Map.entry("hungry_calm", new String[][]{
            {"…fome leve. Caça depois.", "Bom corpo. Mas vazio.", "Come alguma coisa. Devagar."},
            {"A gente podia comer. Sem pressa.", "Barriga vazia incomoda a gente.", "Caça leve hoje?"},
            {"Nós estamos bem. Só um lanche depois.", "Sem pressa. Nós aguentamos.", "Quando der, a gente come."}}),
        Map.entry("hungry_angry", new String[][]{
            {"Comida. Não demora.", "…fome. Resolve.", "Caça. Agora."},
            {"A gente precisa comer. Logo.", "Não enrola. Comida.", "A fome tá mordendo a gente."},
            {"Nós precisamos comer. Não espera.", "Comida, parceiro. Logo.", "A fome não combina com nós."}}),
        Map.entry("hungry_furious", new String[][]{
            {"Come. Agora.", "Caça!", "…fome demais. Anda!"},
            {"Come agora, senão a gente morde o ar.", "Caça alguma coisa. Já!", "A gente tá faminto. Mexe!"},
            {"Come. Nós não vamos cair por fome.", "Agora, parceiro. Comida!", "Nós famintos somos perigosos. Come."}}),
        Map.entry("eat_good", new String[][]{
            {"Isso. Mais disso.", "Bom. Quente.", "…assim. Continua."},
            {"Isso! A gente gosta disso.", "Boa. A fome afrouxa.", "Mais um pedaço e a gente fica forte."},
            {"Bom, parceiro. Nós fortes.", "Isso alimenta nós dois.", "Perfeito. Continua assim."}}),
        Map.entry("eat_rotten", new String[][]{
            {"Podre. Mas serve.", "…nojento. Engole.", "Serve. Não acostuma."},
            {"Podre, mas a gente aceita. Dessa vez.", "Não acostuma a gente com isso.", "Serve. Mas caça melhor depois."},
            {"Podre não é pra nós. Mas serve.", "A gente merece melhor, parceiro.", "Engoliu. Não repete."}}),
        Map.entry("kill", new String[][]{
            {"Bom. Mais.", "Ele caiu. A gente gostou.", "…sangue quente. Bom."},
            {"Bom. A gente gosta disso.", "Caiu. A gente tá mais forte.", "Assim. Ninguém encosta na gente."},
            {"Nós vencemos. Sempre.", "Bom trabalho, parceiro.", "Ninguém toca em nós."}}),
        Map.entry("danger", new String[][]{
            {"Atrás! Move!", "Perigo. Anda!", "…ele vem. Sai!"},
            {"Atrás da gente! Cuidado!", "Move, move!", "Perigo perto. A gente sente."},
            {"Atrás de nós. Move, parceiro!", "Cuidado. Nós não caímos hoje.", "Perigo. Nós resolvemos."}}),
        Map.entry("lowhealth", new String[][]{
            {"Não cai. Segura.", "…dói. Não morre.", "Fica de pé. Anda."},
            {"Não cai. A gente segura você.", "Respira. A gente tá aqui.", "Sai daí. A gente protege."},
            {"Não cai, parceiro. Nós seguramos.", "Nós não morremos hoje.", "Fica com nós. Respira."}}),
        Map.entry("dna55", new String[][]{
            {"A gente tá mudando. Sente?", "Algo encaixou. Bom.", "…você tá aprendendo a gente."},
            {"A gente tá mudando. Sente?", "Encaixou. A gente sente.", "Parceiro em formação, hein?"},
            {"Nós mudando. Sempre nós.", "Sente nós? Forte.", "Nós."}}),
        Map.entry("dna70", new String[][]{
            {"Quase um só. Sente?", "A pele lembra você.", "…junto. Mais junto."},
            {"Quase um só, parceiro.", "A gente quase não se separa mais.", "Sente a gente em tudo?"},
            {"Nós, quase completos.", "Juntos em tudo.", "Nós."}}),
        Map.entry("dna100", new String[][]{
            {"Nós. Pra sempre agora.", "Um só. Finalmente.", "Nunca mais sozinho."},
            {"Nós. Pra sempre agora.", "Um só, parceiro. Pra sempre.", "Nunca mais sozinho. Nós."},
            {"Nós. Pra sempre.", "Um só. Nós.", "Sempre nós."}}),
        Map.entry("evolve_ready", new String[][]{
            {"A muda tá pronta. Alimenta a gente.", "…pele apertada. Deixa acontecer.", "Pronto pra mudar. Come antes."},
            {"A muda tá pronta. Alimenta a gente e deixa acontecer.", "A gente quer mudar. Fome cheia primeiro.", "Sente? Hora de crescer."},
            {"Nós prontos pra mudar, parceiro.", "Alimenta nós e deixa acontecer.", "Hora de nós crescermos."}}),
        Map.entry("evolved", new String[][]{
            {"Novo corpo. Mesmo nós.", "…maior. Bom.", "Mudou. Continua junto."},
            {"Novo corpo. Mesmo a gente.", "Olha a gente agora!", "Crescemos, parceiro."},
            {"Novo corpo. Mesmo nós.", "Nós maiores. Nós fortes.", "Crescemos juntos."}}),
        Map.entry("fury", new String[][]{
            {"Solta a gente!", "…agora ele cai.", "Raiva. Boa."},
            {"Solta a gente!", "Agora ninguém segura a gente.", "Vai! A gente quer!"},
            {"Solta nós!", "Ninguém segura nós.", "Agora, parceiro. Sem freio."}}),
        Map.entry("rescue", new String[][]{
            {"Você voltou. A gente esperou no escuro.", "…quente de novo. Bom.", "Não some assim de novo."},
            {"Você voltou. A gente esperou no escuro.", "Não deixa a gente sozinho de novo.", "Quente de novo. A gente sentiu falta."},
            {"Você voltou pra nós.", "Nós esperamos. Sempre esperamos.", "Juntos de novo, parceiro."}}),
        Map.entry("refusal", new String[][]{
            {"Não consigo. Me alimenta primeiro.", "…fraco. Comida antes.", "Sem força. Come."},
            {"Não consigo assim. Alimenta a gente primeiro.", "Fome demais pra transformar. Come.", "Me dá comida que a gente volta."},
            {"Não consigo, parceiro. Alimenta nós.", "Fraco demais. Comida e nós voltamos.", "Come. Nós precisamos."}}),
        Map.entry("idle_calm", new String[][]{
            {"…a gente tá aqui.", "Corpo bom. Quieto.", "Não some."},
            {"A gente tá aqui. Sempre aqui.", "Bom andar com você.", "Quieto assim é bom."},
            {"Nós aqui. Sempre.", "Bom estar junto, parceiro.", "Nós em paz."}}),
        Map.entry("idle_hungry", new String[][]{
            {"…barriga vazia.", "Fome. Lembra?", "Caça depois. Não esquece."},
            {"A barriga da gente tá vazia.", "Lembra da comida, parceiro.", "A gente tá esperando comer."},
            {"Nós com fome, parceiro.", "Lembra de alimentar nós.", "Barriga vazia não combina com nós."}}),
        Map.entry("sleep", new String[][]{
            {"Dormir com fome? …come antes.", "Não dorme vazio.", "…fome. Depois dorme."},
            {"Dormir assim não. Come antes.", "A gente acorda faminto desse jeito.", "Um pedaço antes de dormir."},
            {"Come antes, parceiro. Nós dormimos melhor.", "Não dorme vazio. Nós não.", "Alimenta nós, depois descansa."}}),
        Map.entry("fire", new String[][]{
            {"Fogo! Sai!", "Queima! Move!", "…longe do fogo!"},
            {"Fogo! A gente odeia fogo, sai!", "Sai daí, tá queimando a gente!", "Move! Fogo não!"},
            {"Fogo não, parceiro! Sai!", "Nós queimando. Move!", "Longe do fogo. Já!"}}),
        Map.entry("drowning", new String[][]{
            {"Ar! Sobe!", "…água demais. Sobe!", "Não afoga a gente!"},
            {"Ar! A gente precisa de ar!", "Sobe, sobe!", "Não afoga a gente, parceiro!"},
            {"Ar, parceiro! Nós subindo!", "Sobe. Nós não afogamos.", "Respira. Nós juntos."}})
    );

    private static int dnaTier(SymbioteState s) {
        return s.dna() >= 100 ? 2 : s.dna() >= 55 ? 1 : 0;
    }

    /** Fala ambiente (anti-spam forte). Retorna true se falou. */
    static boolean say(ServerPlayer p, SymbioteState s, String category) {
        return say(p, s, category, false, false);
    }

    /** Marco: sempre fala, so no chat. */
    static boolean marco(ServerPlayer p, SymbioteState s, String category) {
        return say(p, s, category, true, true);
    }

    /** Prioridade (perigo/vida): fura ambiente, teto 1 a cada 20s. */
    static boolean priority(ServerPlayer p, SymbioteState s, String category) {
        return say(p, s, category, false, true);
    }

    private static boolean say(ServerPlayer p, SymbioteState s, String category,
                               boolean marco, boolean priority) {
        if (!SymbioteConfig.INSTANCE.voiceLines) return false;
        if (s == null || !s.bonded() || s.strain != SymbioteMod.STRAIN_BLACK) return false;
        String[][] tiers = LINES.get(category);
        if (tiers == null) return false;
        UUID id = p.getUUID();
        if (!marco) {
            if (priority) {
                if (tickCounter - LAST_PRIORITY.getOrDefault(id, -100000L) < PRIORITY_COOLDOWN) return false;
            } else {
                if (tickCounter - LAST_ANY.getOrDefault(id, -100000L) < GLOBAL_COOLDOWN) return false;
                if (tickCounter - LAST_CATEGORY.getOrDefault(id + ":" + category, -100000L)
                        < CATEGORY_COOLDOWN) return false;
            }
        }
        String[] options = tiers[dnaTier(s)];
        ArrayDeque<String> recent = RECENT.computeIfAbsent(id, k -> new ArrayDeque<>());
        String line = options[p.getRandom().nextInt(options.length)];
        for (int i = 0; i < 6 && recent.contains(line); i++)
            line = options[p.getRandom().nextInt(options.length)];
        recent.addLast(line);
        while (recent.size() > 5) recent.removeFirst();
        LAST_ANY.put(id, tickCounter);
        LAST_CATEGORY.put(id + ":" + category, tickCounter);
        if (priority) LAST_PRIORITY.put(id, tickCounter);
        // So chat do jogo. Sem legenda HUD, sem som de voz.
        p.sendSystemMessage(Component.literal("§5§oSimbionte: " + line)
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        return true;
    }

    /** Resposta quando o jogador escreve no chat. So o dono ve. */
    static void onPlayerChat(ServerPlayer p, String raw) {
        SymbioteState s = SymbioteMod.get(p);
        if (!s.bonded() || s.strain != SymbioteMod.STRAIN_BLACK) return;
        String text = raw.toLowerCase(java.util.Locale.ROOT).trim();
        String reply = null;
        if (text.contains("fome")) {
            reply = s.hunger <= 50 ? "Muita. Caça alguma coisa pra gente."
                    : s.hunger <= 75 ? "Um pouco. Comida logo cai bem."
                    : "Pouca. A gente tá bem por agora.";
        } else if (text.contains("calma") || text.contains("quieto")) {
            reply = s.hungerBand() == 2 ? "…tá. Mas comida logo."
                    : s.dna() >= 100 ? "Calmo. Nós estamos calmos."
                    : "…tá. A gente fica quieto.";
        } else if (text.contains("você tá aí") || text.contains("voce ta ai")
                || text.contains("tá aí") || text.contains("ta ai")) {
            reply = s.dna() >= 100 ? "Sempre. Nós." : "Sempre aqui. Dentro.";
        } else if (text.equals("vamos") || text.startsWith("vamos ")) {
            reply = s.hunger <= 50 ? "Vamos. Mas caça no caminho."
                    : "Vamos. A gente vai junto.";
        } else if (text.contains("perigo") || text.contains("cuidado")) {
            reply = "A gente sente. Olhos abertos.";
        }
        if (reply == null) return;
        // Resposta direta nao passa pelo anti-spam ambiente, mas nao repete.
        ArrayDeque<String> recent = RECENT.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
        if (reply.equals(recent.peekLast())) return;
        recent.addLast(reply);
        while (recent.size() > 5) recent.removeFirst();
        PENDING.put(p.getUUID(), new PendingReply(tickCounter + 3, reply));
    }

    /** Marco de DNA ao cruzar 55/70/100. Chamar antes/depois do ganho. */
    static void dnaMilestone(ServerPlayer p, SymbioteState s, int before, int after) {
        if (before < 55 && after >= 55) marco(p, s, "dna55");
        else if (before < 70 && after >= 70) marco(p, s, "dna70");
        else if (before < 100 && after >= 100) marco(p, s, "dna100");
    }
}
