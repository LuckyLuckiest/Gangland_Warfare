package org.luckyraven.gangland.gadget.car.vehicle;

import lombok.CustomLog;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.scheduler.BukkitRunnable;
import org.luckyraven.gangland.events.vehicle.CarMoveEvent;
import org.luckyraven.keystone.util.ParticleUtil;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.ExhaustSide;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.gadget.car.vehicle.packet.VehicleInputInterceptor;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.gangland.item.fuel.FuelBar;

import java.util.List;

/**
 * Tick-based movement handler for an active car. Runs every server tick (50 ms) while a player is driving.
 *
 * <p>WASD keys control movement. Input is written into {@link VehicleSession} by
 * {@link VehicleInputInterceptor} (Netty IO thread) each time the client sends a steering packet, and read here on the
 * main thread. W speeds up forward, S brakes then reverses, A/D steer, W+S triggers a burnout spin. Fuel is consumed
 * each tick if fuel is enabled.
 */
@CustomLog
public class VehicleMovementTask extends BukkitRunnable {

	/**
	 * Ticks between two debug samples of an NPC-driven car.
	 */
	private static final int NPC_DEBUG_INTERVAL = 20;

	/**
	 * A path point this close to the car (horizontally, in blocks) counts as reached.
	 */
	public static final double PATH_ARRIVE = 3.0;

	/**
	 * Blocks an NPC-driven car keeps between its rest position and the last point of its path (council C-96).
	 */
	public static final double STOP_MARGIN = 1.5;

	/**
	 * Extra blocks the corner lookahead brakes ahead of {@link #STOP_MARGIN}. The lookahead aims to be down at the cap
	 * {@link #STOP_MARGIN} (1.5) before the vertex, while the path drops the vertex at {@link #PATH_ARRIVE} (3.0) and the
	 * car turns in from there; this lead closes part of that gap, so the cap holds when the car turns in.
	 * ponytail: a fixed lead, scale it with the tick travel if a faster car turns in over the cap.
	 */
	private static final double CORNER_LEAD = 0.6;

	/**
	 * Blocks of path ahead that must run straight (within {@link #STRAIGHT_TOLERANCE}) for the car to count as lined up.
	 */
	private static final double CORNER_SPAN = 6.0;

	/**
	 * Degrees short of Npc_Corner_Angle that the branch B release still counts as turned (T-1171). Only that release uses it;
	 * the shared 'turned' flag and branch A keep the full angle. A bend of exactly Npc_Corner_Angle (a pickup truck turning
	 * 45.0 degrees) leaves the heading creeping toward the angle from inside the turn without reaching it, so a heading turned
	 * by exactly the corner angle, or within TURN_SLACK of it, counts as turned for the branch B release (review B1).
	 */
	private static final double TURN_SLACK = 1.0;

	/**
	 * Largest bearing difference in degrees at which a leg still counts as straight on.
	 */
	private static final double STRAIGHT_TOLERANCE = 10.0;

	private final VehicleSession      session;
	private final CarService          carService;
	private final GadgetPhysicsConfig physicsConfig;

	@Getter
	private double currentSpeed;
	@Getter
	private float  currentYaw;
	private int      movingTicks;
	private Location lastEventLocation;

	// the NPC corner cap, latched at the first governing tick; the release rules are in the governingCornerSpeed javadoc
	private boolean cornerLatched;
	private float   cornerLatchYaw;
	// the heading the next bend is measured from: the approach heading, reset to the current one when the latch is released at a bend
	private float   approachYaw;
	private Location sharpLegVertex;
	private Location cornerLatchPoint;

	// NPC debug sampling (t1127): the position at the end of the previous tick and of the previous sample
	private int      npcDebugTicks;
	private Location npcDebugLastTick;
	private Location npcDebugLastSample;

	public VehicleMovementTask(VehicleSession session, CarService carService, GadgetPhysicsConfig physicsConfig) {
		this.session       = session;
		this.carService    = carService;
		this.physicsConfig = physicsConfig;
		this.currentSpeed  = 0;
		this.currentYaw    = seat().getLocation().getYaw();
		this.approachYaw   = currentYaw;
	}

	/** Starts the task at {@code yaw} instead of the seat's look yaw: the heading a drawn car already shows. */
	public void seedYaw(float yaw) {
		this.currentYaw  = yaw;
		this.approachYaw = yaw;
	}

