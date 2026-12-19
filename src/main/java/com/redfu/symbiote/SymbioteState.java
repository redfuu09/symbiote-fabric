package com.redfu.symbiote;

import java.util.Set;

final class SymbioteState {
    private static final System.Logger LOGGER = System.getLogger(SymbioteState.class.getName());
    private static final Set<String> EQUIPPABLE_ABILITIES = Set.of(
            "morph:1", "yank", "morph:3", "morph:4", "scream", "morph:2", "burst", "sense");

    int strain = -1, bond = 0, hunger = 70, trust = 50;
    boolean armor = false;
    long apexUntil = 0;
    // Etapa 1: perfil/humor/traços/contadores (fundação dos sistemas seguintes)
    int mood = 0;              // -100 (hostil) .. 100 (devotado)
    int aggression = 50, curiosity = 50, jealousy = 30, protectiveness = 50;
    int instability = 0;       // 0..100
    int kills = 0, feeds = 0, deaths = 0;
    long bondedAtTick = 0;
    int directive = 0; // etapa 4 (menu radial): 0 nenhuma, 1 caçar, 2 proteger, 3 esconder
    // Etapa 5: braços adicionais, morph de mão, enxerto, muda e slots dos braços
    boolean arms = false;
    int morph = 0; // 0 nenhum, 1 garra, 2 lâmina, 3 martelo, 4 escudo
    int graftArm = 0, graftClaw = 0, graftPlate = 0; // níveis 0..3
    int molts = 0;
    String[] armSlots = {"-", "-", "-", "-"}; // "item_id#quantidade" ou "-"
    // Etapa 6: personalidade, desejo, override, rejeição e memória emocional
    int desire = 0; // 0 nenhum, 1 alimentar, 2 caçar, 3 explorar, 4 proteger, 5 descansar
    long desireUntil = 0;
    long overrideUntil = 0;
    int rejection = 0; // 0..100: sobe com fome extrema/humor hostil
    int revivals = 0, takeovers = 0, refusals = 0;
    int memories = 0; // -100..100: memória emocional acumulada
    // Etapa 7: combate e mobilidade
    boolean cling = false;
    long frenzyUntil = 0, bloomUntil = 0, roarUntil = 0;
    boolean frenzyActive = false, roarActive = false; // flags sincronizadas p/ render
    int frenzyTotalTicks = 0; // fabric.79: duracao total da furia (barra fundida)
    // fabric.65 estagios B: adaptacao ganha jogando, estagio nunca regride
    int adaptation = 0, stageLevel = 1, adaptFeeds = 0, adaptConsumes = 0;
    int adaptKillWindow = 0; long adaptKillWindowUntil = 0, adaptActiveDay = -1;
    int adaptActiveToday = 0; long adaptBigDamageUntil = 0, adaptActiveUntil = 0;
    int consumes = 0, slams = 0;
    // fabric.14: forma horror, manto (mantle), cenas scriptadas
    boolean horror = false;
    int mantle = 0; // 0 recolhido, 1 curto, 2 longo, 3 espinhoso
    int scenes = 0;
    String[] equippedAbilities = {"", ""};
    boolean shield = false; // ficha5 escudo liga/desliga
    boolean elytra = false; // fabric.85 asas E4 (idx63)
    int arrowDebt = 0; // fabric.87 idx64: tiros acumulados p/ custo de fome da flecha
    // fabric.90 idx65-68 skill trees: versao, niveis (41 digitos),
    // toggles ON/OFF (41 digitos), marcos de pontos (bitmask).
    // Append sem bump: save .89 le zerado e ganha pontos retroativos
    // pelos marcos semeados no set(); downgrade .89 ignora extras.
    String skillLevels = SymbioteSkills.blankLevels();
    String skillToggles = SymbioteSkills.blankToggles();
    int skillMilestones = 0;
    // fabric.96 idx69-71: essencia, essencia gasta (reset 80%),
    // instant mine por funcao da paxel (picareta/machado/pa/enxada).
    int essence = 0, essenceSpent = 0;
    String instantMine = "1111";
    long immortalDay = -1; // Imortal Faminto 1x/dia (sessao, nao salva)
    // fabric.79 sentido DNA: casulo de morte aguardando resgate (idx58-62)
    int cocoonX = 0, cocoonY = 0, cocoonZ = 0, cocoonDna = -1;
    String cocoonDim = "";

