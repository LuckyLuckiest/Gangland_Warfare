package org.luckyraven.gangland.gadget.car;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleMovementTask;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.gangland.item.fuel.FuelService;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Task 13: a minecart's own yaw is not the car's heading after a drive, so a car with a model saves the drive yaw at
 * each of the three save sites; a plain car saves the cart's yaw, as before.
 */
@DisplayName("CarService - a car with a model saves its drive yaw")
class CarServiceModelYawTest {

	private static final UUID OWNER = UUID.randomUUID();

	private final VehicleRegistry        registry = new VehicleRegistry();
	@SuppressWarnings("unchecked")
	private final IRepository<ParkedCar> repository = mock(IRepository.class);
	private CarService    carService;
	private BukkitStatics bukkit;
	private VehicleEntity vehicleEntity;
	private UUID          entityUuid;

	@BeforeEach
	void setUp() {
		BukkitRegistryFixture.install();
		JavaPlugin plugin = mock(JavaPlugin.class);
		when(plugin.getName()).thenReturn("Gangland");
		carService = new CarService(mock(CarManager.class), registry, plugin, repository, mock(FuelService.class),
		                            mock(GadgetPhysicsConfig.class));
		carService.setDrawable(car -> car.getModel() != null);

		entityUuid = UUID.randomUUID();
		Entity bukkitEntity = mock(Entity.class);
		when(bukkitEntity.getPersistentDataContainer()).thenReturn(FakePdc.create(new HashMap<>()));
		vehicleEntity = mock(VehicleEntity.class);
		when(vehicleEntity.getEntityUUID()).thenReturn(entityUuid);
		when(vehicleEntity.getBukkitEntity()).thenReturn(bukkitEntity);
	}

	@AfterEach
	void tearDown() {
		if (bukkit != null) bukkit.close();
	}

	static Car car(String model) {
		return Car.builder().carId("car").displayName("Car").itemMaterial(Material.MINECART).lore(List.of())
		          .maxDurability(500).model(model).build();
	}

	private void drive(String model) {
		bukkit = BukkitStatics.install();
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
		      .thenReturn(mock(BossBar.class));
		Player driver = mock(Player.class);
		when(driver.getUniqueId()).thenReturn(OWNER);

		VehicleSession session = new VehicleSession(vehicleEntity, car(model), driver, OWNER, 500, 0, 0,
		                                            ExhaustSide.LEFT);
		VehicleMovementTask task = mock(VehicleMovementTask.class);
		when(task.getCurrentYaw()).thenReturn(45f);
		session.setTask(task);
		World world = mock(World.class);
		when(world.getName()).thenReturn("world");
		session.setLastKnownLocation(new Location(world, 1, 2, 3, 10f, 0));
		registry.register(session);
	}

	private float savedYaw() {
		ArgumentCaptor<ParkedCar> captor = ArgumentCaptor.forClass(ParkedCar.class);
		verify(repository, atLeastOnce()).save(captor.capture());
		return captor.getAllValues().get(0).getYaw();
	}

	@Test
	@DisplayName("parkCar: a car with a model saves the drive yaw; a plain car the cart's")
	void parkCar() {
		drive("sports_car");
		carService.parkCar(entityUuid);
		assertEquals(45f, savedYaw());
	}

	@Test
	@DisplayName("parkCar_plain: a plain car saves the cart's yaw")
	void parkCar_plain() {
		drive(null);
		carService.parkCar(entityUuid);
		assertEquals(10f, savedYaw());
	}

	@Test
	@DisplayName("parkCar_notDrawable: a car whose model this server cannot draw saves the cart's yaw, as today")
	void parkCar_notDrawable() {
		carService.setDrawable(car -> false);
		drive("sports_car");
		carService.parkCar(entityUuid);
		assertEquals(10f, savedYaw());
	}

	@Test
	@DisplayName("forcePark: a car with a model saves the drive yaw")
	void forcePark() {
		drive("sports_car");
		carService.forcePark(entityUuid, null);
		assertEquals(45f, savedYaw());
	}

	@Test
	@DisplayName("forcePark_plain: a plain car saves the cart's yaw")
	void forcePark_plain() {
		drive(null);
		carService.forcePark(entityUuid, null);
		assertEquals(10f, savedYaw());
	}

	@Test
	@DisplayName("destroyAll: a car with a model saves the drive yaw")
	void destroyAll() {
		drive("sports_car");
		carService.destroyAll();
		assertEquals(45f, savedYaw());
	}

	@Test
	@DisplayName("destroyAll_plain: a plain car saves the cart's yaw")
	void destroyAll_plain() {
		drive(null);
		carService.destroyAll();
		assertEquals(10f, savedYaw());
	}

	@Test
	@DisplayName("buildRecord: a replaced record keeps its own yaw for a car with a model, the location's otherwise")
	void buildRecord_keepsRecordYaw() {
		World world = mock(World.class);
		when(world.getName()).thenReturn("world");
		Location at = new Location(world, 1, 2, 3, 10f, 0);
		carService.getParkedCarRecords().put(entityUuid, new ParkedCar("db", "car", "world", 1, 2, 3, 45f, 0, 0, 500,
		                                                               OWNER, null));

		ParkedVehicle modelled = new ParkedVehicle(vehicleEntity, car("sports_car"), OWNER, 0, 0, 500, null);
		assertEquals(45f, carService.buildRecord(entityUuid, modelled, at).getYaw());

		ParkedVehicle plain = new ParkedVehicle(vehicleEntity, car(null), OWNER, 0, 0, 500, null);
		assertEquals(10f, carService.buildRecord(entityUuid, plain, at).getYaw());
	}
}
