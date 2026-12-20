package com.redfu.symbiote;

import com.redfu.symbiote.block.CapsuleBlock;
import com.redfu.symbiote.block.SymbioteBlocks;
import com.redfu.symbiote.config.SymbioteConfig;
import com.redfu.symbiote.entity.MeteorCapsuleEntity;
import com.redfu.symbiote.entity.SymbioteEntities;
import com.redfu.symbiote.entity.TendrilFxEntity;
import com.redfu.symbiote.worldgen.SymbioteWorldgen;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue;

import java.util.Set;

import static com.redfu.symbiote.SymbioteMod.*;

final class SymbioteRegistries {
    private SymbioteRegistries() {}

    static void registerContent() {
        registerEntities();
        registerWorldgen();
        registerBlocksAndItems();
        registerCreativeTab();
        registerSampleLoot();
    }

    private static void registerEntities() {
        ResourceKey<EntityType<?>> tendrilFxKey = ResourceKey.create(Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(MOD_ID, "tendril_fx"));
        TENDRIL_FX = Registry.register(BuiltInRegistries.ENTITY_TYPE, tendrilFxKey,
                EntityType.Builder.of(TendrilFxEntity::new, MobCategory.MISC)
                        .sized(0.4f, 0.4f).clientTrackingRange(64).updateInterval(1)
                        .noSave().noSummon().build(tendrilFxKey));

        // fabric.79 (Davi): zumbis/esqueletos de simbionte fora do jogo.
        // Nao existe entidade esqueleto: os que surgiam no mundo eram
        // infected_zombie + wild_host (spawn natural); navigator so vinha
        // por comando. Registro MANTIDO p/ save antigo nao quebrar (a
        // entidade carrega e some no 1o tick, ver SymbioteEntities) e
        // .noSummon() fecha o /summon vanilla. Sem spawn natural abaixo.
        INFECTED_ZOMBIE = registerEntity("infected_zombie",
                EntityType.Builder.of(SymbioteEntities.InfectedZombieEntity::new, MobCategory.MONSTER)
                        .sized(0.6f, 1.95f).clientTrackingRange(64).noSummon());
        WILD_HOST = registerEntity("wild_host",
                EntityType.Builder.of(SymbioteEntities.WildHostEntity::new, MobCategory.MONSTER)
                        .sized(0.65f, 1.95f).clientTrackingRange(64).noSummon());
        NAVIGATOR = registerEntity("navigator",
                EntityType.Builder.of(SymbioteEntities.NavigatorEntity::new, MobCategory.CREATURE)
                        .sized(0.45f, 0.8f).clientTrackingRange(48).noSummon());
        FabricDefaultAttributeRegistry.register(INFECTED_ZOMBIE, SymbioteEntities.InfectedZombieEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(WILD_HOST, SymbioteEntities.WildHostEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(NAVIGATOR, SymbioteEntities.NavigatorEntity.createAttributes());

        ResourceKey<EntityType<?>> meteorKey = ResourceKey.create(Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(MOD_ID, "meteor_capsule"));
        METEOR_CAPSULE = Registry.register(BuiltInRegistries.ENTITY_TYPE, meteorKey,
                EntityType.Builder.of(MeteorCapsuleEntity::new, MobCategory.MISC)
                        .sized(0.9f, 0.9f).clientTrackingRange(160).updateInterval(1)
                        .build(meteorKey));

        // fabric.79: nenhum spawn natural de mob simbionte (removido a
        // pedido do Davi; pesos de config forcados a 0 em SymbioteConfig).
    }

    private static void registerWorldgen() {
        Registry.register(BuiltInRegistries.FEATURE_TYPE,
                Identifier.fromNamespaceAndPath(MOD_ID, "meteor"), SymbioteWorldgen.MeteorFeature.CODEC);
        Registry.register(BuiltInRegistries.FEATURE_TYPE,
                Identifier.fromNamespaceAndPath(MOD_ID, "ancient_lab"), SymbioteWorldgen.LabFeature.CODEC);
        if (!SymbioteConfig.INSTANCE.worldgenEnabled) return;
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(),
                GenerationStep.Decoration.SURFACE_STRUCTURES,
                ResourceKey.create(Registries.PLACED_FEATURE, Identifier.fromNamespaceAndPath(MOD_ID, "meteor")));
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(),
                GenerationStep.Decoration.SURFACE_STRUCTURES,
                ResourceKey.create(Registries.PLACED_FEATURE, Identifier.fromNamespaceAndPath(MOD_ID, "ancient_lab")));
    }

