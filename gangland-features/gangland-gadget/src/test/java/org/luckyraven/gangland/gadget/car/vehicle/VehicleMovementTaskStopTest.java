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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * Lane gadget-speed-stop (council C-96, probe finding F1, acceptance row cnc231-PCAR-3): an NPC-driven car brakes in
 * time for the end of its path instead of keeping the pedal down until the last point is within
 * {@link VehicleMovementTask#PATH_ARRIVE}.
 *
 * <p>Unlike {@code VehicleMovementTaskNpcTest} the car really moves here: the {@code updateMovement} answer advances
 * the entity by the applied speed along the yaw (Bukkit yaw 0 faces +Z, the same maths as {@code MinecartVehicle}), so
 * every test drives the task tick by tick over a straight path along +Z with the real sports_car numbers (top speed 0.8,
 * acceleration 0.04, deceleration 0.02, hard brake x 3 = 0.06 per braking tick).
 *
 * <p>Design note pinned here (it corrects the lane brief's literal R1, see the lane report): a tick that pedals moves the
 * car before the next decision, so "brake once distance <= stopDistance + STOP_MARGIN" alone ends the stop between 0.7
 * and 1.5 blocks from the last point (and past it at speed multiplier 2.0). The pinned rule is the one-tick lookahead:
 * the pedal stays down only while, after this tick's own move at the speed it would reach, the car could still brake to
 * rest with {@link VehicleMovementTask#STOP_MARGIN} to spare. That keeps the rest distance in [1.5, ~2.4].
 */
@DisplayName("VehicleMovementTask - NPC speed-aware stop")
class VehicleMovementTaskStopTest {

	private static final double EPS       = 1e-9;
	private static final double MAX       = 0.8;
	private static final double ACCEL     = 0.04;
	private static final double BRAKE     = 0.02 * 3.0;
	private static final double MARGIN    = 1.5;
	private static final double ARRIVE    = 3.0;
	private static final int    MAX_TICKS = 700;

	/**
	 * One tick: the horizontal distance to the last path point before it, the stored speed before and after, the
	 * heading after, and the entity z after.
	 */
	private record Tick(double distanceBefore, double storedBefore, double storedAfter, float yawAfter, double zAfter) {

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
	private Location lastPoint;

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

		config = mock(GadgetPhysicsConfig.class);
		when(config.getCarMoveIntervalTicks()).thenReturn(4);
		when(config.getCarHardBrakeMultiplier()).thenReturn(3.0);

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
	 * Signed blocks still to go to the last point (every path here runs along +Z at x 0): negative once the car is past it.
	 */
	private double distanceToLast() {
		return lastPoint.getZ() - posZ;
	}

	private double lastStored() {
		return applied.isEmpty() ? 0.0 : applied.get(applied.size() - 1) / multiplier;
	}

	/**
	 * Distance the car still covers when it brakes from the stored speed with the real brake step: every braking tick
	 * lowers the stored speed first and then moves by the scaled result.
	 */
	private double brakeSum(double stored, double scale) {
		double speed = stored;
		double sum   = 0.0;
		while (speed > 0.0) {
			speed = Math.max(0.0, speed - BRAKE);
			sum += scale * speed;
		}
		return sum;
	}

	/**
	 * The pinned rule: pedalling this tick would leave no room to stop with the margin.
	 */
	private boolean pedalLeavesNoRoom(double distance, double stored, double scale) {
		double next = Math.min(MAX, stored + ACCEL);
		return distance - scale * next - brakeSum(next, scale) < MARGIN;
	}

	/**
	 * Drives the path tick by tick until the car is at rest again (or the tick cap), recording every tick.
	 */
	private List<Tick> driveToRest(List<Location> path) {
		lastPoint = path.get(path.size() - 1);
		session.setSteerPath(path);

		List<Tick> ticks = new ArrayList<>();
		for (int i = 0; i < MAX_TICKS; i++) {
			double distanceBefore = distanceToLast();
			double storedBefore   = lastStored();
			task.run();
			double stored = lastStored();
			ticks.add(new Tick(distanceBefore, storedBefore, stored, yaws.get(yaws.size() - 1), posZ));
			if (i > 0 && stored <= 0.0) {
				break;
			}
		}
		return ticks;
	}

	// ------------------------------------------------------------------ constant and helper

	@Test
	@DisplayName("stopMargin_isOnePointFive: the constant the cop side and the acceptance row pin (R1)")
	void stopMargin_isOnePointFive() {
		assertEquals(1.5, VehicleMovementTask.STOP_MARGIN, 0.0);
	}

	@Test
	@DisplayName("stopDistance_sportsCar_isTheSumOfTheRealBrakeSteps: 13 braking ticks from 0.8 cover 4.94 blocks")
	void stopDistance_sportsCar_isTheSumOfTheRealBrakeSteps() {
		double expected = 0.0;
		double speed    = MAX;
		while (speed > 0.0) {
			speed = Math.max(0.0, speed - BRAKE);
			expected += speed;
		}

		assertEquals(4.94, expected, 1e-9, "precondition: the discrete sum (the closed form says 4.933)");
		assertEquals(4.94, task.stopDistance(MAX, car), 1e-9, "same step, same order as updateSpeed + updateMovement");
	}

	@Test
	@DisplayName("stopDistance_atRestOrReversing_isZeroNeverNegative")
	void stopDistance_atRestOrReversing_isZeroNeverNegative() {
		assertEquals(0.0, task.stopDistance(0.0, car), 0.0);
		assertEquals(0.0, task.stopDistance(-0.3, car), 0.0);
		assertEquals(0.0, task.stopDistance(0.05, car), 0.0, "below one brake step the next tick already stops it");
		assertTrue(task.stopDistance(0.07, car) > 0.0);
	}

	@Test
	@DisplayName("stopDistance_speedMultiplier_scalesTheFigure: multiplier 0.5 and 2.0 scale the covered distance (R3)")
	void stopDistance_speedMultiplier_scalesTheFigure() {
		session.setSpeedMultiplier(0.5);
		assertEquals(2.47, task.stopDistance(MAX, car), 1e-9);

		session.setSpeedMultiplier(2.0);
		assertEquals(9.88, task.stopDistance(MAX, car), 1e-9);
	}

	@Test
	@DisplayName("stopDistance_matchesWhatTheCarReallyCoversWhenItBrakes: measured through the task, multiplier 0.5/1/2")
	void stopDistance_matchesWhatTheCarReallyCoversWhenItBrakes() {
		for (double scale : new double[]{0.5, 1.0, 2.0}) {
			start(MAX, scale);
			session.setSteerPath(List.of(at(0, 500)));
			for (int i = 0; i < 20; i++) {
				task.run();
			}
			assertEquals(MAX, lastStored(), EPS, "precondition: cruising at top speed, multiplier " + scale);

			double before = posZ;
			session.setSteerPath(List.of());
			for (int i = 0; i < 40 && lastStored() > 0.0; i++) {
				task.run();
			}

			assertEquals(0.0, lastStored(), EPS);
			assertEquals(posZ - before, task.stopDistance(MAX, car), 1e-9, "multiplier " + scale);
		}
	}

	// ------------------------------------------------------------------ the stop

	@Test
	@DisplayName("fullSpeed_straight_stopsShortOfLastPoint: last point 40 ahead -> never closer than 1.5, rests within the band")
	void fullSpeed_straight_stopsShortOfLastPoint() {
		List<Tick> ticks = driveToRest(List.of(at(0, 40)));

		double rest = distanceToLast();
		assertEquals(0.0, lastStored(), EPS, "the car comes to rest");
		for (Tick tick : ticks) {
			assertTrue(40 - tick.zAfter() >= MARGIN - 1e-6, "never closer than the margin, was " + (40 - tick.zAfter()));
		}
		assertTrue(rest >= MARGIN - 1e-6, "rest distance " + rest);
		assertTrue(rest <= ARRIVE + task.stopDistance(MAX, car), "no further than PATH_ARRIVE + one brake distance: " + rest);
		assertEquals(MAX, ticks.stream().mapToDouble(Tick::storedAfter).max().orElse(0), EPS,
		             "it did reach full speed before braking");
	}

	@Test
	@DisplayName("restDistance_sweepOfLastPointOffsets_neverCloserThanMargin: 31 offsets x multiplier 0.5/1/2 (PCAR-3)")
	void restDistance_sweepOfLastPointOffsets_neverCloserThanMargin() {
		for (double scale : new double[]{1.0, 0.5, 2.0}) {
			for (int step = 0; step <= 30; step++) {
				double last = 30.0 + step * 0.1;
				start(MAX, scale);

				driveToRest(List.of(at(0, last)));

				double rest = distanceToLast();
				assertEquals(0.0, lastStored(), EPS, "at rest: last point " + last + " multiplier " + scale);
				assertTrue(posZ <= last - MARGIN + 1e-6,
				           "centre stays " + MARGIN + " short of the last point " + last + " at multiplier " + scale
				           + " (rest distance " + rest + ")");
				assertTrue(rest <= ARRIVE + task.stopDistance(MAX, car) + 1e-9, "band: " + rest);
			}
		}
	}

	@Test
	@DisplayName("brakeStartsWhenAPedalTickLeavesNoRoom: every tick brakes or pedals exactly as the rule says, multiplier 0.5/1/2")
	void brakeStartsWhenAPedalTickLeavesNoRoom() {
		for (double scale : new double[]{1.0, 0.5, 2.0}) {
			start(MAX, scale);

			List<Tick> ticks    = driveToRest(List.of(at(0, 40)));
			boolean    braked   = false;
			double     firstBrakeDistance = -1;
			float      yawBefore = 0f;
			for (Tick tick : ticks) {
				if (tick.distanceBefore() > ARRIVE) {
					double margin = tick.distanceBefore() - scale * Math.min(MAX, tick.storedBefore() + ACCEL)
					                - brakeSum(Math.min(MAX, tick.storedBefore() + ACCEL), scale);
					if (Math.abs(margin - MARGIN) > 1e-6) {
						boolean mustBrake = pedalLeavesNoRoom(tick.distanceBefore(), tick.storedBefore(), scale);
						if (mustBrake || braked) {
							assertEquals(Math.max(0.0, tick.storedBefore() - BRAKE), tick.storedAfter(), EPS,
							             "brakes by the hard-brake step at distance " + tick.distanceBefore() + ", multiplier "
							             + scale);
							assertEquals(yawBefore, tick.yawAfter(), 0.0001f, "the heading is kept while braking");
							if (!braked) {
								firstBrakeDistance = tick.distanceBefore();
							}
							braked = true;
						} else {
							assertEquals(Math.min(MAX, tick.storedBefore() + ACCEL), tick.storedAfter(), EPS,
							             "pedal stays down at distance " + tick.distanceBefore() + ", multiplier " + scale);
						}
					}
				}
				yawBefore = tick.yawAfter();
			}

			assertTrue(braked, "the path end was reached with a brake, multiplier " + scale);
			if (scale == 1.0) {
				double stop = task.stopDistance(MAX, car);
				assertTrue(firstBrakeDistance > stop + MARGIN && firstBrakeDistance <= stop + MARGIN + MAX + 1e-9,
				           "the first braking tick is one tick of lookahead above stopDistance + 1.5 (about 6.44): "
				           + firstBrakeDistance);
			}
		}
	}

	@Test
	@DisplayName("farLastPoint_keepsFullSpeed: last point 60 ahead -> no braking tick in the first 20 ticks")
	void farLastPoint_keepsFullSpeed() {
		assertTrue(60 - 9 > task.stopDistance(MAX, car) + MARGIN + MAX, "precondition: nowhere near the brake zone");

		lastPoint = at(0, 60);
		session.setSteerPath(List.of(lastPoint));
		double previous = 0.0;
		for (int i = 0; i < 20; i++) {
			task.run();
			double stored = lastStored();
			assertEquals(Math.min(MAX, previous + ACCEL), stored, EPS, "tick " + i + " accelerates");
			previous = stored;
		}
		assertEquals(MAX, previous, EPS);
	}

	@Test
	@DisplayName("crawl_unchanged: a slow follower keeps the pedal down until the path empties, then brakes as today (R4)")
	void crawl_unchanged() {
		start(0.2, 1.0);
		assertTrue(task.stopDistance(0.2, car) + MARGIN < ARRIVE, "precondition: crawl speed stays inside the arrival radius");

		List<Tick> ticks = driveToRest(List.of(at(0, 5)));

		int pedalTicks = 0;
		for (Tick tick : ticks) {
			if (tick.distanceBefore() > ARRIVE) {
				assertEquals(Math.min(0.2, tick.storedBefore() + ACCEL), tick.storedAfter(), EPS,
				             "pedal down until the path empties, distance " + tick.distanceBefore());
				pedalTicks++;
			} else {
				assertTrue(tick.storedAfter() <= tick.storedBefore() + EPS, "after the point is dropped it only slows");
			}
		}
		assertTrue(pedalTicks >= 5, "it really drove toward the point first");
		assertEquals(0.0, lastStored(), EPS);
		assertTrue(distanceToLast() >= MARGIN - 1e-6);
	}

	// ------------------------------------------------------------------ R5 / R7

	@Test
	@DisplayName("fromRest_pointsLeft_drivesOnThenStops: a point 4 and a point 12 ahead of a car at rest -> no deadlock, rest in the band")
	void fromRest_pointsLeft_drivesOnThenStops() {
		for (double last : new double[]{4.0, 12.0}) {
			start(MAX, 1.0);

			List<Tick> ticks = driveToRest(List.of(at(0, last)));

			double rest = distanceToLast();
			assertTrue(ticks.get(0).storedAfter() > 0.0, "it drives on from rest toward " + last);
			assertTrue(posZ > 0.5, "it moved, last point " + last);
			assertEquals(0.0, lastStored(), EPS, "and ends at rest, last point " + last);
			assertTrue(rest >= MARGIN - 1e-6, "not closer than the margin: " + rest);
			assertTrue(rest <= ARRIVE + task.stopDistance(MAX, car), "not further than the band: " + rest);

			for (int i = 0; i < 5; i++) {
				task.run();
				assertEquals(0.0, lastStored(), EPS, "stays at rest, no creep past the margin");
			}
			assertTrue(distanceToLast() >= MARGIN - 1e-6);
		}
	}

	@Test
	@DisplayName("severalPoints_stopsShortOfTheLastOne: the intermediate points are passed at speed, the last one is respected")
	void severalPoints_stopsShortOfTheLastOne() {
		driveToRest(List.of(at(0, 6), at(0, 20), at(0, 45)));

		assertEquals(0.0, lastStored(), EPS);
		assertTrue(posZ <= 45 - MARGIN + 1e-6, "centre " + posZ + " stays short of the last point");
		assertTrue(distanceToLast() <= ARRIVE + task.stopDistance(MAX, car));
	}

	@Test
	@DisplayName("onePoint_emptyPath_pointBehind_noException: R7")
	void onePoint_emptyPath_pointBehind_noException() {
		// one point: the whole stop works with a path of length one
		assertDoesNotThrow(() -> driveToRest(List.of(at(0, 40))));
		assertEquals(0.0, lastStored(), EPS);
		assertTrue(distanceToLast() >= MARGIN - 1e-6, "one point: rests " + distanceToLast() + " short");

		// empty path with the pedal down: nothing to steer to, the car stays put
		start(MAX, 1.0);
		session.setSteerPath(List.of());
		assertDoesNotThrow(() -> {
			for (int i = 0; i < 5; i++) {
				task.run();
			}
		});
		assertEquals(0.0, lastStored(), EPS);

		// a point with a null world: only x/z count, nothing reads the world
		start(MAX, 1.0);
		assertDoesNotThrow(() -> driveToRest(List.of(new Location(null, 0, 64, 40))));
		assertEquals(0.0, lastStored(), EPS);
		assertTrue(40 - posZ >= MARGIN - 1e-6, "null-world point: rests " + (40 - posZ) + " short");

		// a last point behind a cruising car: brakes or coasts, never accelerates, never reverses, never throws
		start(MAX, 1.0);
		session.setSteerPath(List.of(at(0, 500)));
		for (int i = 0; i < 25; i++) {
			task.run();
		}
		assertEquals(MAX, lastStored(), EPS, "precondition: cruising");
		session.setSteerPath(List.of(at(0, posZ - 10)));
		double previous = lastStored();
		for (int i = 0; i < 30; i++) {
			assertDoesNotThrow(() -> task.run());
			double stored = lastStored();
			assertTrue(stored <= previous + EPS, "never speeds up toward a point behind it");
			assertTrue(stored >= 0.0, "never reverses");
			previous = stored;
		}
		assertFalse(fired.stream().anyMatch(event -> event.getClass().getSimpleName().equals("CarMoveEvent")),
		            "an NPC session still fires no CarMoveEvent");
	}
}
