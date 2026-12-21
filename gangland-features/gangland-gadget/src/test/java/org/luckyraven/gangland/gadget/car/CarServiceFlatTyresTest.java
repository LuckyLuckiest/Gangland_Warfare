package org.luckyraven.gangland.gadget.car;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-SPIKE-2: a flat tyre survives park / remount / server restart (PDC {@code car_flat} on the entity plus the
 * {@code tyreMultiplier} on the {@link ParkedCar} row) and is repaired only by picking the car up and placing it again.
 */
@DisplayName("CarService - flat tyres persist until pickup")
class CarServiceFlatTyresTest {

	private static final UUID OWNER = UUID.randomUUID();

	private VehicleRegistry              vehicleRegistry;
	private IRepository<ParkedCar>       repository;
	private CarManager                   carManager;
	private CarService                   carService;
	private BukkitStatics                bukkit;
	private NamespacedKey                flatKey;
	private final Map<NamespacedKey, Object> pdcStore = new HashMap<>();
	private Entity                       bukkitEntity;
	private VehicleEntity                vehicleEntity;
	private UUID                         entityUuid;
	private JavaPlugin                   plugin;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() {
		BukkitRegistryFixture.install();

		vehicleRegistry = new VehicleRegistry();
		repository      = mock(IRepository.class);
		carManager      = mock(CarManager.class);

		plugin = mock(JavaPlugin.class);
		when(plugin.getName()).thenReturn("Gangland");
		flatKey = new NamespacedKey(plugin, "car_flat");

		carService = new CarService(carManager, vehicleRegistry, plugin, repository, mock(FuelService.class),
		                            mock(GadgetPhysicsConfig.class));

		entityUuid    = UUID.randomUUID();
		bukkitEntity  = mock(Entity.class);
		when(bukkitEntity.getPersistentDataContainer()).thenReturn(FakePdc.create(pdcStore));
		vehicleEntity = mock(VehicleEntity.class);
		when(vehicleEntity.getEntityUUID()).thenReturn(entityUuid);
		when(vehicleEntity.getBukkitEntity()).thenReturn(bukkitEntity);
	}

	@AfterEach
	void tearDown() {
		if (bukkit != null) bukkit.close();
	}

	private static Car car() {
		return Car.builder()
		          .carId("car")
		          .displayName("Car")
		          .itemMaterial(Material.MINECART)
		          .lore(List.of())
		          .maxDurability(500)
		          .build();
	}

	private VehicleSession session(double multiplier, boolean flat) {
		if (bukkit == null) bukkit = BukkitStatics.install();
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
		      .thenReturn(mock(BossBar.class));
		bukkit.statics().when(Bukkit::getItemFactory).thenReturn(mock(org.bukkit.inventory.ItemFactory.class));

		Player driver = mock(Player.class);
		when(driver.getUniqueId()).thenReturn(OWNER);

		VehicleSession session = new VehicleSession(vehicleEntity, car(), driver, OWNER, 500, 0, 0, ExhaustSide.LEFT);
		session.setTask(mock(VehicleMovementTask.class));
		session.setSpeedMultiplier(multiplier);
		session.setFlat(flat);
		vehicleRegistry.register(session);

		Location loc = mock(Location.class);
		when(loc.getWorld()).thenReturn(mock(World.class));
		session.setLastKnownLocation(loc);
		return session;
	}

	private ParkedCar savedRecord() {
		ArgumentCaptor<ParkedCar> captor = ArgumentCaptor.forClass(ParkedCar.class);
		verify(repository).save(captor.capture());
		return captor.getValue();
	}

	@Test
	@DisplayName("flatSurvivesParkAndRemount: flat session parked -> PDC car_flat=0.5; remount -> multiplier 0.5, flat")
	void flatSurvivesParkAndRemount() {
		session(0.5, true);

		carService.parkCar(entityUuid);

		assertEquals(0.5, (Double) pdcStore.get(flatKey), 1e-9);

		VehicleSession remounted = session(1.0, false);
		carService.applyStoredTyres(remounted);

		assertEquals(0.5, remounted.getSpeedMultiplier(), 1e-9);
		assertTrue(remounted.isFlat());
	}

