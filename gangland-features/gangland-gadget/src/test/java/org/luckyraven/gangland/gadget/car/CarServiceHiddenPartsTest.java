package org.luckyraven.gangland.gadget.car;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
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
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Task 13 "Saved parts": the names of a car's hidden parts ride on the session while it is driven and on its record
 * while it is parked, copied wherever the tyre multiplier is copied.
 */
@DisplayName("CarService - hidden parts follow the car")
class CarServiceHiddenPartsTest {

	private static final UUID OWNER = UUID.randomUUID();

	private final VehicleRegistry            registry   = new VehicleRegistry();
	@SuppressWarnings("unchecked")
	private final IRepository<ParkedCar>     repository = mock(IRepository.class);
	private final Map<NamespacedKey, Object> pdc        = new HashMap<>();
	private CarService    carService;
	private BukkitStatics bukkit;
	private VehicleEntity vehicleEntity;
	private UUID          entityUuid;
	private NamespacedKey flatKey;

	@BeforeEach
	void setUp() {
		BukkitRegistryFixture.install();
		JavaPlugin plugin = mock(JavaPlugin.class);
		when(plugin.getName()).thenReturn("Gangland");
		flatKey    = new NamespacedKey(plugin, "car_flat");
		carService = new CarService(mock(CarManager.class), registry, plugin, repository, mock(FuelService.class),
		                            mock(GadgetPhysicsConfig.class));

		entityUuid = UUID.randomUUID();
		Entity bukkitEntity = mock(Entity.class);
		when(bukkitEntity.getPersistentDataContainer()).thenReturn(FakePdc.create(pdc));
		when(bukkitEntity.getUniqueId()).thenReturn(entityUuid);
		vehicleEntity = mock(VehicleEntity.class);
		when(vehicleEntity.getEntityUUID()).thenReturn(entityUuid);
		when(vehicleEntity.getBukkitEntity()).thenReturn(bukkitEntity);
	}

	@AfterEach
	void tearDown() {
		if (bukkit != null) bukkit.close();
	}

	private VehicleSession session(boolean flat, String... parts) {
		if (bukkit == null) {
			bukkit = BukkitStatics.install();
			bukkit.statics()
			      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
			      .thenReturn(mock(BossBar.class));
		}
		Player driver = mock(Player.class);
		when(driver.getUniqueId()).thenReturn(OWNER);

		VehicleSession session = new VehicleSession(vehicleEntity, CarServiceModelYawTest.car("sports_car"), driver,
		                                            OWNER, 500, 0, 0, ExhaustSide.LEFT);
		session.setTask(mock(VehicleMovementTask.class));
		session.setSpeedMultiplier(flat ? 0.5 : 1.0);
		session.setFlat(flat);
		session.setHiddenParts(List.of(parts));
		World world = mock(World.class);
		when(world.getName()).thenReturn("world");
		session.setLastKnownLocation(new Location(world, 1, 2, 3, 10f, 0));
		return session;
	}

	private ParkedCar saved() {
		ArgumentCaptor<ParkedCar> captor = ArgumentCaptor.forClass(ParkedCar.class);
		verify(repository, atLeastOnce()).save(captor.capture());
		return captor.getAllValues().get(0);
	}

	@Test
	@DisplayName("parkCar: the record holds the session's hidden parts")
	void parkCar() {
		registry.register(session(true, "Front_Tyre_Left"));
		carService.parkCar(entityUuid);
		assertEquals(Set.of("Front_Tyre_Left"), saved().getHiddenParts());
	}

	@Test
	@DisplayName("forcePark: the record holds the session's hidden parts")
	void forcePark() {
		registry.register(session(true, "Front_Tyre_Left"));
		carService.forcePark(entityUuid, null);
		assertEquals(Set.of("Front_Tyre_Left"), saved().getHiddenParts());
	}

	@Test
	@DisplayName("destroyAll: the record holds the session's hidden parts")
	void destroyAll() {
		registry.register(session(true, "Front_Tyre_Left"));
		carService.destroyAll();
		assertEquals(Set.of("Front_Tyre_Left"), saved().getHiddenParts());
	}

	@Test
	@DisplayName("notFlat_savesEmpty: a car that is not flat is saved with an empty set")
	void notFlat_savesEmpty() {
		registry.register(session(false, "Front_Tyre_Left"));
		carService.parkCar(entityUuid);
		assertTrue(saved().getHiddenParts().isEmpty());
	}

	@Test
	@DisplayName("drivingAFlatParkedCar: the session gets the record's hidden parts")
	void drivingAFlatParkedCar() {
		pdc.put(flatKey, 0.5);
		ParkedCar record = new ParkedCar("db", "car", "world", 1, 2, 3, 0f, 0, 0, 500, OWNER, null);
		record.setTyreMultiplier(0.5);
		record.setHiddenParts(List.of("Front_Tyre_Left"));
		carService.getParkedCarRecords().put(entityUuid, record);
		VehicleSession session = session(false);

		carService.applyStoredTyres(session);

		assertEquals(Set.of("Front_Tyre_Left"), session.getHiddenParts());
	}

	@Test
	@DisplayName("replacedRecord_keepsParts: a record built over an existing one keeps its hidden parts")
	void replacedRecord_keepsParts() {
		ParkedCar existing = new ParkedCar("db", "car", "world", 1, 2, 3, 0f, 0, 0, 500, OWNER, null);
		existing.setHiddenParts(List.of("Rear_Tyre_Right", "Front_Tyre_Left"));
		carService.getParkedCarRecords().put(entityUuid, existing);
		World world = mock(World.class);
		when(world.getName()).thenReturn("world");

		ParkedCar rebuilt = carService.buildRecord(entityUuid, new ParkedVehicle(vehicleEntity,
				CarServiceModelYawTest.car(null), OWNER, 0, 0, 500, null), new Location(world, 1, 2, 3));

		assertEquals(List.of("Rear_Tyre_Right", "Front_Tyre_Left"), List.copyOf(rebuilt.getHiddenParts()));
	}

	@Test
	@DisplayName("setHiddenParts_copies: the setter copies, the getter is the live set")
	void setHiddenParts_copies() {
		ParkedCar record = new ParkedCar("db", "car", "world", 1, 2, 3, 0f, 0, 0, 500, OWNER, null);
		List<String> given = new java.util.ArrayList<>(List.of("A"));
		record.setHiddenParts(given);
		given.add("B");
		record.getHiddenParts().add("C");

		assertEquals(List.of("A", "C"), List.copyOf(record.getHiddenParts()));
	}
}