	@Override
	public void run() {
		VehicleEntity entity = session.getEntity();
		LivingEntity  body   = seat();
		Car           car    = session.getCar();

		if (checkGuards(entity, body)) return;

		boolean forward  = session.isInputForward();
		boolean backward = session.isInputBackward();
		boolean left     = session.isInputLeft();
		boolean right    = session.isInputRight();
		double  cornerCap = Double.NaN;

		if (session.isNpcDriven()) {
			// the path, not the keys, is the input: no goal or no pedal brakes, a goal over 90 deg off coasts
			Location goal = dropReachedPoints(entity.getLocation());
			if (goal == null) unlatchCorner();
			if (goal == null || !forward || pedalLeavesNoRoom(entity.getLocation(), car)) {
				forward  = false;
				backward = currentSpeed > 0;
			} else {
				forward  = steerToward(entity.getLocation(), goal);
				backward = false;
				if (forward) {
					if (!cornerLatched && legsStraight(entity.getLocation(), currentYaw)) approachYaw = currentYaw;
					cornerCap = governingCornerSpeed(entity.getLocation(), car);
					if (!Double.isNaN(cornerCap) && currentSpeed > cornerCap) {
						forward  = false;
						backward = true;
					}
				}
			}
			left  = false;
			right = false;
		}

		if (!car.isFuelEnabled() || session.hasFuel()) {
			if (forward && backward) {
				tickBurnout(entity, car, left, right);
				return;
			}
			if (!session.isNpcDriven()) updateSteering(body, forward, left, right);
			updateSpeed(car, forward, backward);
			if (forward && !Double.isNaN(cornerCap) && currentSpeed > cornerCap) currentSpeed = cornerCap;
		} else {
			coastToStop(car);
		}

		finalizeTick(entity, car);
	}

	/**
	 * The seated entity whose heading and presence drive this task: the NPC body, or the driving player.
	 */
	private LivingEntity seat() {
		return session.isNpcDriven() ? session.getBody() : session.getDriver();
	}

	/**
	 * True when the seated entity can no longer drive: a player who went offline, or an NPC body that is invalid or dead.
	 */
	private boolean seatGone(LivingEntity body) {
		if (session.isNpcDriven()) return !body.isValid() || body.isDead();

		return !session.getDriver().isOnline();
	}

	/**
	 * Checks whether the entity or the seated body are in an invalid state. Cancels the task and triggers the appropriate
	 * cleanup if so.
	 *
	 * @return {@code true} if the tick should be aborted
	 */
	private boolean checkGuards(VehicleEntity entity, LivingEntity body) {
		if (!entity.isAlive()) {
			Location fallback = seatGone(body) ? null : body.getLocation();
			carService.forcePark(entity.getEntityUUID(), fallback);
			cancel();
			return true;
		}

		if (seatGone(body) || body.getVehicle() != entity.getBukkitEntity()) {
			carService.parkCar(entity.getEntityUUID());
			cancel();
			return true;
		}

		return false;
	}

	/**
	 * Handles the burnout state — W+S held simultaneously. Brakes the car to a stop, lets A/D spin the heading, and
	 * emits tire-smoke particles.
	 */
	private void tickBurnout(VehicleEntity entity, Car car, boolean left, boolean right) {
		currentSpeed = decelerate(currentSpeed, car.getDeceleration() * physicsConfig.getCarHardBrakeMultiplier());

		if (left) currentYaw -= (float) car.getTurnSpeed();
		if (right) currentYaw += (float) car.getTurnSpeed();

		entity.updateMovement(appliedSpeed(currentSpeed), currentYaw);
		entity.setFacing(currentYaw);
		ParticleUtil.spawnBurnoutSmoke(entity.getLocation(), currentYaw);

		World world = entity.getLocation().getWorld();
		if (world != null) {
			world.playSound(entity.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.3f, 1.5f);
		}

		if (car.isFuelEnabled()) session.consumeFuel(physicsConfig.getCarFuelConsumePerTick());

		Location live = entity.getLocation();
		if (live != null && live.getWorld() != null) {
			session.setLastKnownLocation(live.clone());
		}

		session.updateDisplays(buildFuelDisplay(car));
	}