    private static void registerBlocksAndItems() {
        DORMANT_SAMPLE = Registry.register(BuiltInRegistries.BLOCK, blockKey("dormant_sample"),
                new SymbioteBlocks.SampleBlock(BlockBehaviour.Properties.of().setId(blockKey("dormant_sample"))
                        .strength(2.0f, 6.0f).sound(SoundType.SCULK).lightLevel(s -> 3)));
        DEATH_COCOON = Registry.register(BuiltInRegistries.BLOCK, blockKey("death_cocoon"),
                new SymbioteBlocks.CocoonBlock(BlockBehaviour.Properties.of().setId(blockKey("death_cocoon"))
                        .strength(1.5f, 4.0f).sound(SoundType.SCULK).noOcclusion()));
        ResourceKey<BlockEntityType<?>> cocoonTypeKey = ResourceKey.create(Registries.BLOCK_ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(MOD_ID, "death_cocoon"));
        COCOON_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, cocoonTypeKey,
                new BlockEntityType<>(SymbioteBlocks.CocoonBlockEntity::new, Set.of(DEATH_COCOON)));

        CAPSULE = Registry.register(BuiltInRegistries.BLOCK, blockKey("symbiote_capsule"),
                new CapsuleBlock(BlockBehaviour.Properties.of().setId(blockKey("symbiote_capsule"))
                        .strength(1.5f, 3600000.0f).sound(SoundType.GLASS).lightLevel(s -> 5).noOcclusion()));
        ResourceKey<BlockEntityType<?>> capsuleTypeKey = ResourceKey.create(Registries.BLOCK_ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(MOD_ID, "symbiote_capsule"));
        CAPSULE_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, capsuleTypeKey,
                new BlockEntityType<>(CapsuleBlock.CapsuleBlockEntity::new, Set.of(CAPSULE)));
        TENDRIL_BLOCK = Registry.register(BuiltInRegistries.BLOCK, blockKey("tendril_block"),
                new Block(BlockBehaviour.Properties.of().setId(blockKey("tendril_block"))
                        .strength(3.0f, 9.0f).sound(SoundType.SCULK)));

        DORMANT_ITEM = Registry.register(BuiltInRegistries.ITEM, itemKey("dormant_sample"),
                new SymbioteBlocks.SampleItem(DORMANT_SAMPLE, new Item.Properties().setId(itemKey("dormant_sample")).rarity(Rarity.EPIC)));
        COCOON_ITEM = Registry.register(BuiltInRegistries.ITEM, itemKey("death_cocoon"),
                new BlockItem(DEATH_COCOON, new Item.Properties().setId(itemKey("death_cocoon")).rarity(Rarity.RARE)));
        TENDRIL_ITEM = Registry.register(BuiltInRegistries.ITEM, itemKey("tendril_block"),
                new BlockItem(TENDRIL_BLOCK, new Item.Properties().setId(itemKey("tendril_block")).rarity(Rarity.RARE)));
        CAPSULE_ITEM = Registry.register(BuiltInRegistries.ITEM, itemKey("symbiote_capsule"),
                new BlockItem(CAPSULE, new Item.Properties().setId(itemKey("symbiote_capsule")).rarity(Rarity.EPIC)));
        // fabric.100 (Davi): pedra do meteoro quebrada vira item com
        // textura 2D pixel art propria (pedra escura com olho),
        // nao a skin da capsula. Mesmo bloco ao colocar de volta.
        METEOR_STONE_ITEM = Registry.register(BuiltInRegistries.ITEM, itemKey("meteor_stone"),
                new BlockItem(CAPSULE, new Item.Properties().setId(itemKey("meteor_stone")).rarity(Rarity.EPIC)));
        BIOMASS = Registry.register(BuiltInRegistries.ITEM, itemKey("biomass"),
                new SymbioteBlocks.BiomassItem(new Item.Properties().setId(itemKey("biomass")).rarity(Rarity.UNCOMMON)));
        // fabric.76: armas pretas como item vanilla na mao (forma do
        // simbionte, fora da aba criativa: nascem pela rodinha).
        BLACK_PAXEL = Registry.register(BuiltInRegistries.ITEM, itemKey("black_paxel"),
                new SymbioteWeapons.PaxelItem(SymbioteWeapons.paxelProperties(itemKey("black_paxel"))));
        BLACK_SWORD = Registry.register(BuiltInRegistries.ITEM, itemKey("black_sword"),
                new SymbioteWeapons.WeaponItem(SymbioteWeapons.swordProperties(itemKey("black_sword"))));
        BLACK_MACE = Registry.register(BuiltInRegistries.ITEM, itemKey("black_mace"),
                new SymbioteWeapons.BlackMaceItem(SymbioteWeapons.maceProperties(itemKey("black_mace"))));
        BLACK_SHIELD = Registry.register(BuiltInRegistries.ITEM, itemKey("black_shield"),
                new SymbioteWeapons.BlackShieldItem(SymbioteWeapons.shieldProperties(itemKey("black_shield"))));
        // fabric.85 (Davi): arco E3 + elytra E4, itens virtuais vanilla.
        BLACK_BOW = Registry.register(BuiltInRegistries.ITEM, itemKey("black_bow"),
                new SymbioteWeapons.BlackBowItem(SymbioteWeapons.bowProperties(itemKey("black_bow"))));
        BLACK_ELYTRA = Registry.register(BuiltInRegistries.ITEM, itemKey("black_elytra"),
                new SymbioteWeapons.WeaponItem(SymbioteWeapons.elytraProperties(itemKey("black_elytra"))));
    }

    private static void registerCreativeTab() {
        ResourceKey<CreativeModeTab> tabKey = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
                Identifier.fromNamespaceAndPath(MOD_ID, "symbiote_tab"));
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, tabKey,
                FabricCreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.symbiote.symbiote_tab"))
                        .icon(() -> new ItemStack(DORMANT_ITEM))
                        .build());
        CreativeModeTabEvents.modifyOutputEvent(tabKey).register(out -> {
            out.accept(DORMANT_ITEM); out.accept(CAPSULE_ITEM); out.accept(METEOR_STONE_ITEM); out.accept(BIOMASS);
            out.accept(COCOON_ITEM); out.accept(TENDRIL_ITEM);
        });
    }

    private static void registerSampleLoot() {
        LootTableEvents.MODIFY.register((key, builder, source, registries) -> {
            if (source.isBuiltin() && (BuiltInLootTables.SIMPLE_DUNGEON.equals(key)
                    || BuiltInLootTables.ABANDONED_MINESHAFT.equals(key)
                    || BuiltInLootTables.ANCIENT_CITY.equals(key)
                    || BuiltInLootTables.STRONGHOLD_LIBRARY.equals(key)
                    || BuiltInLootTables.END_CITY_TREASURE.equals(key)
                    || BuiltInLootTables.WOODLAND_MANSION.equals(key)
                    || BuiltInLootTables.JUNGLE_TEMPLE.equals(key)
                    || BuiltInLootTables.DESERT_PYRAMID.equals(key))) {
                builder.withPool(LootPool.lootPool()
                        .setRolls(Holder.direct(new ConstantValue(1)))
                        .when(LootItemRandomChanceCondition.randomChance(0.35f))
                        .add(LootItem.lootTableItem(DORMANT_ITEM)));
            }
        });
    }

    private static <T extends net.minecraft.world.entity.Entity> EntityType<T> registerEntity(
            String name, EntityType.Builder<T> builder) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(MOD_ID, name));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
    }

    private static ResourceKey<Block> blockKey(String name) {
        return ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(MOD_ID, name));
    }

    private static ResourceKey<Item> itemKey(String name) {
        return ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MOD_ID, name));
    }
}
