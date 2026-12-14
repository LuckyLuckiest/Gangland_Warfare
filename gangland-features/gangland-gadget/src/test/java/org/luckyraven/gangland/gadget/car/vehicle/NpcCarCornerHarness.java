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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * The tick-by-tick harness of {@code VehicleMovementTaskCornerTest}, shared by the 0.23.2 corner lane tests (T-1171
 * exact-angle latch, T-1172 one-point path, T-1163 replay): an NPC-driven sports car (top speed 0.8, acceleration 0.04,
 * deceleration 0.02, hard brake x 3, the turn speed of {@link #start(double)}) whose {@code updateMovement} answer advances the entity by
 * the applied speed along the yaw (Bukkit yaw 0 faces +Z, yaw -90 faces +X). The corner knobs are the shipped
 * defaults: Npc_Corner_Speed 0.3, Npc_Corner_Angle 45.
 */
abstract class NpcCarCornerHarness {

	static final double EPS    = 1e-9;
	static final double MAX    = 0.8;
	static final double ACCEL  = 0.04;
	static final double CORNER = 0.3;
	static final double BRAKE  = 0.02 * 3.0;
	static final int    MAX_TICKS = 700;

	/**
	 * One tick: the car position before and after, the stored speed before and after and the heading after.
	 */
	record Tick(double xBefore, double zBefore, double x, double z, double storedBefore, double storedAfter,
	            float yawAfter) {

	}

	private BukkitStatics              bukkit;
	private MockedStatic<ParticleUtil> particles;
	private final List<Double>         applied = new ArrayList<>();
	private final List<Float>          yaws    = new ArrayList<>();

	World                world;
	VehicleSession       session;
	VehicleMovementTask  task;
	double               posX;
	double               posZ;
	double               cornerSpeed = CORNER;
	double               cornerAngle = 45.0;

	private UUID                carUuid;
	private VehicleEntity       entity;
	private Entity              bukkitEntity;
	private LivingEntity        body;
	private Location            bodyLocation;
	private CarService          carService;
	private GadgetPhysicsConfig config;
	private Car                 car;

	@BeforeEach
	void setUpHarness() {
		bukkit    = BukkitStatics.install();
		particles = mockStatic(ParticleUtil.class);
		doAnswer(invocation -> null).when(bukkit.pluginManager()).callEvent(any(Event.class));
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
		when(config.getNpcCornerSpeed()).thenAnswer(invocation -> cornerSpeed);
		when(config.getNpcCornerAngle()).thenAnswer(invocation -> cornerAngle);

		carService = mock(CarService.class);

		start(4.0);
	}

	@AfterEach
	void tearDownHarness() {
		particles.close();
		bukkit.close();
	}

	/**
	 * A fresh car at the origin facing +Z, at rest, with the given turn speed in degrees per tick.
	 */
	void start(double turnSpeed) {
		posX = 0;
		posZ = 0;
		applied.clear();
		yaws.clear();

		car = Car.builder()
		         .carId("sports_car")
		         .displayName("Sports Car")
		         .itemMaterial(Material.MINECART)
		         .lore(List.of())
		         .maxSpeed(MAX)
		         .acceleration(ACCEL)
		         .deceleration(0.02)
		         .turnSpeed(turnSpeed)
		         .maxHealth(100.0)
		         .fuelEnabled(false)
		         .maxDurability(500)
		         .build();

		session = VehicleSession.npcDriven(entity, car, body, UUID.randomUUID(), 500, 0, 0, ExhaustSide.LEFT);
		session.setInput(true, false, false, false);
		session.setSpeedMultiplier(1.0);
		task = new VehicleMovementTask(session, carService, config);
	}

	/**
	 * Puts the car at rest at the given spot facing {@code yaw}: a fresh task whose heading is read from the body.
	 */
	void startAt(double x, double z, float yaw) {
		start(4.0);
		posX                  = x;
		posZ                  = z;
		bodyLocation.setYaw(yaw);
		task = new VehicleMovementTask(session, carService, config);
	}

	Location at(double x, double z) {
		return new Location(world, x, 64, z);
	}

	/**
	 * Path points every {@code step} blocks from {@code from} to {@code to} (the end point always included).
	 */
	List<Location> leg(double fromX, double fromZ, double toX, double toZ, double step) {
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
	 * Straight along +Z for {@code first} blocks, then {@code second} blocks turned by {@code degrees} (towards +X); the
	 * trail the police car follows, one point every 3 blocks.
	 */
	List<Location> bendPath(double first, double degrees, double second) {
		double         radians = Math.toRadians(degrees);
		double         toX     = Math.sin(radians) * second;
		double         toZ     = first + Math.cos(radians) * second;
		List<Location> path    = new ArrayList<>(leg(0, 0, 0, first, 3.0));
		path.addAll(leg(0, first, toX, toZ, 3.0));
		return path;
	}

	/**
	 * The same trail turned the other way (towards -X).
	 */
	List<Location> mirrored(List<Location> path) {
		List<Location> out = new ArrayList<>();
		for (Location point : path) {
			out.add(at(-point.getX(), point.getZ()));
		}
		return out;
	}

	double stored(int index) {
		return applied.get(index);
	}

	double lastStored() {
		return applied.isEmpty() ? 0.0 : applied.get(applied.size() - 1);
	}

	int appliedCount() {
		return applied.size();
	}

	/**
	 * Runs one tick and records it.
	 */
	Tick tick() {
		double xBefore      = posX;
		double zBefore      = posZ;
		double storedBefore = lastStored();
		task.run();
		return new Tick(xBefore, zBefore, posX, posZ, storedBefore, lastStored(), yaws.get(yaws.size() - 1));
	}

	/**
	 * Drives the path tick by tick until the car is at rest again after moving (or the tick cap), recording every tick.
	 */
	List<Tick> drive(List<Location> path) {
		session.setSteerPath(path);

		List<Tick> ticks = new ArrayList<>();
		for (int i = 0; i < MAX_TICKS; i++) {
			Tick tick = tick();
			ticks.add(tick);
			if (i > 0 && tick.storedAfter <= 0.0) {
				break;
			}
		}
		return ticks;
	}
}
