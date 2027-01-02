package net.gegy1000.psf.server.spacecraft;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;

/**
 * Persistent flight-state and motion model ported from the original
 * EntitySpacecraft. The entity/world adapter is responsible for collision,
 * fuel transactions, spawning, and converting an ORBITING result into a
 * registered satellite.
 */
public final class SpacecraftFlightRuntime {
    public static final double BASE_AIR_RESISTANCE = 0.98D;
    public static final double GRAVITY = 1.6D;
    public static final double ORBIT_ALTITUDE = 1000.0D;

    public enum Stage {
        STATIC,
        LAUNCH,
        ORBITING,
        CRASHED
    }

    public record TickResult(Stage stage, Vec3 position, Vec3 velocity,
                             double force, double acceleration, boolean enteredOrbit) {
        public TickResult {
            Objects.requireNonNull(stage);
            Objects.requireNonNull(position);
            Objects.requireNonNull(velocity);
            if (!Double.isFinite(force) || force < 0.0D
                    || !Double.isFinite(acceleration) || acceleration < 0.0D) {
                throw new IllegalArgumentException("Invalid spacecraft flight result");
            }
        }
    }

    private Stage stage;
    private Vec3 position;
    private Vec3 velocity;
    private int launchTicks;
    private double lastForce;
    private boolean flightStarted;

    public SpacecraftFlightRuntime(Vec3 position) {
        this(Stage.STATIC, position, Vec3.ZERO, 0, 0.0D);
    }

    public SpacecraftFlightRuntime(Stage stage, Vec3 position, Vec3 velocity,
                                   int launchTicks, double lastForce) {
        this.stage = Objects.requireNonNull(stage);
        this.position = Objects.requireNonNull(position);
        this.velocity = Objects.requireNonNull(velocity);
        if (launchTicks < 0 || !Double.isFinite(lastForce) || lastForce < 0.0D) {
            throw new IllegalArgumentException("Invalid persisted flight progress");
        }
        this.launchTicks = launchTicks;
        this.lastForce = lastForce;
        this.flightStarted = stage != Stage.STATIC;
    }

    public Stage stage() { return stage; }
    public Vec3 position() { return position; }
    public Vec3 velocity() { return velocity; }
    public int launchTicks() { return launchTicks; }
    public double lastForce() { return lastForce; }
    public boolean shouldAdvanceMotion() {
        return flightStarted && stage != Stage.CRASHED && stage != Stage.ORBITING;
    }

    public boolean beginLaunch() {
        if (stage != Stage.STATIC) return false;
        stage = Stage.LAUNCH;
        flightStarted = true;
        launchTicks = 0;
        lastForce = 0.0D;
        return true;
    }

    public void stop() {
        if (stage == Stage.LAUNCH || stage == Stage.STATIC) {
            // The original entity continues coasting and falling after thrust
            // is cut; only the propulsion state changes to STATIC.
            stage = Stage.STATIC;
            lastForce = 0.0D;
        }
    }

    /**
     * Advances one server tick. During launch, the caller supplies the
     * acceleration calculated from the original thrust curve and confirmed
     * propellant consumption. No thrust is applied when fuel was unavailable.
     */
    public TickResult tick(double launchAcceleration, double appliedForce) {
        if (!Double.isFinite(launchAcceleration) || launchAcceleration < 0.0D
                || !Double.isFinite(appliedForce) || appliedForce < 0.0D) {
            throw new IllegalArgumentException("Launch force and acceleration must be finite and non-negative");
        }

        if (stage == Stage.CRASHED || stage == Stage.ORBITING || !flightStarted) {
            return snapshot(0.0D, 0.0D, false);
        }

        boolean launching = stage == Stage.LAUNCH;
        double airResistance = BASE_AIR_RESISTANCE + airResistanceCurve(position.y);
        Vec3 nextVelocity = velocity.scale(airResistance);
        nextVelocity = nextVelocity.add(0.0D, -GRAVITY / 20.0D, 0.0D);
        if (launching) {
            nextVelocity = nextVelocity.add(0.0D, launchAcceleration, 0.0D);
        }
        position = position.add(nextVelocity);
        velocity = nextVelocity;
        if (launching) {
            launchTicks++;
            lastForce = appliedForce;
        } else {
            lastForce = 0.0D;
        }

        if (launching && position.y >= ORBIT_ALTITUDE) {
            stage = Stage.ORBITING;
            return snapshot(appliedForce, launchAcceleration, true);
        }
        return snapshot(launching ? appliedForce : 0.0D,
                launching ? launchAcceleration : 0.0D, false);
    }

    /**
     * Resolves contact with the launch pad while the engines are still
     * building enough thrust to lift the craft. The world collision solver
     * clips the entity's movement, so the simulation must be brought back
     * to the actual grounded position instead of accumulating invisible
     * downward velocity inside the flight runtime.
     */
    public void resolveLaunchGroundContact(Vec3 actualPosition) {
        Objects.requireNonNull(actualPosition);
        if (stage != Stage.LAUNCH) return;
        position = actualPosition;
        velocity = new Vec3(velocity.x, 0.0D, velocity.z);
    }

    /** Marks a collision with the ground as a terminal crash. */
    public void crash() {
        stage = Stage.CRASHED;
    }

    private TickResult snapshot(double force, double acceleration, boolean enteredOrbit) {
        return new TickResult(stage, position, velocity, force, acceleration, enteredOrbit);
    }

    private static double airResistanceCurve(double y) {
        // Original LogisticGrowthCurve(1 - 0.98, 10, -0.015).
        return 0.02D / (1.0D + Math.exp(10.0D - 0.015D * y));
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("stage", stage.name());
        tag.putDouble("x", position.x);
        tag.putDouble("y", position.y);
        tag.putDouble("z", position.z);
        tag.putDouble("velocity_x", velocity.x);
        tag.putDouble("velocity_y", velocity.y);
        tag.putDouble("velocity_z", velocity.z);
        tag.putInt("launch_ticks", launchTicks);
        tag.putDouble("last_force", lastForce);
        tag.putBoolean("flight_started", flightStarted);
        return tag;
    }

    public static SpacecraftFlightRuntime load(CompoundTag tag) {
        Stage stage;
        try {
            stage = Stage.valueOf(tag.getString("stage").orElse(Stage.STATIC.name()));
        } catch (IllegalArgumentException exception) {
            stage = Stage.STATIC;
        }
        SpacecraftFlightRuntime runtime = new SpacecraftFlightRuntime(
                stage,
                new Vec3(tag.getDouble("x").orElse(0.0D),
                        tag.getDouble("y").orElse(0.0D),
                        tag.getDouble("z").orElse(0.0D)),
                new Vec3(tag.getDouble("velocity_x").orElse(0.0D),
                        tag.getDouble("velocity_y").orElse(0.0D),
                        tag.getDouble("velocity_z").orElse(0.0D)),
                Math.max(0, tag.getInt("launch_ticks").orElse(0)),
                Math.max(0.0D, tag.getDouble("last_force").orElse(0.0D))
        );
        runtime.flightStarted = tag.getBoolean("flight_started").orElse(stage != Stage.STATIC);
        return runtime;
    }
}
