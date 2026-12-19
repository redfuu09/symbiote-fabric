package com.redfu.symbiote.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * fabric.63 (contramedida pedida pelo Davi): ajuste do morph em 1a
 * pessoa DENTRO do Minecraft, sem recompilar jar a cada chute.
 * /morphfp show|set <garra|lamina|martelo|escudo|all> <campo> <valor>|reset
 * Campos: x y z rotX rotY rotZ scale anchor (1=antebraco visivel).
 * Valores salvos em config/symbiote-morph-fp.json e lidos no boot;
 * o render usa na hora. Rotacao por morph + ancora de antebraco
 * atacam o gate FAIL da .62 (morph flutuando, sem leitura).
 */
public final class MorphFpTuning {
    private MorphFpTuning() {}

    public static final class Params {
        public float x, y, z, rotX, rotY, rotZ, scale;
        public boolean anchor = true;
        /** Versao dos defaults; config antigo sem o campo le 0 e migra. */
        public int v = 2;
        Params(float x, float y, float z, float rotX, float rotY, float rotZ, float scale) {
            this.x = x; this.y = y; this.z = z;
            this.rotX = rotX; this.rotY = rotY; this.rotZ = rotZ;
            this.scale = scale;
        }
        Params copy() {
            Params p = new Params(x, y, z, rotX, rotY, rotZ, scale);
            p.anchor = anchor;
            p.v = v;
            return p;
        }
    }

    private static final String[] NAMES = {null, "garra", "lamina", "martelo", "escudo"};

    // Defaults v2 (prints do Davi 2026-12-17 14:58-15:01): a causa
    // raiz compartilhada era palma no MEIO da tela (y~-0,10) +
    // antebraco ancora DESLIGADO em lamina/martelo/escudo + rotY 55
    // varrendo a arma pro centro = massa preta gigante flutuando,
    // com o braco vanilla solto embaixo. Agora: palma no canto
    // inferior (y~-0,4, igual mao vanilla), ancora LIGADA nos 4
    // (antebraco de gosma liga o morph ao canto da tela), escala
    // menor e rotY curto -- lamina/martelo sobem na diagonal pra
    // cima (rotX positivo levanta a ponta -Z) sem cobrir a mira.
    // Garra um pouco maior que a .63 (0,38 -> 0,42) mas baixa.
    // Escudo: placa ~17px a 0,48 = ~0,51 de altura na tela (perto
    // do escudo vanilla), rotY 32 angula a placa e deixa o
    // antebraco/mao esquerda aparecerem na borda interna;
    // defendendo o Gecko sobe/amplia (x*0,6, y+0,28, escala*1,18).
    private static Params[] defaults() {
        return new Params[]{null,
                new Params(0.50f, -0.38f, -1.00f, -10f, -18f, 12f, 0.42f),
                new Params(0.52f, -0.44f, -1.05f, 28f, 28f, -18f, 0.30f),
                new Params(0.52f, -0.46f, -1.10f, 24f, 24f, -12f, 0.27f),
                new Params(-0.50f, -0.34f, -1.05f, -12f, 32f, -6f, 0.48f)};
    }