	@Test
	@DisplayName("healthyCarWritesNoFlag: parking a car with fresh tyres leaves no car_flat and clears a stale one")
	void healthyCarWritesNoFlag() {
		pdcStore.put(flatKey, 0.5);
		session(1.0, false);

		carService.parkCar(entityUuid);

		assertFalse(pdcStore.containsKey(flatKey));
	}

	@Test
	@DisplayName("noFlagFreshCar: no PDC entry -> multiplier 1.0 and not flat")
	void noFlagFreshCar() {
		VehicleSession fresh = session(1.0, false);

		carService.applyStoredTyres(fresh);

		assertEquals(1.0, fresh.getSpeedMultiplier(), 1e-9);
		assertFalse(fresh.isFlat());
	}

	@Test
	@DisplayName("corruptFlagIsIgnored: a non-positive stored value is treated as fresh tyres")
	void corruptFlagIsIgnored() {
		pdcStore.put(flatKey, -3.0);
		VehicleSession fresh = session(1.0, false);

		carService.applyStoredTyres(fresh);

		assertEquals(1.0, fresh.getSpeedMultiplier(), 1e-9);
		assertFalse(fresh.isFlat());
	}

	@Test
	@DisplayName("markFlatWritesDoublePdc: markFlat stores the multiplier itself under car_flat")
	void markFlatWritesDoublePdc() {
		carService.markFlat(bukkitEntity, 0.35);

		assertEquals(0.35, (Double) pdcStore.get(flatKey), 1e-9);
	}

	@Test
	@DisplayName("pickupRepairs: pickup clears car_flat and hands back an item (a placed car starts fresh)")
	void pickupRepairs() {
		pdcStore.put(flatKey, 0.5);
		carService.getParkedVehicles().put(entityUuid, new ParkedVehicle(vehicleEntity, car(), OWNER, 0, 0, 100, null));

		Player          player    = mock(Player.class);
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(player.getInventory()).thenReturn(inventory);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		when(inventory.addItem(any(ItemStack.class))).thenReturn(new HashMap<>());

		carService.pickupCar(player, entityUuid);

		assertFalse(pdcStore.containsKey(flatKey));
		verify(inventory).addItem(any(ItemStack.class));
	}

	@Test
	@DisplayName("parkCarRecordCarriesTyre: the persisted ParkedCar row holds the flat multiplier (restart survival)")
	void parkCarRecordCarriesTyre() {
		session(0.5, true);

		carService.parkCar(entityUuid);

		assertEquals(0.5, savedRecord().getTyreMultiplier(), 1e-9);
	}

	@Test
	@DisplayName("parkCarRecordFreshTyresIsOne: a healthy session persists multiplier 1.0")
	void parkCarRecordFreshTyresIsOne() {
		session(1.0, false);

		carService.parkCar(entityUuid);

		assertEquals(1.0, savedRecord().getTyreMultiplier(), 1e-9);
	}

	@Test
	@DisplayName("forceParkRecordCarriesTyre: a force-parked flat car persists its multiplier")
	void forceParkRecordCarriesTyre() {
		session(0.5, true);

		carService.forcePark(entityUuid, null);

		assertEquals(0.5, savedRecord().getTyreMultiplier(), 1e-9);
	}

