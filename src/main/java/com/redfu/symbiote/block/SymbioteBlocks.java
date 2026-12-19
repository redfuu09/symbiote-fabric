package com.redfu.symbiote.block;

import com.redfu.symbiote.SymbioteMod;
import com.redfu.symbiote.SymbioteSelection;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;

public final class SymbioteBlocks {
    private SymbioteBlocks() {}

    public static class SampleBlock extends Block {
        public static final IntegerProperty STRAIN = IntegerProperty.create("strain", 0, 5);

        public SampleBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(STRAIN, SymbioteMod.STRAIN_BLACK));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(STRAIN);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                   Player player, BlockHitResult hit) {
            if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer)
                SymbioteSelection.openBlock(serverPlayer, pos);
            return InteractionResult.SUCCESS;
        }
    }

    public static class CocoonBlock extends Block implements EntityBlock {
        // fabric.80: hitbox do ovo de gosma v001 aprovado (escala 0,62
        // no renderer): corpo largo embaixo, estreitando no topo.
        private static final VoxelShape SHAPE = Shapes.or(
                Block.box(2, 0, 2, 14, 10, 14),
                Block.box(3, 10, 3, 13, 16, 13));

        public CocoonBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level,
                                      BlockPos pos, CollisionContext ctx) {
            return SHAPE;
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState state, net.minecraft.world.level.BlockGetter level,
                                               BlockPos pos, CollisionContext ctx) {
            return SHAPE;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new CocoonBlockEntity(pos, state);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                   Player player, BlockHitResult hit) {
            if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer
                    && level.getBlockEntity(pos) instanceof CocoonBlockEntity cocoon) {
                boolean hadSymbiote = cocoon.hasSymbiote();
                int given = cocoon.giveAll(serverPlayer);
                boolean restored = hadSymbiote && !cocoon.hasSymbiote();
                SymbioteMod.msg(serverPlayer, restored
                        ? "§5O casulo devolve " + given + " itens e o simbionte, do jeito que ele ficou."
                        : hadSymbiote
                        ? "§5O casulo devolve " + given + " itens. O simbionte continua guardado: guarde o seu antes de pegar."
                        : given > 0
                        ? "§5O casulo devolve " + given + " itens guardados."
                        : "§5O casulo esta vazio.");
                if (restored) com.redfu.symbiote.SymbioteMod.conversationMarco(serverPlayer, "rescue");
                if (cocoon.isEmpty()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
            return InteractionResult.SUCCESS;
        }
    }

    public static class CocoonBlockEntity extends BlockEntity {
        private final ItemStack[] items = new ItemStack[41];
        // Ficha 6: estado completo do simbionte (encode existente, sem quebrar save).
        private String storedSymbiote = "";

        public CocoonBlockEntity(BlockPos pos, BlockState state) {
            super(SymbioteMod.COCOON_TYPE, pos, state);
            Arrays.fill(items, ItemStack.EMPTY);
        }

        public void storeFrom(Player player) {
            var inventory = player.getInventory();
            for (int i = 0; i < Math.min(items.length, inventory.getContainerSize()); i++) {
                items[i] = inventory.getItem(i).copy();
                inventory.setItem(i, ItemStack.EMPTY);
            }
            setChanged();
        }

        public void storeSymbiote(String encoded) {
            storedSymbiote = encoded == null ? "" : encoded;
            setChanged();
        }

        public boolean hasSymbiote() {
            return storedSymbiote != null && !storedSymbiote.isBlank();
        }

        public boolean isEmpty() {
            if (hasSymbiote()) return false;
            for (ItemStack stack : items)
                if (!stack.isEmpty()) return false;
            return true;
        }

        public int giveAll(ServerPlayer player) {
            int given = 0;
            for (int i = 0; i < items.length; i++) {
                if (items[i].isEmpty()) continue;
                ItemStack stack = items[i].copy();
                if (!player.getInventory().add(stack))
                    player.spawnAtLocation((ServerLevel) player.level(), stack);
                items[i] = ItemStack.EMPTY;
                given++;
            }
            // fabric.84: so o casulo do ponteiro (ultima morte) devolve
            // o simbionte; casulo antigo devolve so itens (sem fork E3).
            boolean isPointerCocoon = SymbioteMod.isPointerCocoon(player, getBlockPos());
            if (hasSymbiote() && isPointerCocoon && SymbioteSelection.restoreFromCocoon(player, storedSymbiote))
                storedSymbiote = "";
            setChanged();
            return given;
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            for (int i = 0; i < items.length; i++)
                output.store("item" + i, ItemStack.OPTIONAL_CODEC, items[i]);
            output.store("storedSymbiote", Codec.STRING, storedSymbiote);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            for (int i = 0; i < items.length; i++)
                items[i] = input.read("item" + i, ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
            storedSymbiote = input.read("storedSymbiote", Codec.STRING).orElse("");
        }
    }

    public static class BiomassItem extends Item {
        public BiomassItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
                if (!SymbioteMod.feedBiomass(serverPlayer)) return InteractionResult.FAIL;
                if (!serverPlayer.isCreative()) stack.shrink(1);
            }
            return InteractionResult.SUCCESS;
        }
    }

    public static class SampleItem extends BlockItem {
        public SampleItem(Block block, Properties properties) {
            super(block, properties);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (player.isShiftKeyDown()) return super.use(level, player, hand);
            if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer)
                SymbioteSelection.openItem(serverPlayer, hand);
            return InteractionResult.SUCCESS;
        }
    }
}
