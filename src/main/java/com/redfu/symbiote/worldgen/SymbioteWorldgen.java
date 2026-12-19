package com.redfu.symbiote.worldgen;

import com.redfu.symbiote.SymbioteMod;
import com.redfu.symbiote.block.CapsuleBlock;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/** Etapa 8: worldgen procedural próprio (meteoro + laboratório antigo).
 *  Estruturas desenhadas por código, sem NBT copiado de ninguém. */
public final class SymbioteWorldgen {
    private SymbioteWorldgen() {}

    private static BlockPos surface(LevelAccessor level, BlockPos pos) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        return new BlockPos(pos.getX(), y, pos.getZ());
    }

    /** Cratera de meteoro: tigela de pedra negra/magma com amostra dormente no centro. */
    public static class MeteorFeature implements Feature {
        public static final MapCodec<MeteorFeature> CODEC = MapCodec.unit(MeteorFeature::new);
        @Override public MapCodec<? extends Feature> codec() { return CODEC; }
        @Override public boolean place(WorldGenLevel level, ChunkGenerator gen, RandomSource random, BlockPos pos) {
            return placeMeteor(level, surface(level, pos), random);
        }
    }

    /** Só a cratera (impacto do meteoro caindo, fabric.17). */
    public static boolean placeCrater(LevelAccessor level, BlockPos center, RandomSource random) {
        carveCrater(level, center, random);
        return true;
    }

    private static void carveCrater(LevelAccessor level, BlockPos center, RandomSource random) {
        int r = 4 + random.nextInt(3);
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > r) continue;
            BlockPos top = surface(level, center.offset(dx, 0, dz));
            int depth = (int) Math.round((1 - d / r) * 3);
            for (int dy = 0; dy <= depth; dy++) {
                BlockPos pos = top.below(dy);
                BlockState state = dy == depth
                        ? (random.nextFloat() < 0.18f ? Blocks.MAGMA_BLOCK.defaultBlockState()
                           : random.nextFloat() < 0.5f ? Blocks.BLACKSTONE.defaultBlockState()
                           : Blocks.OBSIDIAN.defaultBlockState())
                        : Blocks.AIR.defaultBlockState();
                level.setBlock(pos, state, 3);
            }
            if (d > r - 1.2 && random.nextFloat() < 0.5f)
                level.setBlock(top.above(1), Blocks.BLACKSTONE.defaultBlockState(), 3);
        }
    }

    public static boolean placeMeteor(LevelAccessor level, BlockPos center, RandomSource random) {
        carveCrater(level, center, random);
        BlockPos core = surface(level, center);
        level.setBlock(core, Blocks.OBSIDIAN.defaultBlockState(), 3);
        level.setBlock(core.above(1), SymbioteMod.CAPSULE.defaultBlockState(), 3);
        if (level.getBlockEntity(core.above(1)) instanceof CapsuleBlock.CapsuleBlockEntity cap)
            cap.setNewStrain(SymbioteMod.STRAIN_BLACK);
        for (int i = 0; i < 8; i++) {
            BlockPos p = surface(level, center.offset(random.nextInt(9) - 4, 0, random.nextInt(9) - 4));
            if (level.getBlockState(p).isAir())
                level.setBlock(p, random.nextBoolean() ? Blocks.BLACKSTONE.defaultBlockState()
                        : SymbioteMod.TENDRIL_BLOCK.defaultBlockState(), 3);
        }
        return true;
    }

    /** Laboratório antigo: sala de pedra rachada semienterrada, com amostra,
     *  biomassa em baú, mesa de encantamento decorativa e tentáculos. */
    public static class LabFeature implements Feature {
        public static final MapCodec<LabFeature> CODEC = MapCodec.unit(LabFeature::new);
        @Override public MapCodec<? extends Feature> codec() { return CODEC; }
        @Override public boolean place(WorldGenLevel level, ChunkGenerator gen, RandomSource random, BlockPos pos) {
            return placeLab(level, surface(level, pos).below(2), random);
        }
    }

    public static boolean placeLab(LevelAccessor level, BlockPos origin, RandomSource random) {
        int w = 9, h = 5, d = 9;
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) for (int y = 0; y < h; y++) {
            BlockPos p = origin.offset(x, y, z);
            boolean shell = x == 0 || z == 0 || x == w - 1 || z == d - 1 || y == 0 || y == h - 1;
            if (!shell) { level.setBlock(p, Blocks.AIR.defaultBlockState(), 3); continue; }
            if (y == h - 1 && random.nextFloat() < 0.25f) { level.setBlock(p, Blocks.AIR.defaultBlockState(), 3); continue; }
            BlockState wall = random.nextFloat() < 0.3f ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState()
                    : random.nextFloat() < 0.2f ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState()
                    : Blocks.STONE_BRICKS.defaultBlockState();
            level.setBlock(p, wall, 3);
        }
        // porta na parede sul + escada de saída
        for (int y = 1; y <= 2; y++) level.setBlock(origin.offset(w / 2, y, 0), Blocks.AIR.defaultBlockState(), 3);
        for (int i = 1; i <= 3; i++)
            level.setBlock(origin.offset(w / 2, i, -i), Blocks.STONE_BRICK_STAIRS.defaultBlockState(), 3);
        // interior: cápsulas de vidro com as linhagens (troca de classe), baú, mesa, luz
        level.setBlock(origin.offset(w / 2, 1, d / 2), Blocks.POLISHED_BLACKSTONE.defaultBlockState(), 3);
        level.setBlock(origin.offset(w / 2, 2, d / 2), SymbioteMod.CAPSULE.defaultBlockState(), 3);
        if (level.getBlockEntity(origin.offset(w / 2, 2, d / 2)) instanceof CapsuleBlock.CapsuleBlockEntity cap)
            cap.setNewStrain(SymbioteMod.STRAIN_BLACK);
        int[] labStrains = {0, 1, 2, 3, 4};
        for (int i = 0; i < labStrains.length; i++) {
            BlockPos cp = origin.offset(1 + i * 2, 1, d - 2);
            if (i == 0 || i == labStrains.length - 1) continue; // cantos têm tentáculo/casulo
            level.setBlock(cp, SymbioteMod.CAPSULE.defaultBlockState(), 3);
            if (level.getBlockEntity(cp) instanceof CapsuleBlock.CapsuleBlockEntity cap)
                cap.setNewStrain(labStrains[i]);
        }
        // faixa de perigo no chão da entrada (visual laboratório)
        for (int x = 1; x < w - 1; x++)
            level.setBlock(origin.offset(x, 0, 1),
                    (x % 2 == 0 ? Blocks.CONCRETE.yellow() : Blocks.CONCRETE.black()).defaultBlockState(), 3);
        level.setBlock(origin.offset(1, 1, 1), Blocks.CHEST.defaultBlockState(), 3);
        level.setBlock(origin.offset(w - 2, 1, 1), Blocks.ENCHANTING_TABLE.defaultBlockState(), 3);
        level.setBlock(origin.offset(1, 1, d - 2), SymbioteMod.TENDRIL_BLOCK.defaultBlockState(), 3);
        level.setBlock(origin.offset(w - 2, 1, d - 2), SymbioteMod.DEATH_COCOON.defaultBlockState(), 3);
        level.setBlock(origin.offset(w / 2, h - 2, d / 2), Blocks.SOUL_LANTERN.defaultBlockState(), 3);
        return true;
    }
}