	/**
	 * Decelerates to a stop when the car has no fuel. Does not modify steering.
	 */
	private void coastToStop(Car car) {
		currentSpeed = decelerate(currentSpeed, car.getDeceleration() * physicsConfig.getCarHardBrakeMultiplier());
	}

	/**
	 * Updates {@link #currentYaw} based on driver input.
	 * <p>
	 * W pressed from a stop re-aligns the heading to the driver's look direction. A/D steers while moving. When neither
	 * condition applies (coasting, decelerating with no A/D input) the heading is preserved.
	 */
	private void updateSteering(LivingEntity body, boolean forward, boolean left, boolean right) {
		if (forward && Math.abs(currentSpeed) <= 0.001) {
			currentYaw = body.getLocation().getYaw();
		} else if (Math.abs(currentSpeed) > 0.001 && (left || right)) {
			if (left) currentYaw -= (float) session.getCar().getTurnSpeed();
			if (right) currentYaw += (float) session.getCar().getTurnSpeed();
		}
	}

	/**
	 * Drops every leading path point within {@link #PATH_ARRIVE} of {@code at}.
	 *
	 * @return the first point left, or {@code null} when the path is empty
	 */
	private Location dropReachedPoints(Location at) {
		List<Location> path    = session.getSteerPath();
		int            dropped = 0;
		while (dropped < path.size() && horizontalDistance(at, path.get(dropped)) <= PATH_ARRIVE) dropped++;

		if (dropped > 0) {
			path = path.subList(dropped, path.size());
			session.setSteerPath(path);
		}

		return path.isEmpty() ? null : path.get(0);
	}

	/**
	 * Blocks the car still covers when it brakes from the stored {@code speed} with the brake step the NPC branch applies,
	 * scaled by the session speed multiplier. Never negative.
	 */
	double stopDistance(double speed, Car car) {
		return slowDistance(speed, 0.0, car);
	}

	/**
	 * Blocks the car still covers when it brakes from the stored {@code speed} down to {@code target} (the last step may
	 * land below it), with the NPC brake step scaled by the session speed multiplier. Never negative.
	 */
	double slowDistance(double speed, double target, Car car) {
		double step = car.getDeceleration() * physicsConfig.getCarHardBrakeMultiplier();
		double distance = 0.0;
		double v = speed;
		// ponytail: step <= 0 would never reach zero, so the loop is guarded and the distance stays 0.
		while (v > target && v > 0 && step > 0) {
			v = decelerate(v, step);
			distance += appliedSpeed(v);
		}

		return distance;
	}

