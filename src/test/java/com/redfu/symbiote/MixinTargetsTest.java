package com.redfu.symbiote;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

final class MixinTargetsTest {
    @Test
    void gameplayHooksMatchTheMinecraftBytecode() throws Exception {
        assertEquals(1, count("net/minecraft/world/entity/player/Player", "attack",
                "net/minecraft/world/entity/Entity", "hurtOrSimulate", Opcodes.INVOKEVIRTUAL));
        assertEquals(1, count("net/minecraft/world/food/FoodProperties", "onConsume",
                "net/minecraft/world/food/FoodData", "eat", Opcodes.INVOKEVIRTUAL));
        assertEquals(1, count("net/minecraft/world/food/FoodData", "tick",
                "net/minecraft/world/food/FoodData", "foodLevel", Opcodes.PUTFIELD));
    }

    private static int count(String type, String method, String targetOwner, String targetName, int targetOpcode)
            throws Exception {
        AtomicInteger result = new AtomicInteger();
        try (InputStream stream = MixinTargetsTest.class.getResourceAsStream("/" + type + ".class")) {
            assertNotNull(stream);
            new ClassReader(stream).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                                                 String[] exceptions) {
                    if (!name.equals(method)) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name, String descriptor,
                                                    boolean isInterface) {
                            if (opcode == targetOpcode && owner.equals(targetOwner) && name.equals(targetName))
                                result.incrementAndGet();
                        }

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                            if (opcode == targetOpcode && owner.equals(targetOwner) && name.equals(targetName))
                                result.incrementAndGet();
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return result.get();
    }
}
