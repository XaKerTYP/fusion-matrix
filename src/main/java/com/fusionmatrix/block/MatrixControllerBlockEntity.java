package com.fusionmatrix.block;

import com.fusionmatrix.network.QuantumChannelNode;
import com.fusionmatrix.network.QuantumNetworkState;
import com.fusionmatrix.util.EnergyFormat;
import com.fusionmatrix.util.MatrixGeometry;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.EnergyStorageUtil;

import java.util.List;

public class MatrixControllerBlockEntity extends BlockEntity implements QuantumChannelNode {
    public static final long BASE_CAPACITY = 10_000_000_000L;       // 10 G EU base
    public static final long COIL_CAPACITY = 25_000_000_000L;       // +25 G EU per Matrix Coil
    public static final long CORE_CAPACITY = 250_000_000_000L;      // +250 G EU per Quantum Core
    public static final long BASE_IO_RATE = 100_000_000L;           // 100 M EU/t base per face
    public static final long IO_PER_LAYER = 10_000_000L;            // +10 M EU/t per active layer (up to 600 M EU/t)

    // Modes: 0 = AUTO (Input+Output), 1 = INPUT_ONLY (Fast Charge from Reactor), 2 = OUTPUT_ONLY
    private int ioMode = 0;
    // Channel: 0 = Local Standalone, 1..16 = Shared Interdimensional Quantum Network
    private int channel = 1;

    private long localEnergy = 0L;
    private int activeLayers = 0;
    private int coilCount = 0;
    private int coreCount = 0;
    private long calculatedCapacity = BASE_CAPACITY;
    private long maxIoRate = BASE_IO_RATE;

    // Telemetry & lazy rescanning (keeps CPU usage minimal even at Size 50)
    private int tickCounter = 0;
    private boolean needsRescan = true;
    private long lastSnapshotEnergy = 0L;
    private long avgDeltaPerTick = 0L;

    private final MatrixEnergyStorage energyStorage = new MatrixEnergyStorage();