	/**
	 * The speed cap the NPC car must hold this tick for a sharp bend ahead, or {@code NaN} when none applies. The knobs are
	 * read live on every call. A cap of 0 or less, or one at or above the car's top speed, never applies. Inside the
	 * bend's hold zone the cap applies outright; before it, only once one more tick of travel plus the braking distance
	 * down to the cap would no longer fit in the distance left. The cap latches at that point, measured from the approach
	 * heading, and then has two holds and three releases.
	 * <p>
	 * Hold 1, the bend is still in the path: the cap is held until the heading has turned the corner angle less TURN_SLACK
	 * AND lines up with the road ahead. Hold 2, a refreshed steer window lacks the bend (no leg of it is sharp any more): the cap is held
	 * while the heading has not turned the corner angle and the latched corner point is still ahead on the path.
	 * <p>
	 * Release 1 (branch B), the bend is in the path and the heading has turned the corner angle less TURN_SLACK (T-1171) and
	 * lines up with the road ahead; the shared turned flag keeps the full angle. Release 2, the window lacks the bend and
	 * the heading has turned the corner angle. Release 3, the window lacks the bend, the heading has not turned the corner
	 * angle, and the corner point is behind the car or off its path. After a
	 * turned release (1 or 2) the approach heading is set to the current heading and the next bend is measured from it in
	 * the same tick, so it may latch again at once. After an unturned drop (3) the approach heading is also set to the
	 * current heading, but the next bend is measured one tick later: that tick has no cap.
	 * <p>
	 * A one-point steer path is one leg, the car-to-point leg (T-1172): only an empty path counts as short.
	 */
	private double governingCornerSpeed(Location at, Car car) {
		double configured = physicsConfig.getNpcCornerSpeed();
		// T-1172: a one-point path is measured as the car-to-point leg, so only an empty path is "short" here
		boolean shortPath = session.getSteerPath().isEmpty();
		if (configured <= 0 || configured >= car.getMaxSpeed() || (shortPath && !cornerLatched)) {
			unlatchCorner();
			return Double.NaN;
		}

		// a rounded trail has no single sharp leg: hold the cap until the heading has really turned
		if (cornerLatched) {
			double turnedBy = Math.abs(wrapDegrees(currentYaw - cornerLatchYaw));
			boolean turned = turnedBy >= physicsConfig.getNpcCornerAngle();
			if (Double.isNaN(cornerDistance(at, cornerLatchYaw))) {
				// a steer window that lacks the bend keeps the cap while the latched corner point is still ahead on the path
				if (!turned && cornerPointStillAhead(at)) return configured;
				unlatchCorner();
				if (!turned) {
					// dropped unturned: the approach heading follows the car and the next bend is measured one tick later,
					// hence this early return; R1 keeps it (C-117)
					approachYaw = currentYaw;
					return Double.NaN;
				}
			} else if (!(turnedBy >= physicsConfig.getNpcCornerAngle() - TURN_SLACK)
					|| !legsStraight(at, currentYaw)) {
				// released only once turned the corner angle less TURN_SLACK (T-1171) AND lined up with the road ahead
				return configured;
			} else {
				unlatchCorner();
			}
			// the next bend is measured from the heading the car has now, not the one it approached the last bend with
			approachYaw = currentYaw;
		}

		double distance = cornerDistance(at, approachYaw);
		if (Double.isNaN(distance)) return Double.NaN;
		if (distance <= PATH_ARRIVE + STOP_MARGIN) return latchCorner(configured);

		double next = Math.min(car.getMaxSpeed(), currentSpeed + car.getAcceleration());
		if (currentSpeed > configured
		    && distance - appliedSpeed(next) - slowDistance(next, configured, car) < STOP_MARGIN + CORNER_LEAD) {
			return latchCorner(configured);
		}

		return Double.NaN;
	}

	private double latchCorner(double configured) {
		cornerLatched    = true;
		cornerLatchYaw   = approachYaw;
		cornerLatchPoint = sharpLegVertex;
		return configured;
	}

	private void unlatchCorner() {
		cornerLatched    = false;
		cornerLatchPoint = null;
	}

	/**
	 * True while the latched corner point is still ahead of the car (not passed) and the steer path either runs through
	 * it (within {@link #PATH_ARRIVE} of a leg) or still heads toward it.
	 */
	private boolean cornerPointStillAhead(Location at) {
		List<Location> path = session.getSteerPath();
		if (cornerLatchPoint == null || path.isEmpty()) return false;

		double yaw   = Math.toRadians(cornerLatchYaw);
		double along = (cornerLatchPoint.getX() - at.getX()) * -Math.sin(yaw)
		               + (cornerLatchPoint.getZ() - at.getZ()) * Math.cos(yaw);
		if (along <= 0) return false;

		Location from = at;
		for (Location to : path) {
			if (segmentDistance(cornerLatchPoint, from, to) <= PATH_ARRIVE) return true;
			from = to;
		}

		return horizontalDistance(path.get(path.size() - 1), cornerLatchPoint) < horizontalDistance(at, cornerLatchPoint);
	}

	/**
	 * True when every leg that starts within {@link #CORNER_SPAN} of {@code at} along the path bears within
	 * {@link #STRAIGHT_TOLERANCE} of {@code yaw}.
	 */
	private boolean legsStraight(Location at, double yaw) {
		double   distance = 0.0;
		Location from     = at;
		for (Location to : session.getSteerPath()) {
			if (distance >= CORNER_SPAN) break;

			double dx  = to.getX() - from.getX();
			double dz  = to.getZ() - from.getZ();
			double len = Math.hypot(dx, dz);
			if (len > 1e-6) {
				double bearing = Math.toDegrees(Math.atan2(-dx, dz));
				if (Math.abs(wrapDegrees(bearing - yaw)) > STRAIGHT_TOLERANCE) return false;
			}
			distance += len;
			from = to;
		}

		return true;
	}

	private static double wrapDegrees(double degrees) {
		return ((degrees % 360.0) + 540.0) % 360.0 - 180.0;
	}

