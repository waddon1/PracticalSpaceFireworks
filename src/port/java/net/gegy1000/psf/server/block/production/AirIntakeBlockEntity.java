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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Original PSF intake: supplies filtered air to the machine immediately behind
 * its intake face. Energy is consumed only when the receiving machine accepts it.
 */
public final class AirIntakeBlockEntity extends BlockEntity {
    public static final int ENERGY_CAPACITY = 500;
    public static final int ENERGY_PER_TICK = 10;
    public static final int AIR_PER_TICK = 1;

    private final SimpleEnergyHandler energy = new SimpleEnergyHandler(
            ENERGY_CAPACITY, ENERGY_CAPACITY, ENERGY_CAPACITY, ENERGY_CAPACITY) {
        @Override
        protected void onEnergyChanged(int previousAmount) {
            setChanged();
        }
    };

    public AirIntakeBlockEntity(BlockPos position, BlockState state) {
        super(PSFBlockEntities.AIR_INTAKE.get(), position, state);
    }

    public static void serverTick(Level level, BlockPos position, BlockState state, AirIntakeBlockEntity intake) {
        Direction intakeFace = state.getValue(BlockAirIntake.FACING);
        BlockPos outputPosition = position.relative(intakeFace.getOpposite());
        Direction outputSide = intakeFace;

        ResourceHandler<FluidResource> output =
                level.getCapability(Capabilities.Fluid.BLOCK, outputPosition, outputSide);
        if (output == null) {
            intake.setActive(false);
            return;
        }

        try (Transaction transaction = Transaction.openRoot()) {
            if (intake.energy.extract(ENERGY_PER_TICK, transaction) != ENERGY_PER_TICK) {
                intake.setActive(false);
                return;
            }
            int inserted = output.insert(0, FluidResource.of(PSFFluids.FILTERED_AIR.get()),
                    AIR_PER_TICK, transaction);
            if (inserted != AIR_PER_TICK) {
                intake.setActive(false);
                return;
            }
            transaction.commit();
            intake.setActive(true);
        }
    }

    private void setActive(boolean active) {
        if (level == null || level.isClientSide()) return;
        BlockState state = getBlockState();
        if (state.getValue(BlockAirIntake.ACTIVE) != active) {
            level.setBlockAndUpdate(worldPosition, state.setValue(BlockAirIntake.ACTIVE, active));
        }
    }

    public EnergyHandler energyHandler(Direction side) {
        Direction intakeFace = getBlockState().getValue(BlockAirIntake.FACING);
        return side == null || side != intakeFace ? energy : null;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        energy.serialize(output);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        energy.deserialize(input);
    }
}
