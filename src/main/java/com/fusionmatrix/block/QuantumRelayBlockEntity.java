package com.fusionmatrix.block;

import com.fusionmatrix.network.QuantumChannelNode;
import com.fusionmatrix.network.QuantumNetworkState;
import com.fusionmatrix.util.EnergyFormat;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.EnergyStorageUtil;

/**
 * Interdimensional Hyper-IDSU Relay:
 * Shares energy wirelessly across all coordinates and dimensions at up to 100M EU/t per face!
 */
public class QuantumRelayBlockEntity extends BlockEntity implements QuantumChannelNode {
    public static final long RELAY_IO_RATE = 100_000_000L; // 100 M EU/t per face (over 12,000x faster than IDSU!)

    private int channel = 1;
    private final RelayEnergyStorage storage = new RelayEnergyStorage();

    public QuantumRelayBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.QUANTUM_RELAY, pos, state);
    }

    @Override
    public int getQuantumChannel() {
        return channel;
    }

    public EnergyStorage getEnergyStorage(@Nullable Direction side) {
        return storage;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, QuantumRelayBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        QuantumNetworkState network = QuantumNetworkState.get(serverLevel.getServer());
        if (network.getEnergy(be.channel) <= 0L) return;

        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = pos.relative(dir);
            BlockEntity neighborBe = serverLevel.getBlockEntity(neighborPos);
            if (neighborBe instanceof QuantumChannelNode node && node.getQuantumChannel() == be.channel) {
                continue;
            }
            EnergyStorage target = EnergyStorage.SIDED.find(serverLevel, neighborPos, dir.getOpposite());
            if (target != null && target.supportsInsertion()) {
                EnergyStorageUtil.move(be.storage, target, RELAY_IO_RATE, null);
            }
        }
    }

    public void cycleChannel(Player player) {
        channel = (channel % QuantumNetworkState.MAX_CHANNELS) + 1;
        setChanged();
        player.displayClientMessage(
                Component.literal("◈ Квантовый Узел переключён на Канал #" + channel)
                        .withStyle(ChatFormatting.LIGHT_PURPLE),
                false
        );
    }

    public void reportStatus(Player player) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        QuantumNetworkState network = QuantumNetworkState.get(serverLevel.getServer());
        long stored = network.getEnergy(channel);
        long cap = network.getCapacity(channel);
        double pct = cap > 0L ? (stored * 100.0 / cap) : 0.0;
        player.displayClientMessage(
                Component.literal(String.format(
                        "◈ Квантовый Узел [Канал #%d] | %s / %s (%.2f%%) | Лимит: %s/t",
                        channel, EnergyFormat.format(stored), EnergyFormat.format(cap), pct, EnergyFormat.format(RELAY_IO_RATE)
                )).withStyle(ChatFormatting.LIGHT_PURPLE),
                false
        );
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("channel", channel);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        channel = Math.max(1, Math.min(QuantumNetworkState.MAX_CHANNELS, input.getIntOr("channel", 1)));
    }

    private class RelayEnergyStorage extends SnapshotParticipant<Long> implements EnergyStorage {
        @Override
        public long insert(long maxAmount, TransactionContext transaction) {
            StoragePreconditions.notNegative(maxAmount);
            if (!(level instanceof ServerLevel serverLevel) || maxAmount == 0L) return 0L;
            QuantumNetworkState network = QuantumNetworkState.get(serverLevel.getServer());
            long limit = Math.min(maxAmount, RELAY_IO_RATE);
            long inserted = network.insert(channel, limit, true);
            if (inserted > 0L) {
                updateSnapshots(transaction);
                network.insert(channel, inserted, false);
            }
            return inserted;
        }

        @Override
        public long extract(long maxAmount, TransactionContext transaction) {
            StoragePreconditions.notNegative(maxAmount);
            if (!(level instanceof ServerLevel serverLevel) || maxAmount == 0L) return 0L;
            QuantumNetworkState network = QuantumNetworkState.get(serverLevel.getServer());
            long limit = Math.min(maxAmount, RELAY_IO_RATE);
            long extracted = network.extract(channel, limit, true);
            if (extracted > 0L) {
                updateSnapshots(transaction);
                network.extract(channel, extracted, false);
            }
            return extracted;
        }

        @Override
        public long getAmount() {
            if (!(level instanceof ServerLevel serverLevel)) return 0L;
            return QuantumNetworkState.get(serverLevel.getServer()).getEnergy(channel);
        }

        @Override
        public long getCapacity() {
            if (!(level instanceof ServerLevel serverLevel)) return QuantumNetworkState.BASE_CHANNEL_CAPACITY;
            return QuantumNetworkState.get(serverLevel.getServer()).getCapacity(channel);
        }

        @Override
        protected Long createSnapshot() {
            return getAmount();
        }

        @Override
        protected void readSnapshot(Long snapshot) {
            if (level instanceof ServerLevel serverLevel) {
                QuantumNetworkState.get(serverLevel.getServer()).setEnergy(channel, snapshot);
            }
        }
    }
}