    // fabric.84: casulo de morte aguardando resgate trava novo vinculo
    // (morrer perto da pedra do meteoro resetava E3 -> E1 novo).
    boolean hasPendingCocoon() { return cocoonDna >= 0 && cocoonDim != null && !cocoonDim.isEmpty(); }
    void clearCocoonPointer() { cocoonDim = ""; cocoonDna = -1; }

    String encode() {
        return "10;" + strain + ";" + bond + ";" + hunger + ";" + trust + ";" + (armor ? 1 : 0)
                + ";" + apexUntil + ";" + mood + ";" + aggression + ";" + curiosity + ";" + jealousy
                + ";" + protectiveness + ";" + instability + ";" + kills + ";" + feeds + ";" + deaths
                + ";" + bondedAtTick + ";" + directive
                + ";" + (arms ? 1 : 0) + ";" + morph + ";" + graftArm + ";" + graftClaw
                + ";" + graftPlate + ";" + molts + ";" + String.join("|", armSlots)
                + ";" + desire + ";" + desireUntil + ";" + overrideUntil + ";" + rejection
                + ";" + revivals + ";" + takeovers + ";" + refusals + ";" + memories
                + ";" + (cling ? 1 : 0) + ";" + frenzyUntil + ";" + bloomUntil
                + ";" + consumes + ";" + slams + ";" + (horror ? 1 : 0) + ";" + mantle + ";" + scenes
                + ";" + equippedAbilities[0] + ";" + equippedAbilities[1]
                + ";" + (frenzyActive ? 1 : 0) + ";" + (roarActive ? 1 : 0)
                + ";" + adaptation + ";" + stageLevel + ";" + adaptFeeds + ";" + adaptConsumes
                + ";" + adaptKillWindow + ";" + adaptKillWindowUntil + ";" + adaptActiveDay
                + ";" + adaptActiveToday + ";" + adaptBigDamageUntil + ";" + adaptActiveUntil
                + ";" + (shield ? 1 : 0)
                // fabric.79 idx56/57: furia restante/total em ticks p/ a
                // barra fundida no cliente (restante calculado no servidor
                // no instante do encode; cliente conta p/ baixo local).
                + ";" + Math.max(0L, frenzyUntil - SymbioteMod.tickCounter)
                + ";" + frenzyTotalTicks
                + ";" + cocoonX + ";" + cocoonY + ";" + cocoonZ
                + ";" + cocoonDim + ";" + cocoonDna + ";" + (elytra ? 1 : 0) + ";" + arrowDebt
                + ";2;" + SymbioteSkills.normalize(skillLevels, false)
                + ";" + SymbioteSkills.normalize(skillToggles, true)
                + ";" + skillMilestones
                + ";" + essence + ";" + essenceSpent + ";" + instantMine;
    }

    boolean toggleEquippedAbility(String action) {
        if (!EQUIPPABLE_ABILITIES.contains(action)) return false;
        if (equippedAbilities[0].equals(action)) {
            equippedAbilities[0] = equippedAbilities[1];
            equippedAbilities[1] = "";
        } else if (equippedAbilities[1].equals(action)) {
            equippedAbilities[1] = "";
        } else if (equippedAbilities[0].isEmpty()) {
            equippedAbilities[0] = action;
        } else if (equippedAbilities[1].isEmpty()) {
            equippedAbilities[1] = action;
        } else {
            equippedAbilities[0] = equippedAbilities[1];
            equippedAbilities[1] = action;
        }
        return true;
    }

    boolean hasEquippedAbility(String action) {
        return equippedAbilities[0].equals(action) || equippedAbilities[1].equals(action);
    }

