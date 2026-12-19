package com.redfu.symbiote;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Tool;

import java.util.List;
import java.util.Optional;

import static com.redfu.symbiote.SymbioteMod.*;

/**
 * fabric.76 (ordem do Davi, 2026-12-17): escudo, espada e paxel
 * pretos como ITEM do Minecraft na mao, no lugar dos morphs
 * GeckoLib que flutuavam sem braco em 1a pessoa. Morph 1 = paxel
 * (picareta+machado+pa+enxada desde a fabric.78, durabilidade
 * infinita, sem encantamento),
 * morph 2 = espada preta, escudo liga/desliga = escudo preto na
 * mao esquerda bloqueando igual escudo vanilla. Morph 3 = maca
 * preta (fabric.77, no lugar do martelo morph): MaceItem vanilla
 * com queda esmagadora, sem durabilidade/encantamento.
 *
 * O item e virtual do simbionte: nasce na mao ao selecionar a
 * forma, some ao recolher/destransformar/morrer, nao vai pra bau
 * (reconcile apaga copia fora da forma ativa) e nao duplica.
 * fabric.77 (ficha 5): item real selecionado na hotbar ESCONDE a
 * forma sem ser movido; ao selecionar slot vazio ela volta pra
 * mao. Item real na mao esquerda esconde o escudo do mesmo jeito.
 */
final class SymbioteWeapons {
    private SymbioteWeapons() {}

    /** Item virtual: nao entra em bundle/container de item. */
    static class WeaponItem extends Item {
        WeaponItem(Properties properties) { super(properties); }
        @Override public boolean canFitInsideContainerItems() { return false; }
    }

    /** Escudo preto: ShieldItem vanilla (fabric.82: o renderer FP
     *  so pula o transform extra de bloqueio p/ ShieldItem; item
     *  generico recebia rotacao X -102 e a placa sumia/inclinava). */
    static final class BlackShieldItem extends ShieldItem {
        BlackShieldItem(Properties properties) { super(properties); }
        @Override public boolean canFitInsideContainerItems() { return false; }
    }

    /** Arco preto: BowItem vanilla (puxar/soltar de verdade).
     *  fabric.87 (Davi): flecha propria do simbionte, infinita --
     *  atira sem flecha no inventario e nunca consome flecha
     *  normal. Custo baixo de fome que acumula: 1 de fome a cada
     *  4 tiros (uso normal nao pune, spam faz diferenca). */
    static final class BlackBowItem extends BowItem {
        BlackBowItem(Properties properties) { super(properties); }
        @Override public boolean canFitInsideContainerItems() { return false; }

        @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
            player.startUsingItem(hand);
            return InteractionResult.CONSUME;
        }