	/**
	 * Horizontal distance along the path from {@code at} to the first leg whose bearing differs from the reference heading
	 * {@code referenceYaw} by more than the corner angle knob. Records that leg's start as {@code sharpLegVertex}. A
	 * one-point path is one leg: the car-to-point leg (T-1172).
	 *
	 * @return that distance, or {@code NaN} when the path is empty or no leg is that sharp
	 */
	private double cornerDistance(Location at, double referenceYaw) {
		List<Location> path = session.getSteerPath();
		if (path.isEmpty()) return Double.NaN;

		double   angle    = physicsConfig.getNpcCornerAngle();
		double   distance = 0.0;
		Location from     = at;
		for (Location to : path) {
			double dx = to.getX() - from.getX();
			double dz = to.getZ() - from.getZ();
			if (Math.hypot(dx, dz) > 1e-6) {
				double bearing = Math.toDegrees(Math.atan2(-dx, dz));
				if (Math.abs(wrapDegrees(bearing - referenceYaw)) > angle) {
					sharpLegVertex  = from.clone();
					return distance;
				}
			}
			distance += Math.hypot(dx, dz);
			from = to;
		}

		return Double.NaN;
	}

	/**
	 * True when one more pedal tick would leave the car no room to stop within {@link #STOP_MARGIN} of the last path
	 * point: the horizontal distance left, minus that tick's travel and the braking distance from the speed it reaches.
	 * An empty path is never "no room".
	 */
	private boolean pedalLeavesNoRoom(Location at, Car car) {
		List<Location> path = session.getSteerPath();
		if (path.isEmpty()) return false;

		double next = Math.min(car.getMaxSpeed(), currentSpeed + car.getAcceleration());

		return horizontalDistance(at, path.get(path.size() - 1)) - appliedSpeed(next) - stopDistance(next, car)
		       < STOP_MARGIN;
	}

	private static double segmentDistance(Location point, Location a, Location b) {
		double dx   = b.getX() - a.getX();
		double dz   = b.getZ() - a.getZ();
		double len2 = dx * dx + dz * dz;
		double t    = len2 < 1e-12 ? 0.0 : Math.max(0.0, Math.min(1.0,
				((point.getX() - a.getX()) * dx + (point.getZ() - a.getZ()) * dz) / len2));

		return Math.hypot(point.getX() - (a.getX() + t * dx), point.getZ() - (a.getZ() + t * dz));
	}

