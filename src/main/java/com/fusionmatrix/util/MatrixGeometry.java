package com.fusionmatrix.util;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic stepped concentric ring geometry (layers 1..50).
 * Always grows at dy >= 0 so the Matrix Controller can sit directly on top of
 * TechReborn's Fusion Control Computer without colliding with the reactor coils underneath.
 */
public final class MatrixGeometry {
    public static final int MAX_LAYERS = 50;

    private MatrixGeometry() {}

    /**
     * Returns vertical height (1..4 blocks upward) for a given concentric layer,
     * creating a dramatic stepped energy stadium silhouette matching the Fusion Reactor.
     */
    public static int heightForLayer(int layer) {
        if (layer <= 5) return 1;
        if (layer <= 15) return 2;
        if (layer <= 30) return 3;
        return 4;
    }

    /**
     * Computes all block positions belonging to concentric layer L (1..50).
     */
    public static List<BlockPos> getLayerPositions(BlockPos center, int layer) {
        List<BlockPos> positions = new ArrayList<>();
        if (layer < 1 || layer > MAX_LAYERS) return positions;

        int maxDy = heightForLayer(layer);
        double minR = layer - 0.5;
        double maxR = layer + 0.5;
        double minR2 = minR * minR;
        double maxR2 = maxR * maxR;

        for (int dx = -layer; dx <= layer; dx++) {
            for (int dz = -layer; dz <= layer; dz++) {
                if (dx == 0 && dz == 0) continue; // Keep center column free for Controller & direct conduits
                double dist2 = (double) dx * dx + (double) dz * dz;
                if (dist2 >= minR2 && dist2 < maxR2) {
                    for (int dy = 0; dy < maxDy; dy++) {
                        positions.add(center.offset(dx, dy, dz));
                    }
                }
            }
        }
        return positions;
    }
}
