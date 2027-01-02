package net.gegy1000.psf.server.spacecraft;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.api.module.IScannedChunk;
import net.gegy1000.psf.api.module.ITerrainScan;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.Level;
import net.gegy1000.psf.server.block.module.BlockLaser;
import net.gegy1000.psf.server.init.PSFBlocks;
import net.gegy1000.psf.server.network.LaserBeamPayload;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Collection;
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
                    Codec.DOUBLE.optionalFieldOf("orbit_x", 0.0D).forGetter(CraftRecord::orbitX),
                    Codec.DOUBLE.optionalFieldOf("orbit_y", 1000.0D).forGetter(CraftRecord::orbitY),
                    Codec.DOUBLE.optionalFieldOf("orbit_z", 0.0D).forGetter(CraftRecord::orbitZ),
                    Codec.FLOAT.optionalFieldOf("orbit_yaw", 180.0F).forGetter(CraftRecord::yaw),
                    Codec.FLOAT.optionalFieldOf("orbit_pitch", 0.0F).forGetter(CraftRecord::pitch),
                    Codec.DOUBLE.optionalFieldOf("dry_mass", 1.0D).forGetter(CraftRecord::dryMass),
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
    // Live entity references are intentionally represented by UUIDs and kept transiently;
    // entity lists are rebuilt by the detector after a server restart.
    private final Map<String, Map<BlockPos, List<UUID>>> detectedEntities = new HashMap<>();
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
    public void add(UUID id, String name, BlockPos anchor,
                    Vec3 orbitPosition, SpacecraftSnapshot snapshot) {
        add(id, name, anchor, orbitPosition, 180.0F, 0.0F, 1.0D, snapshot);
    }

    /** Backward-compatible registration for callers that already supply orientation. */
    public void add(UUID id, String name, BlockPos anchor, Vec3 orbitPosition,
                    float yaw, float pitch, SpacecraftSnapshot snapshot) {
        add(id, name, anchor, orbitPosition, yaw, pitch, 1.0D, snapshot);
    }

    /** Adds a spacecraft with its final flight orientation and dry mass. */
    public void add(UUID id, String name, BlockPos anchor, Vec3 orbitPosition,
                    float yaw, float pitch, double dryMass, SpacecraftSnapshot snapshot) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(anchor, "anchor");
        Objects.requireNonNull(orbitPosition, "orbitPosition");
        Objects.requireNonNull(snapshot, "snapshot");
        if (!Double.isFinite(orbitPosition.x) || !Double.isFinite(orbitPosition.y)
                || !Double.isFinite(orbitPosition.z) || !Float.isFinite(yaw) || !Float.isFinite(pitch)
                || !Double.isFinite(dryMass) || dryMass <= 0.0D) {
            throw new IllegalArgumentException("Orbit position, orientation and dry mass must be finite and valid");
        }
        if (snapshot.size() == 0) {
            throw new IllegalArgumentException("Cannot register an empty spacecraft");
        }

        String key = id.toString();
        if (crafts.containsKey(key)) {
            throw new IllegalStateException("Spacecraft is already registered: " + key);
        }

        crafts.put(key, new CraftRecord(key, name,
                anchor.getX(), anchor.getY(), anchor.getZ(),
                orbitPosition.x, orbitPosition.y, orbitPosition.z, yaw, pitch, dryMass, snapshot.save()));
        malformedCrafts.remove(key);
        setDirty();
    }

    /**
     * Backward-compatible registration for callers that predate orbital
     * coordinates. New launches should supply the actual flight position.
     */
    public void add(UUID id, String name, BlockPos anchor, SpacecraftSnapshot snapshot) {
        add(id, name, anchor, new Vec3(anchor.getX() + 0.5D, 1000.0D, anchor.getZ() + 0.5D), snapshot);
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

    /** Renames a registered spacecraft and persists the updated directory entry. */
    public boolean rename(UUID id, String requestedName) {
        Objects.requireNonNull(id, "id");
        if (requestedName == null) return false;
        String name = requestedName.strip();
        if (name.isEmpty() || name.length() > 32 || name.codePoints().anyMatch(Character::isISOControl)) {
            return false;
        }
        String key = id.toString();
        CraftRecord record = crafts.get(key);
        if (record == null) return false;
        crafts.put(key, record.withName(name));
        setDirty();
        return true;
    }

    public int size() {
        return crafts.size();
    }

    /** Returns the saved settings for custom entity detectors on a spacecraft. */
    public List<EntityDetectorInfo> customEntityDetectors(ServerLevel level, UUID craftId) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(craftId, "craftId");
        CraftRecord record = crafts.get(craftId.toString());
        if (record == null || malformedCrafts.contains(record.id())) return List.of();
        final SpacecraftSnapshot snapshot;
        try {
            snapshot = SpacecraftSnapshot.load(record.snapshot(), level.registryAccess());
        } catch (RuntimeException exception) {
            malformedCrafts.add(record.id());
            PracticalSpaceFireworks.LOGGER.error("Cannot inspect custom entity detectors on spacecraft {}", record.id(), exception);
            return List.of();
        }
        List<EntityDetectorInfo> result = new ArrayList<>();
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            if (!part.state().is(PSFBlocks.ENTITY_DETECTOR_CUSTOM.get())) continue;
            CompoundTag data = part.blockEntityData();
            int range = data == null ? 5 : Math.clamp(data.getIntOr("psf_entity_detector_range", 5), 1, 16);
            boolean enabled = data == null || data.getBooleanOr("psf_entity_detector_enabled", true);
            result.add(new EntityDetectorInfo(part.relativePosition(), range, enabled));
        }
        return List.copyOf(result);
    }

    /** Persists settings for one custom detector in the detached spacecraft snapshot. */
    public boolean setCustomEntityDetectorSettings(ServerLevel level, UUID craftId,
                                                    BlockPos relativePosition, int range, boolean enabled) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(craftId, "craftId");
        Objects.requireNonNull(relativePosition, "relativePosition");
        CraftRecord record = crafts.get(craftId.toString());
        if (record == null || malformedCrafts.contains(record.id())) return false;
        final SpacecraftSnapshot snapshot;
        try {
            snapshot = SpacecraftSnapshot.load(record.snapshot(), level.registryAccess());
        } catch (RuntimeException exception) {
            malformedCrafts.add(record.id());
            PracticalSpaceFireworks.LOGGER.error("Cannot configure custom entity detector on spacecraft {}", record.id(), exception);
            return false;
        }
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            if (!part.relativePosition().equals(relativePosition)
                    || !part.state().is(PSFBlocks.ENTITY_DETECTOR_CUSTOM.get())) continue;
            CompoundTag data = part.blockEntityData();
            if (data == null) data = new CompoundTag();
            data.putInt("psf_entity_detector_range", Math.clamp(range, 1, 16));
            data.putBoolean("psf_entity_detector_enabled", enabled);
            SpacecraftSnapshot updated = snapshot.withBlockEntityData(Map.of(relativePosition, data));
            crafts.put(record.id(), record.withSnapshot(updated.save()));
            setDirty();
            return true;
        }
        return false;
    }

    public record EntityDetectorInfo(BlockPos relativePosition, int range, boolean enabled) {
        public EntityDetectorInfo {
            relativePosition = Objects.requireNonNull(relativePosition).immutable();
            range = Math.clamp(range, 1, 16);
        }
    }

    /** Returns the latest persisted weather readings for every weather scanner. */
    public List<WeatherScanInfo> weatherScans(ServerLevel level, UUID craftId) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(craftId, "craftId");
        CraftRecord record = crafts.get(craftId.toString());
        if (record == null || malformedCrafts.contains(record.id())) return List.of();
        final SpacecraftSnapshot snapshot;
        try {
            snapshot = SpacecraftSnapshot.load(record.snapshot(), level.registryAccess());
        } catch (RuntimeException exception) {
            malformedCrafts.add(record.id());
            PracticalSpaceFireworks.LOGGER.error("Cannot inspect weather scans on spacecraft {}", record.id(), exception);
            return List.of();
        }
        List<WeatherScanInfo> result = new ArrayList<>();
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            if (!part.state().is(PSFBlocks.WEATHER_SCANNER.get()) || part.blockEntityData() == null
                    || !WeatherScanData.hasScan(part.blockEntityData())) continue;
            CompoundTag scan = WeatherScanData.read(part.blockEntityData());
            result.add(new WeatherScanInfo(part.relativePosition(),
                    scan.getIntOr("clear_weather_time", 0),
                    scan.getIntOr("rain_time", 0),
                    scan.getIntOr("thunder_time", 0)));
        }
        return List.copyOf(result);
    }

    /** Weather timers captured by a single orbital weather scanner. */
    public record WeatherScanInfo(BlockPos relativePosition, int clearWeatherTime,
                                  int rainTime, int thunderTime) {
        public WeatherScanInfo {
            relativePosition = Objects.requireNonNull(relativePosition).immutable();
        }
    }

    /**
     * Returns saved terrain surveys for all scanner modules on a spacecraft.
     * The returned views are detached from the mutable save record.
     */
    public List<TerrainScanInfo> terrainScans(ServerLevel level, UUID craftId) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(craftId, "craftId");
        CraftRecord record = crafts.get(craftId.toString());
        if (record == null || malformedCrafts.contains(record.id())) return List.of();

        final SpacecraftSnapshot snapshot;
        try {
            snapshot = SpacecraftSnapshot.load(record.snapshot(), level.registryAccess());
        } catch (RuntimeException exception) {
            malformedCrafts.add(record.id());
            PracticalSpaceFireworks.LOGGER.error(
                    "Cannot inspect terrain scans on malformed spacecraft {}", record.id(), exception);
            return List.of();
        }

        List<TerrainScanInfo> result = new ArrayList<>();
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            if (!part.state().is(PSFBlocks.TERRAIN_SCANNER.get())
                    || part.blockEntityData() == null) continue;
            CompoundTag moduleData = part.blockEntityData();
            if (!TerrainScanData.hasScan(moduleData)) continue;
            CompoundTag scan = TerrainScanData.readFromBlockEntity(moduleData);
            result.add(new TerrainScanInfo(part.relativePosition(),
                    TerrainScanData.getMinHeight(scan),
                    TerrainScanData.getMaxHeight(scan),
                    scan));
        }
        return List.copyOf(result);
    }

    /** Read-only view of a terrain scanner's latest saved survey. */
    public record TerrainScanInfo(BlockPos relativePosition, int minHeight, int maxHeight,
                                  CompoundTag scanData) implements ITerrainScan {
        public TerrainScanInfo {
            relativePosition = Objects.requireNonNull(relativePosition).immutable();
            scanData = Objects.requireNonNull(scanData).copy();
        }

        @Override
        public CompoundTag scanData() {
            return scanData.copy();
        }

        @Override
        public MapColor getMapColor(int x, int y, int z) {
            return TerrainScanData.getMapColorRelative(scanData, x, y, z);
        }

        /** Looks up a sample using absolute world coordinates. */
        public MapColor getMapColorAtWorld(int worldX, int y, int worldZ) {
            return TerrainScanData.getMapColor(scanData, worldX, y, worldZ);
        }

        @Override
        public List<IScannedChunk> getChunks() {
            return TerrainScanData.getChunks(scanData);
        }

        @Override
        public int getOriginChunkX() {
            return scanData.getIntOr("origin_chunk_x", 0);
        }

        @Override
        public int getOriginChunkZ() {
            return scanData.getIntOr("origin_chunk_z", 0);
        }

        @Override
        public int getMinHeight() {
            return minHeight;
        }

        @Override
        public int getMaxHeight() {
            return maxHeight;
        }
    }

    /**
     * Returns the installed master laser modules and their persisted operating
     * state for a registered spacecraft. The relative positions are the stable
     * identifiers used by remote-control requests.
     */
    public List<LaserInfo> lasers(ServerLevel level, UUID craftId) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(craftId, "craftId");
        CraftRecord record = crafts.get(craftId.toString());
        if (record == null || malformedCrafts.contains(record.id())) return List.of();

        final SpacecraftSnapshot snapshot;
        try {
            snapshot = SpacecraftSnapshot.load(record.snapshot(), level.registryAccess());
        } catch (RuntimeException exception) {
            malformedCrafts.add(record.id());
            PracticalSpaceFireworks.LOGGER.error("Cannot inspect lasers on malformed spacecraft {}", record.id(), exception);
            return List.of();
        }

        List<LaserInfo> result = new ArrayList<>();
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            if (!part.state().is(PSFBlocks.LASER.get())
                    || part.state().getValue(BlockLaser.DUMMY)
                    || part.blockEntityData() == null) continue;
            CompoundTag runtimeTag = part.blockEntityData().getCompound("psf_laser")
                    .orElseGet(CompoundTag::new);
            SpaceLaserRuntime runtime = SpaceLaserRuntime.load(runtimeTag);
            result.add(new LaserInfo(part.relativePosition(), runtime.strength(),
                    runtime.target(), runtime.storedCharge(), runtime.strength().requiredEnergy(),
                    runtime.fireTicks(), runtime.isActive()));
        }
        return List.copyOf(result);
    }

    /** Read-only laser state exposed to the remote-control interface. */
    public record LaserInfo(BlockPos relativePosition, SpaceLaserRuntime.Strength strength,
                            BlockPos target, int storedCharge, int requiredEnergy,
                            int fireTicks, boolean active) {
        public LaserInfo {
            relativePosition = Objects.requireNonNull(relativePosition).immutable();
            Objects.requireNonNull(strength);
            target = target == null ? null : target.immutable();
        }
    }

    /**
     * Activates a laser mounted at a relative spacecraft position against a
     * world-space target. The request is accepted only for a registered craft
     * and a master laser module contained in its immutable snapshot.
     */
    public boolean activateLaser(ServerLevel level, UUID craftId,
                                 BlockPos relativeLaserPosition, BlockPos target) {
        Objects.requireNonNull(level);
        Objects.requireNonNull(craftId);
        Objects.requireNonNull(relativeLaserPosition);
        Objects.requireNonNull(target);
        CraftRecord record = crafts.get(craftId.toString());
        if (record == null || malformedCrafts.contains(record.id())) return false;

        SpacecraftSnapshot snapshot;
        try {
            snapshot = SpacecraftSnapshot.load(record.snapshot(), level.registryAccess());
        } catch (RuntimeException exception) {
            malformedCrafts.add(record.id());
            PracticalSpaceFireworks.LOGGER.error("Cannot activate laser on malformed spacecraft {}", record.id(), exception);
            return false;
        }

        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            if (!part.relativePosition().equals(relativeLaserPosition)
                    || !part.state().is(PSFBlocks.LASER.get())
                    || part.state().getValue(BlockLaser.DUMMY)
                    || part.blockEntityData() == null) continue;

            CompoundTag data = part.blockEntityData();
            CompoundTag runtimeTag = data.getCompound("psf_laser")
                    .map(CompoundTag::copy).orElseGet(CompoundTag::new);
            SpaceLaserRuntime runtime = SpaceLaserRuntime.load(runtimeTag);
            BlockPos craftBlock = BlockPos.containing(record.orbitX(), record.orbitY(), record.orbitZ());
            BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, craftBlock);
            // Reject an out-of-range request without disturbing an existing shot.
            if (surface.distSqr(target) > SpaceLaserRuntime.MAX_TARGET_DISTANCE_SQUARED) {
                return false;
            }
            Vec3 emitterPosition = laserEmitterPosition(record, snapshot, part);
            for (SpaceLaserRuntime.Event event : runtime.activate(surface, target)) {
                if (event instanceof SpaceLaserRuntime.BeamEvent beam) {
                    PacketDistributor.sendToPlayersInDimension(level,
                            new LaserBeamPayload(UUID.fromString(record.id()),
                                    part.relativePosition(), emitterPosition, beam.target(), runtime.strength(), beam.state()));
                }
            }
            data.put("psf_laser", runtime.save());
            SpacecraftSnapshot updated = snapshot.withBlockEntityData(Map.of(part.relativePosition(), data));
            crafts.put(record.id(), record.withSnapshot(updated.save()));
            setDirty();
            return runtime.isActive();
        }
        return false;
    }

    /**
     * Changes the configured strength of a spacecraft laser. The setting is
     * persisted immediately and applies to the current or next shot.
     */
    public boolean setLaserStrength(ServerLevel level, UUID craftId,
                                    BlockPos relativeLaserPosition,
                                    SpaceLaserRuntime.Strength strength) {
        Objects.requireNonNull(strength, "strength");
        return updateLaser(level, craftId, relativeLaserPosition, runtime -> runtime.setStrength(strength));
    }

    /**
     * Cancels a pending or firing shot, clearing its charge and delay.
     * Returns false when the craft or laser master cannot be found.
     */
    public boolean cancelLaser(ServerLevel level, UUID craftId, BlockPos relativeLaserPosition) {
        return updateLaser(level, craftId, relativeLaserPosition, SpaceLaserRuntime::cancel);
    }

    private boolean updateLaser(ServerLevel level, UUID craftId, BlockPos relativeLaserPosition,
                                java.util.function.Consumer<SpaceLaserRuntime> update) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(craftId, "craftId");
        Objects.requireNonNull(relativeLaserPosition, "relativeLaserPosition");
        Objects.requireNonNull(update, "update");
        CraftRecord record = crafts.get(craftId.toString());
        if (record == null || malformedCrafts.contains(record.id())) return false;

        final SpacecraftSnapshot snapshot;
        try {
            snapshot = SpacecraftSnapshot.load(record.snapshot(), level.registryAccess());
        } catch (RuntimeException exception) {
            malformedCrafts.add(record.id());
            PracticalSpaceFireworks.LOGGER.error("Cannot update laser on malformed spacecraft {}", record.id(), exception);
            return false;
        }

        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            if (!part.relativePosition().equals(relativeLaserPosition)
                    || !part.state().is(PSFBlocks.LASER.get())
                    || part.state().getValue(BlockLaser.DUMMY)
                    || part.blockEntityData() == null) continue;

            CompoundTag data = part.blockEntityData();
            CompoundTag runtimeTag = data.getCompound("psf_laser")
                    .map(CompoundTag::copy).orElseGet(CompoundTag::new);
            SpaceLaserRuntime runtime = SpaceLaserRuntime.load(runtimeTag);
            update.accept(runtime);
            data.put("psf_laser", runtime.save());
            SpacecraftSnapshot updated = snapshot.withBlockEntityData(Map.of(part.relativePosition(), data));
            crafts.put(record.id(), record.withSnapshot(updated.save()));
            setDirty();
            return true;
        }
        return false;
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
            SpacecraftSnapshot updated = generation.snapshot();
            Map<BlockPos, CompoundTag> laserUpdates = new LinkedHashMap<>();

            for (SpacecraftSnapshot.Part part : updated.parts()) {
                if (!part.state().is(PSFBlocks.LASER.get())
                        || part.state().getValue(BlockLaser.DUMMY)
                        || part.blockEntityData() == null) continue;

                CompoundTag blockEntityData = part.blockEntityData();
                CompoundTag runtimeTag = blockEntityData.getCompound("psf_laser")
                        .map(CompoundTag::copy).orElseGet(CompoundTag::new);
                SpaceLaserRuntime runtime = SpaceLaserRuntime.load(runtimeTag);
                if (!runtime.isActive()) continue;

                int energyExtracted = 0;
                int requested = runtime.energyNeededThisTick();
                if (requested > 0) {
                    SpacecraftPower.SnapshotEnergy extraction =
                            SpacecraftPower.extractFromBatteries(updated, level.registryAccess(), requested);
                    updated = extraction.snapshot();
                    energyExtracted = extraction.energyExtracted();
                }

                BlockPos target = runtime.target();
                BlockPos landing = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, target);
                for (SpaceLaserRuntime.Event event : runtime.tick(energyExtracted, landing, level.getRandom())) {
                    if (event instanceof SpaceLaserRuntime.BeamEvent beam) {
                        PacketDistributor.sendToPlayersInDimension(level,
                                new LaserBeamPayload(UUID.fromString(record.id()),
                                        part.relativePosition(),
                                        laserEmitterPosition(record, updated, part),
                                        beam.target(), runtime.strength(), beam.state()));
                    } else if (event instanceof SpaceLaserRuntime.ExplosionEvent explosion) {
                        BlockPos position = explosion.position();
                        level.explode(null, position.getX() + 0.5D, position.getY(),
                                position.getZ() + 0.5D, explosion.strength(), Level.ExplosionInteraction.TNT);
                    }
                }
                blockEntityData.put("psf_laser", runtime.save());
                laserUpdates.put(part.relativePosition(), blockEntityData);
            }

            if (!laserUpdates.isEmpty()) {
                updated = updated.withBlockEntityData(laserUpdates);
            }

            SpacecraftSnapshot moduleUpdated = tickEntityModules(level, record, updated);
            if (moduleUpdated != updated) {
                updated = moduleUpdated;
                changed = true;
            }
            if (generation.energyAccepted() > 0 || !laserUpdates.isEmpty()) {
                crafts.put(record.id(), record.withSnapshot(updated.save()));
                changed = true;
            }
        }

        if (changed) setDirty();
    }

    /**
     * Runs the original satellite entity detector and marker schedules against
     * the detached craft snapshot. Detector results are transient UUID lists,
     * matching the legacy entity-list capability without retaining entities.
     */
    private SpacecraftSnapshot tickEntityModules(ServerLevel level, CraftRecord record,
                                                  SpacecraftSnapshot snapshot) {
        String craftId = record.id();
        Map<BlockPos, List<UUID>> craftDetections =
                detectedEntities.computeIfAbsent(craftId, ignored -> new HashMap<>());
        long gameTime = level.getGameTime();
        SpacecraftSnapshot updated = snapshot;

        Set<BlockPos> activeDetectorPositions = new HashSet<>();
        for (SpacecraftSnapshot.Part part : updated.parts()) {
            int range = entityDetectorRange(part.state(), part.blockEntityData());
            if (range < 0) continue;

            BlockPos modulePosition = part.relativePosition();
            activeDetectorPositions.add(modulePosition);
            CompoundTag moduleData = part.blockEntityData();
            if (moduleData != null && !moduleData.getBooleanOr("psf_entity_detector_enabled", true)) {
                craftDetections.put(modulePosition, List.of());
                continue;
            }
            if (Math.floorMod(gameTime, 200L) != 0L) continue;

            SpacecraftPower.SnapshotEnergy energy = SpacecraftPower.extractExactFromBatteries(
                    updated, level.registryAccess(), 6_000);
            if (energy.energyExtracted() != 6_000) {
                craftDetections.put(modulePosition, List.of());
                continue;
            }
            updated = energy.snapshot();

            int satelliteChunkX = BlockPos.containing(record.orbitX(), record.orbitY(), record.orbitZ()).getX() >> 4;
            int satelliteChunkZ = BlockPos.containing(record.orbitX(), record.orbitY(), record.orbitZ()).getZ() >> 4;
            int minX = (satelliteChunkX - range) * 16;
            int maxX = (satelliteChunkX + range + 1) * 16;
            int minZ = (satelliteChunkZ - range) * 16;
            int maxZ = (satelliteChunkZ + range + 1) * 16;
            AABB scanArea = new AABB(minX, level.getMinY(), minZ, maxX, level.getMaxY(), maxZ);
            List<UUID> found = level.getEntitiesOfClass(LivingEntity.class, scanArea,
                            entity -> !(entity instanceof Player)
                                    && level.canSeeSky(entity.blockPosition())
                                    && Math.abs((entity.getBlockX() >> 4) - satelliteChunkX) <= range
                                    && Math.abs((entity.getBlockZ() >> 4) - satelliteChunkZ) <= range)
                    .stream().map(LivingEntity::getUUID).toList();
            craftDetections.put(modulePosition, found);
        }
        craftDetections.keySet().removeIf(position -> !activeDetectorPositions.contains(position));

        if (Math.floorMod(gameTime, 40L) == 0L) {
            List<UUID> candidates = craftDetections.values().stream().flatMap(Collection::stream).distinct().toList();
            for (SpacecraftSnapshot.Part part : updated.parts()) {
                if (!part.state().is(PSFBlocks.ENTITY_MARKER.get())) continue;

                for (UUID entityId : candidates) {
                    if (!(level.getEntity(entityId) instanceof LivingEntity living)
                            || living.isRemoved() || living.hasEffect(MobEffects.GLOWING)) continue;

                    SpacecraftPower.SnapshotEnergy energy = SpacecraftPower.extractExactFromBatteries(
                            updated, level.registryAccess(), 5_000);
                    if (energy.energyExtracted() != 5_000) break;

                    updated = energy.snapshot();
                    living.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, false, false));
                    break;
                }
            }
        }

        // The original weather scanner captures all three vanilla weather timers
        // immediately, then every 1,200 ticks. Failed energy extraction preserves
        // the previous reading and does not partially drain the spacecraft.
        for (SpacecraftSnapshot.Part part : updated.parts()) {
            if (!part.state().is(PSFBlocks.WEATHER_SCANNER.get())) continue;
            CompoundTag blockEntityData = part.blockEntityData();
            boolean firstScan = !WeatherScanData.hasScan(blockEntityData);
            long lastScanTick = blockEntityData == null ? Long.MIN_VALUE
                    : blockEntityData.getLongOr("psf_weather_scan_last_tick", Long.MIN_VALUE);
            if (!firstScan && gameTime - lastScanTick < 1_200L) continue;

            SpacecraftPower.SnapshotEnergy energy = SpacecraftPower.extractExactFromBatteries(
                    updated, level.registryAccess(), 288_000);
            if (energy.energyExtracted() != 288_000) continue;

            CompoundTag scanData = WeatherScanData.capture(level);
            if (blockEntityData == null) blockEntityData = new CompoundTag();
            WeatherScanData.write(blockEntityData, scanData);
            blockEntityData.putLong("psf_weather_scan_last_tick", gameTime);
            updated = energy.snapshot().withBlockEntityData(
                    Map.of(part.relativePosition(), blockEntityData));
        }

        // The original terrain scanner performs an immediate first survey and
        // then repeats every 1,200 ticks (60 seconds). A failed energy check
        // leaves both the previous scan and all batteries untouched.
        for (SpacecraftSnapshot.Part part : updated.parts()) {
            if (!part.state().is(PSFBlocks.TERRAIN_SCANNER.get()) || part.blockEntityData() == null) continue;
            CompoundTag blockEntityData = part.blockEntityData();
            boolean firstScan = !TerrainScanData.hasScan(blockEntityData);
            long lastScanTick = blockEntityData.getLongOr("psf_terrain_scan_last_tick", Long.MIN_VALUE);
            if (!firstScan && gameTime - lastScanTick < 1_200L) continue;

            BlockPos orbitPosition = BlockPos.containing(record.orbitX(), record.orbitY(), record.orbitZ());
            int originChunkX = orbitPosition.getX() >> 4;
            int originChunkZ = orbitPosition.getZ() >> 4;
            SpacecraftPower.SnapshotEnergy energy = SpacecraftPower.extractExactFromBatteries(
                    updated, level.registryAccess(), 100_000);
            if (energy.energyExtracted() != 100_000) continue;

            CompoundTag scanData;
            try {
                scanData = TerrainScanData.scan(level, originChunkX, originChunkZ);
            } catch (RuntimeException exception) {
                PracticalSpaceFireworks.LOGGER.error(
                        "Terrain scan failed for spacecraft {} at module {}",
                        record.id(), part.relativePosition(), exception);
                continue;
            }

            TerrainScanData.writeToBlockEntity(blockEntityData, scanData);
            blockEntityData.putLong("psf_terrain_scan_last_tick", gameTime);
            updated = energy.snapshot().withBlockEntityData(
                    Map.of(part.relativePosition(), blockEntityData));
        }

        return updated;
    }

    private static int entityDetectorRange(net.minecraft.world.level.block.state.BlockState state,
                                            CompoundTag moduleData) {
        if (state.is(PSFBlocks.ENTITY_DETECTOR_SIMPLE.get())) return 1;
        if (state.is(PSFBlocks.ENTITY_DETECTOR_ADVANCED.get())) return 5;
        if (state.is(PSFBlocks.ENTITY_DETECTOR_CUSTOM.get())) {
            int configured = moduleData == null ? 5 : moduleData.getIntOr("psf_entity_detector_range", 5);
            return Math.clamp(configured, 1, 16);
        }
        return -1;
    }

    /** Converts a snapshot-relative module position to its world-space block centre. */
    private static Vec3 laserEmitterPosition(CraftRecord record, SpacecraftSnapshot snapshot,
                                             SpacecraftSnapshot.Part part) {
        double width = snapshot.maximum().getX() - snapshot.minimum().getX() + 1.0D;
        double depth = snapshot.maximum().getZ() - snapshot.minimum().getZ() + 1.0D;
        return new Vec3(
                record.orbitX() + part.relativePosition().getX() - width / 2.0D + 0.5D,
                record.orbitY() + part.relativePosition().getY() + 1.0D,
                record.orbitZ() + part.relativePosition().getZ() - depth / 2.0D + 0.5D);
    }

    /**
     * Minecraft's day clock is normalised to the same 0..1 range used by the
     * original solar-panel response curve, including its quarter-day offset.
     */
    private static double celestialAngle(ServerLevel level) {
        long dayTime = Math.floorMod(level.getDefaultClockTime(), 24_000L);
        double angle = dayTime / 24_000.0D - 0.25D;
        if (angle < 0.0D) angle += 1.0D;
        if (angle > 1.0D) angle -= 1.0D;

        // Port of the vanilla celestial-angle easing used by the legacy
        // World#getCelestialAngle(0) call in ModuleSolarPanel.
        double eased = 1.0D - (Math.cos(angle * Math.PI) + 1.0D) / 2.0D;
        return angle + (eased - angle) / 3.0D;
    }

    public record CraftInfo(UUID id, String name, BlockPos anchor,
                            Vec3 orbitPosition, float yaw, float pitch, double dryMass, CompoundTag snapshot) {
        public CraftInfo {
            Objects.requireNonNull(id);
            Objects.requireNonNull(name);
            Objects.requireNonNull(orbitPosition);
            anchor = anchor.immutable();
            snapshot = snapshot.copy();
        }

        @Override
        public CompoundTag snapshot() {
            return snapshot.copy();
        }
    }

    private record CraftRecord(String id, String name, int anchorX, int anchorY, int anchorZ,
                               double orbitX, double orbitY, double orbitZ,
                               float yaw, float pitch, double dryMass, CompoundTag snapshot) {
        private CraftRecord {
            Objects.requireNonNull(id);
            Objects.requireNonNull(name);
            if (!Double.isFinite(orbitX) || !Double.isFinite(orbitY) || !Double.isFinite(orbitZ)
                    || !Float.isFinite(yaw) || !Float.isFinite(pitch)
                    || !Double.isFinite(dryMass) || dryMass <= 0.0D) {
                throw new IllegalArgumentException("Invalid saved orbit position or orientation");
            }
            snapshot = snapshot.copy();
        }

        @Override
        public CompoundTag snapshot() {
            return snapshot.copy();
        }

        private CraftRecord withName(String updatedName) {
            return new CraftRecord(id, updatedName, anchorX, anchorY, anchorZ,
                    orbitX, orbitY, orbitZ, yaw, pitch, dryMass, snapshot);
        }

        private CraftRecord withSnapshot(CompoundTag updatedSnapshot) {
            return new CraftRecord(id, name, anchorX, anchorY, anchorZ,
                    orbitX, orbitY, orbitZ, yaw, pitch, dryMass, updatedSnapshot);
        }

        private CraftInfo toInfo() {
            return new CraftInfo(UUID.fromString(id), name,
                    new BlockPos(anchorX, anchorY, anchorZ),
                    new Vec3(orbitX, orbitY, orbitZ), yaw, pitch, dryMass, snapshot);
        }
    }
}
