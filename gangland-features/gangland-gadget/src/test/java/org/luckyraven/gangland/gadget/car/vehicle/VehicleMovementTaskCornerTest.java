package org.luckyraven.gangland.gadget.car.vehicle;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.ExhaustSide;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ParticleUtil;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lane gadget-corner-speed (OWNER ruling C-97 "Create a configurable speed cap", spd-verdict-r2 designChanges #3/#4,
 * acceptance row cnc231-PCAR-12): an NPC-driven car brakes in time for a sharp bend of its steer path, holds the
 * configured corner speed through it and accelerates again on the straight after.
 *
 * <p>Same harness shape as {@code VehicleMovementTaskStopTest}: the {@code updateMovement} answer advances the entity by
 * the applied speed along the yaw (Bukkit yaw 0 faces +Z, yaw -90 faces +X), so every test drives the task tick by tick
 * with the real sports_car numbers (top speed 0.8, acceleration 0.04, deceleration 0.02, hard brake x 3 = 0.06 per
 * braking tick, turn speed 4 degrees per tick). The road is an L: 40 blocks along +Z, a 90 degree turn at the vertex
 * (0, 40), 30 blocks along +X, path points about 3 blocks apart.
 *
 * <p>Pinned reading of the brief (R0/R3/R4): the slow-down is the stop lane's one-tick lookahead, so a tick brakes
 * for the corner when, after this tick's own move at the speed it would reach, the car could no longer be at the corner
 * speed with {@link VehicleMovementTask#STOP_MARGIN} (1.5) plus the corner lead 0.6 (2.1 blocks in all) to spare; the corner speed is never exceeded by a pedal tick.
 */
@DisplayName("VehicleMovementTask - NPC corner speed cap")
class VehicleMovementTaskCornerTest {

	private static final double EPS       = 1e-9;
	private static final double MAX       = 0.8;
	private static final double ACCEL     = 0.04;
	private static final double BRAKE     = 0.02 * 3.0;
	private static final double MARGIN    = 1.5;
	private static final double ROAD_HALF = 3.5;
	private static final double CORNER    = 0.3;
	private static final int    MAX_TICKS = 700;

	/**
	 * One tick: the car position before and after, the stored speed before and after and the heading after.
	 */
	private record Tick(double xBefore, double zBefore, double x, double z, double storedBefore, double storedAfter,
	                    float yawAfter) {

		boolean braked() {
			return storedAfter < storedBefore - EPS;
		}
	}

	private BukkitStatics              bukkit;
	private MockedStatic<ParticleUtil> particles;
	private final List<Event>          fired   = new ArrayList<>();
	private final List<Double>         applied = new ArrayList<>();
	private final List<Float>          yaws    = new ArrayList<>();

	private World               world;
	private UUID                carUuid;
	private VehicleEntity       entity;
	private Entity              bukkitEntity;
	private LivingEntity        body;
	private Location            bodyLocation;
	private CarService          carService;
	private GadgetPhysicsConfig config;
	private Car                 car;
	private VehicleSession      session;
	private VehicleMovementTask task;

	private double posX;
	private double posZ;
	private double multiplier;
	private double cornerSpeed;
	private double cornerAngle;

	@BeforeEach
	void setUp() {
		bukkit    = BukkitStatics.install();
		particles = mockStatic(ParticleUtil.class);
		doAnswer(invocation -> {
			fired.add(invocation.getArgument(0));
			return null;
		}).when(bukkit.pluginManager()).callEvent(any(Event.class));
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(org.mockito.ArgumentMatchers.anyString(), any(BarColor.class),
		                                       any(BarStyle.class)))
		      .thenReturn(mock(BossBar.class));

		BukkitScheduler scheduler = mock(BukkitScheduler.class);
		BukkitTask      scheduled = mock(BukkitTask.class);
		when(scheduled.getTaskId()).thenReturn(77);
		when(scheduler.runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong())).thenReturn(scheduled);
		bukkit.statics().when(Bukkit::getScheduler).thenReturn(scheduler);

		world        = mock(World.class);
		carUuid      = UUID.randomUUID();
		bukkitEntity = mock(Entity.class);

		entity = mock(VehicleEntity.class);
		when(entity.isAlive()).thenReturn(true);
		when(entity.getEntityUUID()).thenReturn(carUuid);
		when(entity.getBukkitEntity()).thenReturn(bukkitEntity);
		when(entity.getLocation()).thenAnswer(invocation -> new Location(world, posX, 64, posZ));
		doAnswer(invocation -> {
			double speed = invocation.getArgument(0);
			float  yaw   = invocation.getArgument(1);
			applied.add(speed);
			yaws.add(yaw);
			double radians = Math.toRadians(yaw);
			posX += -Math.sin(radians) * speed;
			posZ += Math.cos(radians) * speed;
			return null;
		}).when(entity).updateMovement(anyDouble(), anyFloat());

		bodyLocation = new Location(world, 0, 64, 0, 0f, 0f);
		body         = mock(LivingEntity.class);
		when(body.getUniqueId()).thenReturn(UUID.randomUUID());
		when(body.isValid()).thenReturn(true);
		when(body.isDead()).thenReturn(false);
		when(body.getVehicle()).thenReturn(bukkitEntity);
		when(body.getLocation()).thenAnswer(invocation -> bodyLocation);

		cornerSpeed = CORNER;
		cornerAngle = 45.0;

		config = mock(GadgetPhysicsConfig.class);
		when(config.getCarMoveIntervalTicks()).thenReturn(4);
		when(config.getCarHardBrakeMultiplier()).thenReturn(3.0);
		when(config.getNpcCornerSpeed()).thenAnswer(invocation -> cornerSpeed);
		when(config.getNpcCornerAngle()).thenAnswer(invocation -> cornerAngle);

		carService = mock(CarService.class);

		start(MAX, 1.0);
	}

	@AfterEach
	void tearDown() {
		particles.close();
		bukkit.close();
	}

	// ------------------------------------------------------------------ helpers

	/**
	 * A fresh car at the origin facing +Z, at rest, with the given top speed and session speed multiplier.
	 */
	private void start(double maxSpeed, double speedMultiplier) {
		posX       = 0;
		posZ       = 0;
		multiplier = speedMultiplier;
		applied.clear();
		yaws.clear();

		car = Car.builder()
		         .carId("sports_car")
		         .displayName("Sports Car")
		         .itemMaterial(Material.MINECART)
		         .lore(List.of())
		         .maxSpeed(maxSpeed)
		         .acceleration(ACCEL)
		         .deceleration(0.02)
		         .turnSpeed(4.0)
		         .maxHealth(100.0)
		         .fuelEnabled(false)
		         .maxDurability(500)
		         .build();

		session = VehicleSession.npcDriven(entity, car, body, UUID.randomUUID(), 500, 0, 0, ExhaustSide.LEFT);
		session.setInput(true, false, false, false);
		session.setSpeedMultiplier(speedMultiplier);
		task = new VehicleMovementTask(session, carService, config);
	}

	private Location at(double x, double z) {
		return new Location(world, x, 64, z);
	}

	/**
	 * Path points every {@code step} blocks from {@code from} to {@code to} (the end point always included).
	 */
	private List<Location> leg(double fromX, double fromZ, double toX, double toZ, double step) {
		double         length = Math.hypot(toX - fromX, toZ - fromZ);
		int            count  = (int) Math.ceil(length / step - 1e-9);
		List<Location> points = new ArrayList<>();
		for (int i = 1; i <= count; i++) {
			double t = Math.min(1.0, i * step / length);
			points.add(at(fromX + (toX - fromX) * t, fromZ + (toZ - fromZ) * t));
		}
		return points;
	}

	/**
	 * The L: 40 blocks along +Z, a 90 degree turn at (0, 40), {@code second} blocks along +X.
	 */
	private List<Location> lPath(double second) {
		List<Location> path = new ArrayList<>(leg(0, 0, 0, 40, 3.0));
		path.addAll(leg(0, 40, second, 40, 3.0));
		return path;
	}

	/**
	 * Straight along +Z for {@code first} blocks, then {@code second} blocks turned by {@code degrees} (towards +X).
	 */
	private List<Location> bendPath(double first, double degrees, double second) {
		double         radians = Math.toRadians(degrees);
		double         toX     = Math.sin(radians) * second;
		double         toZ     = first + Math.cos(radians) * second;
		List<Location> path    = new ArrayList<>(leg(0, 0, 0, first, 3.0));
		path.addAll(leg(0, first, toX, toZ, 3.0));
		return path;
	}

	private double stored(int index) {
		return applied.get(index) / multiplier;
	}

	/**
	 * Drives the path tick by tick until the car is at rest again after moving (or the tick cap), recording every tick.
	 */
	private List<Tick> drive(List<Location> path) {
		session.setSteerPath(path);

		List<Tick> ticks = new ArrayList<>();
		for (int i = 0; i < MAX_TICKS; i++) {
			double xBefore      = posX;
			double zBefore      = posZ;
			double storedBefore = applied.isEmpty() ? 0.0 : stored(applied.size() - 1);
			task.run();
			double storedAfter = stored(applied.size() - 1);
			ticks.add(new Tick(xBefore, zBefore, posX, posZ, storedBefore, storedAfter, yaws.get(yaws.size() - 1)));
			if (i > 0 && storedAfter <= 0.0) {
				break;
			}
		}
		return ticks;
	}

	/**
	 * Runs exactly {@code count} ticks (no stop at rest): the baseline fingerprint window.
	 */
	private void runTicks(List<Location> path, int count) {
		session.setSteerPath(path);
		for (int i = 0; i < count; i++) {
			task.run();
		}
	}

	/**
	 * Distance the car covers braking from {@code stored} down to {@code target} (the last step may land below it), one
	 * scaled step per tick, in the order the task applies them.
	 */
	private double slowSum(double stored, double target, double scale) {
		double speed = stored;
		double sum   = 0.0;
		while (speed > target) {
			speed = Math.max(0.0, speed - BRAKE);
			sum += scale * speed;
		}
		return sum;
	}

	/**
	 * The pinned lookahead rule: a tick brakes for a corner {@code distance} blocks ahead when pedalling it would leave
	 * the car unable to be at the corner speed with the margin to spare.
	 */
	private boolean cornerBrakes(double distance, double stored, double corner, double scale, double margin) {
		if (stored <= corner) {
			return false;
		}
		double next = Math.min(MAX, stored + ACCEL);
		return distance - scale * next - slowSum(next, corner, scale) < margin;
	}

	/**
	 * Distance of a point to the L centre line: the leg (0, 0)-(0, 40) and the leg (0, 40)-(second, 40).
	 */
	private static double offRoad(double x, double z, double second) {
		return Math.min(segmentDistance(x, z, 0, 0, 0, 40), segmentDistance(x, z, 0, 40, second, 40));
	}

	private static double segmentDistance(double px, double pz, double ax, double az, double bx, double bz) {
		double dx   = bx - ax;
		double dz   = bz - az;
		double t    = Math.max(0.0, Math.min(1.0, ((px - ax) * dx + (pz - az) * dz) / (dx * dx + dz * dz)));
		return Math.hypot(px - (ax + t * dx), pz - (az + t * dz));
	}

	private static double distanceToVertex(Tick tick) {
		return Math.hypot(tick.xBefore, 40 - tick.zBefore);
	}

	// ------------------------------------------------------------------ the helper

	@Test
	@DisplayName("slowDistance_isTheSumOfTheRealBrakeSteps: 0.8 to 0.3 is 9 braking ticks, 4.5 blocks; to 0 it is stopDistance")
	void slowDistance_isTheSumOfTheRealBrakeSteps() {
		assertEquals(slowSum(MAX, CORNER, 1.0), task.slowDistance(MAX, CORNER, car), 1e-9,
		             "same step, same order as updateSpeed + updateMovement");
		assertEquals(4.5, task.slowDistance(MAX, CORNER, car), 1e-9, "0.74 + 0.68 + ... + 0.26");
		assertEquals(task.stopDistance(MAX, car), task.slowDistance(MAX, 0.0, car), 1e-9,
		             "one helper: stopDistance(v) = slowDistance(v, 0)");
	}

	@Test
	@DisplayName("slowDistance_atOrBelowTarget_isZero: nothing to shed, never negative")
	void slowDistance_atOrBelowTarget_isZero() {
		assertEquals(0.0, task.slowDistance(0.3, CORNER, car), EPS);
		assertEquals(0.0, task.slowDistance(0.1, CORNER, car), EPS);
		assertEquals(0.0, task.slowDistance(-0.2, CORNER, car), EPS);
	}

	@Test
	@DisplayName("slowDistance_scalesWithTheSpeedMultiplier: the applied speed is what moves the car (R9)")
	void slowDistance_scalesWithTheSpeedMultiplier() {
		start(MAX, 2.0);

		assertEquals(slowSum(MAX, CORNER, 2.0), task.slowDistance(MAX, CORNER, car), 1e-9);
		assertEquals(9.0, task.slowDistance(MAX, CORNER, car), 1e-9);
	}

	// ------------------------------------------------------------------ the 90 degree corner

	@Test
	@DisplayName("corner90_entrySpeedAtOrUnderCap: full speed on the straight, at the cap within 1.5 blocks of the corner point")
	void corner90_entrySpeedAtOrUnderCap() {
		List<Tick> ticks = drive(lPath(30));

		double straightTop = 0.0;
		double entrySpeed  = Double.NaN;
		double turnInSpeed = Double.NaN;
		for (Tick tick : ticks) {
			if (tick.zBefore < 20.0) {
				straightTop = Math.max(straightTop, tick.storedAfter);
			}
			if (Double.isNaN(entrySpeed) && 40.0 - tick.z <= VehicleMovementTask.STOP_MARGIN) {
				entrySpeed = tick.storedAfter;
			}
			// the first turning tick: the vertex has just been dropped, the lookahead leaves at most one brake step over
			if (Double.isNaN(turnInSpeed) && tick.yawAfter != 0f) {
				turnInSpeed = tick.storedAfter;
			}
		}

		assertEquals(MAX, straightTop, EPS, "full speed on the straight");
		assertFalse(Double.isNaN(entrySpeed), "the car reached the corner");
		assertTrue(entrySpeed <= CORNER + EPS, "speed within the margin of the corner point " + entrySpeed);
		assertTrue(turnInSpeed <= CORNER + BRAKE + 1e-6, "speed on the first turning tick " + turnInSpeed);
	}

	@Test
	@DisplayName("corner90_neverAboveCapWhileTurning: from the first tick at the cap until the heading is 40 degrees round")
	void corner90_neverAboveCapWhileTurning() {
		List<Tick> ticks = drive(lPath(30));

		boolean atCap = false;
		for (Tick tick : ticks) {
			// the cap is first reached short of the vertex, at the very start of the turn
			if (tick.storedAfter <= CORNER + EPS && tick.zBefore > 30.0 && tick.zBefore < 40.0
			    && tick.yawAfter > -20.0f) {
				atCap = true;
			}
			boolean turnedEnough = tick.yawAfter <= -40.0f;
			if (atCap && !turnedEnough) {
				assertTrue(tick.storedAfter <= CORNER + EPS,
				           "speed " + tick.storedAfter + " at z " + tick.zBefore + " yaw " + tick.yawAfter);
			}
		}
		assertTrue(atCap, "the car slowed to the corner speed before the bend");
	}

	@Test
	@DisplayName("corner90_staysWithinRoad: with the defaults the car stays within 3.5 blocks of the centre line (7-wide road)")
	void corner90_staysWithinRoad() {
		List<Tick> ticks = drive(lPath(30));

		double worst = 0.0;
		for (Tick tick : ticks) {
			worst = Math.max(worst, offRoad(tick.x, tick.z, 30));
		}

		assertTrue(worst <= ROAD_HALF, "largest distance from the centre line " + worst);
	}

	@Test
	@DisplayName("corner90_atCruiserSpeed: the police cruiser (0.9) is down at the cap when it turns in and stays on the 7-wide road, as a car at 0.8 does")
	void corner90_atCruiserSpeed() {
		start(0.9, 1.0);
		double  worst       = 0.0;
		double  top         = 0.0;
		double  turnInSpeed = Double.NaN;
		for (Tick tick : drive(lPath(30))) {
			worst = Math.max(worst, offRoad(tick.x, tick.z, 30));
			top   = Math.max(top, tick.storedAfter);
			if (Double.isNaN(turnInSpeed) && tick.yawAfter != 0f) {
				turnInSpeed = tick.storedAfter;
			}
		}
		assertEquals(0.9, top, EPS, "full speed on the straight");
		assertTrue(turnInSpeed <= CORNER + BRAKE + 1e-6, "speed on the first turning tick " + turnInSpeed);
		assertTrue(worst <= ROAD_HALF, "largest distance from the centre line " + worst);
	}

	@Test
	@DisplayName("corner90_speedsUpAfter: within 60 ticks after the bend the car is back above 0.7 on the second straight")
	void corner90_speedsUpAfter() {
		List<Tick> ticks = drive(lPath(30));

		int bendDone = -1;
		for (int i = 0; i < ticks.size(); i++) {
			if (ticks.get(i).yawAfter <= -89.0f) {
				bendDone = i;
				break;
			}
		}
		assertTrue(bendDone >= 0, "the car turned the corner");

		double slowest = MAX;
		for (int i = 25; i < bendDone; i++) {
			slowest = Math.min(slowest, ticks.get(i).storedAfter);
		}
		assertTrue(slowest <= CORNER + BRAKE + 1e-6, "the car slowed for the bend first, slowest " + slowest);

		double best = 0.0;
		for (int i = bendDone; i < Math.min(ticks.size(), bendDone + 60); i++) {
			best = Math.max(best, ticks.get(i).storedAfter);
		}
		assertTrue(best > 0.7, "best speed in the 60 ticks after the bend " + best);
	}

	@Test
	@DisplayName("brakeNotEarlierThanNeeded: the first braking tick is the first where distance <= slowDistance(next) + 1.5 + CORNER_LEAD 0.6")
	void brakeNotEarlierThanNeeded() {
		for (double scale : new double[] {1.0, 2.0}) {
			start(MAX, scale);
			List<Tick> ticks = drive(lPath(30));

			int first = -1;
			for (int i = 0; i < ticks.size(); i++) {
				if (ticks.get(i).braked()) {
					first = i;
					break;
				}
			}
			assertTrue(first >= 0, "scale " + scale + ": the car braked for the corner");

			for (int i = 0; i <= first; i++) {
				Tick   tick     = ticks.get(i);
				double distance = 40.0 - tick.zBefore;
				assertEquals(i == first, cornerBrakes(distance, tick.storedBefore, CORNER, scale, MARGIN + 0.6),
				             "scale " + scale + " tick " + i + " distance " + distance + " speed " + tick.storedBefore);
			}
		}
	}

	@Test
	@DisplayName("speedMultiplier_slowsInTimeToo: at 2.0 the stored speed is the same at the turn-in, the car still takes the road")
	void speedMultiplier_slowsInTimeToo() {
		start(MAX, 2.0);
		List<Tick> ticks = drive(lPath(30));

		double turnInSpeed = Double.NaN;
		for (Tick tick : ticks) {
			if (Double.isNaN(turnInSpeed) && tick.yawAfter != 0f) {
				turnInSpeed = tick.storedAfter;
			}
		}

		assertFalse(Double.isNaN(turnInSpeed), "the car turned");
		assertTrue(turnInSpeed <= CORNER + BRAKE + 1e-6, "stored speed at the turn-in " + turnInSpeed);
	}

	// ------------------------------------------------------------------ cap off and out of reach

	/**
	 * The recorded baseline: the tick sequence through the L with no cap (the first {@link #BASELINE_TICKS} ticks, which
	 * cover the whole approach, the slide round the bend and the run-out), taken from the code before this lane. A
	 * fingerprint: the sum of the applied speeds, the position and the heading after the last tick.
	 */
	private void assertBaselineSequence() {
		runTicks(lPath(30), BASELINE_TICKS);

		double sumApplied = 0.0;
		for (double value : applied) {
			sumApplied += value;
		}

		assertEquals(BASELINE_TICKS, applied.size(), "tick count");
		assertEquals(BASELINE_SUM, sumApplied, 1e-6, "sum of applied speeds");
		assertEquals(BASELINE_X, posX, 1e-6, "end x");
		assertEquals(BASELINE_Z, posZ, 1e-6, "end z");
		assertEquals(BASELINE_YAW, yaws.get(yaws.size() - 1), 1e-4, "end heading");
	}

	private static final int    BASELINE_TICKS = 150;
	private static final double BASELINE_SUM   = 89.52;
	private static final double BASELINE_X     = -1.8884274667719516;
	private static final double BASELINE_Z     = 41.773990651857424;
	private static final float  BASELINE_YAW   = -376f;

	@Test
	@DisplayName("capOff_sequenceUnchanged: Npc_Corner_Speed 0 or below drives exactly the pre-lane tick sequence (R6)")
	void capOff_sequenceUnchanged() {
		for (double off : new double[] {0.0, -1.0}) {
			start(MAX, 1.0);
			cornerSpeed = off;

			assertBaselineSequence();
		}
		verify(config, atLeastOnce()).getNpcCornerSpeed();
	}

	@Test
	@DisplayName("capAboveTopSpeed_noEffect: Npc_Corner_Speed 2.0 (over the car's 0.8) is the same as the cap off")
	void capAboveTopSpeed_noEffect() {
		cornerSpeed = 2.0;

		assertBaselineSequence();
		verify(config, atLeastOnce()).getNpcCornerSpeed();
	}

	@Test
	@DisplayName("capAtTopSpeed_noEffect: a cap equal to the car's own top speed brakes for nothing")
	void capAtTopSpeed_noEffect() {
		cornerSpeed = MAX;

		assertBaselineSequence();
		verify(config, atLeastOnce()).getNpcCornerSpeed();
	}

	@Test
	@DisplayName("knobReadLive: switching the cap on mid-drive (a reload) takes effect on the next tick")
	void knobReadLive() {
		cornerSpeed = 0.0;
		session.setSteerPath(lPath(30));
		for (int i = 0; i < 25; i++) {
			task.run();
		}
		assertEquals(MAX, stored(applied.size() - 1), EPS, "cap off: full speed after 25 ticks");

		cornerSpeed = CORNER;
		double slowest = MAX;
		for (int i = 0; i < 60; i++) {
			task.run();
			slowest = Math.min(slowest, stored(applied.size() - 1));
		}

		assertTrue(slowest <= CORNER + EPS, "the freshly read cap slowed the car, slowest " + slowest);
	}

	// ------------------------------------------------------------------ never triggers

	@Test
	@DisplayName("straight_and_gentleBend_neverCapped: a straight path and a 30 degree bend: no braking before the final stop")
	void straight_and_gentleBend_neverCapped() {
		double stopZone = task.stopDistance(MAX, car) + 2.0 * MARGIN + MAX;

		List<Tick> straight = drive(leg(0, 0, 0, 90, 3.0));
		assertNoBrakingBeforeStop(straight, 90.0, stopZone);
		verify(config, atLeastOnce()).getNpcCornerSpeed();

		start(MAX, 1.0);
		List<Tick> bend = drive(bendPath(30, 30, 40));
		double     endZ = 30 + Math.cos(Math.toRadians(30)) * 40;
		double     endX = Math.sin(Math.toRadians(30)) * 40;
		for (int i = 25; i < bend.size(); i++) {
			Tick tick = bend.get(i);
			if (Math.hypot(endX - tick.xBefore, endZ - tick.zBefore) > stopZone) {
				assertEquals(MAX, tick.storedAfter, EPS, "tick " + i + ": full speed through the gentle bend");
			}
		}
	}

	private void assertNoBrakingBeforeStop(List<Tick> ticks, double endZ, double stopZone) {
		boolean topped = false;
		for (int i = 0; i < ticks.size(); i++) {
			Tick tick = ticks.get(i);
			topped |= tick.storedAfter >= MAX - EPS;
			if (endZ - tick.zBefore > stopZone) {
				assertFalse(tick.braked(), "tick " + i + " braked far from the end");
			}
		}
		assertTrue(topped, "the car reached full speed");
	}

	@Test
	@DisplayName("singlePointAndEmptyPath_neverCapped: one far point is a plain run to the stop, no path coasts (R7)")
	void singlePointAndEmptyPath_neverCapped() {
		List<Tick> one = drive(List.of(at(0, 60)));
		assertNoBrakingBeforeStop(one, 60.0, task.stopDistance(MAX, car) + 2.0 * MARGIN + MAX);
		verify(config, atLeastOnce()).getNpcCornerSpeed();

		start(MAX, 1.0);
		session.setSteerPath(List.of());
		task.run();
		assertEquals(0.0, stored(applied.size() - 1), EPS, "no path: the car stays put");
	}

	@Test
	@DisplayName("angleKnob: Npc_Corner_Angle 20 brakes for the 30 degree bend that the default 45 leaves alone")
	void angleKnob() {
		cornerAngle = 20.0;
		List<Tick> ticks = drive(bendPath(40, 30, 40));

		double endZ = 40 + Math.cos(Math.toRadians(30)) * 40;
		double endX = Math.sin(Math.toRadians(30)) * 40;
		double stopZone = task.stopDistance(MAX, car) + 2.0 * MARGIN + MAX;

		boolean brakedForBend = false;
		double  slowest       = MAX;
		for (int i = 25; i < ticks.size(); i++) {
			Tick tick = ticks.get(i);
			if (Math.hypot(endX - tick.xBefore, endZ - tick.zBefore) > stopZone) {
				brakedForBend |= tick.braked();
				slowest = Math.min(slowest, tick.storedAfter);
			}
		}

		assertTrue(brakedForBend, "the 30 degree bend is over a 20 degree angle: the car brakes for it");
		assertTrue(slowest <= MAX / 2.0, "slowest speed before the final stop " + slowest);
	}

	// ------------------------------------------------------------------ the stop still wins

	@Test
	@DisplayName("stopStillWins: a short second leg after the corner: the car still rests >= 1.5 blocks short of the last point (R5)")
	void stopStillWins() {
		List<Tick> ticks = drive(lPath(9));

		Tick last = ticks.get(ticks.size() - 1);
		assertEquals(0.0, last.storedAfter, EPS, "the car came to rest");
		double restToEnd = Math.hypot(9.0 - last.x, 40.0 - last.z);
		assertTrue(restToEnd >= MARGIN - 1e-6, "rest " + restToEnd + " blocks short of the last point");

		double worst = 0.0;
		for (Tick tick : ticks) {
			worst = Math.max(worst, offRoad(tick.x, tick.z, 9));
		}
		assertTrue(worst <= ROAD_HALF, "and the corner was taken on the road, largest distance from the centre line " + worst);
	}

	// ------------------------------------------------------------------ PCAR-12: the rounded (arc) trail

	/**
	 * Straight along +Z for {@code first} blocks, then a quarter circle of {@code radius} blocks turning towards +X (path
	 * points about {@code step} blocks apart, the way a rounded Runner trail is laid), then {@code second} blocks along +X.
	 */
	private List<Location> arcPath(double first, double radius, double second, double step) {
		List<Location> path = new ArrayList<>(leg(0, 0, 0, first, 3.0));
		int            n    = (int) Math.ceil(radius * Math.PI / 2.0 / step);
		for (int i = 1; i <= n; i++) {
			double theta = Math.PI / 2.0 * i / n;
			path.add(at(radius - radius * Math.cos(theta), first + radius * Math.sin(theta)));
		}
		path.addAll(leg(radius, first + radius, radius + second, first + radius, 3.0));
		return path;
	}

	private static double arcOffRoad(double x, double z, double first, double radius, double second) {
		double arc = Math.abs(Math.hypot(x - radius, z - first) - radius);
		boolean onArc = x <= radius && z >= first;
		return Math.min(Math.min(segmentDistance(x, z, 0, 0, 0, first),
		                         segmentDistance(x, z, radius, first + radius, radius + second, first + radius)),
		                onArc ? arc : Double.MAX_VALUE);
	}

	@Test
	@DisplayName("PCAR-12 arc_capHoldsUntilHeadingTurned: radius-7 trail, speed stays at the cap from the bend until the heading is 40 degrees round")
	void arc_capHoldsUntilHeadingTurned() {
		List<Tick> ticks = drive(arcPath(40, 7, 30, 2.0));

		boolean braking = false;
		for (Tick tick : ticks) {
			if (tick.braked()) {
				braking = true;
			}
			// from the first braking tick until the heading is 40 degrees round the car never speeds up past the cap
			if (braking && tick.yawAfter > -40.0f) {
				assertTrue(tick.storedAfter <= Math.max(CORNER + EPS, tick.storedBefore) + EPS,
				           "sped up to " + tick.storedAfter + " from " + tick.storedBefore + " at z " + tick.zBefore
				           + " yaw " + tick.yawAfter);
			}
			// and by 30 degrees round it is at the cap, not on its way back to 0.8
			if (braking && tick.yawAfter < -30.0f && tick.yawAfter > -40.0f) {
				assertTrue(tick.storedAfter <= CORNER + BRAKE + 1e-6,
				           "speed " + tick.storedAfter + " at yaw " + tick.yawAfter);
			}
		}
		assertTrue(braking, "the car braked for the bend");
	}

	@Test
	@DisplayName("PCAR-12 arc_staysWithinRoad: radius-7 trail, the car stays within 3.5 blocks of the centre line")
	void arc_staysWithinRoad() {
		List<Tick> ticks = drive(arcPath(40, 7, 30, 2.0));

		double worst = 0.0;
		for (Tick tick : ticks) {
			worst = Math.max(worst, arcOffRoad(tick.x, tick.z, 40, 7, 30));
		}

		assertTrue(worst <= ROAD_HALF, "largest distance from the centre line " + worst);
	}

	@Test
	@DisplayName("PCAR-12 arc_speedsUpAfterTheBend: guard, once round the arc the car is back above 0.7 on the straight and is not re-capped for ever")
	void arc_speedsUpAfterTheBend() {
		List<Tick> ticks = drive(arcPath(40, 7, 30, 2.0));

		int bendDone = -1;
		for (int i = 0; i < ticks.size(); i++) {
			if (ticks.get(i).yawAfter <= -89.0f) {
				bendDone = i;
				break;
			}
		}
		assertTrue(bendDone >= 0, "the car turned the bend");

		double best = 0.0;
		for (int i = bendDone; i < Math.min(ticks.size(), bendDone + 60); i++) {
			best = Math.max(best, ticks.get(i).storedAfter);
		}
		assertTrue(best > 0.7, "best speed in the 60 ticks after the bend " + best);
	}

	// ------------------------------------------------------------------ T-1141: the recorded r9 trails

	/**
	 * Leg bearings (degrees from the first road, towards the second) of the rounded suspect trails the r9 acceptance
	 * recorded round a 90 degree road corner: 3-block legs turning 10 to 30 degrees each (CarTrail.STEP).
	 */
	private static final double[][] R9_TRAILS = {
			{-7, 23, 43, 53, 69, 86}, {-1, 14, 36, 48, 65, 83}, {-2, 32, 40, 53, 75, 95}
	};
	private static final double[]   R9_KNOBS  = {0.5, 0.3};

	private double r9Vertex(double first, double[] bearings) {
		double z = first;
		for (double bearing : bearings) {
			z += 3.0 * Math.cos(Math.toRadians(bearing));
		}
		return z;
	}

	/**
	 * The trail: a straight of {@code first} blocks along +Z, one 3-block leg per bearing, then 60 blocks along +X. The
	 * road is the L through (0, 0), the vertex (0, r9Vertex) and on along +X.
	 */
	private List<Location> r9Trail(double first, double[] bearings) {
		List<Location> path = new ArrayList<>(leg(0, 0, 0, first, 3.0));
		double         x    = 0.0;
		double         z    = first;
		for (double bearing : bearings) {
			x += 3.0 * Math.sin(Math.toRadians(bearing));
			z += 3.0 * Math.cos(Math.toRadians(bearing));
			path.add(at(x, z));
		}
		path.addAll(leg(x, z, x + 60.0, z, 3.0));
		return path;
	}

	/**
	 * The window PoliceCarUnits feeds: the 16 points from the one nearest the car.
	 */
	private List<Location> r9Window(List<Location> full) {
		int    nearest = 0;
		double best    = Double.MAX_VALUE;
		for (int i = 0; i < full.size(); i++) {
			double distance = Math.hypot(full.get(i).getX() - posX, full.get(i).getZ() - posZ);
			if (distance < best) {
				best    = distance;
				nearest = i;
			}
		}
		return new ArrayList<>(full.subList(nearest, Math.min(full.size(), nearest + 16)));
	}

	/**
	 * Drives the trail with the steer window renewed every 20 ticks until the car is at rest again.
	 */
	private List<Tick> driveFed(List<Location> full) {
		List<Tick> ticks = new ArrayList<>();
		for (int i = 0; i < MAX_TICKS; i++) {
			if (i % 20 == 0) {
				session.setSteerPath(r9Window(full));
			}
			double xBefore      = posX;
			double zBefore      = posZ;
			double storedBefore = applied.isEmpty() ? 0.0 : stored(applied.size() - 1);
			task.run();
			double storedAfter = stored(applied.size() - 1);
			ticks.add(new Tick(xBefore, zBefore, posX, posZ, storedBefore, storedAfter, yaws.get(yaws.size() - 1)));
			if (i > 0 && storedAfter <= 0.0) {
				break;
			}
		}
		return ticks;
	}

	@Test
	@DisplayName("T-1141 r9Trails_capHeldAtTheApex: every recorded rounded trail, knobs 0.5 and 0.3, 10 phases: at the cap at the closest approach to the vertex")
	void r9Trails_capHeldAtTheApex() {
		List<String> failures = new ArrayList<>();
		for (double knob : R9_KNOBS) {
			for (double[] bearings : R9_TRAILS) {
				for (int p = 0; p < 10; p++) {
					double phase  = 0.3 * p;
					double vertex = r9Vertex(60.0 + phase, bearings);
					cornerSpeed = knob;
					start(MAX, 1.0);
					List<Tick> ticks = driveFed(r9Trail(60.0 + phase, bearings));

					double closest = Double.MAX_VALUE;
					double apex    = Double.NaN;
					for (Tick tick : ticks) {
						double distance = Math.hypot(tick.x, tick.z - vertex);
						if (distance < closest) {
							closest = distance;
							apex    = tick.storedAfter;
						}
					}
					if (!(apex <= knob + 0.03)) {
						failures.add("knob " + knob + " trail " + bearings[0] + "/" + bearings[5] + " phase " + phase
						             + " apex speed " + apex);
					}
				}
			}
		}
		assertTrue(failures.isEmpty(), failures.size() + " of 60 runs above the cap at the apex: " + failures);
	}

	@Test
	@DisplayName("T-1141 r9Trails_staysWithinRoad: every recorded rounded trail, knobs 0.5 and 0.3, 10 phases: within 3.5 blocks of the road")
	void r9Trails_staysWithinRoad() {
		List<String> failures = new ArrayList<>();
		for (double knob : R9_KNOBS) {
			for (double[] bearings : R9_TRAILS) {
				for (int p = 0; p < 10; p++) {
					double phase  = 0.3 * p;
					double vertex = r9Vertex(60.0 + phase, bearings);
					cornerSpeed = knob;
					start(MAX, 1.0);
					List<Tick> ticks = driveFed(r9Trail(60.0 + phase, bearings));

					double worst = 0.0;
					for (Tick tick : ticks) {
						worst = Math.max(worst, Math.min(segmentDistance(tick.x, tick.z, 0, 0, 0, vertex),
						                                 segmentDistance(tick.x, tick.z, 0, vertex, 80, vertex)));
					}
					if (worst > ROAD_HALF) {
						failures.add("knob " + knob + " trail " + bearings[0] + "/" + bearings[5] + " phase " + phase
						             + " off the road by " + worst);
					}
				}
			}
		}
		assertTrue(failures.isEmpty(), failures.size() + " of 60 runs left the road: " + failures);
	}

	@Test
	@DisplayName("T-1141 r9Trails_speedsUpAfterTheBend: guard, the cap is released once the car is round and lined up: above 0.7 within 60 ticks")
	void r9Trails_speedsUpAfterTheBend() {
		List<String> failures = new ArrayList<>();
		for (double knob : R9_KNOBS) {
			for (double[] bearings : R9_TRAILS) {
				for (int p = 0; p < 10; p++) {
					double phase = 0.3 * p;
					cornerSpeed = knob;
					start(MAX, 1.0);
					List<Tick> ticks = driveFed(r9Trail(60.0 + phase, bearings));

					int round = -1;
					for (int i = 0; i < ticks.size(); i++) {
						if (ticks.get(i).yawAfter <= -80.0f) {
							round = i;
							break;
						}
					}
					double best = 0.0;
					for (int i = Math.max(round, 0); round >= 0 && i < Math.min(ticks.size(), round + 60); i++) {
						best = Math.max(best, ticks.get(i).storedAfter);
					}
					if (round < 0 || best <= 0.7) {
						failures.add("knob " + knob + " trail " + bearings[0] + "/" + bearings[5] + " phase " + phase
						             + " round at tick " + round + " best " + best);
					}
				}
			}
		}
		assertTrue(failures.isEmpty(), failures.size() + " of 60 runs stayed capped after the bend: " + failures);
	}

	@Test
	@DisplayName("T-1141 r9LaneJog_speedsUpAfterTheJog: guard, a 48.6 degree 3-block jog on a fed window: back above 0.7 within 40 ticks")
	void r9LaneJog_speedsUpAfterTheJog() {
		List<String> failures = new ArrayList<>();
		for (int p = 0; p < 10; p++) {
			double         first = 60.0 + 0.3 * p;
			double         jogX  = 3.0 * Math.sin(Math.toRadians(48.6));
			double         jogZ  = first + 3.0 * Math.cos(Math.toRadians(48.6));
			List<Location> full  = new ArrayList<>(leg(0, 0, 0, first, 3.0));
			full.add(at(jogX, jogZ));
			full.addAll(leg(jogX, jogZ, jogX, jogZ + 120.0, 3.0));
			start(MAX, 1.0);

			int passed = -1;
			int i      = 0;
			for (; i < MAX_TICKS; i++) {
				if (i % 20 == 0) {
					session.setSteerPath(r9Window(full));
				}
				task.run();
				if (posZ > jogZ + 2.0) {
					passed = i;
					break;
				}
			}
			double best = 0.0;
			for (int k = 0; passed >= 0 && k < 40; k++) {
				i++;
				if (i % 20 == 0) {
					session.setSteerPath(r9Window(full));
				}
				task.run();
				best = Math.max(best, stored(applied.size() - 1));
			}
			if (passed < 0 || best <= 0.7) {
				failures.add("phase " + 0.3 * p + " passed " + passed + " best " + best);
			}
		}
		assertTrue(failures.isEmpty(), "the car stayed capped after the jog: " + failures);
	}

	// ------------------------------------------------------------------ T-1136: the latch must let go

	/**
	 * Runs ticks on the given path until the car is at the corner cap (the latch is set), then returns.
	 */
	private void driveUntilCapped(List<Location> path) {
		session.setSteerPath(path);
		for (int i = 0; i < MAX_TICKS; i++) {
			task.run();
			if (posZ > 20.0 && stored(applied.size() - 1) <= CORNER + EPS) {
				return;
			}
		}
		throw new AssertionError("the car never reached the corner cap");
	}

	private double bestSpeedOver(int ticks) {
		double best = 0.0;
		for (int i = 0; i < ticks; i++) {
			task.run();
			best = Math.max(best, stored(applied.size() - 1));
		}
		return best;
	}

	@Test
	@DisplayName("T-1136 latch_pathSwapToStraight_speedsUp: the corner leaves the path (a refreshed path): back above 0.7 within 60 ticks")
	void latch_pathSwapToStraight_speedsUp() {
		driveUntilCapped(lPath(30));

		session.setSteerPath(leg(posX, posZ, posX, posZ + 120.0, 3.0));

		double best = bestSpeedOver(60);
		assertTrue(best > 0.7, "the corner is gone from the path but the car stayed capped, best speed " + best);
	}

	@Test
	@DisplayName("T-1136 latch_laneJog_speedsUpAfterTheJog: a 47 degree lane jog latches and then the 110-block straight runs at full speed")
	void latch_laneJog_speedsUpAfterTheJog() {
		List<Location> path = new ArrayList<>(leg(0, 0, 0, 40, 3.0));
		path.add(at(-3.2, 43.0));
		path.addAll(leg(-3.2, 43.0, -3.2, 160.0, 3.0));
		session.setSteerPath(path);

		int passed = -1;
		for (int i = 0; i < MAX_TICKS; i++) {
			task.run();
			if (posZ > 50.0) {
				passed = i;
				break;
			}
		}
		assertTrue(passed >= 0, "the car passed the jog");

		double best = bestSpeedOver(60);
		assertTrue(best > 0.7, "past the jog the car stayed capped, best speed " + best);
	}

	@Test
	@DisplayName("T-1136 latch_forgetsTheBend_laterSharpCornerIsCapped: right turn to east, a gentle left curve back, then a sharp right is capped (measured from approachYaw plus CORNER_LEAD)")
	void latch_forgetsTheBend_laterSharpCornerIsCapped() {
		// bearings: north (0), east (-90), curve left to -70 then -50 (20 degrees each: never sharp), then -100 (50 off the
		// heading -50, so sharp, yet within 45 degrees of the first bend's bearing -90)
		double[] p3 = {40 + 20 * Math.sin(Math.toRadians(70)), 40 + 20 * Math.cos(Math.toRadians(70))};
		double[] p4 = {p3[0] + 40 * Math.sin(Math.toRadians(50)), p3[1] + 40 * Math.cos(Math.toRadians(50))};
		double[] p5 = {p4[0] + 60 * Math.sin(Math.toRadians(100)), p4[1] + 60 * Math.cos(Math.toRadians(100))};

		List<Location> path = new ArrayList<>(leg(0, 0, 0, 40, 3.0));
		path.addAll(leg(0, 40, 40, 40, 3.0));
		path.addAll(leg(40, 40, p3[0], p3[1], 3.0));
		path.addAll(leg(p3[0], p3[1], p4[0], p4[1], 3.0));
		path.addAll(leg(p4[0], p4[1], p5[0], p5[1], 3.0));

		List<Tick> ticks = drive(path);

		Tick entry = null;
		for (Tick tick : ticks) {
			if (Math.hypot(p4[0] - tick.xBefore, p4[1] - tick.zBefore) <= 3.0) {
				entry = tick;
				break;
			}
		}
		assertTrue(entry != null, "the car reached the second corner");
		assertTrue(entry.storedAfter <= CORNER + BRAKE + 1e-6,
		           "the later sharp corner was taken uncapped at " + entry.storedAfter);
	}

	@Test
	@DisplayName("T-1137 latch_windowEndsAtTheBend_keepsTheCap: a refreshed steer window that ends short of the bend keeps the cap")
	void latch_windowEndsAtTheBend_keepsTheCap() {
		driveUntilCapped(lPath(30));

		// the next consumed window: it ends 6 blocks ahead, short of the vertex (0, 40); the bend is in a later window
		session.setSteerPath(leg(posX, posZ, 0, posZ + 6.0, 3.0));

		for (int i = 0; i < 5; i++) {
			task.run();
			assertTrue(stored(applied.size() - 1) <= CORNER + EPS,
			           "the cap dropped before the apex, stored speed " + stored(applied.size() - 1) + " at z " + posZ);
		}
	}

	@Test
	@DisplayName("T-1136 m10 latch_debugOff_noNpcCarTickSample: a debug-off NPC session never samples the car")
	void latch_debugOff_noNpcCarTickSample() {
		session.setSteerPath(leg(0, 0, 0, 120, 3.0));
		for (int i = 0; i < 60; i++) {
			task.run();
		}

		verify(bukkitEntity, org.mockito.Mockito.never()).isOnGround();
	}

	// ------------------------------------------------------------------ T-1148: the second corner of an S-bend

	@Test
	@DisplayName("T-1148 sBend_secondCornerCapped: +Z 40, sharp right for M blocks, sharp left back to +Z (M 8, 9, 10): on the road, capped at the second vertex")
	void sBend_secondCornerCapped() {
		List<String> failures = new ArrayList<>();
		for (double between : new double[] {8.0, 9.0, 10.0}) {
			start(MAX, 1.0);
			List<Location> path = new ArrayList<>(leg(0, 0, 0, 40, 3.0));
			path.addAll(leg(0, 40, between, 40, 3.0));
			path.addAll(leg(between, 40, between, 100, 3.0));

			double worstOff   = 0.0;
			double fastestAtB = 0.0;
			for (Tick tick : drive(path)) {
				double off = Math.min(segmentDistance(tick.x, tick.z, 0, 0, 0, 40),
				                      Math.min(segmentDistance(tick.x, tick.z, 0, 40, between, 40),
				                               segmentDistance(tick.x, tick.z, between, 40, between, 100)));
				worstOff = Math.max(worstOff, off);
				if (Math.hypot(tick.xBefore - between, tick.zBefore - 40) <= 3.0) {
					fastestAtB = Math.max(fastestAtB, tick.storedAfter);
				}
			}
			if (worstOff > ROAD_HALF) {
				failures.add("M " + between + " left the road by " + worstOff);
			}
			if (fastestAtB > CORNER + BRAKE + 1e-6) {
				failures.add("M " + between + " took the second corner at " + fastestAtB);
			}
		}
		assertTrue(failures.isEmpty(), "the S-bend's second corner was taken uncapped: " + failures);
	}

	@Test
	@DisplayName("T-1148 m2 gentleBendAfterSharpCorner_runsFlatOut: a 35 degree bend 40 blocks after a sharp corner runs at 0.8")
	void gentleBendAfterSharpCorner_runsFlatOut() {
		start(MAX, 1.0);
		double         radians = Math.toRadians(35.0);
		List<Location> path    = new ArrayList<>(leg(0, 0, 0, 40, 3.0));
		path.addAll(leg(0, 40, 40, 40, 3.0));
		path.addAll(leg(40, 40, 40 + 60 * Math.cos(radians), 40 + 60 * Math.sin(radians), 3.0));

		int seen = 0;
		for (Tick tick : drive(path)) {
			if (tick.xBefore >= 28.0 && tick.xBefore <= 62.0) {
				seen++;
				assertTrue(tick.storedAfter >= MAX - 1e-6,
				           "the gentle bend was capped: stored " + tick.storedAfter + " at x " + tick.xBefore);
			}
		}
		assertTrue(seen > 10, "the car drove the stretch, ticks " + seen);
	}

	@Test
	@DisplayName("T-1148 m3 brakeLookahead_marginIsOnePointFivePlusTheLead: first braking tick pinned against 1.5 + 0.6 over shifted vertices")
	void brakeLookahead_marginIsOnePointFivePlusTheLead() {
		double margin = MARGIN + 0.6;
		for (double first = 40.0; first < 41.9; first += 0.1) {
			start(MAX, 1.0);
			List<Tick> ticks = drive(bendPath(first, 90.0, 30.0));

			int firstBrake = -1;
			for (int i = 0; i < ticks.size(); i++) {
				if (ticks.get(i).braked()) {
					firstBrake = i;
					break;
				}
			}
			assertTrue(firstBrake >= 0, "first " + first + ": the car braked for the corner");

			for (int i = 0; i <= firstBrake; i++) {
				Tick   tick     = ticks.get(i);
				double distance = first - tick.zBefore;
				double next     = Math.min(MAX, tick.storedBefore + ACCEL);
				boolean brakes  = tick.storedBefore > CORNER
				                  && distance - next - slowSum(next, CORNER, 1.0) < margin;
				assertEquals(i == firstBrake, brakes,
				             "first " + first + " tick " + i + " distance " + distance + " speed " + tick.storedBefore);
			}
		}
	}

	// ------------------------------------------------------------------ r13 acc-fix: the recorded t3 trail (S corner B)

	/**
	 * The runner trail the cnc231-r13 PCAR-12e t3 acceptance recorded (3-block legs, world coordinates, heading east then
	 * the S round x 150): cars 46 and 56 took corner B at 9-10 blocks per second and ran 1.78 and 3.64 blocks off it.
	 */
	private static final double[][] T3_TRAIL = {
			{45.5, 300.5}, {49.7, 300.5}, {53.2, 300.5}, {56.8, 300.5}, {59.9, 300.5}, {63.0, 300.5}, {66.5, 300.5}, {69.9, 300.5}, {73.0, 300.5}, {76.6, 300.5}, {79.8, 300.5}, {83.5, 300.5}, {87.3, 300.5}, {91.2, 300.5}, {94.4, 300.5}, {98.1, 300.5}, {102.0, 300.5}, {106.8, 300.5}, {111.0, 300.5}, {115.8, 300.5}, {120.6, 300.5}, {125.2, 300.5}, {130.0, 300.5}, {134.2, 300.5}, {138.5, 300.5}, {143.2, 300.5}, {146.6, 300.5}, {150.6, 301.2}, {152.7, 303.8}, {150.7, 306.2}, {150.4, 309.6}, {153.6, 312.0}, {157.5, 313.2}, {162.1, 312.7}, {166.3, 310.7}, {170.4, 308.2}, {174.7, 307.0}, {178.5, 307.0}, {182.0, 307.9}, {186.2, 310.0}, {190.3, 312.4}, {194.4, 313.2}, {198.6, 312.8}, {203.2, 311.3}, {207.4, 309.1}, {212.0, 307.8}, {215.8, 308.0}, {220.0, 309.7}, {224.1, 312.1}, {228.5, 313.5}, {231.9, 313.3}
	};

	@Test
	@DisplayName("r13 t3Trail_shortWindows_stayWithinRoad: the recorded S trail, steer windows cut to 3 or 4 points (the bend often missing), renewed every 4, 5 or 6 ticks, from three starts at rest: within 3.5 blocks of it and at most 0.2 over the corner speed near corner B")
	void t3Trail_shortWindows_stayWithinRoad() {
		List<String> failures = new ArrayList<>();
		// three starts, each at rest: the recorded one, and one a few blocks before and after corner A
		for (double[] begin : new double[][] {{45.5, 300.5, -90.0}, {150.22, 304.73, 0.0}, {143.78, 300.5, -90.0}}) {
			for (int points : new int[] {3, 4}) {
				for (int period : new int[] {4, 5, 6}) {
					start(MAX, 1.0);
					bodyLocation = new Location(world, begin[0], 64, begin[1], (float) begin[2], 0f);
					posX         = begin[0];
					posZ         = begin[1];
					task         = new VehicleMovementTask(session, carService, config);

					List<Location> trail = new ArrayList<>();
					for (double[] point : T3_TRAIL) {
						trail.add(at(point[0], point[1]));
					}

					double worst      = 0.0;
					double fastestAtB = 0.0;
					for (int i = 0; i < MAX_TICKS; i++) {
						if (i % period == 0) {
							int    nearest = 0;
							double best    = Double.MAX_VALUE;
							for (int k = 0; k < trail.size(); k++) {
								double distance = Math.hypot(trail.get(k).getX() - posX, trail.get(k).getZ() - posZ);
								if (distance < best) {
									best    = distance;
									nearest = k;
								}
							}
							session.setSteerPath(new ArrayList<>(trail.subList(nearest, Math.min(trail.size(), nearest + points))));
						}
						double xBefore = posX;
						double zBefore = posZ;
						task.run();
						// 0.50 b/t is the hold-zone re-arm after a release (T-1147 family), not the cap 0.30
						if (Math.hypot(xBefore - 150.0, zBefore - 310.0) <= 3.0) {
							fastestAtB = Math.max(fastestAtB, stored(applied.size() - 1));
						}
						double off = Double.MAX_VALUE;
						for (int k = 0; k + 1 < T3_TRAIL.length; k++) {
							off = Math.min(off, segmentDistance(posX, posZ, T3_TRAIL[k][0], T3_TRAIL[k][1], T3_TRAIL[k + 1][0],
							                                    T3_TRAIL[k + 1][1]));
						}
						worst = Math.max(worst, off);
						if (i > 0 && stored(applied.size() - 1) <= 0.0) {
							break;
						}
					}
					String cell = "start (" + begin[0] + ", " + begin[1] + ") yaw " + begin[2] + " window " + points + " period " + period;
					if (worst > ROAD_HALF) {
						failures.add(cell + " left the trail by " + worst);
					}
					if (fastestAtB > CORNER + 0.2 + 1e-6) {
						failures.add(cell + " took corner B at " + fastestAtB + " blocks per tick");
					}
				}
			}
		}
		assertTrue(failures.isEmpty(), "the S corner B was run wide or fast: " + failures);
	}
}
