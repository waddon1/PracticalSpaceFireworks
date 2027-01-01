package net.gegy1000.psf.server.spacecraft;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.gegy1000.psf.PracticalSpaceFireworks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;

/**
 * Dimension-scoped persistent registry for detached, orbiting spacecraft.
 *
 * <p>The saved record owns the entire spacecraft snapshot, including module
 * block-entity metadata. This means spacecraft survive world unloads without
 * keeping construction-world chunks or block entities alive.</p>
 */
public final class OrbitingSpacecraftData extends SavedData {
    private static final Codec<CraftRecord> CRAFT_CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.STRING.fieldOf("id").forGetter(CraftRecord::id),
                    Codec.STRING.fieldOf("name").forGetter(CraftRecord::name),
                    Codec.INT.fieldOf("anchor_x").forGetter(CraftRecord::anchorX),
                    Codec.INT.fieldOf("anchor_y").forGetter(CraftRecord::anchorY),
                    Codec.INT.fieldOf("anchor_z").forGetter(CraftRecord::anchorZ),
                    CompoundTag.CODEC.fieldOf("snapshot").forGetter(CraftRecord::snapshot)
            ).apply(instance, CraftRecord::new));

    public static final Codec<OrbitingSpacecraftData> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    CRAFT_CODEC.listOf().optionalFieldOf("crafts", List.of())
                            .forGetter(data -> List.copyOf(data.crafts.values()))
            ).apply(instance, OrbitingSpacecraftData::new));

    public static final SavedDataType<OrbitingSpacecraftData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, "orbiting_spacecraft"),
            OrbitingSpacecraftData::new,
            CODEC
    );

    private final Map<String, CraftRecord> crafts = new LinkedHashMap<>();
    private final Set<String> malformedCrafts = new HashSet<>();

    public OrbitingSpacecraftData() {
    }

    private OrbitingSpacecraftData(List<CraftRecord> records) {
        for (CraftRecord record : records) {
            // Ignore duplicate UUID records in damaged or hand-edited save data.
            crafts.putIfAbsent(record.id(), record);
        }
    }

    public static OrbitingSpacecraftData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    /**
     * Adds a spacecraft after its launch transaction has committed. The
     * snapshot is copied into the save record so later mutations cannot alter
     * the caller's construction snapshot.
     */
    public void add(UUID id, String name, BlockPos anchor, SpacecraftSnapshot snapshot) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(anchor, "anchor");
        Objects.requireNonNull(snapshot, "snapshot");
        if (snapshot.size() == 0) {
            throw new IllegalArgumentException("Cannot register an empty spacecraft");
        }

        String key = id.toString();
        if (crafts.containsKey(key)) {
            throw new IllegalStateException("Spacecraft is already registered: " + key);
        }

        crafts.put(key, new CraftRecord(key, name,
                anchor.getX(), anchor.getY(), anchor.getZ(), snapshot.save()));
        malformedCrafts.remove(key);
        setDirty();
    }

    public boolean remove(UUID id) {
        Objects.requireNonNull(id, "id");
        String key = id.toString();
        malformedCrafts.remove(key);
        if (crafts.remove(key) == null) {
            return false;
        }
        setDirty();
        return true;
    }

    public Optional<CraftInfo> find(UUID id) {
        Objects.requireNonNull(id, "id");
        CraftRecord record = crafts.get(id.toString());
        return record == null ? Optional.empty() : Optional.of(record.toInfo());
    }

    public List<CraftInfo> crafts() {
        return crafts.values().stream().map(CraftRecord::toInfo).toList();
    }

    public int size() {
        return crafts.size();
    }

    /**
     * Advances detached spacecraft module simulation for this dimension.
     * Solar output is stored in the saved battery block-entity data; the
     * original construction-world blocks are never consulted.
     */
    public void tick(ServerLevel level) {
        if (crafts.isEmpty()) return;

        double celestialAngle = celestialAngle(level);
        boolean changed = false;
        for (CraftRecord record : List.copyOf(crafts.values())) {
            if (malformedCrafts.contains(record.id())) continue;

            final SpacecraftSnapshot snapshot;
            try {
                snapshot = SpacecraftSnapshot.load(record.snapshot(), level.registryAccess());
            } catch (RuntimeException exception) {
                malformedCrafts.add(record.id());
                PracticalSpaceFireworks.LOGGER.error(
                        "Skipping malformed saved spacecraft {} ({})",
                        record.name(), record.id(), exception);
                continue;
            }

            SpacecraftPower.SnapshotGeneration generation =
                    SpacecraftPower.generateAndStore(snapshot, level.registryAccess(), celestialAngle);
            if (generation.energyAccepted() <= 0) continue;

            crafts.put(record.id(), record.withSnapshot(generation.snapshot().save()));
            changed = true;
        }

        if (changed) {
            setDirty();
        }
    }

    /**
     * Minecraft's day clock is normalised to the same 0..1 range used by the
     * original solar-panel response curve, including its quarter-day offset.
     */
    private static double celestialAngle(ServerLevel level) {
        long dayTime = Math.floorMod(level.getLevelData().getDayTime(), 24_000L);
        double angle = dayTime / 24_000.0D - 0.25D;
        if (angle < 0.0D) angle += 1.0D;
        if (angle > 1.0D) angle -= 1.0D;

        // Port of the vanilla celestial-angle easing used by the legacy
        // World#getCelestialAngle(0) call in ModuleSolarPanel.
        double eased = 1.0D - (Math.cos(angle * Math.PI) + 1.0D) / 2.0D;
        return angle + (eased - angle) / 3.0D;
    }

    public record CraftInfo(UUID id, String name, BlockPos anchor, CompoundTag snapshot) {
        public CraftInfo {
            Objects.requireNonNull(id);
            Objects.requireNonNull(name);
            anchor = anchor.immutable();
            snapshot = snapshot.copy();
        }

        @Override
        public CompoundTag snapshot() {
            return snapshot.copy();
        }
    }

    private record CraftRecord(String id, String name, int anchorX, int anchorY, int anchorZ,
                               CompoundTag snapshot) {
        private CraftRecord {
            Objects.requireNonNull(id);
            Objects.requireNonNull(name);
            snapshot = snapshot.copy();
        }

        @Override
        public CompoundTag snapshot() {
            return snapshot.copy();
        }

        private CraftRecord withSnapshot(CompoundTag updatedSnapshot) {
            return new CraftRecord(id, name, anchorX, anchorY, anchorZ, updatedSnapshot);
        }

        private CraftInfo toInfo() {
            return new CraftInfo(UUID.fromString(id), name,
                    new BlockPos(anchorX, anchorY, anchorZ), snapshot);
        }
    }
}
