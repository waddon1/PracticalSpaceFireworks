package net.gegy1000.psf.server.spacecraft;

import net.gegy1000.psf.server.init.PSFBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Performs the first structural checks required before a spacecraft can be
 * snapshotted. This deliberately does not mutate the world or imply that a
 * structure is flight-capable; propulsion and module rules are separate stages.
 */
public final class SpacecraftAssemblyValidator {
    private SpacecraftAssemblyValidator() {}

    public static Validation validate(Level level, BlockPos controllerPosition,
                                      SpacecraftStructureScanner.Result scan) {
        if (level.isClientSide()) {
            throw new IllegalArgumentException("Spacecraft assemblies must be validated on the logical server");
        }

        List<String> errors = new ArrayList<>();
        if (!scan.isValid()) {
            errors.add("The connected structure is empty, incomplete, or exceeds scan limits.");
            return new Validation(errors);
        }

        if (!scan.positions().contains(controllerPosition)) {
            errors.add("The controller is not part of the scanned structure.");
        }

        if (!level.hasChunkAt(controllerPosition)) {
            errors.add("The controller chunk is not loaded.");
            return new Validation(errors);
        }

        if (!level.getBlockState(controllerPosition).is(PSFBlocks.CONTROLLER_SIMPLE.get())) {
            errors.add("The selected position is not a Practical Space Fireworks controller.");
        }

        int controllers = 0;
        for (BlockPos position : scan.positions()) {
            if (!level.hasChunkAt(position)) {
                errors.add("A spacecraft component is in an unloaded chunk.");
                break;
            }
            if (level.getBlockState(position).is(PSFBlocks.CONTROLLER_SIMPLE.get())) {
                controllers++;
            }
        }

        if (controllers != 1) {
            errors.add("A spacecraft assembly must contain exactly one controller; found " + controllers + ".");
        }

        return new Validation(errors);
    }

    /**
     * Performs the separate propulsion check required before an assembly can
     * enter the later launch transaction.
     */
    public static PropulsionValidation validatePropulsion(
            Level level, BlockPos controllerPosition, SpacecraftStructureScanner.Result scan) {
        Validation structure = validate(level, controllerPosition, scan);
        SpacecraftPropulsion.Result propulsion = structure.isValid()
                ? SpacecraftPropulsion.inspect(level, controllerPosition, scan)
                : SpacecraftPropulsion.Result.empty();

        List<String> errors = new ArrayList<>(structure.errors());
        if (structure.isValid() && !propulsion.hasPropulsion()) {
            errors.add("The assembly has no connected, operational thrusters.");
        }
        return new PropulsionValidation(propulsion, errors);
    }

    public record PropulsionValidation(SpacecraftPropulsion.Result propulsion, List<String> errors) {
        public PropulsionValidation {
            errors = Collections.unmodifiableList(new ArrayList<>(errors));
        }

        public boolean isValid() {
            return errors.isEmpty() && propulsion.hasPropulsion();
        }
    }

    public record Validation(List<String> errors) {
        public Validation {
            errors = Collections.unmodifiableList(new ArrayList<>(errors));
        }

        public boolean isValid() {
            return errors.isEmpty();
        }
    }
}