    private static Params[] current = defaults();
    private static boolean loaded = false;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("symbiote-morph-fp.json");
    }

    public static Params get(int morph) {
        if (!loaded) { loaded = true; load(); }
        return current[Math.max(1, Math.min(4, morph))];
    }

    private static void load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                Params[] read = GSON.fromJson(Files.readString(p), Params[].class);
                if (read != null && read.length >= 5) {
                    for (int i = 1; i <= 4; i++)
                        if (read[i] != null) current[i] = read[i];
                    // Config de defaults antigos (sem v=2: palma no
                    // meio da tela, ancora desligada) migra pros
                    // defaults v2, senao a correcao nunca aparece sem
                    // /morphfp reset manual. Ajuste feito DEPOIS da
                    // migracao grava v=2 e nao e sobrescrito.
                    boolean old = false;
                    for (int i = 1; i <= 4; i++) old |= current[i].v < 2;
                    if (old) {
                        current = defaults();
                        save();
                    }
                    return;
                }
            }
            save();
        } catch (Exception ignored) {}
    }

    private static void save() {
        try {
            Files.createDirectories(path().getParent());
            Files.writeString(path(), GSON.toJson(current));
        } catch (Exception ignored) {}
    }

    private static String describe(int morph) {
        Params p = get(morph);
        return String.format(Locale.ROOT,
                "%s x=%.2f y=%.2f z=%.2f rotX=%.0f rotY=%.0f rotZ=%.0f scale=%.2f anchor=%d",
                NAMES[morph], p.x, p.y, p.z, p.rotX, p.rotY, p.rotZ, p.scale,
                p.anchor ? 1 : 0);
    }

    private static boolean setField(int morph, String field, double value) {
        Params p = get(morph);
        switch (field.toLowerCase(Locale.ROOT)) {
            case "x" -> p.x = (float) value;
            case "y" -> p.y = (float) value;
            case "z" -> p.z = (float) value;
            case "rotx" -> p.rotX = (float) value;
            case "roty" -> p.rotY = (float) value;
            case "rotz" -> p.rotZ = (float) value;
            case "scale" -> p.scale = Math.max(0.05f, Math.min(1.5f, (float) value));
            case "anchor" -> p.anchor = value != 0;
            default -> { return false; }
        }
        save();
        return true;
    }

    private static int morphIndex(String name) {
        for (int i = 1; i <= 4; i++) if (NAMES[i].equalsIgnoreCase(name)) return i;
        return 0;
    }

    public static void registerCommand() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) ->
                dispatcher.register(ClientCommands.literal("morphfp")
                        .executes(c -> {
                            for (int i = 1; i <= 4; i++)
                                c.getSource().sendFeedback(Component.literal(describe(i)));
                            return 1;
                        })
                        .then(ClientCommands.literal("show").executes(c -> {
                            for (int i = 1; i <= 4; i++)
                                c.getSource().sendFeedback(Component.literal(describe(i)));
                            return 1;
                        }))
                        .then(ClientCommands.literal("reset").executes(c -> {
                            current = defaults();
                            save();
                            c.getSource().sendFeedback(Component.literal(
                                    "morphfp: defaults v2 restaurados"));
                            return 1;
                        }))
                        .then(ClientCommands.literal("set")
                                .then(ClientCommands.argument("morph", StringArgumentType.word())
                                        .then(ClientCommands.argument("field", StringArgumentType.word())
                                                .then(ClientCommands.argument("value", DoubleArgumentType.doubleArg())
                                                        .executes(c -> {
                                                            String morphName = StringArgumentType.getString(c, "morph");
                                                            String field = StringArgumentType.getString(c, "field");
                                                            double value = DoubleArgumentType.getDouble(c, "value");
                                                            if (morphName.equalsIgnoreCase("all")) {
                                                                boolean ok = true;
                                                                for (int i = 1; i <= 4; i++)
                                                                    ok &= setField(i, field, value);
                                                                c.getSource().sendFeedback(Component.literal(ok
                                                                        ? "morphfp all " + field + "=" + value
                                                                        : "morphfp: campo invalido " + field));
                                                                return ok ? 1 : 0;
                                                            }
                                                            int morph = morphIndex(morphName);
                                                            if (morph == 0 || !setField(morph, field, value)) {
                                                                c.getSource().sendFeedback(Component.literal(
                                                                        "morphfp: uso /morphfp set <garra|lamina|martelo|escudo|all> <x|y|z|rotX|rotY|rotZ|scale|anchor> <valor>"));
                                                                return 0;
                                                            }
                                                            c.getSource().sendFeedback(Component.literal(describe(morph)));
                                                            return 1;
                                                        })))))));
    }
}