	private static double horizontalDistance(Location from, Location to) {
		return Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ());
	}

	/**
	 * Turns the heading toward {@code goal} by at most the car's turn speed (a standstill snaps to the bearing).
	 *
	 * @return {@code true} when the goal is within 90 degrees of the heading, so the car may accelerate
	 */
	private boolean steerToward(Location at, Location goal) {
		float bearing = at.clone().setDirection(goal.toVector().subtract(at.toVector())).getYaw();
		if (Math.abs(currentSpeed) <= 0.001) currentYaw = bearing;

		float delta = ((bearing - currentYaw) % 360f + 540f) % 360f - 180f;
		if (Math.abs(currentSpeed) > 0.001) {
			float turn = (float) session.getCar().getTurnSpeed();
			currentYaw += Math.max(-turn, Math.min(turn, delta));
		}

		return Math.abs(delta) <= 90f;
	}

	/**
	 * Updates {@link #currentSpeed} based on driver input. S brakes before reversing.
	 */
	private void updateSpeed(Car car, boolean forward, boolean backward) {
		if (forward) {
			currentSpeed = Math.min(car.getMaxSpeed(), currentSpeed + car.getAcceleration());
		} else if (backward) {
			if (currentSpeed > 0) {
				currentSpeed = decelerate(currentSpeed,
				                          car.getDeceleration() * physicsConfig.getCarHardBrakeMultiplier());
			} else {
				currentSpeed = Math.max(-car.getMaxSpeed() * physicsConfig.getCarReverseSpeedRatio(),
				                        currentSpeed - car.getAcceleration());
			}
		} else {
			currentSpeed = decelerate(currentSpeed, car.getDeceleration());
		}
	}

	/**
	 * Applies the current speed and yaw to the entity, spawns exhaust particles, consumes fuel, and refreshes HUD
	 * displays.
	 */
	private void finalizeTick(VehicleEntity entity, Car car) {
		double applied = appliedSpeed(currentSpeed);
		entity.updateMovement(applied, currentYaw);
		if (Math.abs(currentSpeed) > 0.001) {
			movingTicks++;
			int interval = Math.max(1, physicsConfig.getCarMoveIntervalTicks());
			if (movingTicks % interval == 0) fireMove(entity, applied);

			ExhaustSide side = session.getExhaustSide();

			ParticleUtil.spawnCarExhaust(entity.getLocation(), currentYaw,
			                             side == ExhaustSide.LEFT || side == ExhaustSide.BOTH,
			                             side == ExhaustSide.RIGHT || side == ExhaustSide.BOTH);

			if (car.isFuelEnabled()) session.consumeFuel(physicsConfig.getCarFuelConsumePerTick());
		}

		Location live = entity.getLocation();
		if (live != null && live.getWorld() != null) {
			session.setLastKnownLocation(live.clone());
		}

		if (session.isNpcDriven()) debugNpcTick(entity, applied);

		session.updateDisplays(buildFuelDisplay(car));
	}

	/**
	 * Debug only, NPC-driven cars only: every {@link #NPC_DEBUG_INTERVAL} ticks logs the applied speed against the
	 * horizontal distance the car moved since the previous tick and since the previous sample (blocks per tick, so a
	 * healthy 0.8 b/t car shows about 0.8 for both), plus whether it stands on the ground. A one-tick step far below the
	 * applied speed while the window average holds up means the position syncs come at an uneven rhythm.
	 */
	private void debugNpcTick(VehicleEntity entity, double applied) {
		if (!log.isDebugEnabled()) return;

		Location now = entity.getLocation();
		if (now == null || now.getWorld() == null) return;

		if (++npcDebugTicks % NPC_DEBUG_INTERVAL == 0) {
			double lastTick = npcDebugLastTick != null && npcDebugLastTick.getWorld() == now.getWorld()
			                  ? horizontalDistance(npcDebugLastTick, now) : Double.NaN;
			double window   = npcDebugLastSample != null && npcDebugLastSample.getWorld() == now.getWorld()
			                  ? horizontalDistance(npcDebugLastSample, now) / NPC_DEBUG_INTERVAL : Double.NaN;
			boolean ground  = entity.getBukkitEntity() != null && entity.getBukkitEntity().isOnGround();

			log.debug("NPC_CAR_TICK car={} applied={} stepSinceLastTick={} stepAvgPerTick={} onGround={}",
			          entity.getEntityUUID(), applied, lastTick, window, ground);
			npcDebugLastSample = now.clone();
		}

		npcDebugLastTick = now.clone();
	}

	/**
	 * Speed actually applied to the entity: the driver's stored speed scaled by the session multiplier. The stored speed
	 * itself stays unscaled so the HUD keeps the driver intent.
	 */
	private double appliedSpeed(double speed) {
		return speed * session.getSpeedMultiplier();
	}

	/**
	 * Fires a {@link CarMoveEvent} with the applied speed in blocks per second (blocks per tick x 20). The "from" point is
	 * where the car was at the previous event, or the current point for the first one.
	 */
	private void fireMove(VehicleEntity entity, double applied) {
		if (session.isNpcDriven()) return;

		Location to = entity.getLocation();
		if (to == null || to.getWorld() == null) return;

		Location from = lastEventLocation != null ? lastEventLocation : to;
		Bukkit.getPluginManager().callEvent(new CarMoveEvent(session.getDriver(), entity.getBukkitEntity(), from, to,
		                                                     Math.abs(applied) * 20.0));
		lastEventLocation = to.clone();
	}

	/**
	 * Builds the action bar fuel display string, or {@code null} if fuel is not enabled.
	 */
	private String buildFuelDisplay(Car car) {
		if (!car.isFuelEnabled()) return null;

		return FuelBar.render(session.getCurrentFuel(), session.getMaxFuel());
	}

	/**
	 * Moves {@code speed} toward zero by {@code amount} without overshooting.
	 */
	private double decelerate(double speed, double amount) {
		if (speed > 0) return Math.max(0, speed - amount);
		if (speed < 0) return Math.min(0, speed + amount);

		return 0;
	}
}
