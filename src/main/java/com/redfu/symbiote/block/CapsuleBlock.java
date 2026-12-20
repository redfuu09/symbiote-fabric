package com.redfu.symbiote.block;

import com.redfu.symbiote.SymbioteMod;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * fabric.17: cápsula de laboratório/meteoro. Objeto redondo vivo (render
 * próprio no cliente): guarda um simbionte em animação suspensa, se
 * mexendo querendo sair. Cada cápsula guarda apenas um simbionte.
 */
public class CapsuleBlock extends Block implements EntityBlock {
    // fabric.80 (Davi): hitbox = volume visual da cápsula v004 na escala
    // do renderer (0,42): base/tampa x[2,14] z[3,13], vidro x[3,13]
    // z[4,12], altura 15. Antes a caixa era mais funda/alta que o
    // modelo e o contorno vazava pro lado no print dele.
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(2, 0, 3, 14, 3, 13),
            Block.box(3, 3, 4, 13, 13, 12),
            Block.box(2, 12, 3, 14, 15, 13));

    public CapsuleBlock(Properties p) { super(p); }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CapsuleBlockEntity(pos, state);
    }

    @Override protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level,
                                            BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override protected VoxelShape getCollisionShape(BlockState state, net.minecraft.world.level.BlockGetter level,
                                                     BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    /** fabric.80 (Davi): cápsula quebrável pra levar e colecionar.
     *  Quebrar dropa o item com o simbionte guardado dentro (estágio/
     *  DNA/fome/habilidades no storedState), igual shulker box.
     *  A loot table fica vazia pra não duplicar com este drop. */
    @Override public BlockState playerWillDestroy(Level level, BlockPos pos,
                                                  BlockState state, Player player) {
        if (!level.isClientSide() && !player.isCreative()
                && level.getBlockEntity(pos) instanceof CapsuleBlockEntity capsule) {
            Block.popResource(level, pos, capsule.toItemStack(level));
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public ItemStack getCloneItemStack(LevelReader level, BlockPos pos,
                                                 BlockState state, boolean includeData) {
        if (level.getBlockEntity(pos) instanceof CapsuleBlockEntity capsule
                && level instanceof Level lvl) {
            return capsule.toItemStack(lvl);
        }
        return super.getCloneItemStack(level, pos, state, includeData);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                         Player player, BlockHitResult hit) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp
                && level.getBlockEntity(pos) instanceof CapsuleBlockEntity capsule) {
            SymbioteMod.useCapsule(sp, capsule);
        }
        return InteractionResult.SUCCESS;
    }

    public static class CapsuleBlockEntity extends BlockEntity {
        /** Linhagem guardada (0..5); -1 = cápsula vazia. */
        public int strain = -1;
        /** Vínculo guardado junto (progresso preservado na troca). */
        public int storedBond = 10;
        public String storedState = "";
        public boolean unchosen = false;

        public CapsuleBlockEntity(BlockPos pos, BlockState state) {
            super(SymbioteMod.CAPSULE_TYPE, pos, state);
        }

        public void setStrain(int strain, int bond) {
            this.strain = strain;
            this.storedBond = bond;
            this.storedState = "";
            this.unchosen = false;
            update();
        }

        public void setNewStrain(int strain) {
            this.strain = SymbioteMod.STRAIN_BLACK; // meteoro = Preto 100%, sem sorteio
            this.storedBond = 10;
            this.storedState = "";
            this.unchosen = true;
            update();
        }

        public void store(int strain, int bond, String state) {
            this.strain = strain;
            this.storedBond = bond;
            this.storedState = state;
            this.unchosen = false;
            update();
        }

        /** Item da cápsula com o conteúdo preservado (coleção). */
        public ItemStack toItemStack(Level level) {
            ItemStack stack = new ItemStack(unchosen ? SymbioteMod.METEOR_STONE_ITEM : SymbioteMod.CAPSULE_ITEM);
            CompoundTag tag = saveWithFullMetadata(level.registryAccess());
            tag.remove("x"); tag.remove("y"); tag.remove("z");
            stack.set(DataComponents.BLOCK_ENTITY_DATA,
                    TypedEntityData.of(SymbioteMod.CAPSULE_TYPE, tag));
            if (strain >= 0) {
                stack.set(DataComponents.CUSTOM_NAME,
                        Component.translatable(unchosen
                                ? "item.symbiote.capsule_meteor"
                                : "item.symbiote.capsule_stored"));
            }
            return stack;
        }

        private void update() {
            setChanged();
            if (level != null && !level.isClientSide())
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }

        @Override protected void saveAdditional(ValueOutput out) {
            super.saveAdditional(out);
            out.putInt("strain", strain);
            out.putInt("storedBond", storedBond);
            out.store("storedState", Codec.STRING, storedState);
            out.putInt("unchosen", unchosen ? 1 : 0);
        }

        @Override protected void loadAdditional(ValueInput in) {
            super.loadAdditional(in);
            strain = in.getIntOr("strain", SymbioteMod.STRAIN_BLACK);
            storedBond = in.getIntOr("storedBond", 10);
            storedState = in.read("storedState", Codec.STRING).orElse("");
            unchosen = in.getIntOr("unchosen", 0) == 1;
        }

        @Override public Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("strain", strain);
            tag.putInt("storedBond", storedBond);
            tag.putInt("unchosen", unchosen ? 1 : 0);
            return tag;
        }
    }
}