    void copyEquippedAbilitiesFrom(SymbioteState other) {
        equippedAbilities = other.equippedAbilities.clone();
    }

    static SymbioteState migrateLegacy(String encoded) {
        SymbioteState old = decodeStrict(encoded);
        if (encoded.startsWith("10;") || encoded.startsWith("9;") || old.strain != SymbioteMod.STRAIN_BLACK) return old;
        SymbioteState detached = new SymbioteState();
        detached.armSlots = old.armSlots.clone();
        detached.copyEquippedAbilitiesFrom(old);
        return detached;
    }

    boolean mergeArmSlotsFrom(SymbioteState other) {
        String[] merged = armSlots.clone();
        for (String item : other.armSlots) {
            if (item.equals("-")) continue;
            int free = 0;
            while (free < merged.length && !merged[free].equals("-")) free++;
            if (free == merged.length) return false;
            merged[free] = item;
        }
        armSlots = merged;
        return true;
    }

    void clearActiveForms() {
        armor = false;
        arms = false;
        morph = 0;
        shield = false;
        elytra = false;
        cling = false;
        horror = false;
        mantle = 0;
        apexUntil = 0;
        frenzyUntil = 0;
        frenzyTotalTicks = 0;
        roarUntil = 0;
        frenzyActive = false;
        roarActive = false;
        bloomUntil = 0;
        overrideUntil = 0;
    }

    static SymbioteState decode(String s) {
        try {
            return decodeStrict(s);
        } catch (RuntimeException e) {
            LOGGER.log(System.Logger.Level.ERROR, "Invalid symbiote state", e);
            return new SymbioteState();
        }
    }

