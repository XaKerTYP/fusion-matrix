package com.fusionmatrix.block;

import com.fusionmatrix.FusionMatrixMod;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {
    public static final BlockEntityType<MatrixControllerBlockEntity> MATRIX_CONTROLLER = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            FusionMatrixMod.id("matrix_controller"),
            FabricBlockEntityTypeBuilder.create(MatrixControllerBlockEntity::new, ModBlocks.MATRIX_CONTROLLER).build()
    );

    public static final BlockEntityType<MatrixPortBlockEntity> MATRIX_PORT = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            FusionMatrixMod.id("matrix_port"),
            FabricBlockEntityTypeBuilder.create(MatrixPortBlockEntity::new, ModBlocks.MATRIX_PORT).build()
    );

    public static final BlockEntityType<QuantumRelayBlockEntity> QUANTUM_RELAY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            FusionMatrixMod.id("quantum_relay"),
            FabricBlockEntityTypeBuilder.create(QuantumRelayBlockEntity::new, ModBlocks.QUANTUM_RELAY).build()
    );

    private ModBlockEntities() {}

    public static void register() {
        // Trigger static initialization
    }
}
