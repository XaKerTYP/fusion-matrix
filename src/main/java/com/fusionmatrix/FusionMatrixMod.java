package com.fusionmatrix;

import com.fusionmatrix.block.ModBlockEntities;
import com.fusionmatrix.block.ModBlocks;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import team.reborn.energy.api.EnergyStorage;

public class FusionMatrixMod implements ModInitializer {
    public static final String MOD_ID = "fusionmatrix";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ModBlocks.register();
        ModBlockEntities.register();

        // Register Team Reborn Energy API (compatible natively with TechReborn cables, machines & Fusion Reactor)
        EnergyStorage.SIDED.registerForBlockEntity(
                (be, direction) -> be.getEnergyStorage(direction),
                ModBlockEntities.MATRIX_CONTROLLER
        );
        EnergyStorage.SIDED.registerForBlockEntity(
                (be, direction) -> be.getEnergyStorage(direction),
                ModBlockEntities.MATRIX_PORT
        );
        EnergyStorage.SIDED.registerForBlockEntity(
                (be, direction) -> be.getEnergyStorage(direction),
                ModBlockEntities.QUANTUM_RELAY
        );

        LOGGER.info("Fusion Quantum Matrix initialized!");
    }
}
