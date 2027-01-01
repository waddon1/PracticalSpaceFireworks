package net.gegy1000.psf.server.block.production;

import net.gegy1000.psf.server.init.PSFBlockEntities;
import net.gegy1000.psf.server.init.PSFFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** Compresses a full 1,000 mB filtered-air batch into compressed air. */
public final class AirCompressorBlockEntity extends BlockEntity {
    public static final int TANK_CAPACITY = 1_000;
    public static final int ENERGY_CAPACITY = 500;
    public static final int COMPRESS_PER_TICK = 2;
    public static final int ENERGY_PER_TICK = 20;
    public static final int OUTPUT_PER_TICK = 60;

    private enum Mode { FILLING, COMPRESSING, DRAINING }

    private final FluidStacksResourceHandler input = new FluidStacksResourceHandler(1, TANK_CAPACITY) {
        @Override public boolean isValid(int index, FluidResource resource) {
            return index == 0 && resource.getFluid() == PSFFluids.FILTERED_AIR.get();
        }
        @Override protected void onContentsChanged(int index, net.neoforged.neoforge.fluids.FluidStack previous) {
            setChanged();
        }
    };
    private final FluidStacksResourceHandler output = new FluidStacksResourceHandler(1, TANK_CAPACITY) {
        @Override public boolean isValid(int index, FluidResource resource) {
            return index == 0 && resource.getFluid() == PSFFluids.COMPRESSED_AIR.get();
        }
        @Override protected void onContentsChanged(int index, net.neoforged.neoforge.fluids.FluidStack previous) {
            setChanged();
        }
    };
    private final SimpleEnergyHandler energy = new SimpleEnergyHandler(
            ENERGY_CAPACITY, ENERGY_CAPACITY, ENERGY_CAPACITY, ENERGY_CAPACITY) {
        @Override protected void onEnergyChanged(int previousAmount) { setChanged(); }
    };

    private Mode mode = Mode.FILLING;
    private long nextModeCheck;

    public AirCompressorBlockEntity(BlockPos position, BlockState state) {
        super(PSFBlockEntities.AIR_COMPRESSOR.get(), position, state);
    }

    public static void serverTick(Level level, BlockPos position, BlockState state, AirCompressorBlockEntity machine) {
        long now = level.getGameTime();
        if (now < machine.nextModeCheck) return;
        switch (machine.mode) {
            case FILLING -> {
                if (machine.input.getAmountAsInt(0) >= TANK_CAPACITY) machine.changeMode(Mode.COMPRESSING, now);
            }
            case COMPRESSING -> {
                if (machine.input.getAmountAsInt(0) <= 0) {
                    machine.changeMode(Mode.DRAINING, now);
                    return;
                }
                try (Transaction transaction = Transaction.openRoot()) {
                    if (machine.energy.extract(ENERGY_PER_TICK, transaction) != ENERGY_PER_TICK) {
                        machine.changeMode(Mode.DRAINING, now);
                        return;
                    }
                    int moved = machine.input.extract(0, FluidResource.of(PSFFluids.FILTERED_AIR.get()),
                            COMPRESS_PER_TICK, transaction);
                    if (moved != COMPRESS_PER_TICK) return;
                    if (machine.output.insert(0, FluidResource.of(PSFFluids.COMPRESSED_AIR.get()),
                            moved, transaction) != moved) return;
                    transaction.commit();
                }
                if (machine.input.getAmountAsInt(0) <= 0) machine.changeMode(Mode.DRAINING, now);
            }
            case DRAINING -> {
                machine.transferOutput(level, position, state);
                if (machine.output.getAmountAsInt(0) <= 0) machine.changeMode(Mode.FILLING, now);
            }
        }
        machine.updateActiveState();
    }

    private void transferOutput(Level level, BlockPos position, BlockState state) {
        Direction outputSide = state.getValue(BlockAirCompressor.FACING).getCounterClockWise();
        var target = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.Fluid.BLOCK,
                position.relative(outputSide), outputSide.getOpposite());
        if (target == null) return;
        try (Transaction transaction = Transaction.openRoot()) {
            ResourceHandlerUtil.moveStacking(
                    output,
                    target,
                    resource -> resource.getFluid() == PSFFluids.COMPRESSED_AIR.get(),
                    OUTPUT_PER_TICK,
                    transaction
            );
            transaction.commit();
        }
    }

    private void changeMode(Mode next, long now) {
        mode = next;
        nextModeCheck = now + 20;
        setChanged();
    }

    private void updateActiveState() {
        if (level == null || level.isClientSide()) return;
        boolean active = mode != Mode.FILLING;
        BlockState current = getBlockState();
        if (current.getValue(BlockAirCompressor.ACTIVE) != active) {
            level.setBlockAndUpdate(worldPosition, current.setValue(BlockAirCompressor.ACTIVE, active));
        }
    }

    public int inputAmount() { return input.getAmountAsInt(0); }
    public int outputAmount() { return output.getAmountAsInt(0); }
    public boolean isActive() { return mode == Mode.COMPRESSING; }

    public ResourceHandler<FluidResource> fluidHandler(Direction side) {
        if (side == null) return new net.neoforged.neoforge.transfer.CombinedResourceHandler<>(java.util.List.of(input, output));
        if (mode == Mode.COMPRESSING) return null;
        Direction facing = getBlockState().getValue(BlockAirCompressor.FACING);
        Direction inputSide = facing.getClockWise();
        Direction outputSide = inputSide.getOpposite();
        if (side == inputSide) return input;
        if (side == outputSide) return output;
        return null;
    }
    public EnergyHandler energyHandler(Direction side) {
        Direction facing = getBlockState().getValue(BlockAirCompressor.FACING);
        Direction inputSide = facing.getClockWise();
        Direction outputSide = inputSide.getOpposite();
        return side == null || side == Direction.DOWN || side == inputSide || side == outputSide ? energy : null;
    }
    public boolean isCompressing() { return mode == Mode.COMPRESSING; }

    @Override protected void saveAdditional(ValueOutput outputTag) {
        super.saveAdditional(outputTag);
        input.serialize(outputTag.child("input"));
        output.serialize(outputTag.child("output"));
        energy.serialize(outputTag);
        outputTag.putString("mode", mode.name());
        outputTag.putLong("next_mode_check", nextModeCheck);
    }

    @Override protected void loadAdditional(ValueInput inputTag) {
        super.loadAdditional(inputTag);
        input.deserialize(inputTag.childOrEmpty("input"));
        output.deserialize(inputTag.childOrEmpty("output"));
        energy.deserialize(inputTag);
        try { mode = Mode.valueOf(inputTag.getStringOr("mode", "FILLING")); }
        catch (IllegalArgumentException ignored) { mode = Mode.FILLING; }
        nextModeCheck = inputTag.getLongOr("next_mode_check", 0L);
    }
}
