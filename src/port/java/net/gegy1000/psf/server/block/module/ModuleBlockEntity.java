package net.gegy1000.psf.server.block.module;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Shared persisted identity for legacy PSF modules. Per-module configuration
 * and runtime capabilities are ported in later module-specific steps.
 */
public final class ModuleBlockEntity extends BlockEntity {
    private String moduleId;

    public ModuleBlockEntity(BlockEntityType<?> type, BlockPos position, BlockState state) {
        super(type, position, state);
        this.moduleId = blockId(state);
    }

    public String moduleId() {
        return moduleId;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("module_id", moduleId);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.moduleId = input.getStringOr("module_id", blockId(getBlockState()));
    }

    private static String blockId(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }
}
