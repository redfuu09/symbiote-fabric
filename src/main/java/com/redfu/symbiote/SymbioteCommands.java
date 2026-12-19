package com.redfu.symbiote;

import com.redfu.symbiote.block.CapsuleBlock;
import com.redfu.symbiote.config.SymbioteConfig;
import com.redfu.symbiote.worldgen.SymbioteWorldgen;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.Arrays;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import static com.redfu.symbiote.SymbioteAbilities.*;
import static com.redfu.symbiote.SymbiotePersonality.*;
import static com.redfu.symbiote.SymbioteMod.*;

final class SymbioteCommands {
    private SymbioteCommands() {}

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> {
            var root = Commands.literal("symbiote")
                    // fabric.83: comandos sao de teste/admin; em servidor
                    // exigem permissao de operador (nivel 2), igual /gamemode.
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(Commands.literal("help").executes(c -> { help(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("status").executes(c -> { status(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("profile").executes(c -> { profile(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("sync").executes(c -> { ServerPlayer p = c.getSource().getPlayerOrException(); sync(p, get(p)); msg(p, "§5Estado sincronizado."); return 1; }))
                    .then(Commands.literal("config")
                            .executes(c -> { msg(c.getSource().getPlayerOrException(), "§7" + SymbioteConfig.INSTANCE.describe()); return 1; })
                            .then(Commands.literal("reload").executes(c -> { SymbioteConfig.load(); msg(c.getSource().getPlayerOrException(), "§5Config recarregada de config/symbiote.json"); return 1; }))
                            .then(Commands.literal("set").then(Commands.argument("key", StringArgumentType.word())
                                    .then(Commands.argument("value", StringArgumentType.word()).executes(c -> {
                                        ServerPlayer p = c.getSource().getPlayerOrException();
                                        boolean ok = SymbioteConfig.INSTANCE.set(StringArgumentType.getString(c, "key"), StringArgumentType.getString(c, "value"));
                                        msg(p, ok ? "§5Config atualizada e salva." : "§cChave ou valor inválido. Use /symbiote config");
                                        return ok ? 1 : 0;
                                    })))))
                    .then(Commands.literal("set")
                            .then(Commands.literal("hunger").then(Commands.argument("v", IntegerArgumentType.integer(0, 100)).executes(c -> setField(c.getSource().getPlayerOrException(), "hunger", IntegerArgumentType.getInteger(c, "v")))))
                            .then(Commands.literal("trust").then(Commands.argument("v", IntegerArgumentType.integer(0, 100)).executes(c -> setField(c.getSource().getPlayerOrException(), "trust", IntegerArgumentType.getInteger(c, "v")))))
                            .then(Commands.literal("mood").then(Commands.argument("v", IntegerArgumentType.integer(-100, 100)).executes(c -> setField(c.getSource().getPlayerOrException(), "mood", IntegerArgumentType.getInteger(c, "v")))))
                            .then(Commands.literal("bond").then(Commands.argument("v", IntegerArgumentType.integer(0, 100000)).executes(c -> setField(c.getSource().getPlayerOrException(), "bond", IntegerArgumentType.getInteger(c, "v")))))
                            .then(Commands.literal("instability").then(Commands.argument("v", IntegerArgumentType.integer(0, 100)).executes(c -> setField(c.getSource().getPlayerOrException(), "instability", IntegerArgumentType.getInteger(c, "v")))))
                            .then(Commands.literal("rejection").then(Commands.argument("v", IntegerArgumentType.integer(0, 100)).executes(c -> setField(c.getSource().getPlayerOrException(), "rejection", IntegerArgumentType.getInteger(c, "v"))))))
                    // fabric.98: comando de teste da Essencia Simbiotica
                    // (pontos da skill tree). Ex.: /symbiote essence add 10000
                    .then(Commands.literal("essence")
                            .executes(c -> essenceCommand(c.getSource().getPlayerOrException(), 0, false))
                            .then(Commands.literal("add").then(Commands.argument("v", IntegerArgumentType.integer(1, 1000000))
                                    .executes(c -> essenceCommand(c.getSource().getPlayerOrException(),
                                            IntegerArgumentType.getInteger(c, "v"), false))))
                            .then(Commands.literal("set").then(Commands.argument("v", IntegerArgumentType.integer(0, 1000000))
                                    .executes(c -> essenceCommand(c.getSource().getPlayerOrException(),
                                            IntegerArgumentType.getInteger(c, "v"), true)))))
                    .then(Commands.literal("essencia")
                            .executes(c -> essenceCommand(c.getSource().getPlayerOrException(), 0, false))
                            .then(Commands.literal("add").then(Commands.argument("v", IntegerArgumentType.integer(1, 1000000))
                                    .executes(c -> essenceCommand(c.getSource().getPlayerOrException(),
                                            IntegerArgumentType.getInteger(c, "v"), false))))
                            .then(Commands.literal("set").then(Commands.argument("v", IntegerArgumentType.integer(0, 1000000))
                                    .executes(c -> essenceCommand(c.getSource().getPlayerOrException(),
                                            IntegerArgumentType.getInteger(c, "v"), true)))))
                    .then(Commands.literal("preto").executes(c -> { testPreto(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("armor").executes(c -> { armor(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("wall").executes(c -> { wall(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("apex").executes(c -> { apex(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("tendrils").executes(c -> { tendrilsTest(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("feed").executes(c -> { feedFromInventory(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("arms").executes(c -> { toggleArms(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("armwall").executes(c -> { armWall(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("morph")
                            .executes(c -> { cycleMorph(c.getSource().getPlayerOrException()); return 1; })
                            .then(Commands.argument("form", StringArgumentType.word()).executes(c -> {
                                ServerPlayer p = c.getSource().getPlayerOrException();
                                String form = StringArgumentType.getString(c, "form").toLowerCase();
                                // fabric.84: aliases antigos nao podem dar erro listando opcao valida
                                form = switch (form) { case "claw" -> "paxel"; case "blade" -> "sword"; case "mace" -> "hammer"; default -> form; };
                                int idx = Arrays.asList(MORPH_ID).indexOf(form);
                                if (idx < 0) { msg(p, "§cFormas: none, paxel, sword, hammer, shield, bow, elytra"); return 0; }
                                setMorph(p, idx); return 1;
                            })))
                    .then(Commands.literal("graft")
                            .executes(c -> { graftStatus(c.getSource().getPlayerOrException()); return 1; })
                            .then(Commands.literal("upgrade").then(Commands.argument("slot", StringArgumentType.word())
                                    .executes(c -> {
                                        ServerPlayer p = c.getSource().getPlayerOrException();
                                        int idx = Arrays.asList("arm", "claw", "plate")
                                                .indexOf(StringArgumentType.getString(c, "slot"));
                                        if (idx < 0) { msg(p, "§cEnxertos: arm, claw, plate"); return 0; }
                                        graftUpgrade(p, idx); return 1;
                                    }))))
                    .then(Commands.literal("molt").executes(c -> { molt(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("personality").executes(c -> { personality(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("desire").executes(c -> { ServerPlayer p = c.getSource().getPlayerOrException(); SymbioteState st = get(p); if (require(p, st)) { chooseDesire(p, st, true); set(p, st); personality(p); } return 1; }))
                    .then(Commands.literal("voice")
                            .executes(c -> { ServerPlayer p = c.getSource().getPlayerOrException(); SymbioteState st = get(p); if (require(p, st)) voiceLine(p, st, "idle", true); return 1; })
                            .then(Commands.argument("category", StringArgumentType.word()).executes(c -> {
                                ServerPlayer p = c.getSource().getPlayerOrException(); SymbioteState st = get(p);
                                if (require(p, st)) voiceLine(p, st, StringArgumentType.getString(c, "category"), true);
                                return 1;
                            })))
                    .then(Commands.literal("override").executes(c -> { forceOverride(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("lash").executes(c -> { lash(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("consume").executes(c -> { consume(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("cling").executes(c -> { toggleCling(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("burst").executes(c -> { burst(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("scream").executes(c -> { scream(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("frenzy").executes(c -> { frenzy(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("charge").executes(c -> { charge(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("bloom").executes(c -> { bloom(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("sense").executes(c -> { sense(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("scavenge").executes(c -> { sense(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("summon").then(Commands.argument("kind", StringArgumentType.word())
                            .executes(c -> { summonEntity(c.getSource().getPlayerOrException(),
                                    StringArgumentType.getString(c, "kind")); return 1; })))
                    .then(Commands.literal("meteor").executes(c -> {
                        ServerPlayer p = c.getSource().getPlayerOrException();
                        spawnMeteor(p, 30 + p.getRandom().nextInt(30));
                        msg(p, "§5Algo está caindo do céu..."); return 1; }))
                    .then(Commands.literal("decree").executes(c -> { decree(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("capsule").then(Commands.argument("strain", StringArgumentType.word())
                            .executes(c -> {
                                ServerPlayer p = c.getSource().getPlayerOrException();
                                int idx = Arrays.asList(STRAINS).indexOf(StringArgumentType.getString(c, "strain"));
                                if (idx < 0) { msg(p, "§cLinhagens: black, shadow, guardian, predator, royal, sculk"); return 0; }
                                BlockPos pos = p.blockPosition().relative(p.getDirection());
                                if (p.level().getBlockEntity(pos) instanceof CapsuleBlock.CapsuleBlockEntity existing
                                        && existing.strain >= 0) {
                                    msg(p, "§cRetire o simbionte guardado antes de substituir a cápsula.");
                                    return 0;
                                }
                                p.level().setBlock(pos, CAPSULE.defaultBlockState(), 3);
                                if (p.level().getBlockEntity(pos) instanceof CapsuleBlock.CapsuleBlockEntity cap)
                                    cap.setStrain(idx, 10);
                                msg(p, "§5Cápsula: " + STRAIN_PT[idx]); return 1;
                            })))
                    .then(Commands.literal("lab").executes(c -> {
                        ServerPlayer p = c.getSource().getPlayerOrException();
                        SymbioteWorldgen.placeLab((ServerLevel) p.level(),
                                p.blockPosition().offset(4, -1, 4), p.getRandom());
                        msg(p, "§5Laboratório antigo colocado ao lado."); return 1; }))
                    .then(Commands.literal("horror").executes(c -> { horror(c.getSource().getPlayerOrException()); return 1; }))
                    .then(Commands.literal("mantle")
                            .executes(c -> { mantle(c.getSource().getPlayerOrException(), -1); return 1; })
                            .then(Commands.argument("style", IntegerArgumentType.integer(0, 4))
                                    .executes(c -> { mantle(c.getSource().getPlayerOrException(),
                                            IntegerArgumentType.getInteger(c, "style")); return 1; })))
                    .then(Commands.literal("scene").then(Commands.argument("kind", StringArgumentType.word())
                            .executes(c -> { scene(c.getSource().getPlayerOrException(),
                                    StringArgumentType.getString(c, "kind")); return 1; })))
                    .then(Commands.literal("sample").then(Commands.argument("strain", StringArgumentType.word())
                            .executes(c -> {
                                ServerPlayer p = c.getSource().getPlayerOrException();
                                int idx = Arrays.asList(STRAINS).indexOf(StringArgumentType.getString(c, "strain"));
                                if (idx < 0) { msg(p, "§cLinhagens: black, shadow, guardian, predator, royal, sculk"); return 0; }
                                placeSample(p, idx); return 1;
                            })))
                    .then(Commands.literal("reject").executes(c -> { rejectionEvent(c.getSource().getPlayerOrException(), true); return 1; }))
                    .then(Commands.literal("armslot").then(Commands.argument("slot", IntegerArgumentType.integer(1, 4))
                            .executes(c -> { armSlot(c.getSource().getPlayerOrException(),
                                    IntegerArgumentType.getInteger(c, "slot") - 1); return 1; })))
                    .then(Commands.literal("stage").then(Commands.argument("level", IntegerArgumentType.integer(0, 4))
                            .executes(c -> {
                                setStage(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "level"));
                                return 1;
                            })))
                    .then(Commands.literal("unbond").executes(c -> {
                        ServerPlayer p = c.getSource().getPlayerOrException();
                        SymbioteState previous = get(p), empty = new SymbioteState();
                        empty.armSlots = previous.armSlots.clone();
                        empty.copyEquippedAbilitiesFrom(previous);
                        set(p, empty);
                        msg(p, "§5O vínculo se desfez."); return 1; }))
                    .then(Commands.literal("bond").then(Commands.argument("strain", StringArgumentType.word())
                            .executes(c -> {
                                ServerPlayer p = c.getSource().getPlayerOrException();
                                int idx = Arrays.asList(STRAINS).indexOf(StringArgumentType.getString(c, "strain"));
                                if (idx < 0) { msg(p, "§cLinhagens: black, shadow, guardian, predator, royal, sculk"); return 0; }
                                SymbioteState replacement = new SymbioteState();
                                SymbioteState previous = get(p);
                                replacement.armSlots = previous.armSlots.clone();
                                replacement.copyEquippedAbilitiesFrom(previous);
                                set(p, replacement); bond(p, idx); return 1;
                            })));
            dispatcher.register(root);
        });
    }
}
