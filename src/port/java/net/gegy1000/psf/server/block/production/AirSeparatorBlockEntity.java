package net.gegy1000.psf.server.block.production;

import java.util.ArrayList;
import java.util.List;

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
import net.neoforged.neoforge.transfer.CombinedResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Each separator block contributes three 1,000 mB tanks and 2 mB/tick
 * processing capacity. The lowest connected block coordinates the vertical
 * stack and owns its fractional distillation remainders.
 */
public final class AirSeparatorBlockEntity extends BlockEntity {
    public static final int TANK_CAPACITY = 1_000;
    public static final int DISTILL_PER_TICK = 2;
    private static final double OXYGEN_RATIO = 0.21;
    private static final double NITROGEN_RATIO = 0.78;

    private enum Mode { FILLING, DISTILLING, DRAINING }

    private final FluidStacksResourceHandler input = new FluidStacksResourceHandler(1, TANK_CAPACITY) {
        @Override public boolean isValid(int index, FluidResource resource) {
            return index == 0 && resource.getFluid() == PSFFluids.COMPRESSED_AIR.get();
        }
        @Override protected void onContentsChanged(int index, net.neoforged.neoforge.fluids.FluidStack previous) {
            setChanged();
        }
    };
    private final FluidStacksResourceHandler oxygen = new FluidStacksResourceHandler(1, TANK_CAPACITY) {
        @Override public boolean isValid(int index, FluidResource resource) {
            return index == 0 && resource.getFluid() == PSFFluids.LIQUID_OXYGEN.get();
        }
        @Override protected void onContentsChanged(int index, net.neoforged.neoforge.fluids.FluidStack previous) {
            setChanged();
        }
    };
    private final FluidStacksResourceHandler nitrogen = new FluidStacksResourceHandler(1, TANK_CAPACITY) {
        @Override public boolean isValid(int index, FluidResource resource) {
            return index == 0 && resource.getFluid() == PSFFluids.LIQUID_NITROGEN.get();
        }
        @Override protected void onContentsChanged(int index, net.neoforged.neoforge.fluids.FluidStack previous) {
            setChanged();
        }
    };

    private Mode mode = Mode.FILLING;
    private double oxygenRemainder;
    private double nitrogenRemainder;

    public AirSeparatorBlockEntity(BlockPos position, BlockState state) {
        super(PSFBlockEntities.AIR_SEPARATOR.get(), position, state);
    }

    public static void serverTick(Level level, BlockPos position, BlockState state, AirSeparatorBlockEntity separator) {
        List<AirSeparatorBlockEntity> stack = separator.connectedStack();
        separator.updatePartState(stack);
        if (stack.isEmpty() || stack.get(0) != separator) return;

        int capacity = stack.size() * TANK_CAPACITY;
        int inputAmount = total(stack, Tank.INPUT);
        int oxygenAmount = total(stack, Tank.OXYGEN);
        int nitrogenAmount = total(stack, Tank.NITROGEN);

        switch (separator.mode) {
            case FILLING -> {
                if (inputAmount >= capacity) separator.mode = Mode.DISTILLING;
            }
            case DISTILLING -> {
                if (oxygenAmount >= capacity || nitrogenAmount >= capacity) {
                    separator.mode = Mode.DRAINING;
                    break;
                }
                int amount = DISTILL_PER_TICK * stack.size();
                int available = Math.min(amount, inputAmount);
                if (available <= 0) {
                    separator.flushRemainders(stack);
                    separator.mode = Mode.FILLING;
                    break;
                }

                double oxygenExact = available * OXYGEN_RATIO + separator.oxygenRemainder;
                double nitrogenExact = available * NITROGEN_RATIO + separator.nitrogenRemainder;
                int oxygenOut = (int) Math.floor(oxygenExact);
                int nitrogenOut = (int) Math.floor(nitrogenExact);

                try (Transaction transaction = Transaction.openRoot()) {
                    if (!extractAcross(stack, Tank.INPUT, available, transaction)) break;
                    if (!insertAcross(stack, Tank.OXYGEN, PSFFluids.LIQUID_OXYGEN.get(), oxygenOut, transaction)) {
                        separator.mode = Mode.DRAINING;
                        break;
                    }
                    if (!insertAcross(stack, Tank.NITROGEN, PSFFluids.LIQUID_NITROGEN.get(), nitrogenOut, transaction)) {
                        separator.mode = Mode.DRAINING;
                        break;
                    }
                    transaction.commit();
                    separator.oxygenRemainder = oxygenExact - oxygenOut;
                    separator.nitrogenRemainder = nitrogenExact - nitrogenOut;
                    separator.setChanged();
                }
                if (total(stack, Tank.INPUT) <= 0) {
                    separator.flushRemainders(stack);
                    separator.mode = Mode.FILLING;
                }
            }
            case DRAINING -> {
                if (capacity - oxygenAmount >= 100 && capacity - nitrogenAmount >= 100) {
                    separator.mode = Mode.FILLING;
                }
            }
        }
        separator.setChanged();
    }

