package com.redfu.symbiote;

import com.redfu.symbiote.audio.SymbioteSounds;
import com.redfu.symbiote.block.CapsuleBlock;
import com.redfu.symbiote.block.SymbioteBlocks;
import com.redfu.symbiote.block.SymbioteBlocks.CocoonBlockEntity;
import com.redfu.symbiote.config.SymbioteConfig;
import com.redfu.symbiote.entity.MeteorCapsuleEntity;
import com.redfu.symbiote.entity.SymbioteEntities;
import com.redfu.symbiote.entity.TendrilFxEntity;
import com.redfu.symbiote.network.SymbioteNet;
import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.redfu.symbiote.SymbioteAbilities.*;
import static com.redfu.symbiote.SymbiotePersonality.*;

public class SymbioteMod implements ModInitializer {
    public static final String MOD_ID = "symbiote";
    public static final String[] STRAINS = {"shadow", "guardian", "predator", "royal", "sculk", "black"};
    public static final int STRAIN_BLACK = 5; // preto padrão (principal, pedido do Davi)
    public static final String[] STRAIN_PT = {"Sombra", "Guardião", "Predador", "Realeza", "Sculk", "Preto"};

    public static final AttachmentType<String> STATE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(MOD_ID, "state"),
            b -> b.persistent(Codec.STRING).copyOnDeath().syncWith(ByteBufCodecs.STRING_UTF8, AttachmentSyncPredicate.all()));

    public static Block DORMANT_SAMPLE, DEATH_COCOON, TENDRIL_BLOCK, CAPSULE;
    public static BlockEntityType<CapsuleBlock.CapsuleBlockEntity> CAPSULE_TYPE;
    public static EntityType<MeteorCapsuleEntity> METEOR_CAPSULE;
    public static EntityType<TendrilFxEntity> TENDRIL_FX;
    public static EntityType<SymbioteEntities.InfectedZombieEntity> INFECTED_ZOMBIE;
    public static EntityType<SymbioteEntities.WildHostEntity> WILD_HOST;
    public static EntityType<SymbioteEntities.NavigatorEntity> NAVIGATOR;
    public static Item DORMANT_ITEM, COCOON_ITEM, TENDRIL_ITEM, BIOMASS, CAPSULE_ITEM, METEOR_STONE_ITEM;
    public static Item BLACK_SWORD, BLACK_PAXEL, BLACK_MACE, BLACK_SHIELD, BLACK_BOW, BLACK_ELYTRA; // fabric.76/77 armas pretas
    static final Map<BlockPos, Long> TEMP_WALLS = new HashMap<>();
    static long tickCounter;
    // Etapa 6: cooldowns transitórios de voz/override (não persistidos)
    static final Map<UUID, Long> LAST_VOICE = new HashMap<>();
    static final Map<UUID, Long> LAST_OVERRIDE = new HashMap<>();
    // Etapa 7: cooldowns de habilidades e impacto meteoro armado (transitórios)
    static final Map<String, Long> LAST_ABILITY = new HashMap<>();
    // fabric.51: debounce do feed (segurar RMB repetia 6x em 2s)
    static final Map<UUID, Long> LAST_FEED = new HashMap<>();
    static final Map<UUID, Long> SLAM_ARMED = new HashMap<>();
    // fabric.16: yank sustentado (prende e puxa por varios ticks, nao impulso unico)
    record Grapple(Vec3 anchor, int entityId, long until) {}
    static final Map<UUID, Grapple> GRAPPLES = new HashMap<>();
    // fabric.17: próximo meteoro agendado por jogador sem vínculo
    private static final Map<UUID, Long> METEOR_SINCE = new HashMap<>();
    private static final Map<UUID, Long> LAST_METEOR_MSG = new HashMap<>();

    static SymbioteState get(Player p) {
        return SymbioteState.decode(((AttachmentTarget) p).getAttachedOrElse(STATE, ""));
    }

    /** Etapas 3+5: leitura segura p/ render no cliente. */
    public static int[] clientArmorState(Player p) {
        SymbioteState s = get(p);
        return new int[]{s.strain, s.armor ? 1 : 0, s.arms ? 1 : 0, s.morph,
                s.graftArm, s.graftClaw, s.graftPlate, s.horror ? 1 : 0, s.mantle,
                s.hunger, s.mood, s.cling ? 1 : 0,
                s.frenzyActive ? 1 : 0, s.roarActive ? 1 : 0};
    }
    /** fabric.87: asas E4 sem ocupar slot de peitoral. */
    public static boolean symbioteElytraActive(Player p) {
        SymbioteState s = get(p);
        return s.bonded() && s.strain == STRAIN_BLACK && s.armor && s.elytra && s.stage() >= 4;
    }
    public static final String[] MORPH_PT = {"nenhum", "paxel preta", "espada preta", "maça preta", "escudo preto", "arco preto", "elytra simbionte"};
    public static final String[] MORPH_ID = {"none", "paxel", "sword", "hammer", "shield", "bow", "elytra"};
    static void set(Player p, SymbioteState s) {
        s.hunger = clamp(s.hunger, 0, 100);
        s.trust = clamp(s.trust, 0, 100);
        s.bond = Math.max(0, s.bond);
        s.mood = clamp(s.mood, -100, 100);
        s.aggression = clamp(s.aggression, 0, 100);
        s.curiosity = clamp(s.curiosity, 0, 100);
        s.jealousy = clamp(s.jealousy, 0, 100);
        s.protectiveness = clamp(s.protectiveness, 0, 100);
        s.instability = clamp(s.instability, 0, 100);
        s.directive = clamp(s.directive, 0, 3);
        // fabric.86: morph 5=arco, 6=elytra. Clamp antigo 0..4
        // transformava arco em escudo (video Davi: Form None +
        // escudo esquerdo continuava apos selecionar Black bow).
        s.morph = clamp(s.morph, 0, 6);
        s.graftArm = clamp(s.graftArm, 0, 3);
        s.graftClaw = clamp(s.graftClaw, 0, 3);
        s.graftPlate = clamp(s.graftPlate, 0, 3);
        s.desire = clamp(s.desire, 0, 5);
        s.rejection = clamp(s.rejection, 0, 100);
        s.memories = clamp(s.memories, -100, 100);
        s.mantle = clamp(s.mantle, 0, 3);
        s.skillLevels = SymbioteSkills.normalize(s.skillLevels, false);
        s.skillToggles = SymbioteSkills.normalize(s.skillToggles, true);
        if (p instanceof ServerPlayer) {
            // timers absolutos de sessao anterior nao sobrevivem (bug furia 43h)
            // fabric.79: teto acompanha a duracao configurada (60s=1200
            // ticks estourava o teto antigo de 600 e a furia nem ligava).
            long frenzyCap = Math.max(600, SymbioteConfig.INSTANCE.frenzyDurationTicks + 100L);
            if (s.frenzyUntil > tickCounter + frenzyCap) s.frenzyUntil = 0;
            if (s.roarUntil > tickCounter + 200) s.roarUntil = 0;
            if (s.apexUntil > tickCounter + frenzyCap) s.apexUntil = 0;
            if (s.bloomUntil > tickCounter + 600) s.bloomUntil = 0;
            s.frenzyActive = tickCounter < s.frenzyUntil;
            s.roarActive = tickCounter < s.roarUntil;
        }
        ((AttachmentTarget) p).setAttached(STATE, s.encode());
        if (p instanceof ServerPlayer sp) sync(sp, s);
    }
    static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    private static final Map<UUID, Long> LAST_SYNC = new HashMap<>();
    static void sync(ServerPlayer p, SymbioteState s) {
        // Etapa 10 (performance/multiplayer): limita pacotes de estado a 1 a cada 5 ticks.
        long last = LAST_SYNC.getOrDefault(p.getUUID(), -100L);
        if (tickCounter - last < 5) return;
        LAST_SYNC.put(p.getUUID(), tickCounter);
        syncNow(p, s);
    }
    static void syncNow(ServerPlayer p, SymbioteState s) {
        try {
            if (ServerPlayNetworking.canSend(p, SymbioteNet.StatePayload.TYPE))
                ServerPlayNetworking.send(p, new SymbioteNet.StatePayload(s.encode()));
        } catch (Exception ignored) {}
    }
    /** Etapa 10: concede conquista propria (criterio impossible, disparado por codigo). */
    static void award(ServerPlayer p, String name) {
        try {
            var holder = p.level().getServer().getAdvancements()
                    .get(Identifier.fromNamespaceAndPath(MOD_ID, name));
            if (holder != null) p.getAdvancements().award(holder, "trigger");
        } catch (Exception ignored) {}
    }

    public static BlockEntityType<CocoonBlockEntity> COCOON_TYPE;

    @Override public void onInitialize() {
        SymbioteConfig.load();
        SymbioteNutrition.init();
        SymbioteSounds.init(); // etapa 9: sons de gosma por evento
        SymbioteNetworking.register();
        SymbioteRegistries.registerContent();
        SymbioteRuntimeEvents.register();
        SymbioteSkillEffects.register(); // fabric.90 skill trees
        SymbioteCommands.register();
    }

    static void summonEntity(ServerPlayer p, String kind) {
        // fabric.79 (Davi): zumbis/esqueletos de simbionte removidos do
        // jogo -- nem por comando. Registro mantido so p/ save antigo.
        msg(p, "§5Esses mobs foram removidos do jogo (fabric.79).");
    }

    public static int strainFor(ServerPlayer p) {
        String dim = p.level().dimension().identifier().toString();
        String biome = p.level().getBiome(p.blockPosition()).unwrapKey()
                .map(k -> k.identifier().toString()).orElse("");
        if (biome.contains("deep_dark") || biome.contains("sculk")) return 4;
        if (dim.contains("the_end")) return 3;
        if (dim.contains("nether")) return 2;
        if (biome.contains("ocean") || biome.contains("river") || biome.contains("beach")) return 1;
        return STRAIN_BLACK; // padrão: preto clássico
    }

    /** fabric.84: casulo clicado e o do ponteiro da ultima morte? */
    public static boolean isPointerCocoon(ServerPlayer p, BlockPos pos) {
        SymbioteState s = get(p);
        return !s.hasPendingCocoon()
                || (s.cocoonX == pos.getX() && s.cocoonY == pos.getY() && s.cocoonZ == pos.getZ()
                    && s.cocoonDim.equals(p.level().dimension().identifier().toString()));
    }

    public static boolean bond(ServerPlayer p, int strain) {
        SymbioteState s = get(p);
        if (s.bonded()) { msg(p, "§5Já existe algo vivendo em você."); return false; }
        if (s.hasPendingCocoon()) { msg(p, "§5Seu simbionte te espera no casulo. Resgate ele antes de um novo vínculo."); return false; }
        s.adaptation = 0; s.stageLevel = 1; s.adaptFeeds = 0; s.adaptConsumes = 0;
        // fabric.90: simbionte novo nao herda skills do anterior
        s.skillLevels = SymbioteSkills.blankLevels();
        s.skillToggles = SymbioteSkills.blankToggles();
        s.skillMilestones = 0; s.essence = 0; s.essenceSpent = 0;
        s.instantMine = "1111"; s.immortalDay = -1;
        s.strain = strain; s.bond = 10; s.hunger = 70; s.trust = 50; s.mood = 10; s.bondedAtTick = tickCounter; s.seedTraits(); set(p, s);
        if (strain == STRAIN_BLACK) SymbioteConversation.marco(p, s, "bond");
        else voice(p, "Um coração a mais começou a bater. Linhagem: " + STRAIN_PT[strain] + ".");
        SymbioteSounds.play(p, SymbioteSounds.BOND, 0.9f, 1f);
        SymbioteSounds.play(p, SymbioteSounds.HEARTBEAT, 0.8f, 1f);
        particles(p, 40);
        award(p, "bond");
        return true;
    }

    /** fabric.31: caminho direto de teste do Preto aprovado. O vídeo do Davi
     *  mostrou o modelo vermelho porque o mundo já tinha a linhagem Predador
     *  salva e a tecla R só liga/desliga a armadura da linhagem atual.
     *  Este comando troca para o Preto preservando bond/fome/estágio e já
     *  transforma, sem quebrar as outras linhagens (continuam via bond). */
    static void testPreto(ServerPlayer p) {
        SymbioteState s = get(p);
        if (!s.bonded()) {
            s.bond = 10; s.hunger = 70; s.trust = 50; s.mood = 10;
            s.bondedAtTick = tickCounter; s.seedTraits();
        }
        s.clearCocoonPointer(); // comando admin de teste fura a trava do casulo
        s.strain = STRAIN_BLACK; s.stageLevel = 3; s.adaptation = Math.max(s.adaptation, 360);
        s.armor = true;
        set(p, s);
        syncNow(p, s); // sem esperar o throttle de sync: troca visual imediata
        voice(p, "Linhagem Preto ativa. O modelo aprovado está no corpo.");
        particles(p, 40);
    }

    static void setStage(ServerPlayer p, int stage) {
        SymbioteState s = get(p);
        if (!s.bonded()) {
            msg(p, "§5Escolha um simbionte antes de definir o estágio.");
            return;
        }
        s.stageLevel = Math.max(1, Math.min(4, stage));
        s.adaptation = switch (s.stageLevel) { case 2 -> 120; case 3 -> 360; case 4 -> 720; default -> 0; };
        // Comando admin/criativo espelha a evolucao real: E3+ forma
        // completa, E4 nasce com asas (fabric.86: Davi nao conseguiu
        // testar asa porque stage parava no 3 e nao sincronizava).
        if (s.stageLevel >= 3) s.armor = true;
        if (s.stageLevel >= 4) {
            // Criativo/admin pula requisitos (consume/abates/DNA).
            s.adaptConsumes = Math.max(s.adaptConsumes, 10);
            s.kills = Math.max(s.kills, 100);
            s.trust = Math.max(s.trust, 85);
            s.elytra = true; // fabric.87: peitoral fica equipado
        }
        else s.elytra = false;
        set(p, s);
        SymbioteWeapons.reconcile(p);
        syncNow(p, s);
        voice(p, "Estágio definido para " + s.stage() + ".");
        particles(p, 30);
    }

    static void feed(ServerPlayer p, SymbioteState s, int amount) {
        s.hunger += amount; s.trust += 2; if (s.adaptFeeds < 3) { s.adaptFeeds++; s.adaptation += 6; } s.mood += 6; s.feeds++; s.memories += 3; s.rejection = Math.max(0, s.rejection - 12); if (s.desire == 1) s.desire = 0; set(p, s);
        voice(p, "Ele se alimenta e afrouxa as garras por dentro.");
        SymbioteSounds.play(p, SymbioteSounds.CONSUME, 0.7f, 1.1f);
        p.heal(2f); particles(p, 18); award(p, "feed");
    }

    /** fabric.51: no maximo 1 feed por segundo, por qualquer caminho. */
    private static boolean feedDebounced(ServerPlayer p) {
        long last = LAST_FEED.getOrDefault(p.getUUID(), -100000L);
        if (tickCounter - last < 20) return true;
        LAST_FEED.put(p.getUUID(), tickCounter);
        return false;
    }

    /** Ficha 1: biomassa nao e comida (+0 fome). Serve para criar
     *  simbiontes/experiencias no laboratorio, nao para saciar. */
    public static boolean feedBiomass(ServerPlayer p) {
        msg(p, "§5Biomassa nao sacia a fome. Ela serve para criar simbiontes no laboratorio. Mate um mob ou coma carne.");
        return false;
    }

    static void feedFromInventory(ServerPlayer p) {
        msg(p, "§5Biomassa nao sacia a fome. Mate um mob ou coma carne.");
    }

    static boolean require(ServerPlayer p, SymbioteState s) {
        if (!s.bonded()) { msg(p, "§5Nada responde. Encontre uma amostra dormente."); return false; }
        return true;
    }

    static void placeSample(ServerPlayer p, int strain) {
        BlockPos pos = p.blockPosition().relative(p.getDirection());
        if (p.level().getBlockState(pos).isAir())
            p.level().setBlock(pos, DORMANT_SAMPLE.defaultBlockState()
                    .setValue(SymbioteBlocks.SampleBlock.STRAIN, clamp(strain, 0, 5)), 3);
        msg(p, "§5Amostra dormente: " + STRAIN_PT[clamp(strain, 0, 5)]);
    }

    static void tendrilsTest(ServerPlayer p) {
        SymbioteState s = get(p); if (!require(p, s)) return;
        Vec3 target = p.getEyePosition().add(p.getLookAngle().scale(7));
        spawnTendrils(p, s, null, target, TendrilFxEntity.MODE_GRAB);
        voice(p, "Os tentáculos se abrem das costas.");
    }

    static void status(ServerPlayer p) {
        SymbioteState s = get(p);
        if (!s.bonded()) {
            // fabric.83: pos-morte o DNA do casulo e o real (nao 50 padrao)
            if (s.cocoonDna >= 0) msg(p, "§5Simbionte no casulo §7| DNA §f" + s.cocoonDna + "/100 §7| fome §f" + s.hunger + "/100 §7| siga o sentido ate ele");
            else msg(p, "§5Sem vínculo. Use uma Amostra Dormente (botão direito) ou /symbiote bond black");
            return;
        }
        msg(p, "§5Simbionte §d" + STRAIN_PT[s.strain] + " §7| estágio §f" + s.stage()
                + " §7| adaptação §f" + s.adaptation + " §7| fome §f" + s.hunger + "/100 §7| DNA §f" + s.dna() + "/100"
                + " §7| armadura §f" + (s.armor ? "ativa" : "recolhida"));
        msg(p, "§7Forma §f" + MORPH_PT[s.morph] + " §7| escudo §f" + (s.shield ? "ligado" : "desligado") + " §7| humor §f" + s.moodLabel());
    }

    static int setField(ServerPlayer p, String field, int v) {
        SymbioteState s = get(p); if (!require(p, s)) return 0;
        switch (field) {
            case "hunger" -> s.hunger = v;
            case "trust" -> s.trust = v;
            case "mood" -> s.mood = v;
            case "bond" -> s.bond = v;
            case "instability" -> s.instability = v;
            case "rejection" -> s.rejection = v;
        }
        set(p, s);
        msg(p, "§5" + field + " = " + v);
        return 1;
    }

    /** fabric.98: teste de Essencia Simbiotica (pontos da skill tree). */
    static int essenceCommand(ServerPlayer p, int v, boolean setValue) {
        SymbioteState s = get(p); if (!require(p, s)) return 0;
        if (setValue) s.essence = v;
        else s.essence = Math.min(1000000, s.essence + v);
        set(p, s);
        sync(p, s);
        msg(p, "§5Essência Simbiótica livre: §f" + s.essence
                + " §7(gasta em skills: " + s.essenceSpent + ")");
        return 1;
    }

    static void help(ServerPlayer p) {
        msg(p, "§5Simbionte §7— controles: §fR §7transforma · §fX §7menu de forma/evolução · botão direito defende com escudo ligado");
        msg(p, "§7/symbiote status §7— estágio, DNA, fome e forma");
        msg(p, "§7Teste (operador): §f/symbiote preto|meteor|capsule black|bond black|unbond");
        msg(p, "§7Essência teste: §f/symbiote essence add 10000 §7· §f/symbiote essence set 0");
        msg(p, "§7Config (operador): §f/symbiote config · config reload");
    }

    static void profile(ServerPlayer p) {
        SymbioteState s = get(p); if (!require(p, s)) return;
        msg(p, "§5Perfil §d" + STRAIN_PT[s.strain] + " §7| humor §f" + s.moodLabel() + " (" + s.mood + ")"
                + " §7| instabilidade §f" + s.instability);
        msg(p, "§7Traços: agressividade §f" + s.aggression + " §7· curiosidade §f" + s.curiosity
                + " §7· ciúme §f" + s.jealousy + " §7· proteção §f" + s.protectiveness);
        msg(p, "§7Histórico: abates §f" + s.kills + " §7· refeições §f" + s.feeds + " §7· mortes §f" + s.deaths);
        msg(p, "§7Memória emocional §f" + s.memories + " §7· desejo §f" + DESIRE_PT[s.desire]
                + " §7· rejeição §f" + s.rejection + "/100 §7· revivals §f" + s.revivals
                + " §7· dominações §f" + s.takeovers + " §7· recusas §f" + s.refusals);
    }


    // ---------- fabric.17: cápsula, meteoro, decreto, morph por classe ----------

    /** Cápsula: guarda ou devolve um único simbionte. */
    public static void useCapsule(ServerPlayer p, CapsuleBlock.CapsuleBlockEntity capsule) {
        SymbioteState s = get(p);
        int inside = capsule.strain;
        if (inside < 0) {
            if (!s.bonded()) { msg(p, "§5A cápsula está vazia. Algo nela já saiu."); return; }
            // Guardar: sair do corpo dói (quase fundido ao DNA).
            capsule.store(s.strain, s.bond, s.encode());
            hurtFromSeparation(p, s);
            SymbioteState detached = new SymbioteState();
            detached.copyEquippedAbilitiesFrom(s);
            set(p, detached);
            syncNow(p, detached);
            voice(p, "Ele é arrancado e preso na cápsula, se debatendo para sair.");
            SymbioteSounds.play(p, SymbioteSounds.REJECTION, 1f, 0.8f);
            particles(p, 60);
            return;
        }
        if (s.bonded()) {
            msg(p, "§5Esta cápsula já está ocupada. Guarde seu simbionte em uma cápsula vazia.");
            return;
        }
        if (s.hasPendingCocoon()) {
            msg(p, "§5Seu simbionte te espera no casulo. Resgate ele antes de pegar outro.");
            return;
        }
        if (capsule.unchosen) {
            SymbioteSelection.openCapsule(p, capsule);
            return;
        }
        if (!s.bonded()) {
            if (!capsule.storedState.isBlank()) {
                SymbioteState restored;
                try {
                    restored = SymbioteState.decodeStrict(capsule.storedState);
                    if (restored.strain != inside) throw new IllegalArgumentException("Capsule strain mismatch");
                } catch (RuntimeException e) {
                    System.getLogger(SymbioteMod.class.getName()).log(System.Logger.Level.ERROR,
                            "Invalid stored symbiote state at " + capsule.getBlockPos(), e);
                    msg(p, "§cNão foi possível ler o simbionte guardado; a cápsula foi preservada.");
                    return;
                }
                if (!restored.mergeArmSlotsFrom(s)) {
                    msg(p, "§cNão há espaço para preservar os itens dos braços. Libere os slots antes.");
                    return;
                }
                restored.copyEquippedAbilitiesFrom(s);
                restored.clearActiveForms();
                set(p, restored);
                syncNow(p, restored);
            } else {
                if (inside >= STRAINS.length || !bond(p, inside)) return;
                SymbioteState restored = get(p);
                restored.bond = Math.max(restored.bond, capsule.storedBond);
                set(p, restored);
                syncNow(p, restored);
            }
            capsule.setStrain(-1, 10);
            SymbioteConversation.marco(p, get(p), "rescue");
            return;
        }
    }

    /** Sair do corpo: dano alto (quase fundido ao DNA), sem matar direto. */
    private static void hurtFromSeparation(ServerPlayer p, SymbioteState s) {
        float damage = Math.min(p.getHealth() - 1f, 8f + s.stage() * 3f);
        if (damage > 0 && !p.isCreative())
            p.hurtServer((ServerLevel) p.level(), p.damageSources().magic(), damage);
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 300, 1, true, false));
        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 1, true, false));
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
    }

    /** fabric.100 (Davi): meteoro SEMPRE na direcao que o jogador
     *  olha, a distancia visivel (35-70), pra ver cair com rastro.
     *  Antes: angulo aleatorio a 100-200, caia fora da vista. */
    static void spawnMeteor(ServerPlayer p, int distance) {
        if (!(p.level() instanceof ServerLevel lvl)) return;
        Vec3 look = p.getLookAngle();
        double len = Math.sqrt(look.x * look.x + look.z * look.z);
        double lx = len < 0.01 ? 0 : look.x / len, lz = len < 0.01 ? 1 : look.z / len;
        int dist = Math.max(35, Math.min(70, distance));
        double tx = p.getX() + lx * dist, tz = p.getZ() + lz * dist;
        MeteorCapsuleEntity meteor = new MeteorCapsuleEntity(METEOR_CAPSULE, lvl);
        meteor.setPos(tx - lx * 24, p.getY() + 48, tz - lz * 24);
        meteor.setup(strainFor(p), new Vec3(lx * 0.65, -0.55, lz * 0.65));
        lvl.addFreshEntity(meteor);
        // fabric.81: anuncio do meteoro no maximo 1x a cada 2h (log overnight
        // mostrou spam a cada ~30min com jogador AFK sem vinculo).
        if (tickCounter - LAST_METEOR_MSG.getOrDefault(p.getUUID(), -1000000L) >= 144000) {
            LAST_METEOR_MSG.put(p.getUUID(), tickCounter);
            voice(p, "Algo rasga o céu ao longe. Ele fareja... parente.");
            SymbioteSounds.play(p, SymbioteSounds.VOICE_WARNING, 0.8f, 0.8f);
        }
    }

    /** Evento: jogador sem vínculo recebe um meteoro perto (100–200 blocos). */
    static void meteorTick(ServerPlayer p) {
        if (!SymbioteConfig.INSTANCE.worldgenEnabled || p.isSpectator()) return;
        SymbioteState s = get(p);
        if (s.bonded()) { METEOR_SINCE.remove(p.getUUID()); return; }
        if (!p.level().dimension().identifier().toString().contains("overworld")) return;
        // fabric.100 (Davi): raro mas nao demais, chegar antes do
        // netherite. Pity: chance cresce com o tempo sem simbionte,
        // garantia em 2,5h de jogo; 1 caindo por vez (raio 512).
        // Checagem a cada 10s: p sobe de 0,2% ate 2,2% por checagem.
        if (p.level() instanceof ServerLevel lvl && !lvl.getEntitiesOfClass(
                MeteorCapsuleEntity.class, p.getBoundingBox().inflate(512),
                e -> true).isEmpty()) return;
        long since = METEOR_SINCE.computeIfAbsent(p.getUUID(), id -> tickCounter);
        long elapsed = tickCounter - since;
        if (elapsed < 3600) return; // 3min de graca no inicio
        double chance = 0.002 + Math.min(1.0, elapsed / 180000.0) * 0.02;
        if (elapsed >= 180000 || p.getRandom().nextDouble() < chance) {
            METEOR_SINCE.put(p.getUUID(), tickCounter); // recomeca o pity
            spawnMeteor(p, 45 + p.getRandom().nextInt(26));
        }
    }

    /** Realeza — decreto: mobs próximos fogem ou lutam por você. */
    static void decree(ServerPlayer p) {
        SymbioteState s = get(p); if (!require(p, s)) return;
        if (s.strain != 3) { voice(p, "Só a Realeza decreta. Os outros obedecem à fome."); return; }
        if (s.stage() < 1) { voice(p, "O decreto exige estágio 1."); return; }
        if (s.hunger < 15) { voice(p, "Fome demais para decretar."); return; }
        if (refused(p, s)) return;
        if (!abilityReady(p, "decree")) return;
        s.hunger -= 15; s.bond += 2; set(p, s);
        int bound = 0, fled = 0;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(16), e -> e != p && e.isAlive() && e instanceof Enemy)) {
            spawnTendrils(p, s, e, null, TendrilFxEntity.MODE_GRAB);
            if (e instanceof net.minecraft.world.entity.Mob mob && bound < 4) {
                // Luta por você: mira o hostil mais próximo que não seja você.
                LivingEntity foe = null; double best = 1e9;
                for (LivingEntity o : p.level().getEntitiesOfClass(LivingEntity.class,
                        e.getBoundingBox().inflate(16),
                        o -> o != p && o != e && o.isAlive() && o instanceof Enemy)) {
                    double d = o.distanceToSqr(e);
                    if (d < best) { best = d; foe = o; }
                }
                if (foe != null) { mob.setTarget(foe); bound++; continue; }
            }
            Vec3 away = e.position().subtract(p.position());
            if (away.lengthSqr() > 0.01)
                e.setDeltaMovement(away.normalize().scale(1.5).add(0, 0.45, 0));
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 120, 1, true, false));
            fled++;
        }
        voice(p, "Decreto real: " + bound + " lutam por você, " + fled + " fogem.");
        SymbioteSounds.play(p, SymbioteSounds.OVERRIDE, 0.9f, 1.1f);
        particles(p, 60);
    }

    /** Morph em todas as classes, efeito próprio por classe ao acertar. */
    static void particles(ServerPlayer p, int n) {
        if (p.level() instanceof ServerLevel lvl)
            lvl.sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 0.3, p.getZ(), Math.max(1, n / 4), 0.35, 0.5, 0.35, 0.005);
    }
    public static void msg(ServerPlayer p, String text) { p.sendSystemMessage(Component.literal(text)); }
    public static void conversationMarco(ServerPlayer p, String category) {
        SymbioteConversation.marco(p, get(p), category);
    }
    static void voice(ServerPlayer p, String text) {
        // fabric.81: conversa so no chat do jogo, sem legenda HUD duplicada.
        if (!SymbioteConfig.INSTANCE.voiceLines) return;
        msg(p, "§5§o" + text);
    }
}
