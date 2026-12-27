package com.fusionmatrix.block;

import net.minecraft.world.level.block.Block;

public class SimpleCoilBlock extends Block {
    private final boolean quantumTier;

    public SimpleCoilBlock(Properties properties, boolean quantumTier) {
        super(properties);
        this.quantumTier = quantumTier;
    }

    public boolean isQuantumTier() {
        return quantumTier;
    }
}
