package org.luckyraven.gangland.gadget.car;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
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
import org.luckyraven.keystone.nms.input.PlayerInputInterceptor;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * P-CAR-11 / P-CAR-13 / P-CAR-7 gadget half (lane gadget-npc-drive, brief R7-R10): a transient car is spawned
 * non-persistent, never has a {@code parked_car} record, is never saved on any path (place, park, forcePark,
 * destroyAll, refuel, damage), is never picked up, and is removed through the held reference even when its chunk is
 * unloaded (design 14 #2). A player may still sit in a parked transient car.
 *
 * <p>Cars are real {@code MinecartVehicle}s around mocked {@link Minecart}s, so what reaches the world is observed on
 * the minecart: {@code remove()}, {@code eject()}, {@code setPersistent(false)} and its PDC.
 */
@DisplayName("CarService - transient (never saved) cars")
class CarServiceTransientTest {

	private static final UUID OWNER = UUID.randomUUID();

	private VehicleRegistry                  vehicleRegistry;
	private IRepository<ParkedCar>           repository;
	private CarManager                       carManager;
	private CarService                       carService;
	private BukkitStatics                    bukkit;
	private MockedStatic<PlayerInputInterceptor> interceptor;
	private BukkitScheduler                  scheduler;
	private BossBar                          bossBar;
	private World                            world;
	private Location                         where;

	/**
	 * A placed transient car and the world objects behind it.
	 */
	private static final class Placed {
		UUID                     id;
		Minecart                 cart;
		Map<NamespacedKey, Object> pdc;
	}

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() {
		BukkitRegistryFixture.install();

		vehicleRegistry = new VehicleRegistry();
		repository      = mock(IRepository.class);
		carManager      = mock(CarManager.class);

		JavaPlugin plugin = mock(JavaPlugin.class);
		when(plugin.getName()).thenReturn("Gangland");

		carService = new CarService(carManager, vehicleRegistry, plugin, repository, mock(FuelService.class),
		                            mock(GadgetPhysicsConfig.class));

		bukkit  = BukkitStatics.install();
		bossBar = mock(BossBar.class);
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
		      .thenReturn(bossBar);
		scheduler = mock(BukkitScheduler.class);
		BukkitTask scheduled = mock(BukkitTask.class);
		when(scheduler.runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong())).thenReturn(scheduled);
		bukkit.statics().when(Bukkit::getScheduler).thenReturn(scheduler);
		interceptor = mockStatic(PlayerInputInterceptor.class);

		when(carManager.getCar("car")).thenReturn(car("car"));
		when(carManager.getCar("regular")).thenReturn(car("regular"));

		world = mock(World.class);
		where = mock(Location.class);
		when(where.getWorld()).thenReturn(world);
		when(where.clone()).thenReturn(where);
		when(where.getYaw()).thenReturn(90f);
	}

	@AfterEach
	void tearDown() {
		interceptor.close();
		bukkit.close();
	}

	private static Car car(String id) {
		return Car.builder()
		          .carId(id)
		          .displayName("Car " + id)
		          .itemMaterial(Material.MINECART)
		          .fuelEnabled(true)
		          .fuelKey("gasoline")
		          .maxFuel(100)
		          .maxDurability(500)
		          .build();
	}

	/**
	 * Places a transient "car" through the service; the minecart the world hands out is a fresh mock.
	 */
	private Placed place() {
		Placed placed = new Placed();
		placed.pdc  = new HashMap<>();
		placed.cart = mock(Minecart.class);
		UUID cartUuid = UUID.randomUUID();
		when(placed.cart.getUniqueId()).thenReturn(cartUuid);
		when(placed.cart.getPersistentDataContainer()).thenReturn(FakePdc.create(placed.pdc));
		when(placed.cart.getLocation()).thenReturn(new Location(world, 1, 64, 1));
		when(placed.cart.isDead()).thenReturn(false);
		when(placed.cart.isValid()).thenReturn(true);
		when(world.spawn(where, Minecart.class)).thenReturn(placed.cart);

		placed.id = carService.placeTransient("car", where, OWNER);
		assertNotNull(placed.id, "precondition: the transient car was placed");
		return placed;
	}

	private static Object pdcValue(Placed placed, String keyName) {
		return placed.pdc.entrySet()
		                 .stream()
		                 .filter(entry -> entry.getKey().getKey().equals(keyName))
		                 .map(Map.Entry::getValue)
		                 .findFirst()
		                 .orElse(null);
	}

	/**
	 * Makes the placed car an NPC-driven session the way {@code mountNpc} leaves it: out of the parked map, still
	 * transient, with a task mock and a last known location so a persisting path would write a record.
	 */
	private VehicleSession drive(Placed placed) {
		VehicleEntity entity = carService.getParkedVehicle(placed.id).getEntity();
		LivingEntity  body   = mock(LivingEntity.class);
		when(body.getUniqueId()).thenReturn(UUID.randomUUID());

		VehicleSession session = VehicleSession.npcDriven(entity, car("car"), body, OWNER, 500, 100, 100,
		                                                  ExhaustSide.LEFT);
		session.setTask(mock(VehicleMovementTask.class));
		Location last = mock(Location.class);
		when(last.getWorld()).thenReturn(world);
		session.setLastKnownLocation(last);

		carService.getParkedVehicles().remove(placed.id);
		vehicleRegistry.register(session);
		return session;
	}

	private Player player() {
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		when(player.getLocation()).thenReturn(mock(Location.class));
		return player;
	}

	// ------------------------------------------------------------------ place

	@Test
	@DisplayName("placeTransient_savesNothing: non-persistent, PDC identity and placer, no db id, parked, never saved")
	void placeTransient_savesNothing() {
		Placed placed = place();

		verify(repository, never()).save(any(ParkedCar.class));
		verify(repository, never()).delete(any(ParkedCar.class));
		verify(placed.cart).setPersistent(false);
		assertEquals(placed.cart.getUniqueId(), placed.id);
		assertEquals("car", pdcValue(placed, "car_id"));
		assertEquals(OWNER.toString(), pdcValue(placed, "car_placer"));
		assertEquals(100, pdcValue(placed, "car_fuel"), "full tank");
		assertEquals(500, pdcValue(placed, "car_durability"), "full durability");
		assertNull(pdcValue(placed, "car_db_id"), "no database identity");
		assertTrue(carService.isTransient(placed.id));
		assertTrue(carService.isParkedVehicle(placed.id));
		assertTrue(carService.getParkedCarRecords().isEmpty(), "no record");

		ParkedVehicle parked = carService.getParkedVehicle(placed.id);
		assertEquals(100, parked.getFuel());
		assertEquals(100, parked.getMaxFuel());
		assertEquals(500, parked.getDurability());
		assertEquals(OWNER, parked.getPlacerUUID());
	}

	@Test
	@DisplayName("placeTransient_unknownOrNoWorld_null: unknown car id or a location without a world spawns nothing")
	void placeTransient_unknownOrNoWorld_null() {
		assertNull(carService.placeTransient("nope", where, OWNER));

		Location noWorld = mock(Location.class);
		when(noWorld.getWorld()).thenReturn(null);
		when(noWorld.clone()).thenReturn(noWorld);
		assertNull(carService.placeTransient("car", noWorld, OWNER));

		verify(world, never()).spawn(any(Location.class), eq(Minecart.class));
		assertTrue(carService.getParkedVehicles().isEmpty());
		verify(repository, never()).save(any(ParkedCar.class));
	}

	@Test
	@DisplayName("isTransient_falseForOthers: an ordinary parked car and an unknown id are not transient")
	void isTransient_falseForOthers() {
		Placed placed    = place();
		UUID   regularId = UUID.randomUUID();
		carService.getParkedVehicles()
		          .put(regularId, new ParkedVehicle(mock(VehicleEntity.class), car("regular"), OWNER, 1, 100, 400, null));

		assertTrue(carService.isTransient(placed.id));
		assertFalse(carService.isTransient(UUID.randomUUID()));
		assertFalse(carService.isTransient(regularId));
	}

	// ------------------------------------------------------------------ park / forcePark / destroyAll

	@Test
	@DisplayName("parkCar_transient_savesNothing_carStays: no record, no save, the car stays parked and transient, eject")
	void parkCar_transient_savesNothing_carStays() {
		Placed         placed  = place();
		VehicleSession session = drive(placed);

		carService.parkCar(placed.id);

		verify(repository, never()).save(any(ParkedCar.class));
		assertTrue(carService.getParkedCarRecords().isEmpty());
		assertTrue(carService.isParkedVehicle(placed.id), "the car stays");
		assertTrue(carService.isTransient(placed.id), "and stays transient");
		assertNull(vehicleRegistry.getByEntity(placed.id));
		verify(placed.cart).eject();
		verify(placed.cart, never()).remove();
		verify(session.getTask()).cancel();
	}

	@Test
	@DisplayName("forcePark_transient_despawnsNoRecord: unregistered, displays and task gone, removed, nothing saved")
	void forcePark_transient_despawnsNoRecord() {
		Placed         placed  = place();
		VehicleSession session = drive(placed);

		carService.forcePark(placed.id, null);

		verify(repository, never()).save(any(ParkedCar.class));
		assertTrue(carService.getParkedCarRecords().isEmpty());
		assertNull(vehicleRegistry.getByEntity(placed.id));
		verify(bossBar).removeAll();
		verify(session.getTask()).cancel();
		verify(placed.cart).remove();
		assertFalse(carService.isTransient(placed.id));
		assertFalse(carService.isParkedVehicle(placed.id));
	}

	@Test
	@DisplayName("destroyAll_transient_savesNothing: both passes skip transient cars and despawn them; the set is cleared")
	void destroyAll_transient_savesNothing() {
		Placed driven = place();
		drive(driven);
		Placed parkedOne = place();

		// An ordinary player-driven car is still saved: the guard is the transient mark, nothing else.
		Player driver = player();
		VehicleEntity regularEntity = mock(VehicleEntity.class);
		UUID          regularId     = UUID.randomUUID();
		when(regularEntity.getEntityUUID()).thenReturn(regularId);
		Entity regularLive = mock(Entity.class);
		when(regularLive.getPersistentDataContainer()).thenReturn(FakePdc.create(new HashMap<>()));
		when(regularEntity.getBukkitEntity()).thenReturn(regularLive);
		VehicleSession regular = new VehicleSession(regularEntity, car("regular"), driver, OWNER, 400, 10, 100,
		                                            ExhaustSide.LEFT);
		regular.setTask(mock(VehicleMovementTask.class));
		Location last = mock(Location.class);
		when(last.getWorld()).thenReturn(world);
		regular.setLastKnownLocation(last);
		vehicleRegistry.register(regular);

		carService.destroyAll();

		verify(repository, atLeastOnce()).save(argThat((ParkedCar record) -> "regular".equals(record.getCarId())));
		verify(repository, never()).save(argThat((ParkedCar record) -> "car".equals(record.getCarId())));
		verify(driven.cart).remove();
		verify(parkedOne.cart).remove();
		assertFalse(carService.isTransient(driven.id));
		assertFalse(carService.isTransient(parkedOne.id));
		assertTrue(carService.getParkedVehicles().isEmpty());
	}

	// ------------------------------------------------------------------ refuel / damage / pickup

	@Test
	@DisplayName("refuelDamage_saveNothing: stored values change, nothing is written (there is no record)")
	void refuelDamage_saveNothing() {
		Placed placed = place();
		carService.getParkedVehicle(placed.id).addFuel(-50);

		assertTrue(carService.refuelParkedCar(placed.id, 20));
		assertEquals(70, carService.getParkedVehicle(placed.id).getFuel());
		assertEquals(70, pdcValue(placed, "car_fuel"));

		carService.damageParkedCar(placed.id, 100);
		assertEquals(400, carService.getParkedVehicle(placed.id).getDurability());

		verify(repository, never()).save(any(ParkedCar.class));
		assertTrue(carService.isParkedVehicle(placed.id));
	}

	@Test
	@DisplayName("pickup_noItem: pickupCar on a transient car gives no item, changes nothing, the car stays parked")
	void pickup_noItem() {
		Placed placed = place();
		Player player = mock(Player.class);

		carService.pickupCar(player, placed.id);

		verifyNoInteractions(player);
		verify(placed.cart, never()).remove();
		assertTrue(carService.isParkedVehicle(placed.id));
		assertTrue(carService.isTransient(placed.id));
		verify(repository, never()).delete(any(ParkedCar.class));
	}

	// ------------------------------------------------------------------ destroyCar

	@Test
	@DisplayName("destroyCar_parked_clearsSet: the parked branch removes the car and forgets the transient mark")
	void destroyCar_parked_clearsSet() {
		Placed placed = place();

		carService.destroyCar(placed.id, false);

		verify(placed.cart).remove();
		assertFalse(carService.isTransient(placed.id));
		assertFalse(carService.isParkedVehicle(placed.id));
		verify(repository, never()).delete(any(ParkedCar.class));
	}

	@Test
	@DisplayName("destroyCar_session_clearsSet_noItemForNpc: the session branch forgets the mark and gives no item")
	void destroyCar_session_clearsSet_noItemForNpc() {
		Placed         placed  = place();
		VehicleSession session = drive(placed);

		assertDoesNotThrow(() -> carService.destroyCar(placed.id, true), "no driver to give the car item back to");

		verify(placed.cart).remove();
		assertFalse(carService.isTransient(placed.id));
		assertNull(vehicleRegistry.getByEntity(placed.id));
		verify(bossBar).removeAll();
		verify(session.getTask()).cancel();
		verify(repository, never()).delete(any(ParkedCar.class));
	}

	// ------------------------------------------------------------------ player in a transient car

	@Test
	@DisplayName("mountCarPlayer_onTransient_thenParkSavesNothing: a player can drive a stolen police car; parking it writes nothing")
	void mountCarPlayer_onTransient_thenParkSavesNothing() {
		Placed placed = place();
		Player thief  = player();

		assertTrue(carService.mountCar(thief, placed.id));
		assertNotNull(carService.getSession(thief));
		verify(placed.cart).addPassenger(thief);

		carService.parkCar(placed.id);

		verify(repository, never()).save(any(ParkedCar.class));
		assertTrue(carService.getParkedCarRecords().isEmpty());
		assertTrue(carService.isParkedVehicle(placed.id));
		assertTrue(carService.isTransient(placed.id));
	}

	// ------------------------------------------------------------------ unloaded chunk (design 14 #2)

	@Test
	@DisplayName("unloaded_destroyCar_parked_removesThroughHeldRef: isValid false, isDead false -> minecart.remove() anyway")
	void unloaded_destroyCar_parked_removesThroughHeldRef() {
		Placed placed = place();
		when(placed.cart.isValid()).thenReturn(false);

		carService.destroyCar(placed.id, false);

		verify(placed.cart).remove();
	}

	@Test
	@DisplayName("unloaded_destroyCar_session_removesThroughHeldRef: the session branch removes through the held entity too")
	void unloaded_destroyCar_session_removesThroughHeldRef() {
		Placed placed = place();
		drive(placed);
		when(placed.cart.isValid()).thenReturn(false);

		carService.destroyCar(placed.id, false);

		verify(placed.cart).remove();
	}

	@Test
	@DisplayName("unloaded_forcePark_removesThroughHeldRef: no location to persist and no guard in the way -> remove()")
	void unloaded_forcePark_removesThroughHeldRef() {
		Placed         placed  = place();
		VehicleSession session = drive(placed);
		session.setLastKnownLocation(null);
		when(placed.cart.isValid()).thenReturn(false);

		carService.forcePark(placed.id, null);

		verify(placed.cart, times(1)).remove();
		verify(repository, never()).save(any(ParkedCar.class));
	}

	// ------------------------------------------------------------------ dead entity

	@Test
	@DisplayName("deadTransient_droppedOnMount: a dead transient car leaves the maps and is not looked up in the database")
	void deadTransient_droppedOnMount() {
		Placed placed = place();
		when(placed.cart.isDead()).thenReturn(true);

		assertFalse(carService.mountCar(player(), placed.id));

		assertFalse(carService.isParkedVehicle(placed.id));
		assertFalse(carService.isTransient(placed.id));
		verify(repository, never()).loadAll();
		verify(repository, never()).save(any(ParkedCar.class));
	}

	@Test
	@DisplayName("deadTransient_droppedOnMountNpc: the NPC mount drops a dead transient car the same way")
	void deadTransient_droppedOnMountNpc() {
		Placed placed = place();
		when(placed.cart.isDead()).thenReturn(true);
		LivingEntity body = mock(LivingEntity.class);
		when(body.getUniqueId()).thenReturn(UUID.randomUUID());

		assertFalse(carService.mountNpc(body, placed.id));

		assertFalse(carService.isParkedVehicle(placed.id));
		assertFalse(carService.isTransient(placed.id));
		assertTrue(vehicleRegistry.getAllSessions().isEmpty());
	}
}
