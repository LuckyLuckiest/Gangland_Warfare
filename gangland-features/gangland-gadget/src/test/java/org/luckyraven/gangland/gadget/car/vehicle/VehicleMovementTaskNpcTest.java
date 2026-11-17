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
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.events.vehicle.CarMoveEvent;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-CAR-10 / P-CAR-11 movement half (lane gadget-npc-drive, brief R2-R5): the movement task steers an NPC session
 * along its path (drop what is reached, turn at the car's own rate, brake when nothing is left), watches the NPC body
 * instead of a player, and never fires a {@link CarMoveEvent}. The player path is pinned by the last test (and by
 * {@code VehicleMovementTaskTest}, which stays unedited).
 *
 * <p>The car stands still at the origin (the entity mock answers the same location every tick), so a path point is
 * reached only when the test puts it within {@link VehicleMovementTask#PATH_ARRIVE} of the origin. Bukkit yaw: 0 faces
 * +Z, 90 faces -X, so a goal at yaw 90 is to the right of a heading of 0.
 */
@DisplayName("VehicleMovementTask - NPC steering, pedal and guards")
class VehicleMovementTaskNpcTest {

	private static final double EPS = 1e-9;

	private BukkitStatics              bukkit;
	private MockedStatic<ParticleUtil> particles;
	private final List<Event>          fired  = new ArrayList<>();
	private final List<Double>         speeds = new ArrayList<>();
	private final List<Float>          yaws   = new ArrayList<>();

	private World               world;
	private BukkitScheduler     scheduler;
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

		scheduler = mock(BukkitScheduler.class);
		BukkitTask scheduled = mock(BukkitTask.class);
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
		when(entity.getLocation()).thenAnswer(invocation -> new Location(world, 0, 64, 0));
		doAnswer(invocation -> {
			speeds.add(invocation.getArgument(0));
			yaws.add(invocation.getArgument(1));
			return null;
		}).when(entity).updateMovement(anyDouble(), anyFloat());

		bodyLocation = new Location(world, 0, 64, 0, 0f, 0f);
		body         = mock(LivingEntity.class);
		when(body.getUniqueId()).thenReturn(UUID.randomUUID());
		when(body.isValid()).thenReturn(true);
		when(body.isDead()).thenReturn(false);
		when(body.getVehicle()).thenReturn(bukkitEntity);
		when(body.getLocation()).thenAnswer(invocation -> bodyLocation);

		car = Car.builder()
		         .carId("sports_car")
		         .displayName("Sports Car")
		         .itemMaterial(Material.MINECART)
		         .lore(List.of())
		         .maxSpeed(0.8)
		         .acceleration(0.5)
		         .deceleration(0.02)
		         .turnSpeed(4.0)
		         .maxHealth(100.0)
		         .fuelEnabled(false)
		         .maxDurability(500)
		         .build();

		config = mock(GadgetPhysicsConfig.class);
		when(config.getCarMoveIntervalTicks()).thenReturn(4);
		when(config.getCarHardBrakeMultiplier()).thenReturn(3.0);

		carService = mock(CarService.class);

		session = VehicleSession.npcDriven(entity, car, body, UUID.randomUUID(), 500, 0, 0, ExhaustSide.LEFT);
		session.setInput(true, false, false, false);
		task = new VehicleMovementTask(session, carService, config);
	}

	@AfterEach
	void tearDown() {
		particles.close();
		bukkit.close();
	}

	// ------------------------------------------------------------------ helpers

	private Location at(double x, double z) {
		return new Location(world, x, 64, z);
	}

	/**
	 * A point {@code distance} blocks from the origin in Bukkit yaw direction {@code yaw}.
	 */
	private Location ahead(float yaw, double distance) {
		Location origin = new Location(world, 0, 64, 0, yaw, 0f);
		return origin.clone().add(origin.getDirection().multiply(distance));
	}

	private void tick(int times) {
		for (int i = 0; i < times; i++) {
			task.run();
		}
	}

	private void schedule() {
		task.runTaskTimer(mock(JavaPlugin.class), 1L, 1L);
	}

	private float lastYaw() {
		return yaws.get(yaws.size() - 1);
	}

	private double lastSpeed() {
		return speeds.get(speeds.size() - 1);
	}

	private static float norm(float yaw) {
		return ((yaw % 360f) + 360f) % 360f;
	}

	/**
	 * Two ticks toward a far goal straight ahead: the car stands at yaw 0 and has reached its top speed 0.8.
	 */
	private void cruise() {
		session.setSteerPath(List.of(ahead(0f, 50)));
		tick(2);
		assertEquals(0.8, lastSpeed(), EPS, "precondition: the car cruises at top speed");
	}

	// ------------------------------------------------------------------ constant

	@Test
	@DisplayName("pathArrive_isThree: the arrival radius the cop side pins too (D-231-02)")
	void pathArrive_isThree() {
		assertEquals(3.0, VehicleMovementTask.PATH_ARRIVE, 0.0);
	}

	@Test
	@DisplayName("constructor_npcSession_noNpeOnNullDriver: the heading is read from the NPC body")
	void constructor_npcSession_noNpeOnNullDriver() {
		assertDoesNotThrow(() -> new VehicleMovementTask(session, carService, config));
	}

	// ------------------------------------------------------------------ path

	@Test
	@DisplayName("reachedPoint_droppedSameTick: a point 2.5 blocks away is dropped that tick, the car turns to the next")
	void reachedPoint_droppedSameTick() {
		Location second = ahead(90f, 50);
		session.setSteerPath(List.of(at(0, 2.5), second));

		tick(1);

		assertEquals(90f, norm(lastYaw()), 0.01f, "heading toward the second point in the same tick");
		assertEquals(second, session.steerGoal(), "the reached point is gone from the path");
	}

	@Test
	@DisplayName("severalReachedPoints_allDropped: every leading point within 3 blocks goes in one tick")
	void severalReachedPoints_allDropped() {
		Location far = ahead(0f, 50);
		session.setSteerPath(List.of(at(0, 1), at(1, 2), at(0.5, 2.5), far));

		tick(1);

		assertEquals(far, session.steerGoal());
	}

	@Test
	@DisplayName("pointOutsideArrive_kept: a point 3.5 blocks away is still the goal")
	void pointOutsideArrive_kept() {
		Location near = at(0, 3.5);
		session.setSteerPath(List.of(near));

		tick(1);

		assertEquals(near, session.steerGoal());
	}

	@Test
	@DisplayName("standstillSnap: speed 0, forward, a goal -> the heading equals the bearing in that tick")
	void standstillSnap() {
		session.setSteerPath(List.of(ahead(90f, 50)));

		tick(1);

		assertEquals(90f, norm(lastYaw()), 0.01f);
		assertEquals(0.5, lastSpeed(), EPS, "and the car accelerates in the same tick");
	}

	@Test
	@DisplayName("turnsAtMostTurnSpeed: goal 90 deg right -> exactly turnSpeed per tick, lands on the bearing, no overshoot")
	void turnsAtMostTurnSpeed() {
		session.setSteerPath(List.of(ahead(0f, 50)));
		tick(1);
		assertEquals(0f, norm(lastYaw()), 0.01f);

		session.setSteerPath(List.of(ahead(90f, 50)));
		for (int step = 1; step <= 22; step++) {
			tick(1);
			assertEquals(4f * step, norm(lastYaw()), 0.01f, "step " + step + " turns by exactly turnSpeed");
		}
		tick(1);
		assertEquals(90f, norm(lastYaw()), 0.01f, "the last step is the remaining 2 degrees, not another 4");
		tick(1);
		assertEquals(90f, norm(lastYaw()), 0.01f, "and it stays on the bearing");
	}

	@Test
	@DisplayName("turnsLeftTheShortWay: goal at 270 deg turns left by turnSpeed, not 356 degrees right")
	void turnsLeftTheShortWay() {
		session.setSteerPath(List.of(ahead(0f, 50)));
		tick(1);

		session.setSteerPath(List.of(ahead(270f, 50)));
		tick(1);

		assertEquals(356f, norm(lastYaw()), 0.01f);
	}

	@Test
	@DisplayName("beyond90_coasts: goal more than 90 deg off -> no throttle, speed falls by deceleration")
	void beyond90_coasts() {
		session.setSteerPath(List.of(ahead(0f, 50)));
		tick(1);
		assertEquals(0.5, lastSpeed(), EPS);

		session.setSteerPath(List.of(ahead(120f, 30)));
		tick(1);

		assertEquals(0.5 - 0.02, lastSpeed(), EPS);
		assertEquals(4f, norm(lastYaw()), 0.01f, "it still turns at the car's own rate while it coasts");
	}

	@Test
	@DisplayName("within90_accelerates: goal 60 deg off -> throttle, speed rises by acceleration up to the top speed")
	void within90_accelerates() {
		session.setSteerPath(List.of(ahead(0f, 50)));
		tick(1);

		session.setSteerPath(List.of(ahead(60f, 50)));
		tick(1);

		assertEquals(0.8, lastSpeed(), EPS);
	}

	@Test
	@DisplayName("lastPointDropped_brakesNeverReverses: speed falls by deceleration x 3 per tick to 0 and stays 0, heading kept")
	void lastPointDropped_brakesNeverReverses() {
		cruise();
		float headingBefore = lastYaw();

		session.setSteerPath(List.of(at(0, 1)));
		double previous = 0.8;
		for (int i = 0; i < 20; i++) {
			tick(1);
			double expected = Math.max(0.0, previous - 0.02 * 3.0);
			assertEquals(expected, lastSpeed(), EPS, "brake step " + i);
			assertTrue(lastSpeed() >= 0.0, "never negative: the car does not reverse");
			assertEquals(headingBefore, lastYaw(), 0.001f, "the heading is kept while braking");
			previous = lastSpeed();
		}
		assertEquals(0.0, lastSpeed(), EPS, "stopped");
		assertNull(session.steerGoal(), "the reached last point was dropped");
	}

	@Test
	@DisplayName("pedalOff_brakes: empty path and no forward -> the same brake")
	void pedalOff_brakes() {
		cruise();

		session.setSteerPath(List.of());
		session.setInput(false, false, false, false);
		tick(1);

		assertEquals(0.8 - 0.06, lastSpeed(), EPS);
	}

	@Test
	@DisplayName("pedalOff_withGoal_brakes: forward released while a goal is left -> brake as well")
	void pedalOff_withGoal_brakes() {
		cruise();

		session.setInput(false, false, false, false);
		tick(1);

		assertEquals(0.8 - 0.06, lastSpeed(), EPS);
	}

	@Test
	@DisplayName("noGoalAtStandstill_staysStopped: forward pressed, nothing to steer to -> the car does not move")
	void noGoalAtStandstill_staysStopped() {
		tick(3);

		assertEquals(0.0, lastSpeed(), EPS);
	}

	@Test
	@DisplayName("noCarMoveEvent: an NPC session moving for 20 ticks never fires a CarMoveEvent")
	void noCarMoveEvent() {
		session.setSteerPath(List.of(ahead(0f, 50)));

		tick(20);

		assertEquals(20, speeds.size());
		assertTrue(speeds.stream().anyMatch(speed -> speed > 0.0), "the car did move");
		assertTrue(fired.stream().noneMatch(CarMoveEvent.class::isInstance),
		           "no CarMoveEvent names an NPC driver (so no pull-over, spike strip or trail sample)");
	}

	// ------------------------------------------------------------------ guards

	@Test
	@DisplayName("healthyNpc_keepsDriving: a valid, seated body and a live car park nothing")
	void healthyNpc_keepsDriving() {
		session.setSteerPath(List.of(ahead(0f, 50)));

		tick(1);

		verify(carService, never()).parkCar(any(UUID.class));
		verify(carService, never()).forcePark(any(UUID.class), any());
		verify(entity, times(1)).updateMovement(anyDouble(), anyFloat());
	}

	@Test
	@DisplayName("guard_deadBody_parks: isDead true (isValid false, the Citizens death tick) -> parkCar, task cancelled")
	void guard_deadBody_parks() {
		when(body.isValid()).thenReturn(false);
		when(body.isDead()).thenReturn(true);
		schedule();

		tick(1);

		verify(carService).parkCar(carUuid);
		verify(scheduler).cancelTask(77);
		verify(entity, never()).updateMovement(anyDouble(), anyFloat());
	}

	@Test
	@DisplayName("guard_invalidBody_parks: isValid false (removed or its chunk unloaded) -> parkCar")
	void guard_invalidBody_parks() {
		when(body.isValid()).thenReturn(false);
		schedule();

		tick(1);

		verify(carService).parkCar(carUuid);
	}

	@Test
	@DisplayName("guard_unseated_parks: the body is not in the car any more -> parkCar, task cancelled")
	void guard_unseated_parks() {
		when(body.getVehicle()).thenReturn(mock(Entity.class));
		schedule();

		tick(1);

		verify(carService).parkCar(carUuid);
		verify(scheduler).cancelTask(77);
		verify(entity, never()).updateMovement(anyDouble(), anyFloat());
	}

	@Test
	@DisplayName("guard_entityDead_forceParks: the car is gone, the body is fine -> forcePark(id, body location)")
	void guard_entityDead_forceParks() {
		when(entity.isAlive()).thenReturn(false);
		bodyLocation = new Location(world, 5, 64, 5, 30f, 0f);
		schedule();

		tick(1);

		verify(carService).forcePark(carUuid, bodyLocation);
		verify(scheduler).cancelTask(77);
		verify(carService, never()).parkCar(any(UUID.class));
	}

	@Test
	@DisplayName("guard_entityDead_bodyGone_forceParksWithoutLocation: nothing trustworthy to fall back on -> null")
	void guard_entityDead_bodyGone_forceParksWithoutLocation() {
		when(entity.isAlive()).thenReturn(false);
		when(body.isValid()).thenReturn(false);
		when(body.isDead()).thenReturn(true);
		schedule();

		tick(1);

		verify(carService).forcePark(eq(carUuid), isNull());
	}

	// ------------------------------------------------------------------ player path

	@Test
	@DisplayName("playerSession_noGoal_steersByInput: a real player session turns by A/D exactly as before, snaps to the look yaw")
	void playerSession_noGoal_steersByInput() {
		Player driver = mock(Player.class);
		when(driver.getUniqueId()).thenReturn(UUID.randomUUID());
		when(driver.isOnline()).thenReturn(true);
		when(driver.getLocation()).thenReturn(new Location(world, 0, 64, 0, 90f, 0f));
		when(driver.getVehicle()).thenReturn(bukkitEntity);

		VehicleSession player = new VehicleSession(entity, car, driver, UUID.randomUUID(), 500, 0, 0, ExhaustSide.LEFT);
		VehicleMovementTask playerTask = new VehicleMovementTask(player, carService, config);

		player.setInput(true, false, false, false);
		playerTask.run();
		assertEquals(90f, lastYaw(), 0.01f, "standstill + W snaps to the look yaw");

		player.setInput(true, false, false, true);
		playerTask.run();
		assertEquals(94f, lastYaw(), 0.01f, "D turns right by turnSpeed");

		player.setInput(true, false, true, false);
		playerTask.run();
		assertEquals(90f, lastYaw(), 0.01f, "A turns left by turnSpeed");

		player.setInput(true, false, false, false);
		playerTask.run();
		assertEquals(90f, lastYaw(), 0.01f, "no steering input keeps the heading");
		assertFalse(player.isNpcDriven());
	}
}
