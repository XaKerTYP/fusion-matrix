package com.fusionmatrix.network;

/**
 * Implemented by Matrix Controllers, Matrix Ports, and Quantum Relays so
 * same-channel nodes never wastefully push energy back and forth in loops.
 */
public interface QuantumChannelNode {
    int getQuantumChannel();
}
