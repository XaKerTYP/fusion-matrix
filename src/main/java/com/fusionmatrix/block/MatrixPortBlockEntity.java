package com.fusionmatrix.block;

import com.fusionmatrix.network.QuantumChannelNode;
import com.fusionmatrix.util.EnergyFormat;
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

public class MatrixPortBlockEntity extends BlockEntity implements QuantumChannelNode {
    @Nullable
    private BlockPos controllerPos = null;
    private boolean outputEnabled = true;

    public MatrixPortBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MATRIX_PORT, pos, state);
    }

    public void bindController(BlockPos pos) {
        if (!pos.equals(this.controllerPos)) {
            this.controllerPos = pos.immutable();
            setChanged();
        }
    }

    @Nullable
    private MatrixControllerBlockEntity getController() {
        if (level == null || controllerPos == null) return null;
        if (!level.isLoaded(controllerPos)) return null;
        if (level.getBlockEntity(controllerPos) instanceof MatrixControllerBlockEntity ctrl) {
            return ctrl;
        }
        return null;
    }

    @Override
    public int getQuantumChannel() {
        MatrixControllerBlockEntity ctrl = getController();
        return ctrl != null ? ctrl.getQuantumChannel() : 0;
    }

    public EnergyStorage getEnergyStorage(@Nullable Direction side) {
        MatrixControllerBlockEntity ctrl = getController();
        return ctrl != null ? ctrl.getEnergyStorage(side) : EnergyStorage.EMPTY;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MatrixPortBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (!be.outputEnabled) return;

        MatrixControllerBlockEntity ctrl = be.getController();
        if (ctrl == null || ctrl.getIoMode() == 1) return;

        EnergyStorage source = ctrl.getEnergyStorage(null);
        long maxIo = ctrl.getMaxIoRate();
        int myChannel = ctrl.getQuantumChannel();

        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = pos.relative(dir);
            BlockEntity neighborBe = serverLevel.getBlockEntity(neighborPos);
            if (neighborBe instanceof MatrixControllerBlockEntity || neighborBe instanceof MatrixPortBlockEntity) {
                continue;
            }
            if (neighborBe instanceof QuantumChannelNode node && myChannel > 0 && node.getQuantumChannel() == myChannel) {
                continue;
            }
            EnergyStorage target = EnergyStorage.SIDED.find(serverLevel, neighborPos, dir.getOpposite());
            if (target != null && target.supportsInsertion()) {
                EnergyStorageUtil.move(source, target, maxIo, null);
            }
        }
    }

    public void cycleOutputMode(Player player) {
        outputEnabled = !outputEnabled;
        setChanged();
        player.displayClientMessage(
                Component.literal("⚡ Порт Матрицы: " + (outputEnabled ? "Вход + Выход" : "Только Вход"))
                        .withStyle(ChatFormatting.GOLD),
                false
        );
    }

    public void reportStatus(Player player) {
        MatrixControllerBlockEntity ctrl = getController();
        if (ctrl == null) {
            player.displayClientMessage(
                    Component.literal("⚠ Порт не привязан к Контроллеру (поставь вплотную к Контроллеру или кольцу и кликни по Контроллеру).")
                            .withStyle(ChatFormatting.YELLOW),
                    false
            );
        } else {
            player.displayClientMessage(
                    Component.literal("✦ Порт привязан к Контроллеру [" + controllerPos.toShortString() + "] | "
                            + EnergyFormat.format(ctrl.getStoredEnergy()) + " / " + EnergyFormat.format(ctrl.getEffectiveCapacity())
                            + " | I/O: " + EnergyFormat.format(ctrl.getMaxIoRate()) + "/t")
                            .withStyle(ChatFormatting.AQUA),
                    false
            );
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putBoolean("outputEnabled", outputEnabled);
        output.putBoolean("hasController", controllerPos != null);
        if (controllerPos != null) {
            output.putLong("controllerPos", controllerPos.asLong());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        outputEnabled = input.getBooleanOr("outputEnabled", true);
        if (input.getBooleanOr("hasController", false)) {
            controllerPos = BlockPos.of(input.getLongOr("controllerPos", 0L));
        } else {
            controllerPos = null;
        }
    }
}
