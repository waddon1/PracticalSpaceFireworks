package net.gegy1000.psf.server.block.production;

import net.minecraft.util.StringRepresentable;

public enum AirSeparatorPart implements StringRepresentable {
    NONE, BOTTOM, TOP, BOTH;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