    private void flushRemainders(List<AirSeparatorBlockEntity> stack) {
        int oxygenWhole = (int) Math.round(oxygenRemainder);
        int nitrogenWhole = (int) Math.round(nitrogenRemainder);
        if (oxygenWhole > 0 && insertAcross(stack, Tank.OXYGEN, PSFFluids.LIQUID_OXYGEN.get(), oxygenWhole, null)) oxygenRemainder = 0;
        if (nitrogenWhole > 0 && insertAcross(stack, Tank.NITROGEN, PSFFluids.LIQUID_NITROGEN.get(), nitrogenWhole, null)) nitrogenRemainder = 0;
    }

    private void updatePartState(List<AirSeparatorBlockEntity> stack) {
        boolean above = level.getBlockEntity(worldPosition.above()) instanceof AirSeparatorBlockEntity;
        boolean below = level.getBlockEntity(worldPosition.below()) instanceof AirSeparatorBlockEntity;
        AirSeparatorPart part = above && below ? AirSeparatorPart.BOTH
                : above ? AirSeparatorPart.BOTTOM : below ? AirSeparatorPart.TOP : AirSeparatorPart.NONE;
        BlockState state = getBlockState();
        if (state.getValue(BlockAirSeparator.PART) != part) {
            level.setBlockAndUpdate(worldPosition, state.setValue(BlockAirSeparator.PART, part));
        }
    }

    private List<AirSeparatorBlockEntity> connectedStack() {
        List<AirSeparatorBlockEntity> result = new ArrayList<>();
        BlockPos cursor = worldPosition;
        while (level.getBlockEntity(cursor.below()) instanceof AirSeparatorBlockEntity) cursor = cursor.below();
        while (level.getBlockEntity(cursor) instanceof AirSeparatorBlockEntity current) {
            result.add(current);
            cursor = cursor.above();
        }
        return result;
    }

    private static int total(List<AirSeparatorBlockEntity> stack, Tank tank) {
        int sum = 0;
        for (AirSeparatorBlockEntity part : stack) {
            sum += switch (tank) {
                case INPUT -> part.input.getAmountAsInt(0);
                case OXYGEN -> part.oxygen.getAmountAsInt(0);
                case NITROGEN -> part.nitrogen.getAmountAsInt(0);
            };
        }
        return sum;
    }

    private static boolean extractAcross(List<AirSeparatorBlockEntity> stack, Tank tank, int amount, Transaction transaction) {
        int remaining = amount;
        for (AirSeparatorBlockEntity part : stack) {
            if (remaining <= 0) break;
            FluidStacksResourceHandler handler = tank == Tank.INPUT ? part.input : tank == Tank.OXYGEN ? part.oxygen : part.nitrogen;
            var resource = switch (tank) {
                case INPUT -> FluidResource.of(PSFFluids.COMPRESSED_AIR.get());
                case OXYGEN -> FluidResource.of(PSFFluids.LIQUID_OXYGEN.get());
                case NITROGEN -> FluidResource.of(PSFFluids.LIQUID_NITROGEN.get());
            };
            int moved = handler.extract(0, resource, remaining, transaction);
            remaining -= moved;
        }
        return remaining == 0;
    }