        @Override public boolean releaseUsing(ItemStack stack, Level level,
                                              LivingEntity entity, int timeLeft) {
            if (!(entity instanceof Player player)) return false;
            int draw = getUseDuration(stack, entity) - timeLeft;
            // fabric.90 Tensao Viva: puxa mais rapido (forca cheia
            // com menos tempo segurado), alem da Forca encantada.
            SymbioteState skillState = player instanceof ServerPlayer sp0 ? get(sp0) : null;
            int tension = skillState == null ? 0
                    : SymbioteSkills.activeLevel(skillState, "bow_tension");
            float power = getPowerForTime((int) (draw * (1.0f + tension * 0.35f)));
            if (power < 0.1f) return false;
            if (!level.isClientSide()) {
                boolean rain = skillState != null
                        && SymbioteSkills.active(skillState, "bow_rain")
                        && player.getXRot() < -55.0f;
                if (rain) {
                    // Chuva de Dentes: tiro pra cima vira chuva na
                    // area a frente do jogador.
                    var look = player.getLookAngle();
                    double cx = player.getX() + look.x * 14;
                    double cz = player.getZ() + look.z * 14;
                    for (int i = 0; i < 16; i++) {
                        Arrow drop = new Arrow(level, player,
                                new ItemStack(Items.ARROW), stack);
                        drop.setPos(cx + (level.getRandom().nextDouble() - 0.5) * 8,
                                player.getY() + 18, cz + (level.getRandom().nextDouble() - 0.5) * 8);
                        drop.setDeltaMovement(0, -1.6, 0);
                        drop.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
                        level.addFreshEntity(drop);
                    }
                } else {
                    int shots = skillState != null
                            && SymbioteSkills.active(skillState, "bow_double") ? 2 : 1;
                    for (int i = 0; i < shots; i++) {
                        Arrow arrow = new Arrow(level, player,
                                new ItemStack(Items.ARROW), stack);
                        arrow.shootFromRotation(player, player.getXRot(),
                                player.getYRot() + (i == 0 ? 0.0f : 2.5f),
                                0.0f, power * 3.0f, 1.0f);
                        if (power == 1.0f) arrow.setCritArrow(true);
                        // Flecha do simbionte nao vira farm: nao coletavel.
                        arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
                        if (skillState != null && SymbioteSkills.active(skillState, "bow_pierce"))
                            setPierce(arrow, (byte) 3);
                        if (skillState != null)
                            SymbioteSkillEffects.trackArrow(arrow,
                                    SymbioteSkills.active(skillState, "bow_hungry"),
                                    SymbioteSkills.active(skillState, "bow_devourer"));
                        level.addFreshEntity(arrow);
                    }
                }
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS,
                        1.0f, 1.0f / (level.getRandom().nextFloat() * 0.4f + 1.2f)
                                + power * 0.5f);
                player.awardStat(Stats.ITEM_USED.get(this));
                if (player instanceof ServerPlayer sp) {
                    SymbioteState s = get(sp);
                    if (s.bonded() && s.strain == STRAIN_BLACK && s.hunger > 0) {
                        // fabric.90: flecha dupla/chuva custam dobrado.
                        s.arrowDebt += SymbioteSkills.active(s, "bow_double")
                                || (SymbioteSkills.active(s, "bow_rain")
                                    && sp.getXRot() < -55.0f) ? 2 : 1;
                        if (s.arrowDebt >= 4) {
                            s.arrowDebt = 0;
                            s.hunger = Math.max(0, s.hunger - 1);
                        }
                        set(sp, s);
                    }
                }
            }
            return true;
        }
    }

    /** Perfurante (fabric.90): PIERCE_LEVEL e privado no vanilla;
     *  reflexao uma vez, falha silenciosa vira flecha normal. */
    private static java.lang.reflect.Field pierceField;
    private static void setPierce(Arrow arrow, byte level) {
        try {
            if (pierceField == null) {
                pierceField = AbstractArrow.class.getDeclaredField("PIERCE_LEVEL");
                pierceField.setAccessible(true);
            }
            @SuppressWarnings("unchecked")
            net.minecraft.network.syncher.EntityDataAccessor<Byte> accessor =
                    (net.minecraft.network.syncher.EntityDataAccessor<Byte>) pierceField.get(null);
            arrow.getEntityData().set(accessor, level);
        } catch (Exception ignored) {}
    }

    /** Maca preta: MaceItem vanilla (queda esmagadora de verdade). */
    static final class BlackMaceItem extends MaceItem {
        BlackMaceItem(Properties properties) { super(properties); }
        @Override public boolean canFitInsideContainerItems() { return false; }
    }

    /**
     * Paxel: alem de quebrar/minerar/cavar (componente TOOL), o
     * botao direito faz o que machado, pa e enxada fazem -- descasca
     * tronco, faz caminho de terra e ara. Sem custo de fome por uso
     * e sem durabilidade.
     *
     * fabric.78 (enxada, ordem do Davi): regra sem conflito pa x
     * enxada pela FACE clicada, igual o jogador ja mira:
     * - clicou no TOPO do bloco: enxada -- grama/terra/caminho de
     *   terra viram terra arada (farmland umidade 0), terra grossa
     *   (coarse) e terra com raizes (rooted) viram terra comum
     *   (rooted solta raizes penduradas, igual enxada vanilla);
     * - clicou na LATERAL: pa -- faz caminho de terra;
     * - clicou por BAIXO: nada (igual ferramentas vanilla).
     * Topo e lateral exigem ar em cima do bloco, igual vanilla.
     */
    static final class PaxelItem extends WeaponItem {
        PaxelItem(Properties properties) { super(properties); }
        @Override public InteractionResult useOn(UseOnContext context) {
            Level level = context.getLevel();
            BlockPos pos = context.getClickedPos();
            BlockState state = level.getBlockState(pos);
            Direction face = context.getClickedFace();
            String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
            // Machado: descascar tronco/madeira/haste.
            if (!path.startsWith("stripped_") && (path.endsWith("_log")
                    || path.endsWith("_wood") || path.endsWith("_stem")
                    || path.endsWith("_hyphae"))) {
                Block stripped = BuiltInRegistries.BLOCK.getValue(
                        Identifier.fromNamespaceAndPath("minecraft", "stripped_" + path));
                if (stripped != null && stripped != Blocks.AIR) {
                    if (!level.isClientSide()) {
                        level.setBlock(pos, stripped.withPropertiesOf(state), 11);
                        level.playSound(null, pos, SoundEvents.AXE_STRIP.value(),
                                SoundSource.BLOCKS, 1f, 1f);
                    }
                    return InteractionResult.SUCCESS;
                }
            }
            boolean airAbove = level.getBlockState(pos.above()).isAir();
            // Enxada (topo): arar igual vanilla. turns_into_farmland
            // = grama/terra/caminho; coarse/rooted viram terra comum.
            if (face == Direction.UP && airAbove) {
                BlockState tilled = null;
                boolean dropRoots = false;
                if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT)
                        || state.is(Blocks.DIRT_PATH)) {
                    // defaultBlockState da farmland = umidade 0.
                    tilled = Blocks.FARMLAND.defaultBlockState();
                } else if (state.is(Blocks.COARSE_DIRT)) {
                    tilled = Blocks.DIRT.defaultBlockState();
                } else if (state.is(Blocks.ROOTED_DIRT)) {
                    tilled = Blocks.DIRT.defaultBlockState();
                    dropRoots = true;
                }
                if (tilled != null) {
                    if (!level.isClientSide()) {
                        level.setBlock(pos, tilled, 11);
                        if (dropRoots) Block.popResource(level, pos,
                                new ItemStack(Items.HANGING_ROOTS));
                        level.playSound(null, pos, SoundEvents.HOE_TILL.value(),
                                SoundSource.BLOCKS, 1f, 1f);
                    }
                    return InteractionResult.SUCCESS;
                }
            }
            // Pa (lateral): fazer caminho (so com ar em cima).
            // Micelio/podzol no topo tambem viram caminho: enxada
            // vanilla nao ara esses dois, entao nao ha conflito.
            if (face != Direction.DOWN && airAbove
                    && (face != Direction.UP
                        || state.is(Blocks.MYCELIUM) || state.is(Blocks.PODZOL))
                    && (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT)
                    || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.MYCELIUM)
                    || state.is(Blocks.PODZOL) || state.is(Blocks.ROOTED_DIRT))) {
                if (!level.isClientSide()) {
                    level.setBlock(pos, Blocks.DIRT_PATH.defaultBlockState(), 11);
                    level.playSound(null, pos, SoundEvents.SHOVEL_FLATTEN.value(),
                            SoundSource.BLOCKS, 1f, 1f);
                }
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }
    }

    private static ItemAttributeModifiers attributes(String id, double damage, double speed) {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(Identifier.fromNamespaceAndPath(MOD_ID, id + "_damage"),
                                damage, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,
                        new AttributeModifier(Identifier.fromNamespaceAndPath(MOD_ID, id + "_speed"),
                                speed, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
    }

    static Item.Properties swordProperties(net.minecraft.resources.ResourceKey<Item> key) {
        // Espada preta: dano/velocidade de espada de netherite
        // (8 total, -2.4), sem durabilidade e sem encantamento
        // (sem componente MAX_DAMAGE/ENCHANTABLE).
        return new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.EPIC)
                .fireResistant()
                .attributes(attributes("black_sword", 7.0, -2.4));
    }

    static Item.Properties paxelProperties(net.minecraft.resources.ResourceKey<Item> key) {
        // Paxel preta: minera/corta/cava/ara com velocidade e drops
        // de ferramenta de netherite nos quatro tags (fabric.78:
        // +MINEABLE_WITH_HOE, folhas e afins quebram rapido igual
        // enxada), dano de machado, durabilidade infinita, sem
        // encantamento.
        return new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.EPIC)
                .fireResistant()
                .attributes(attributes("black_paxel", 6.0, -3.0))
                .delayedComponent(DataComponents.TOOL, provider -> new Tool(List.of(
                        Tool.Rule.deniesDrops(provider.getOrThrow(BlockTags.INCORRECT_FOR_NETHERITE_TOOL)),
                        Tool.Rule.minesAndDrops(provider.getOrThrow(BlockTags.MINEABLE_WITH_PICKAXE), 9.0f),
                        Tool.Rule.minesAndDrops(provider.getOrThrow(BlockTags.MINEABLE_WITH_AXE), 9.0f),
                        Tool.Rule.minesAndDrops(provider.getOrThrow(BlockTags.MINEABLE_WITH_SHOVEL), 9.0f),
                        Tool.Rule.minesAndDrops(provider.getOrThrow(BlockTags.MINEABLE_WITH_HOE), 9.0f)),
                        1.0f, 0, true));
    }

    static Item.Properties maceProperties(net.minecraft.resources.ResourceKey<Item> key) {
        // Maca preta: atributos/ferramenta da maca vanilla (dano,
        // velocidade e queda esmagadora), sem durabilidade (sem
        // MAX_DAMAGE) e sem encantamento (sem ENCHANTABLE).
        return new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.EPIC)
                .fireResistant()
                .attributes(MaceItem.createAttributes())
                .component(DataComponents.TOOL, MaceItem.createToolProperties());
    }

    static Item.Properties shieldProperties(net.minecraft.resources.ResourceKey<Item> key) {
        // Escudo preto: mesmo componente de bloqueio do escudo
        // vanilla (levanta em 0.25s, frente 90 graus, dano que fura
        // escudo passa, sons vanilla), sem durabilidade.
        return new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.EPIC)
                .fireResistant()
                .delayedComponent(DataComponents.BLOCKS_ATTACKS, provider -> new BlocksAttacks(
                        0.25f, 1.0f,
                        List.of(new BlocksAttacks.DamageReduction(
                                90.0f, Optional.empty(), 0.0f, 1.0f)),
                        new BlocksAttacks.ItemDamageFunction(3.0f, 1.0f, 1.0f),
                        Optional.of(provider.getOrThrow(DamageTypeTags.BYPASSES_SHIELD)),
                        Optional.of(SoundEvents.SHIELD_BLOCK),
                        Optional.of(SoundEvents.SHIELD_BREAK)));
    }

    static Item.Properties bowProperties(net.minecraft.resources.ResourceKey<Item> key) {
        return new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.EPIC).fireResistant();
    }

    static Item.Properties elytraProperties(net.minecraft.resources.ResourceKey<Item> key) {
        // Elytra simbionte: item so existe como referencia visual
        // (asset/textura das asas v003). fabric.87: nao equipa no
        // peito -- planar via canGlide do estado E4 e WingsLayer
        // desenha as asas por cima do peitoral real.
        ResourceKey<EquipmentAsset> asset = ResourceKey.create(EquipmentAssets.ROOT_ID,
                Identifier.fromNamespaceAndPath(MOD_ID, "black_elytra"));
        return new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.EPIC).fireResistant()
                .component(DataComponents.GLIDER, Unit.INSTANCE)
                .component(DataComponents.EQUIPPABLE,
                        Equippable.builder(EquipmentSlot.CHEST).setAsset(asset)
                                .setDamageOnHurt(false).setSwappable(false)
                                .setEquipOnInteract(false).build());
    }

    static boolean isVirtual(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(BLACK_SWORD) || stack.is(BLACK_PAXEL)
                || stack.is(BLACK_MACE) || stack.is(BLACK_SHIELD)
                || stack.is(BLACK_BOW) || stack.is(BLACK_ELYTRA));
    }

    /** Apaga toda copia virtual do inventario (morte/casulo/detach). */
    static void removeVirtual(ServerPlayer p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++)
            if (isVirtual(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
    }

    /**
     * Mantem o inventario igual a forma ativa: 1 paxel/espada se o
     * morph pede, 1 escudo na mao esquerda se ligado, nada virtual
     * fora disso. Chamado ao trocar de forma e no ticker.
     */
    /** Selecao explicita da forma vence item real na mao: move o
     *  item real pra um slot vazio (nunca apaga) pra forma aparecer.
     *  fabric.86: arco selecionado com flecha/item na mao ficava
     *  invisivel e so o escudo aparecia (reporte do Davi). */
    static boolean freeMainHand(ServerPlayer p) {
        ItemStack held = p.getMainHandItem();
        if (held.isEmpty() || isVirtual(held)) return true;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (i == inv.getSelectedSlot()) continue;
            if (inv.getItem(i).isEmpty()) {
                inv.setItem(i, held.copy());
                inv.setSelectedItem(ItemStack.EMPTY);
                return true;
            }
        }
        return false;
    }

    static void reconcile(ServerPlayer p) {
        SymbioteState s = get(p);
        boolean active = s.bonded() && s.strain == STRAIN_BLACK && p.isAlive();
        Item wantMain = !active ? null
                : s.morph == 1 ? BLACK_PAXEL
                : s.morph == 2 ? BLACK_SWORD
                : s.morph == 3 ? BLACK_MACE
                : s.morph == 5 && s.stage() >= 3 ? BLACK_BOW : null;
        boolean wantShield = active && s.shield && s.stage() >= 2;
        boolean wantElytra = active && s.elytra && s.stage() >= 4;
        Inventory inv = p.getInventory();

        // Apaga virtuais que nao sao a forma ativa e duplicatas.
        boolean keptMain = false, keptShield = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!isVirtual(stack)) continue;
            if (wantMain != null && stack.is(wantMain) && !keptMain
                    && stack == p.getMainHandItem()) {
                keptMain = true;
            } else if (wantShield && stack.is(BLACK_SHIELD) && !keptShield
                    && stack == p.getOffhandItem()) {
                keptShield = true;
            } else if (stack.is(BLACK_ELYTRA)) {
                // fabric.87: asas nao sao item no peito; copia antiga
                // (.86) some e o peitoral real volta a mandar no slot.
                inv.setItem(i, ItemStack.EMPTY);
            } else {
                inv.setItem(i, ItemStack.EMPTY);
            }
        }

        // Ficha 5: item real na mao esconde a forma (nada e movido
        // nem apagado); slot vazio selecionado = forma volta pra mao.
        if (wantMain != null && !keptMain && p.getMainHandItem().isEmpty())
            inv.setSelectedItem(new ItemStack(wantMain));
        if (wantShield && !keptShield && p.getOffhandItem().isEmpty())
            p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(BLACK_SHIELD));
        // fabric.87: nada vai pro slot chest; planar e visual das
        // asas vem do estado (canGlide + WingsLayer), peitoral
        // equipado coexiste com defesa/encantamentos.

        // fabric.90: encantamentos vivos das skills na arma ativa
        // (ON/OFF reflete em ate 5 ticks pelo reconcile do ticker).
        if (wantMain != null && p.getMainHandItem().is(wantMain))
            SymbioteSkills.applyEnchantments(p, p.getMainHandItem(), s.morph);
        if (wantShield && p.getOffhandItem().is(BLACK_SHIELD))
            SymbioteSkills.applyShieldComponent(p, p.getOffhandItem());
        // Forma jogada no chao e recolhida: nao fica item do
        // simbionte largado no mundo pra outro pegar.
        if (tickCounter % 20 == 0) {
            for (ItemEntity drop : p.level().getEntitiesOfClass(ItemEntity.class,
                    p.getBoundingBox().inflate(24),
                    e -> isVirtual(e.getItem())
                            && p.getUUID().equals(e.getOwner() == null ? null : e.getOwner().getUUID())))
                drop.discard();
        }
    }
}
