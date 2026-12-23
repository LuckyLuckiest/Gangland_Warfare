package org.luckyraven.gangland.gadget.car;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleMovementTask;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.gangland.item.fuel.FuelService;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.InOrder;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * S0 / P-SPD-3 (council C-88, docket T-1059): every {@link CarService} path that cancels a session's movement task also
 * calls {@link VehicleEntity#release()} right after the cancel, so a car nobody drives gets its own physics back and
 * comes to rest instead of gliding on at the driven drag. A placed car was never driven and is never released.
 */
@DisplayName("CarService - release the entity wherever a movement task is cancelled")
class CarServiceReleaseTest {

	private static final UUID OWNER = UUID.randomUUID();

	private VehicleRegistry        vehicleRegistry;
	private IRepository<ParkedCar> repository;
	private CarManager             carManager;
	private CarService             carService;
	private BukkitStatics          bukkit;

	@SuppressWarnings("unchecked")
	private final Consumer<UUID> model = mock(Consumer.class);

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
		carService.setDrivenChange(model);

		bukkit = BukkitStatics.install();
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
		      .thenReturn(mock(BossBar.class));
		bukkit.statics().when(Bukkit::getItemFactory).thenReturn(mock(org.bukkit.inventory.ItemFactory.class));
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private static Car car() {
		return Car.builder().carId("car").itemMaterial(Material.MINECART).build();
	}

	/**
	 * Registers an active session the way {@code mountCar} leaves it: a live entity mock, a movement task mock and a
	 * last known location so the park paths persist a record.
	 */
	private Active active(boolean bukkitEntityPresent) {
		Active active = new Active();
		active.entityUuid = UUID.randomUUID();
		active.entity     = mock(VehicleEntity.class);
		when(active.entity.getEntityUUID()).thenReturn(active.entityUuid);
		if (bukkitEntityPresent) {
			active.live = mock(Entity.class);
			when(active.live.isDead()).thenReturn(false);
			when(active.live.getPersistentDataContainer()).thenReturn(FakePdc.create(new java.util.HashMap<>()));
			when(active.entity.getBukkitEntity()).thenReturn(active.live);
		}

		Player driver = mock(Player.class);
		when(driver.getUniqueId()).thenReturn(UUID.randomUUID());

		active.task    = mock(VehicleMovementTask.class);
		active.session = new VehicleSession(active.entity, car(), driver, OWNER, 100, 0, 0, ExhaustSide.LEFT);
		active.session.setTask(active.task);

		Location loc = mock(Location.class);
		when(loc.getWorld()).thenReturn(mock(World.class));
		active.session.setLastKnownLocation(loc);

		vehicleRegistry.register(active.session);
		return active;
	}

	private static final class Active {
		UUID                 entityUuid;
		VehicleEntity        entity;
		Entity               live;
		VehicleMovementTask  task;
		VehicleSession       session;
	}

	@Test
	@DisplayName("parkCar_releasesAfterCancel: cancel -> release, exactly once; the parked record and save are unchanged")
	void parkCar_releasesAfterCancel() {
		Active active = active(true);

		carService.parkCar(active.entityUuid);

		InOrder order = inOrder(active.task, active.entity);
		order.verify(active.task).cancel();
		order.verify(active.entity).release();
		verify(active.entity, times(1)).release();
		assertNotNull(carService.getParkedVehicle(active.entityUuid), "the car is parked, still in the world");
		verify(repository, times(1)).save(any(ParkedCar.class));
	}

	@Test
	@DisplayName("parkCar_releasesBeforeEject: the entity gets its physics back before the passenger is ejected")
	void parkCar_releasesBeforeEject() {
		Active active = active(true);

		carService.parkCar(active.entityUuid);

		InOrder order = inOrder(active.entity, active.live);
		order.verify(active.entity).release();
		order.verify(active.live).eject();
	}

	@Test
	@DisplayName("parkCar_modelLeavesBeforeEject: the model is told once the car is parked and before the cart is emptied")
	void parkCar_modelLeavesBeforeEject() {
		Active active = active(true);
		doAnswer(invocation -> {
			assertNotNull(carService.getParkedVehicle(active.entityUuid));
			assertNull(vehicleRegistry.getByEntity(active.entityUuid));
			verify(active.live, never()).eject();
			return null;
		}).when(model).accept(active.entityUuid);

		carService.parkCar(active.entityUuid);

		verify(model).accept(active.entityUuid);
		verify(active.live).eject();
	}

	@Test
	@DisplayName("forcePark_destroyCar_pickup_modelGoesBeforeDespawn: the car is in no book any more and its cart still stands")
	void carGone_modelToldBeforeDespawn() {
		Active forced    = active(true);
		Active destroyed = active(true);
		Active parked    = active(true);
		Active picked    = active(true);
		carService.parkCar(parked.entityUuid);
		carService.parkCar(picked.entityUuid);
		for (Active each : List.of(forced, destroyed, parked, picked)) {
			reset(model);
			doAnswer(invocation -> {
				assertNull(carService.getParkedVehicle(each.entityUuid));
				assertNull(vehicleRegistry.getByEntity(each.entityUuid));
				verify(each.entity, never()).despawn();
				return null;
			}).when(model).accept(each.entityUuid);

			if (each == forced) carService.forcePark(each.entityUuid, null);
			else if (each == picked) pickup(each.entityUuid);
			else carService.destroyCar(each.entityUuid, false);

			verify(model).accept(each.entityUuid);
			verify(each.entity).despawn();
		}
	}

	/** The item itself is not what this is about: with no server behind it, building it fails after the car is gone. */
	private void pickup(UUID car) {
		try {
			carService.pickupCar(mock(Player.class), car);
		} catch (RuntimeException | LinkageError ignored) {
			// the cart is despawned before the item is built
		}
	}

	@Test
	@DisplayName("carOf: a parked or driven cart is its own car, anything else is asked of the models")
	void carOf() {
		Active driven = active(true);
		Active parked = active(true);
		carService.parkCar(parked.entityUuid);
		when(driven.live.getUniqueId()).thenReturn(driven.entityUuid);
		when(parked.live.getUniqueId()).thenReturn(parked.entityUuid);
		Entity box   = mock(Entity.class);
		Entity other = mock(Entity.class);
		when(box.getUniqueId()).thenReturn(UUID.randomUUID());
		when(other.getUniqueId()).thenReturn(UUID.randomUUID());
		carService.setModelCar(entity -> entity == box ? parked.live : null);

		assertSame(driven.live, carService.carOf(driven.live));
		assertSame(parked.live, carService.carOf(parked.live));
		assertSame(parked.live, carService.carOf(box));
		assertNull(carService.carOf(other));
	}

	@Test
	@DisplayName("parkCar_taskAlreadyCancelled_stillReleases: release is idempotent, a cancelled task must not skip it")
	void parkCar_taskAlreadyCancelled_stillReleases() {
		Active active = active(true);
		when(active.task.isCancelled()).thenReturn(true);

		carService.parkCar(active.entityUuid);

		verify(active.task, never()).cancel();
		verify(active.entity, times(1)).release();
	}

	@Test
	@DisplayName("parkCar_unknownEntity_releasesNothing: no session -> no call, no throw")
	void parkCar_unknownEntity() {
		Active active = active(true);

		assertDoesNotThrow(() -> carService.parkCar(UUID.randomUUID()));

		verify(active.entity, never()).release();
	}

	@Test
	@DisplayName("forcePark_releases: release once after the cancel, before the orphan is despawned")
	void forcePark_releases() {
		Active active = active(true);

		carService.forcePark(active.entityUuid, null);

		InOrder order = inOrder(active.task, active.entity);
		order.verify(active.task).cancel();
		order.verify(active.entity).release();
		order.verify(active.entity).despawn();
		verify(active.entity, times(1)).release();
	}

	@Test
	@DisplayName("forcePark_taskAlreadyCancelled_stillReleases: a chunk-unload park after the task stopped still releases")
	void forcePark_taskAlreadyCancelled_stillReleases() {
		Active active = active(true);
		when(active.task.isCancelled()).thenReturn(true);

		carService.forcePark(active.entityUuid, null);

		verify(active.entity, times(1)).release();
	}

	@Test
	@DisplayName("destroyCar_releasesBeforeDespawn: session branch, cancel -> release -> despawn")
	void destroyCar_releasesBeforeDespawn() {
		Active active = active(true);

		carService.destroyCar(active.entityUuid, false);

		InOrder order = inOrder(active.task, active.entity);
		order.verify(active.task).cancel();
		order.verify(active.entity).release();
		order.verify(active.entity).despawn();
		verify(active.entity, times(1)).release();
	}

	@Test
	@DisplayName("destroyCar_parkedBranch_noRelease: a parked car was released at park time, destroy does not release again")
	void destroyCar_parkedBranch_noRelease() {
		VehicleEntity entity = mock(VehicleEntity.class);
		UUID          uuid   = UUID.randomUUID();
		carService.getParkedVehicles()
		          .put(uuid, new org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle(entity, car(), OWNER, 0, 0,
		                                                                                  100, null));

		carService.destroyCar(uuid, false);

		verify(entity).despawn();
		verify(entity, never()).release();
	}

	@Test
	@DisplayName("destroyAll_passOneReleases: two sessions, each entity releases before its passenger is ejected")
	void destroyAll_passOneReleases() {
		Active first  = active(true);
		Active second = active(true);

		carService.destroyAll();

		InOrder orderFirst  = inOrder(first.task, first.entity, first.live);
		orderFirst.verify(first.task).cancel();
		orderFirst.verify(first.entity).release();
		orderFirst.verify(first.live).eject();
		InOrder orderSecond = inOrder(second.task, second.entity, second.live);
		orderSecond.verify(second.task).cancel();
		orderSecond.verify(second.entity).release();
		orderSecond.verify(second.live).eject();
		verify(first.entity, times(1)).release();
		verify(second.entity, times(1)).release();
	}

	@Test
	@DisplayName("destroyAll_passOneReleases_beforeAnyRecordIsSaved: every release comes before the first save")
	void destroyAll_releasesBeforePersisting() {
		Active first  = active(true);
		Active second = active(true);

		carService.destroyAll();

		// two InOrders: the registry is a ConcurrentHashMap, so the order between sessions is not defined
		InOrder orderFirst  = inOrder(first.entity, repository);
		orderFirst.verify(first.entity).release();
		orderFirst.verify(repository, org.mockito.Mockito.atLeastOnce()).save(any(ParkedCar.class));
		InOrder orderSecond = inOrder(second.entity, repository);
		orderSecond.verify(second.entity).release();
		orderSecond.verify(repository, org.mockito.Mockito.atLeastOnce()).save(any(ParkedCar.class));
	}

	@Test
	@DisplayName("placeCar_noRelease: a placed car was never driven, so it keeps vanilla drag (no modifier call)")
	void placeCar_noRelease() {
		when(carManager.getCar("car")).thenReturn(car());

		World    world = mock(World.class);
		Location where = mock(Location.class);
		when(where.getWorld()).thenReturn(world);
		when(where.clone()).thenReturn(where);
		Minecart cart = mock(Minecart.class);
		when(cart.getUniqueId()).thenReturn(UUID.randomUUID());
		when(cart.getPersistentDataContainer()).thenReturn(FakePdc.create(new java.util.HashMap<>()));
		when(world.spawn(where, Minecart.class)).thenReturn(cart);

		Player player = mock(Player.class);
		when(player.getLocation()).thenReturn(mock(Location.class));
		when(player.getUniqueId()).thenReturn(OWNER);

		boolean placed = carService.placeCar(player, "car", where, 0, 0, 100, null, CarPaint.NONE, CarTyres.WHOLE);

		assertTrue(placed);
		verify(cart, never()).setDerailedVelocityMod(any(Vector.class));
		verify(cart, never()).setVelocity(any(Vector.class));
	}
}
