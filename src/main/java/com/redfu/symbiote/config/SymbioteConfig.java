package com.redfu.symbiote.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Config própria em config/symbiote.json (etapa 1 — fundação). */
public final class SymbioteConfig {
    public int hungerDrainTicks = 1800;      // 1 de fome a cada X ticks
    public int armorDrainTicks = 900;       // dreno extra com armadura viva
    public int configVersion = 0; // fabric.83: 0 = config antiga sem campo (Gson roda inicializador; com 3 a migracao nunca disparava e dreno velho 3x ficava)
    public int yankHungerCost = 3;
    public int wallHungerCost = 7;
    public int apexHungerCost = 18;
    public int apexDurationTicks = 400;
    public int feedHungerGain = 35;
    public double biomassDropChance = 0.35;
    public double cocoonZombieChance = 0.50;
    public boolean hudOverlay = true;
    public boolean voiceLines = true;
    // Etapa 4: HUD/telas (editável na tela de configurações)
    public boolean hudSubtitle = true;
    public boolean hudVignette = true;
    public boolean hudCompact = false;
    public int hudScale = 100;          // 50..150 (%)
    public int vignetteIntensity = 50;  // 0..100
    // Etapa 5: braços/morph/reflexo
    public int armsDrainTicks = 1200;
    public int morphDrainTicks = 1800;
    public int reflexCooldownTicks = 60;
    // Etapa 6: personalidade/overrides/falhas/voz
    public boolean personalityEnabled = true;
    public boolean overridesEnabled = true;
    public boolean revivalEnabled = true;
    public int voiceCooldownTicks = 600;
    public int overrideCooldownTicks = 200;
    public int revivalHungerCost = 35;
    public double refusalBaseChance = 0.35;
    // Etapa 7: combate e mobilidade
    public int lashHungerCost = 3;
    public int burstHungerCost = 9;
    public int slamHungerCost = 11;
    public int screamHungerCost = 7;
    public int frenzyHungerCost = 12;
    public int frenzyDurationTicks = 1200; // fabric.79: 60s (era 500 = 25s)
    public int chargeHungerCost = 9;
    public int bloomHungerCost = 14;
    public int bloomDurationTicks = 400;
    public int senseHungerCost = 4;
    public int abilityCooldownTicks = 40;
    // Etapa 8: entidades e worldgen
    public boolean worldgenEnabled = true;
    // fabric.79: mobs simbionte removidos do jogo; campos mantidos so
    // p/ config antiga carregar, sanitize() forca 0 (nao revivem).
    public int wildHostSpawnWeight = 0;
    public int infectedZombieSpawnWeight = 0;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static SymbioteConfig INSTANCE = new SymbioteConfig();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("symbiote.json");
    }

    public static void load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                SymbioteConfig loaded = GSON.fromJson(Files.readString(p), SymbioteConfig.class);
                if (loaded != null) INSTANCE = loaded;
            } else {
                INSTANCE.configVersion = 4; // config nova nasce na versao atual
                save();
            }
        } catch (Exception e) {
            INSTANCE = new SymbioteConfig();
        }
        if (INSTANCE.configVersion < 2) { // migra config salvo antigo p/ fome B (limpa numeros substituidos)
            SymbioteConfig d = new SymbioteConfig();
            INSTANCE.hungerDrainTicks=d.hungerDrainTicks; INSTANCE.armorDrainTicks=d.armorDrainTicks;
            INSTANCE.morphDrainTicks=d.morphDrainTicks; INSTANCE.armsDrainTicks=d.armsDrainTicks;
            INSTANCE.yankHungerCost=d.yankHungerCost; INSTANCE.wallHungerCost=d.wallHungerCost;
            INSTANCE.apexHungerCost=d.apexHungerCost; INSTANCE.feedHungerGain=d.feedHungerGain;
            INSTANCE.biomassDropChance=d.biomassDropChance; INSTANCE.revivalHungerCost=d.revivalHungerCost;
            INSTANCE.lashHungerCost=d.lashHungerCost; INSTANCE.burstHungerCost=d.burstHungerCost;
            INSTANCE.slamHungerCost=d.slamHungerCost; INSTANCE.screamHungerCost=d.screamHungerCost;
            INSTANCE.frenzyHungerCost=d.frenzyHungerCost; INSTANCE.frenzyDurationTicks=d.frenzyDurationTicks;
            INSTANCE.chargeHungerCost=d.chargeHungerCost; INSTANCE.bloomHungerCost=d.bloomHungerCost;
            INSTANCE.senseHungerCost=d.senseHungerCost; INSTANCE.configVersion=2; save();
        }
        if (INSTANCE.configVersion < 3) { // fabric.79: furia 25s->60s e fim do spawn de mob simbionte
            INSTANCE.frenzyDurationTicks = 1200;
            INSTANCE.wildHostSpawnWeight = 0;
            INSTANCE.infectedZombieSpawnWeight = 0;
            INSTANCE.configVersion = 3; save();
        }
        if (INSTANCE.configVersion < 4) { // fabric.83: config antiga sem configVersion
            // nunca migrava (inicializador 3) e ficava com dreno pre-ficha1
            // (600/200/400 = ~11/min) em vez do ritmo B aprovado
            // (1800/900/1800 = 2,67/min com armadura+morph) e furia 15s.
            SymbioteConfig d = new SymbioteConfig();
            INSTANCE.hungerDrainTicks=d.hungerDrainTicks; INSTANCE.armorDrainTicks=d.armorDrainTicks;
            INSTANCE.morphDrainTicks=d.morphDrainTicks; INSTANCE.armsDrainTicks=d.armsDrainTicks;
            INSTANCE.frenzyDurationTicks=1200; INSTANCE.frenzyHungerCost=d.frenzyHungerCost;
            INSTANCE.wildHostSpawnWeight=0; INSTANCE.infectedZombieSpawnWeight=0;
            INSTANCE.configVersion = 4; save();
        }
        INSTANCE.sanitize();
    }

    public static void save() {
        try {
            Files.createDirectories(path().getParent());
            Files.writeString(path(), GSON.toJson(INSTANCE));
        } catch (Exception ignored) {}
    }

    void sanitize() {
        hungerDrainTicks = Math.max(20, hungerDrainTicks);
        armorDrainTicks = Math.max(20, armorDrainTicks);
        
        armsDrainTicks = Math.max(20, armsDrainTicks);
        morphDrainTicks = Math.max(20, morphDrainTicks);
        reflexCooldownTicks = Math.max(10, reflexCooldownTicks);
        voiceCooldownTicks = Math.max(20, voiceCooldownTicks);
        overrideCooldownTicks = Math.max(20, overrideCooldownTicks);
        revivalHungerCost = Math.max(0, revivalHungerCost);
        refusalBaseChance = Math.max(0, Math.min(1, refusalBaseChance));
        lashHungerCost = Math.max(0, lashHungerCost);
        burstHungerCost = Math.max(0, burstHungerCost);
        slamHungerCost = Math.max(0, slamHungerCost);
        screamHungerCost = Math.max(0, screamHungerCost);
        frenzyHungerCost = Math.max(0, frenzyHungerCost);
        frenzyDurationTicks = Math.max(20, frenzyDurationTicks);
        chargeHungerCost = Math.max(0, chargeHungerCost);
        bloomHungerCost = Math.max(0, bloomHungerCost);
        bloomDurationTicks = Math.max(20, bloomDurationTicks);
        senseHungerCost = Math.max(0, senseHungerCost);
        abilityCooldownTicks = Math.max(0, abilityCooldownTicks);
        wildHostSpawnWeight = 0; // fabric.79 removido: config/comando nao revive
        infectedZombieSpawnWeight = 0;
        yankHungerCost = Math.max(0, yankHungerCost);
        wallHungerCost = Math.max(0, wallHungerCost);
        apexHungerCost = Math.max(0, apexHungerCost);
        apexDurationTicks = Math.max(20, apexDurationTicks);
        feedHungerGain = Math.max(1, feedHungerGain);
        hudScale = Math.max(50, Math.min(150, hudScale));
        vignetteIntensity = Math.max(0, Math.min(100, vignetteIntensity));
        biomassDropChance = Math.max(0, Math.min(1, biomassDropChance));
        cocoonZombieChance = Math.max(0, Math.min(1, cocoonZombieChance));
    }

    /** Define por nome (comando /symbiote config set <chave> <valor>). */
    public boolean set(String key, String value) {
        try {
            switch (key) {
                case "hungerDrainTicks" -> hungerDrainTicks = Integer.parseInt(value);
                case "armorDrainTicks" -> armorDrainTicks = Integer.parseInt(value);
                case "configVersion" -> configVersion = Integer.parseInt(value);
                case "yankHungerCost" -> yankHungerCost = Integer.parseInt(value);
                case "wallHungerCost" -> wallHungerCost = Integer.parseInt(value);
                case "apexHungerCost" -> apexHungerCost = Integer.parseInt(value);
                case "apexDurationTicks" -> apexDurationTicks = Integer.parseInt(value);
                case "feedHungerGain" -> feedHungerGain = Integer.parseInt(value);
                case "biomassDropChance" -> biomassDropChance = Double.parseDouble(value);
                case "cocoonZombieChance" -> cocoonZombieChance = Double.parseDouble(value);
                case "hudOverlay" -> hudOverlay = Boolean.parseBoolean(value);
                case "voiceLines" -> voiceLines = Boolean.parseBoolean(value);
                case "hudSubtitle" -> hudSubtitle = Boolean.parseBoolean(value);
                case "hudVignette" -> hudVignette = Boolean.parseBoolean(value);
                case "hudCompact" -> hudCompact = Boolean.parseBoolean(value);
                case "hudScale" -> hudScale = Integer.parseInt(value);
                case "vignetteIntensity" -> vignetteIntensity = Integer.parseInt(value);
                case "armsDrainTicks" -> armsDrainTicks = Integer.parseInt(value);
                case "morphDrainTicks" -> morphDrainTicks = Integer.parseInt(value);
                case "reflexCooldownTicks" -> reflexCooldownTicks = Integer.parseInt(value);
                case "personalityEnabled" -> personalityEnabled = Boolean.parseBoolean(value);
                case "overridesEnabled" -> overridesEnabled = Boolean.parseBoolean(value);
                case "revivalEnabled" -> revivalEnabled = Boolean.parseBoolean(value);
                case "voiceCooldownTicks" -> voiceCooldownTicks = Integer.parseInt(value);
                case "overrideCooldownTicks" -> overrideCooldownTicks = Integer.parseInt(value);
                case "revivalHungerCost" -> revivalHungerCost = Integer.parseInt(value);
                case "refusalBaseChance" -> refusalBaseChance = Double.parseDouble(value);
                case "lashHungerCost" -> lashHungerCost = Integer.parseInt(value);
                case "burstHungerCost" -> burstHungerCost = Integer.parseInt(value);
                case "slamHungerCost" -> slamHungerCost = Integer.parseInt(value);
                case "screamHungerCost" -> screamHungerCost = Integer.parseInt(value);
                case "frenzyHungerCost" -> frenzyHungerCost = Integer.parseInt(value);
                case "frenzyDurationTicks" -> frenzyDurationTicks = Integer.parseInt(value);
                case "chargeHungerCost" -> chargeHungerCost = Integer.parseInt(value);
                case "bloomHungerCost" -> bloomHungerCost = Integer.parseInt(value);
                case "bloomDurationTicks" -> bloomDurationTicks = Integer.parseInt(value);
                case "senseHungerCost" -> senseHungerCost = Integer.parseInt(value);
                case "abilityCooldownTicks" -> abilityCooldownTicks = Integer.parseInt(value);
                case "worldgenEnabled" -> worldgenEnabled = Boolean.parseBoolean(value);
                case "wildHostSpawnWeight" -> wildHostSpawnWeight = Integer.parseInt(value);
                case "infectedZombieSpawnWeight" -> infectedZombieSpawnWeight = Integer.parseInt(value);
                default -> { return false; }
            }
        } catch (NumberFormatException e) {
            return false;
        }
        sanitize();
        save();
        return true;
    }

    public String describe() {
        return "hungerDrainTicks=" + hungerDrainTicks + " armorDrainTicks=" + armorDrainTicks
                + " configVersion=" + configVersion + " yankHungerCost=" + yankHungerCost
                + " wallHungerCost=" + wallHungerCost + " apexHungerCost=" + apexHungerCost
                + " apexDurationTicks=" + apexDurationTicks + " feedHungerGain=" + feedHungerGain
                + " biomassDropChance=" + biomassDropChance + " cocoonZombieChance=" + cocoonZombieChance
                + " hudOverlay=" + hudOverlay + " voiceLines=" + voiceLines
                + " hudSubtitle=" + hudSubtitle + " hudVignette=" + hudVignette
                + " hudCompact=" + hudCompact + " hudScale=" + hudScale
                + " vignetteIntensity=" + vignetteIntensity
                + " armsDrainTicks=" + armsDrainTicks + " morphDrainTicks=" + morphDrainTicks
                + " reflexCooldownTicks=" + reflexCooldownTicks
                + " personalityEnabled=" + personalityEnabled + " overridesEnabled=" + overridesEnabled
                + " revivalEnabled=" + revivalEnabled + " voiceCooldownTicks=" + voiceCooldownTicks
                + " overrideCooldownTicks=" + overrideCooldownTicks
                + " revivalHungerCost=" + revivalHungerCost + " refusalBaseChance=" + refusalBaseChance;
    }
}