    public MatrixControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MATRIX_CONTROLLER, pos, state);
    }

    @Override
    public int getQuantumChannel() {
        return channel;
    }

    public EnergyStorage getEnergyStorage(@Nullable Direction side) {
        return energyStorage;
    }

    public long getMaxIoRate() {
        return maxIoRate;
    }

    public long getCalculatedCapacity() {
        return calculatedCapacity;
    }

    public int getIoMode() {
        return ioMode;
    }

    public long getStoredEnergy() {
        if (channel > 0 && level instanceof ServerLevel serverLevel) {
            return QuantumNetworkState.get(serverLevel.getServer()).getEnergy(channel);
        }
        return localEnergy;
    }

    public long getEffectiveCapacity() {
        if (channel > 0 && level instanceof ServerLevel serverLevel) {
            return QuantumNetworkState.get(serverLevel.getServer()).getCapacity(channel);
        }
        return calculatedCapacity;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MatrixControllerBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        be.tickCounter++;

        // Lazy rescan every 5 seconds (100 ticks) or immediately when flagged
        if (be.needsRescan || be.tickCounter % 100 == 0) {
            be.scanMultiblock(serverLevel);
            be.needsRescan = false;
        }

        // Update 1-second rolling EU/t delta for status readout
        if (be.tickCounter % 20 == 0) {
            long current = be.getStoredEnergy();
            be.avgDeltaPerTick = (current - be.lastSnapshotEnergy) / 20L;
            be.lastSnapshotEnergy = current;
        }

        // Push energy to neighbors on all 6 faces (unless set to INPUT_ONLY)
        if (be.ioMode != 1) {
            be.pushEnergyToNeighbors(serverLevel, pos);
        }
    }

    private void pushEnergyToNeighbors(ServerLevel serverLevel, BlockPos origin) {
        long available = getStoredEnergy();
        if (available <= 0L) return;

        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = origin.relative(dir);
            BlockEntity neighborBe = serverLevel.getBlockEntity(neighborPos);

            // Prevent ping-pong between nodes on the same Quantum Channel or child Ports
            if (neighborBe instanceof QuantumChannelNode node) {
                if (this.channel > 0 && node.getQuantumChannel() == this.channel) continue;
            }
            if (neighborBe instanceof MatrixPortBlockEntity) continue;

            EnergyStorage target = EnergyStorage.SIDED.find(serverLevel, neighborPos, dir.getOpposite());
            if (target != null && target.supportsInsertion()) {
                EnergyStorageUtil.move(energyStorage, target, maxIoRate, null);
            }
        }
    }

    public void scanMultiblock(ServerLevel serverLevel) {
        int foundLayers = 0;
        int coils = 0;
        int cores = 0;

        for (int layer = 1; layer <= MatrixGeometry.MAX_LAYERS; layer++) {
            List<BlockPos> positions = MatrixGeometry.getLayerPositions(worldPosition, layer);
            int validInLayer = 0;
            int layerCoils = 0;
            int layerCores = 0;

            for (BlockPos p : positions) {
                if (!serverLevel.isLoaded(p)) continue;
                Block block = serverLevel.getBlockState(p).getBlock();
                if (block == ModBlocks.MATRIX_COIL) {
                    validInLayer++;
                    layerCoils++;
                } else if (block == ModBlocks.QUANTUM_CORE) {
                    validInLayer++;
                    layerCores++;
                } else if (block == ModBlocks.MATRIX_PORT) {
                    validInLayer++;
                    if (serverLevel.getBlockEntity(p) instanceof MatrixPortBlockEntity port) {
                        port.bindController(worldPosition);
                    }
                }
            }

            // A layer counts as active when at least 80% of its ring is built (allows ports/cables to pass through cleanly)
            if (!positions.isEmpty() && validInLayer >= Math.max(1, (int) Math.ceil(positions.size() * 0.80))) {
                foundLayers = layer;
                coils += layerCoils;
                cores += layerCores;
            } else {
                break;
            }
        }

        // Also bind any Matrix Ports directly touching the controller (e.g., on top/bottom/sides)
        for (Direction dir : Direction.values()) {
            BlockPos adj = worldPosition.relative(dir);
            if (serverLevel.getBlockEntity(adj) instanceof MatrixPortBlockEntity port) {
                port.bindController(worldPosition);
            }
        }

        this.activeLayers = foundLayers;
        this.coilCount = coils;
        this.coreCount = cores;

        long rawCap = BASE_CAPACITY;
        rawCap = EnergyFormat.safeAdd(rawCap, EnergyFormat.safeMultiply(COIL_CAPACITY, coils));
        rawCap = EnergyFormat.safeAdd(rawCap, EnergyFormat.safeMultiply(CORE_CAPACITY, cores));

        // Resonance bonus: +15% total capacity per active layer (up to x8.5 at 50 layers!)
        double resonance = 1.0 + (0.15 * activeLayers);
        this.calculatedCapacity = EnergyFormat.safeMultiply(rawCap, resonance);
        this.maxIoRate = BASE_IO_RATE + ((long) activeLayers * IO_PER_LAYER);

        if (localEnergy > calculatedCapacity) {
            localEnergy = calculatedCapacity;
        }

        if (channel > 0) {
            QuantumNetworkState.get(serverLevel.getServer())
                    .updateControllerCapacity(channel, worldPosition, calculatedCapacity);
        }
        setChanged();
    }

    /**
     * Auto-builds the next concentric layer on right-click with a Matrix Coil or Quantum Core!
     */
    public void autoBuildNextLayer(Player player, Block blockToPlace, ItemStack heldStack) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        scanMultiblock(serverLevel);

        int nextLayer = activeLayers + 1;
        if (nextLayer > MatrixGeometry.MAX_LAYERS) {
            player.displayClientMessage(
                    Component.literal("✦ Матрица уже достигла максимума (50 слоёв)!").withStyle(ChatFormatting.GOLD),
                    false
            );
            return;
        }

        List<BlockPos> targets = MatrixGeometry.getLayerPositions(worldPosition, nextLayer);
        boolean creative = player.isCreative();
        int placed = 0;

        for (BlockPos target : targets) {
            BlockState existing = serverLevel.getBlockState(target);
            if (existing.getBlock() == ModBlocks.MATRIX_COIL
                    || existing.getBlock() == ModBlocks.QUANTUM_CORE
                    || existing.getBlock() == ModBlocks.MATRIX_PORT) {
                continue;
            }
            if (!existing.isAir() && !existing.canBeReplaced()) {
                continue; // Never destroy Fusion Reactor blocks or player structures!
            }

            if (!creative) {
                if (!consumeBlockFromInventory(player, blockToPlace)) {
                    break;
                }
            }

            serverLevel.setBlock(target, blockToPlace.defaultBlockState(), Block.UPDATE_ALL);
            placed++;

            // Lightweight particle accent on every ~4th block so FPS stays high
            if (placed % 4 == 0) {
                serverLevel.sendParticles(
                        ParticleTypes.ELECTRIC_SPARK,
                        target.getX() + 0.5, target.getY() + 1.1, target.getZ() + 0.5,
                        1, 0.1, 0.1, 0.1, 0.02
                );
            }
        }

        scanMultiblock(serverLevel);

        if (placed > 0) {
            serverLevel.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.9f, 1.1f + (activeLayers * 0.015f));
            player.displayClientMessage(
                    Component.literal("✦ Слой #" + nextLayer + " достроен (+" + placed + " блоков) | Всего слоёв: "
                            + activeLayers + "/50 | Ёмкость: " + EnergyFormat.format(calculatedCapacity)
                            + " | I/O: " + EnergyFormat.format(maxIoRate) + "/t")
                            .withStyle(ChatFormatting.AQUA),
                    false
            );
        } else {
            player.displayClientMessage(
                    Component.literal("⚠ Не удалось поставить блоки слоя #" + nextLayer
                            + " (не хватает блоков в инвентаре или место занято).")
                            .withStyle(ChatFormatting.YELLOW),
                    false
            );
        }
    }

    private boolean consumeBlockFromInventory(Player player, Block block) {
        var item = block.asItem();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.is(item) && !s.isEmpty()) {
                s.shrink(1);
                return true;
            }
        }
        return false;
    }

    public void cycleChannel(Player player) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        QuantumNetworkState state = QuantumNetworkState.get(serverLevel.getServer());
        state.removeController(worldPosition);

        channel = (channel + 1) % (QuantumNetworkState.MAX_CHANNELS + 1);
        if (channel > 0) {
            state.updateControllerCapacity(channel, worldPosition, calculatedCapacity);
            // Transfer any local energy into the newly selected channel
            if (localEnergy > 0L) {
                long moved = state.insert(channel, localEnergy, false);
                localEnergy -= moved;
            }
        }
        setChanged();

        String label = (channel == 0)
                ? "Локальный режим (без межпространственной сети)"
                : "Межпространственный канал #" + channel + " (общий с Квантовыми Узлами)";
        player.displayClientMessage(
                Component.literal("◈ Канал Матрицы: " + label).withStyle(ChatFormatting.LIGHT_PURPLE),
                false
        );
    }

    public void cycleIoMode(Player player) {
        ioMode = (ioMode + 1) % 3;
        setChanged();
        String modeName = switch (ioMode) {
            case 1 -> "ТОЛЬКО ВХОД (макс. зарядка от реактора)";
            case 2 -> "ТОЛЬКО ВЫХОД (раздача в сеть)";
            default -> "АВТО (Вход + Выход)";
        };
        player.displayClientMessage(
                Component.literal("⚡ Режим Контроллера: " + modeName).withStyle(ChatFormatting.GOLD),
                false
        );
    }

    public void forceRescanAndReport(Player player) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        scanMultiblock(serverLevel);

        long stored = getStoredEnergy();
        long cap = getEffectiveCapacity();
        double pct = cap > 0L ? (stored * 100.0 / cap) : 0.0;
        String chText = (channel == 0) ? "Локальный" : ("Квантовый Канал #" + channel);
        String deltaText = (avgDeltaPerTick >= 0 ? "+" : "") + EnergyFormat.format(avgDeltaPerTick) + "/t";
        String modeText = switch (ioMode) {
            case 1 -> "Только Вход";
            case 2 -> "Только Выход";
            default -> "Авто (Вход/Выход)";
        };

        player.displayClientMessage(Component.literal("══════ ◈ КВАНТОВАЯ МАТРИЦА ◈ ══════").withStyle(ChatFormatting.DARK_AQUA), false);
        player.displayClientMessage(Component.literal(
                String.format("Заряд: %s / %s (%.2f%%)", EnergyFormat.format(stored), EnergyFormat.format(cap), pct)
        ).withStyle(ChatFormatting.AQUA), false);
        player.displayClientMessage(Component.literal(
                "Поток: " + deltaText + " | Макс. I/O: " + EnergyFormat.format(maxIoRate) + "/t на грань"
        ).withStyle(ChatFormatting.GREEN), false);
        player.displayClientMessage(Component.literal(
                "Слои: " + activeLayers + "/50 (Катушек: " + coilCount + ", Ядер ×10: " + coreCount
                        + ", Резонанс: ×" + String.format(java.util.Locale.ROOT, "%.2f", 1.0 + 0.15 * activeLayers) + ")"
        ).withStyle(ChatFormatting.WHITE), false);
        player.displayClientMessage(Component.literal(
                "Сеть: " + chText + " | Режим: " + modeText
        ).withStyle(ChatFormatting.LIGHT_PURPLE), false);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel serverLevel) {
            QuantumNetworkState.get(serverLevel.getServer()).removeController(worldPosition);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putLong("localEnergy", localEnergy);
        output.putInt("channel", channel);
        output.putInt("ioMode", ioMode);
        output.putInt("activeLayers", activeLayers);
        output.putLong("calculatedCapacity", calculatedCapacity);
        output.putLong("maxIoRate", maxIoRate);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        localEnergy = input.getLongOr("localEnergy", 0L);
        channel = input.getIntOr("channel", 1);
        ioMode = input.getIntOr("ioMode", 0);
        activeLayers = input.getIntOr("activeLayers", 0);
        calculatedCapacity = Math.max(BASE_CAPACITY, input.getLongOr("calculatedCapacity", BASE_CAPACITY));
        maxIoRate = Math.max(BASE_IO_RATE, input.getLongOr("maxIoRate", BASE_IO_RATE));
        needsRescan = true;
    }

    private class MatrixEnergyStorage extends SnapshotParticipant<Long> implements EnergyStorage {
        @Override
        public boolean supportsInsertion() {
            return ioMode != 2;
        }

        @Override
        public boolean supportsExtraction() {
            return ioMode != 1;
        }

        @Override
        public long insert(long maxAmount, TransactionContext transaction) {
            StoragePreconditions.notNegative(maxAmount);
            if (!supportsInsertion() || maxAmount == 0L) return 0L;

            long limit = Math.min(maxAmount, maxIoRate);
            if (channel > 0 && level instanceof ServerLevel serverLevel) {
                QuantumNetworkState state = QuantumNetworkState.get(serverLevel.getServer());
                long canInsert = state.insert(channel, limit, true);
                if (canInsert > 0L) {
                    updateSnapshots(transaction);
                    state.insert(channel, canInsert, false);
                }
                return canInsert;
            } else {
                long canInsert = Math.min(limit, Math.max(0L, calculatedCapacity - localEnergy));
                if (canInsert > 0L) {
                    updateSnapshots(transaction);
                    localEnergy += canInsert;
                }
                return canInsert;
            }
        }

        @Override
        public long extract(long maxAmount, TransactionContext transaction) {
            StoragePreconditions.notNegative(maxAmount);
            if (!supportsExtraction() || maxAmount == 0L) return 0L;

            long limit = Math.min(maxAmount, maxIoRate);
            if (channel > 0 && level instanceof ServerLevel serverLevel) {
                QuantumNetworkState state = QuantumNetworkState.get(serverLevel.getServer());
                long canExtract = state.extract(channel, limit, true);
                if (canExtract > 0L) {
                    updateSnapshots(transaction);
                    state.extract(channel, canExtract, false);
                }
                return canExtract;
            } else {
                long canExtract = Math.min(limit, localEnergy);
                if (canExtract > 0L) {
                    updateSnapshots(transaction);
                    localEnergy -= canExtract;
                }
                return canExtract;
            }
        }

        @Override
        public long getAmount() {
            return getStoredEnergy();
        }

        @Override
        public long getCapacity() {
            return getEffectiveCapacity();
        }

        @Override
        protected Long createSnapshot() {
            return getStoredEnergy();
        }

        @Override
        protected void readSnapshot(Long snapshot) {
            if (channel > 0 && level instanceof ServerLevel serverLevel) {
                QuantumNetworkState.get(serverLevel.getServer()).setEnergy(channel, snapshot);
            } else {
                localEnergy = snapshot;
            }
        }

        @Override
        protected void onFinalCommit() {
            setChanged();
        }
    }
}