    private static boolean insertAcross(List<AirSeparatorBlockEntity> stack, Tank tank,
                                        net.minecraft.world.level.material.Fluid fluid, int amount,
                                        Transaction parent) {
        if (amount <= 0) return true;
        if (parent == null) {
            try (Transaction transaction = Transaction.openRoot()) {
                boolean result = insertAcross(stack, tank, fluid, amount, transaction);
                if (result) transaction.commit();
                return result;
            }
        }
        int remaining = amount;
        FluidResource resource = FluidResource.of(fluid);
        for (AirSeparatorBlockEntity part : stack) {
            if (remaining <= 0) break;
            FluidStacksResourceHandler handler = tank == Tank.INPUT ? part.input : tank == Tank.OXYGEN ? part.oxygen : part.nitrogen;
            int moved = handler.insert(0, resource, remaining, parent);
            remaining -= moved;
        }
        return remaining == 0;
    }

    private enum Tank { INPUT, OXYGEN, NITROGEN }

    public int inputAmount() { return total(connectedStack(), Tank.INPUT); }
    public int oxygenAmount() { return total(connectedStack(), Tank.OXYGEN); }
    public int nitrogenAmount() { return total(connectedStack(), Tank.NITROGEN); }
    public int combinedCapacity() { return connectedStack().size() * TANK_CAPACITY; }
    public boolean isActive() { return !connectedStack().isEmpty() && connectedStack().get(0).mode == Mode.DISTILLING; }

    public ResourceHandler<FluidResource> fluidHandler(Direction side) {
        List<AirSeparatorBlockEntity> stack = connectedStack();
        if (stack.isEmpty()) return null;
        AirSeparatorBlockEntity master = stack.get(0);
        if (side != null && master.mode == Mode.DISTILLING) return null;

        if (side == null) {
            List<ResourceHandler<FluidResource>> all = new ArrayList<>();
            for (AirSeparatorBlockEntity part : stack) {
                all.add(part.input);
                all.add(part.oxygen);
                all.add(part.nitrogen);
            }
            return new CombinedResourceHandler<>(all);
        }
        if (side.getAxis().isVertical()) {
            return new CombinedResourceHandler<>(stack.stream().map(part -> (ResourceHandler<FluidResource>) part.input).toList());
        }
        Direction facing = getBlockState().getValue(BlockAirSeparator.FACING);
        if (side == facing.getClockWise()) {
            return new CombinedResourceHandler<>(stack.stream().map(part -> (ResourceHandler<FluidResource>) part.nitrogen).toList());
        }
        if (side == facing.getCounterClockWise()) {
            return new CombinedResourceHandler<>(stack.stream().map(part -> (ResourceHandler<FluidResource>) part.oxygen).toList());
        }
        return null;
    }

    @Override protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        input.serialize(output.child("input"));
        oxygen.serialize(output.child("oxygen"));
        nitrogen.serialize(output.child("nitrogen"));
        output.putString("mode", mode.name());
        output.putDouble("oxygen_remainder", oxygenRemainder);
        output.putDouble("nitrogen_remainder", nitrogenRemainder);
    }

    @Override protected void loadAdditional(ValueInput inputTag) {
        super.loadAdditional(inputTag);
        input.deserialize(inputTag.childOrEmpty("input"));
        oxygen.deserialize(inputTag.childOrEmpty("oxygen"));
        nitrogen.deserialize(inputTag.childOrEmpty("nitrogen"));
        try { mode = Mode.valueOf(inputTag.getStringOr("mode", "FILLING")); }
        catch (IllegalArgumentException ignored) { mode = Mode.FILLING; }
        oxygenRemainder = inputTag.getDoubleOr("oxygen_remainder", 0.0);
        nitrogenRemainder = inputTag.getDoubleOr("nitrogen_remainder", 0.0);
    }
}
