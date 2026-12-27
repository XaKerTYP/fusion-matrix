package com.fusionmatrix.network;

import com.fusionmatrix.util.EnergyFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.HashMap;
import java.util.Map;

/**
 * World-global interdimensional energy network (like IDSU, but scaled to Exa-EU and 100M+ EU/t).
 * Stored in the Overworld's DataStorage so Overworld, Nether, and End share the exact same pools.
 */
public class QuantumNetworkState extends SavedData {
    public static final int MAX_CHANNELS = 16;
    public static final long BASE_CHANNEL_CAPACITY = 10_000_000_000L; // 10 G EU even without a multiblock attached

    private final Map<Integer, Long> channelEnergy = new HashMap<>();
    // Transient registry of active Matrix Controllers contributing extra capacity to each channel
    private final Map<Integer, Map<Long, Long>> controllerCapacities = new HashMap<>();

    private static final Codec<Map<String, Long>> STRING_LONG_MAP_CODEC =
            Codec.unboundedMap(Codec.STRING, Codec.LONG);

    public static final Codec<QuantumNetworkState> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    STRING_LONG_MAP_CODEC.fieldOf("channels").forGetter(QuantumNetworkState::serializeChannels)
            ).apply(instance, QuantumNetworkState::new)
    );

    public static final SavedDataType<QuantumNetworkState> TYPE = new SavedDataType<>(
            "fusionmatrix_quantum_network",
            QuantumNetworkState::new,
            CODEC,
            null
    );

    public QuantumNetworkState() {
    }

    private QuantumNetworkState(Map<String, Long> loaded) {
        for (Map.Entry<String, Long> entry : loaded.entrySet()) {
            try {
                int ch = Integer.parseInt(entry.getKey());
                if (ch >= 1 && ch <= MAX_CHANNELS) {
                    channelEnergy.put(ch, Math.max(0L, entry.getValue()));
                }
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private Map<String, Long> serializeChannels() {
        Map<String, Long> out = new HashMap<>();
        for (Map.Entry<Integer, Long> e : channelEnergy.entrySet()) {
            out.put(String.valueOf(e.getKey()), e.getValue());
        }
        return out;
    }

    public static QuantumNetworkState get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public void updateControllerCapacity(int channel, BlockPos pos, long capacity) {
        // Remove old registration if controller switched channel
        long key = pos.asLong();
        for (Map.Entry<Integer, Map<Long, Long>> entry : controllerCapacities.entrySet()) {
            if (entry.getKey() != channel) {
                entry.getValue().remove(key);
            }
        }
        if (channel >= 1 && channel <= MAX_CHANNELS && capacity > 0L) {
            controllerCapacities
                    .computeIfAbsent(channel, c -> new HashMap<>())
                    .put(key, capacity);
        }
    }

    public void removeController(BlockPos pos) {
        long key = pos.asLong();
        for (Map<Long, Long> map : controllerCapacities.values()) {
            map.remove(key);
        }
    }

    public long getCapacity(int channel) {
        if (channel < 1 || channel > MAX_CHANNELS) return 0L;
        long total = BASE_CHANNEL_CAPACITY;
        Map<Long, Long> controllers = controllerCapacities.get(channel);
        if (controllers != null && !controllers.isEmpty()) {
            long sum = 0L;
            for (long cap : controllers.values()) {
                sum = EnergyFormat.safeAdd(sum, cap);
            }
            total = Math.max(total, sum);
        }
        return total;
    }

    public long getEnergy(int channel) {
        if (channel < 1 || channel > MAX_CHANNELS) return 0L;
        return Math.min(channelEnergy.getOrDefault(channel, 0L), getCapacity(channel));
    }

    public void setEnergy(int channel, long amount) {
        if (channel < 1 || channel > MAX_CHANNELS) return;
        long clamped = Math.max(0L, Math.min(amount, getCapacity(channel)));
        channelEnergy.put(channel, clamped);
        setDirty();
    }

    public long insert(int channel, long maxAmount, boolean simulate) {
        if (channel < 1 || channel > MAX_CHANNELS || maxAmount <= 0L) return 0L;
        long current = getEnergy(channel);
        long cap = getCapacity(channel);
        long inserted = Math.min(maxAmount, Math.max(0L, cap - current));
        if (inserted > 0L && !simulate) {
            channelEnergy.put(channel, current + inserted);
            setDirty();
        }
        return inserted;
    }

    public long extract(int channel, long maxAmount, boolean simulate) {
        if (channel < 1 || channel > MAX_CHANNELS || maxAmount <= 0L) return 0L;
        long current = getEnergy(channel);
        long extracted = Math.min(maxAmount, current);
        if (extracted > 0L && !simulate) {
            channelEnergy.put(channel, current - extracted);
            setDirty();
        }
        return extracted;
    }
}