    static SymbioteState decodeStrict(String s) {
        SymbioteState st = new SymbioteState();
        if (s == null || s.isBlank()) return st;
            if (s.startsWith("10;") || s.startsWith("9;") || s.startsWith("8;") || s.startsWith("7;") || s.startsWith("6;") || s.startsWith("5;") || s.startsWith("4;") || s.startsWith("3;") || s.startsWith("2;")) {
                String[] p = s.split(";");
                if ((s.startsWith("10;") || s.startsWith("9;") || s.startsWith("8;")) && s.split(";", -1).length < 43)
                    throw new IllegalArgumentException("Incomplete symbiote state");
                st.strain = Integer.parseInt(p[1]); st.bond = Integer.parseInt(p[2]);
                st.hunger = Integer.parseInt(p[3]); st.trust = Integer.parseInt(p[4]);
                st.armor = "1".equals(p[5]); st.apexUntil = Long.parseLong(p[6]);
                st.mood = Integer.parseInt(p[7]); st.aggression = Integer.parseInt(p[8]);
                st.curiosity = Integer.parseInt(p[9]); st.jealousy = Integer.parseInt(p[10]);
                st.protectiveness = Integer.parseInt(p[11]); st.instability = Integer.parseInt(p[12]);
                st.kills = Integer.parseInt(p[13]); st.feeds = Integer.parseInt(p[14]);
                st.deaths = Integer.parseInt(p[15]); st.bondedAtTick = Long.parseLong(p[16]);
                if (p.length > 17) st.directive = Integer.parseInt(p[17]);
                if (p.length > 18) st.arms = "1".equals(p[18]);
                if (p.length > 19) st.morph = Integer.parseInt(p[19]);
                if (p.length > 20) st.graftArm = Integer.parseInt(p[20]);
                if (p.length > 21) st.graftClaw = Integer.parseInt(p[21]);
                if (p.length > 22) st.graftPlate = Integer.parseInt(p[22]);
                if (p.length > 23) st.molts = Integer.parseInt(p[23]);
                if (p.length > 24) {
                    String[] slots = p[24].split("\\|", -1);
                    for (int i = 0; i < 4 && i < slots.length; i++)
                        st.armSlots[i] = slots[i].isBlank() ? "-" : slots[i];
                }
                if (p.length > 25) st.desire = Integer.parseInt(p[25]);
                if (p.length > 26) st.desireUntil = Long.parseLong(p[26]);
                if (p.length > 27) st.overrideUntil = Long.parseLong(p[27]);
                if (p.length > 28) st.rejection = Integer.parseInt(p[28]);
                if (p.length > 29) st.revivals = Integer.parseInt(p[29]);
                if (p.length > 30) st.takeovers = Integer.parseInt(p[30]);
                if (p.length > 31) st.refusals = Integer.parseInt(p[31]);
                if (p.length > 32) st.memories = Integer.parseInt(p[32]);
                if (p.length > 33) st.cling = "1".equals(p[33]);
                if (p.length > 34) st.frenzyUntil = Long.parseLong(p[34]);
                if (p.length > 35) st.bloomUntil = Long.parseLong(p[35]);
                if (p.length > 36) st.consumes = Integer.parseInt(p[36]);
                if (p.length > 37) st.slams = Integer.parseInt(p[37]);
                if (p.length > 38) st.horror = "1".equals(p[38]);
                if (p.length > 39) st.mantle = Integer.parseInt(p[39]);
                if (p.length > 40) st.scenes = Integer.parseInt(p[40]);
                if (p.length > 43) st.frenzyActive = "1".equals(p[43]);
                if (p.length > 44) st.roarActive = "1".equals(p[44]);
                if (p.length > 54) {
                    st.adaptation = Integer.parseInt(p[45]); st.stageLevel = Integer.parseInt(p[46]);
                    st.adaptFeeds = Integer.parseInt(p[47]); st.adaptConsumes = Integer.parseInt(p[48]);
                    st.adaptKillWindow = Integer.parseInt(p[49]); st.adaptKillWindowUntil = Long.parseLong(p[50]);
                    st.adaptActiveDay = Long.parseLong(p[51]); st.adaptActiveToday = Integer.parseInt(p[52]);
                    st.adaptBigDamageUntil = Long.parseLong(p[53]); st.adaptActiveUntil = Long.parseLong(p[54]);
                } else if (st.bonded()) { // migracao: vinculo>=300 entra E3, resto semente sem punir
                    st.stageLevel = st.bond >= 300 ? 3 : 1;
                    st.adaptation = st.bond >= 300 ? 360 : Math.min(119, st.bond);
                    st.adaptFeeds = Math.min(3, st.feeds); st.adaptConsumes = Math.min(5, st.consumes);
                }

                if (p.length > 55) st.shield = "1".equals(p[55]);
                if (p.length > 63) st.elytra = "1".equals(p[63]);
                if (p.length > 64) st.arrowDebt = Integer.parseInt(p[64]);
                if (p.length > 68) { // skills idx65 versao
                    st.skillMilestones = Integer.parseInt(p[68]);
                    if ("2".equals(p[65].trim())) { // fabric.96
                        st.skillLevels = SymbioteSkills.normalize(p[66].trim(), false);
                        st.skillToggles = SymbioteSkills.normalize(p[67].trim(), true);
                        if (p.length > 71) {
                            st.essence = Integer.parseInt(p[69]);
                            st.essenceSpent = Integer.parseInt(p[70]);
                            String im = p[71].trim();
                            st.instantMine = (im + "1111").substring(0, 4);
                        }
                    } else { // .90-.95: migra 41 nos c/ pips
                        var mig = SymbioteSkills.migrateOld(
                                p[66].trim(), p[67].trim(), st.skillMilestones);
                        st.skillLevels = mig.levels();
                        st.skillToggles = mig.toggles();
                        st.essence = mig.essence();
                        st.essenceSpent = mig.spent();
                    }
                }
                if (p.length > 57) st.frenzyTotalTicks = Integer.parseInt(p[57]); // idx56 restante e derivado
                if (p.length > 62) {
                    st.cocoonX = Integer.parseInt(p[58]); st.cocoonY = Integer.parseInt(p[59]);
                    st.cocoonZ = Integer.parseInt(p[60]); st.cocoonDim = p[61].trim();
                    st.cocoonDna = Integer.parseInt(p[62]);
                }
                if (p.length > 41 || p.length > 42) {
                    String first = p.length > 41 ? p[41] : "";
                    String second = p.length > 42 ? p[42] : "";
                    st.setEquippedAbilities(first, second);
                }
            } else if (s.contains(",") && !s.contains(";")) { // formato v1 (fabric.1-3)
                String[] p = s.split(",");
                st.strain = Integer.parseInt(p[0]); st.bond = Integer.parseInt(p[1]);
                st.hunger = Integer.parseInt(p[2]); st.trust = Integer.parseInt(p[3]);
                st.armor = "1".equals(p[4]); if (p.length > 5) st.apexUntil = Long.parseLong(p[5]);
                st.seedTraits();
            } else {
                throw new IllegalArgumentException("Unknown symbiote state format");
            }
        if (st.strain < -1 || st.strain > SymbioteMod.STRAIN_BLACK)
            throw new IllegalArgumentException("Invalid symbiote strain");
        return st;
    }

