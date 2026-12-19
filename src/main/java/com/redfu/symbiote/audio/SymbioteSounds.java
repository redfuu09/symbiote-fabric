package com.redfu.symbiote.audio;

import com.redfu.symbiote.SymbioteMod;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Etapa 9: sons próprios de gosma/ameba por evento (base CC0 processada, aprovada pelo Davi). */
public final class SymbioteSounds {
    public static final SoundEvent TENDRIL_ERUPT = register("tendril_erupt");
    public static final SoundEvent TENDRIL_EXTEND = register("tendril_extend");
    public static final SoundEvent TENDRIL_GRIP = register("tendril_grip");
    public static final SoundEvent TENDRIL_RETRACT = register("tendril_retract");
    public static final SoundEvent TENDRIL_STRIKE = register("tendril_strike");
    public static final SoundEvent ARMOR_ON = register("armor_on");
    public static final SoundEvent ARMOR_OFF = register("armor_off");
    public static final SoundEvent BOND = register("bond");
    public static final SoundEvent CONSUME = register("consume");
    public static final SoundEvent HEARTBEAT = register("heartbeat");
    public static final SoundEvent OVERRIDE = register("override");
    public static final SoundEvent REJECTION = register("rejection");
    public static final SoundEvent SLAM = register("slam");
    public static final SoundEvent DEFLECT = register("deflect");
    public static final SoundEvent VOICE_AGGRESSIVE = register("voice_aggressive");
    public static final SoundEvent VOICE_WARNING = register("voice_warning");
    public static final SoundEvent VOICE_RISE = register("voice_rise");
    public static final SoundEvent VOICE_FALL = register("voice_fall");

    private SymbioteSounds() {}
    private static SoundEvent register(String name) {
        Identifier id = Identifier.fromNamespaceAndPath(SymbioteMod.MOD_ID, name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }
    public static void init() { /* força o registro dos campos estáticos */ }
    public static void play(ServerPlayer p, SoundEvent event, float volume, float pitch) {
        p.level().playSound(null, p.blockPosition(), event, SoundSource.PLAYERS, volume, pitch);
    }
    public static void playAt(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
                              SoundEvent event, float volume, float pitch) {
        level.playSound(null, pos, event, SoundSource.BLOCKS, volume, pitch);
    }
}
