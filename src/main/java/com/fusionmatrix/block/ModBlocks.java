package com.fusionmatrix.block;

import com.fusionmatrix.FusionMatrixMod;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.function.Function;

public final class ModBlocks {
    public static final Block MATRIX_CONTROLLER = registerBlock(
            "matrix_controller",
            MatrixControllerBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0f, 1200.0f)
                    .sound(SoundType.METAL)
                    .lightLevel(state -> 12)
    );

    public static final Block MATRIX_COIL = registerBlock(
            "matrix_coil",
            props -> new SimpleCoilBlock(props, false),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(4.0f, 600.0f)
                    .sound(SoundType.METAL)
                    .lightLevel(state -> 7)
    );

    public static final Block QUANTUM_CORE = registerBlock(
            "quantum_core",
            props -> new SimpleCoilBlock(props, true),
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .strength(6.0f, 1200.0f)
                    .sound(SoundType.AMETHYST)
                    .lightLevel(state -> 15)
    );

    public static final Block MATRIX_PORT = registerBlock(
            "matrix_port",
            MatrixPortBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0f, 1200.0f)
                    .sound(SoundType.METAL)
                    .lightLevel(state -> 10)
    );

    public static final Block QUANTUM_RELAY = registerBlock(
            "quantum_relay",
            QuantumRelayBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(5.0f, 1200.0f)
                    .sound(SoundType.METAL)
                    .lightLevel(state -> 13)
    );

    public static final CreativeModeTab CREATIVE_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            FusionMatrixMod.id("main"),
            FabricCreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fusionmatrix.main"))
                    .icon(() -> new ItemStack(MATRIX_CONTROLLER))
                    .displayItems((params, output) -> {
                        output.accept(MATRIX_CONTROLLER);
                        output.accept(MATRIX_COIL);
                        output.accept(QUANTUM_CORE);
                        output.accept(MATRIX_PORT);
                        output.accept(QUANTUM_RELAY);
                    })
                    .build()
    );

    private ModBlocks() {}

    private static Block registerBlock(
            String name,
            Function<BlockBehaviour.Properties, Block> factory,
            BlockBehaviour.Properties properties
    ) {
        Identifier id = FusionMatrixMod.id(name);
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        Block block = factory.apply(properties.setId(blockKey));
        Registry.register(BuiltInRegistries.BLOCK, blockKey, block);

        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        Item.Properties itemProps = new Item.Properties()
                .setId(itemKey)
                .useBlockDescriptionPrefix();
        Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, itemProps));
        return block;
    }

    public static void register() {
        // Trigger static initialization
    }
}