    private void setEquippedAbilities(String first, String second) {
        equippedAbilities[0] = EQUIPPABLE_ABILITIES.contains(first) ? first : "";
        equippedAbilities[1] = EQUIPPABLE_ABILITIES.contains(second) && !second.equals(equippedAbilities[0])
                ? second : "";
    }

    void seedTraits() {
        // Traços-base por linhagem (valores próprios da recriação)
        switch (strain) {
            case 0 -> { aggression = 45; curiosity = 70; jealousy = 40; protectiveness = 55; }
            case 1 -> { aggression = 30; curiosity = 45; jealousy = 25; protectiveness = 85; }
            case 2 -> { aggression = 85; curiosity = 40; jealousy = 35; protectiveness = 40; }
            case 3 -> { aggression = 55; curiosity = 60; jealousy = 70; protectiveness = 60; }
            case 4 -> { aggression = 40; curiosity = 85; jealousy = 20; protectiveness = 50; }
            case 5 -> { aggression = 60; curiosity = 55; jealousy = 50; protectiveness = 65; }
            default -> { aggression = 50; curiosity = 50; jealousy = 30; protectiveness = 50; }
        }
    }
    String moodLabel() {
        if (mood >= 60) return "devotado";
        if (mood >= 25) return "contente";
        if (mood >= -10) return "neutro";
        if (mood >= -45) return "irritado";
        return "hostil";
    }
    int stage() { return Math.max(1, Math.min(4, stageLevel)); }
    boolean evolutionReady() {
        if (stageLevel == 1) return adaptation >= 120 && adaptFeeds >= 3 && kills >= 15 && trust >= 55;
        if (stageLevel == 2) return adaptation >= 360 && adaptConsumes >= 5 && kills >= 50 && trust >= 70;
        if (stageLevel == 3) return adaptation >= 720 && adaptConsumes >= 10 && kills >= 100 && trust >= 85;
        return false;
    }
    String evolutionMissing() {
        if (stageLevel == 1) return "adaptacao " + adaptation + "/120, alimentar " + adaptFeeds + "/3, abates " + kills + "/15, confianca " + trust + "/55";
        if (stageLevel == 2) return "adaptacao " + adaptation + "/360, consumir " + adaptConsumes + "/5, abates " + kills + "/50, confianca " + trust + "/70";
        if (stageLevel == 3) return "adaptacao " + adaptation + "/720, consumir " + adaptConsumes + "/10, abates " + kills + "/100, confianca " + trust + "/85";
        return "completo";
    }
    boolean bonded() { return strain >= 0; }
    // ficha7: trust e a fusao de DNA (0..100); 100 = parceiro total
    int dna() { return Math.max(0, Math.min(100, trust)); }
    // ficha1: 76-100 normal, 51-75 bravo, 0-50 muito bravo
    int hungerBand() { return hunger >= 76 ? 0 : hunger >= 51 ? 1 : 2; }
}