	@Test
	@DisplayName("destroyAllRecordCarriesTyre: shutdown while driving a flat car persists the multiplier")
	void destroyAllRecordCarriesTyre() {
		session(0.5, true);

		carService.destroyAll();

		ArgumentCaptor<ParkedCar> captor = ArgumentCaptor.forClass(ParkedCar.class);
		verify(repository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
		assertEquals(0.5, captor.getAllValues().get(0).getTyreMultiplier(), 1e-9);
	}

	@Test
	@DisplayName("reloadRestoresFlatFromRecord: after a restart the respawned/reclaimed entity gets car_flat from the row")
	void reloadRestoresFlatFromRecord() {
		bukkit = BukkitStatics.install();
		World world = mock(World.class);
		Chunk chunk = mock(Chunk.class);
		when(world.getChunkAt(any(Location.class))).thenReturn(chunk);
		bukkit.statics().when(() -> Bukkit.getWorld("world")).thenReturn(world);

		NamespacedKey dbIdKey = new NamespacedKey(carServiceMockPlugin(), "car_db_id");
		Minecart      survivor = mock(Minecart.class);
		UUID          survivorUuid = UUID.randomUUID();
		when(survivor.getUniqueId()).thenReturn(survivorUuid);
		when(survivor.getPersistentDataContainer()).thenReturn(FakePdc.create(pdcStore));
		pdcStore.put(dbIdKey, "db-1");
		when(chunk.getEntities()).thenReturn(new Entity[] {survivor});

		Car car = car();
		when(carManager.getCar("car")).thenReturn(car);
		ParkedCar record = new ParkedCar("db-1", "car", "world", 1, 64, 2, 0f, 10, 100, 450, OWNER, ExhaustSide.LEFT);
		record.setTyreMultiplier(0.5);
		when(repository.loadAll()).thenReturn(List.of(record));

		carService.reloadParkedVehicles();

		assertEquals(1, carService.getParkedVehicles().size(), "the reload must have reached the record");
		assertEquals(0.5, (Double) pdcStore.get(flatKey), 1e-9);
	}

	@Test
	@DisplayName("reloadFacesTheRecordYaw: a reclaimed cart is turned to the row's yaw; a new cart is spawned with it")
	void reloadFacesTheRecordYaw() {
		bukkit = BukkitStatics.install();
		World world = mock(World.class);
		Chunk chunk = mock(Chunk.class);
		when(world.getChunkAt(any(Location.class))).thenReturn(chunk);
		bukkit.statics().when(() -> Bukkit.getWorld("world")).thenReturn(world);

		NamespacedKey dbIdKey  = new NamespacedKey(carServiceMockPlugin(), "car_db_id");
		Minecart      survivor = mock(Minecart.class);
		when(survivor.getUniqueId()).thenReturn(UUID.randomUUID());
		when(survivor.getPersistentDataContainer()).thenReturn(FakePdc.create(pdcStore));
		pdcStore.put(dbIdKey, "db-1");
		when(chunk.getEntities()).thenReturn(new Entity[] {survivor});

		Map<NamespacedKey, Object> freshPdc = new HashMap<>();
		Minecart fresh = mock(Minecart.class);
		when(fresh.getUniqueId()).thenReturn(UUID.randomUUID());
		when(fresh.getPersistentDataContainer()).thenReturn(FakePdc.create(freshPdc));
		ArgumentCaptor<Location> spawnedAt = ArgumentCaptor.forClass(Location.class);
		when(world.spawn(spawnedAt.capture(), eq(Minecart.class))).thenReturn(fresh);

		when(carManager.getCar("car")).thenReturn(car());
		when(repository.loadAll()).thenReturn(List.of(
				new ParkedCar("db-1", "car", "world", 1, 64, 2, 135f, 10, 100, 450, OWNER, ExhaustSide.LEFT),
				new ParkedCar("db-2", "car", "world", 5, 64, 2, -40f, 10, 100, 450, OWNER, ExhaustSide.LEFT)));

		carService.reloadParkedVehicles();

		assertEquals(2, carService.getParkedVehicles().size(), "the reload must have reached both rows");
		verify(survivor).setRotation(135f, 0f);
		assertEquals(-40f, spawnedAt.getValue().getYaw(), 1e-6);
	}

	/** Stubs everything mountCar touches: boss bar, scheduler (the real movement task is created) and the driver. */
	private Player mountingPlayer() {
		if (bukkit == null) bukkit = BukkitStatics.install();
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
		      .thenReturn(mock(BossBar.class));
		bukkit.statics().when(Bukkit::getScheduler).thenReturn(mock(BukkitScheduler.class));

		Player   driver   = mock(Player.class);
		Location location = mock(Location.class);
		when(driver.getUniqueId()).thenReturn(OWNER);
		when(driver.getLocation()).thenReturn(location);
		return driver;
	}

	private void parkedWaiting() {
		carService.getParkedVehicles()
		          .put(entityUuid, new ParkedVehicle(vehicleEntity, car(), OWNER, 10, 100, 400, ExhaustSide.LEFT));
	}

	@Test
	@DisplayName("mountReappliesFlat: remounting a parked car whose entity carries car_flat starts a flat session")
	void mountReappliesFlat() {
		Player driver = mountingPlayer();
		pdcStore.put(flatKey, 0.5);
		parkedWaiting();

		assertTrue(carService.mountCar(driver, entityUuid));

		VehicleSession session = vehicleRegistry.getByEntity(entityUuid);
		assertEquals(0.5, session.getSpeedMultiplier(), 1e-9);
		assertTrue(session.isFlat());
	}

	@Test
	@DisplayName("mountFreshCarStaysFresh: no car_flat on the entity -> multiplier 1.0, not flat")
	void mountFreshCarStaysFresh() {
		Player driver = mountingPlayer();
		parkedWaiting();

		assertTrue(carService.mountCar(driver, entityUuid));

		VehicleSession session = vehicleRegistry.getByEntity(entityUuid);
		assertEquals(1.0, session.getSpeedMultiplier(), 1e-9);
		assertFalse(session.isFlat());
	}

	@Test
	@DisplayName("mountRespawnKeepsFlat: a dead minecart respawned on mount gets car_flat back from the row")
	void mountRespawnKeepsFlat() {
		Player driver = mountingPlayer();
		World  world  = mock(World.class);
		bukkit.statics().when(() -> Bukkit.getWorld("world")).thenReturn(world);
		when(bukkitEntity.isDead()).thenReturn(true);
		when(vehicleEntity.isAlive()).thenReturn(true);
		parkedWaiting();
		ParkedCar record = new ParkedCar("db-1", "car", "world", 1, 64, 2, 0f, 10, 100, 400, OWNER, ExhaustSide.LEFT);
		record.setTyreMultiplier(0.5);
		carService.getParkedCarRecords().put(entityUuid, record);

		assertTrue(carService.mountCar(driver, entityUuid));

		assertEquals(0.5, (Double) pdcStore.get(flatKey), 1e-9);
		VehicleSession session = vehicleRegistry.getByEntity(entityUuid);
		assertEquals(0.5, session.getSpeedMultiplier(), 1e-9);
		assertTrue(session.isFlat());
	}

	private JavaPlugin carServiceMockPlugin() {
		JavaPlugin plugin = mock(JavaPlugin.class);
		when(plugin.getName()).thenReturn("Gangland");
		return plugin;
	}

	@Test
	@DisplayName("spikeOnParkedCarPersistsRow: markFlat on a parked car writes the multiplier to its row, saved by damageParkedCar")
	void spikeOnParkedCarPersistsRow() {
		session(1.0, false);
		carService.parkCar(entityUuid);
		when(bukkitEntity.getUniqueId()).thenReturn(entityUuid);

		carService.markFlat(bukkitEntity, 0.5);
		carService.damageParkedCar(entityUuid, 1);

		ArgumentCaptor<ParkedCar> captor = ArgumentCaptor.forClass(ParkedCar.class);
		verify(repository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
		List<ParkedCar> saved = captor.getAllValues();
		assertEquals(0.5, saved.get(saved.size() - 1).getTyreMultiplier(), 1e-9);
	}

	@Test
	@DisplayName("tyreShotOnParkedCarSavesRow: markFlat alone saves the parked row with the tyre and the hidden part, "
	             + "so a crash keeps them")
	void tyreShotOnParkedCarSavesRow() {
		session(1.0, false);
		carService.parkCar(entityUuid);
		when(bukkitEntity.getUniqueId()).thenReturn(entityUuid);
		org.mockito.Mockito.clearInvocations(repository);
		// CarModels.puncture stores the shot part on the record, then CarRayTargets.flatten calls markFlat
		carService.getParkedCarRecords().get(entityUuid).getHiddenParts().add("Tyre_FL");

		carService.markFlat(bukkitEntity, 0.5);

		ParkedCar saved = savedRecord();
		assertEquals(0.5, saved.getTyreMultiplier(), 1e-9);
		assertTrue(saved.getHiddenParts().contains("Tyre_FL"));
	}

	@Test
	@DisplayName("zeroMultiplierIsRestored:a stored 0.0 (Spike.Speed_Multiplier 0) is flat and stays 0 after remount")
	void zeroMultiplierIsRestored() {
		pdcStore.put(flatKey, 0.0);
		VehicleSession fresh = session(1.0, false);

		carService.applyStoredTyres(fresh);

		assertEquals(0.0, fresh.getSpeedMultiplier(), 1e-9);
		assertTrue(fresh.isFlat());
	}
}
