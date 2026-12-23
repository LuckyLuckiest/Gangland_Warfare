package org.luckyraven.gangland.gadget.car;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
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
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.gangland.item.fuel.FuelService;
import org.luckyraven.keystone.nms.input.PlayerInputInterceptor;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-CAR-10 / P-CAR-11 mount half (lane gadget-npc-drive, brief R0, R8, R15): {@code mountNpc} seats an NPC body in a
 * parked car and starts the same movement task a player gets, without the DB respawn branch and without touching the
 * Netty input interceptor. A body that did not end up seated rolls the mount back. Every NPC session end releases the
 * drag exactly as car-speed's rule says (C-88). {@code sessionOf} is the read-only getter the seam lane needs.
 */
@DisplayName("CarService - NPC mount, session lookup, drag release")
class CarServiceNpcMountTest {

	private static final UUID OWNER = UUID.randomUUID();

	private VehicleRegistry                      vehicleRegistry;
	private IRepository<ParkedCar>               repository;
	private CarService                           carService;
	private BukkitStatics                        bukkit;
	private MockedStatic<PlayerInputInterceptor> interceptor;
	private BukkitScheduler                      scheduler;

	private UUID                     carId;
	private VehicleEntity            vehicleEntity;
	private Entity                   cart;
	private Map<NamespacedKey, Object> pdc;
	private LivingEntity             body;
	private UUID                     bodyUuid;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() {
		BukkitRegistryFixture.install();

		vehicleRegistry = new VehicleRegistry();
		repository      = mock(IRepository.class);

		JavaPlugin plugin = mock(JavaPlugin.class);
		when(plugin.getName()).thenReturn("Gangland");
		carService = new CarService(mock(CarManager.class), vehicleRegistry, plugin, repository,
		                            mock(FuelService.class), mock(GadgetPhysicsConfig.class));

		bukkit = BukkitStatics.install();
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
		      .thenReturn(mock(BossBar.class));
		scheduler = mock(BukkitScheduler.class);
		BukkitTask scheduled = mock(BukkitTask.class);
		when(scheduled.getTaskId()).thenReturn(5);
		when(scheduler.runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong())).thenReturn(scheduled);
		bukkit.statics().when(Bukkit::getScheduler).thenReturn(scheduler);
		interceptor = mockStatic(PlayerInputInterceptor.class);

		carId = UUID.randomUUID();
		pdc   = new HashMap<>();
		cart  = mock(Entity.class);
		when(cart.getUniqueId()).thenReturn(carId);
		when(cart.isDead()).thenReturn(false);
		when(cart.getPersistentDataContainer()).thenReturn(FakePdc.create(pdc));
		when(cart.getLocation()).thenReturn(new Location(null, 1, 64, 1));

		vehicleEntity = mock(VehicleEntity.class);
		when(vehicleEntity.getEntityUUID()).thenReturn(carId);
		when(vehicleEntity.getBukkitEntity()).thenReturn(cart);
		when(vehicleEntity.isAlive()).thenReturn(true);

		bodyUuid = UUID.randomUUID();
		body     = mock(LivingEntity.class);
		when(body.getUniqueId()).thenReturn(bodyUuid);
		when(body.isValid()).thenReturn(true);
		when(body.isDead()).thenReturn(false);
		when(body.getLocation()).thenReturn(new Location(null, 1, 64, 1, 45f, 0f));
		when(body.getName()).thenReturn("Officer");
		when(body.getVehicle()).thenReturn(cart);

		carService.getParkedVehicles()
		          .put(carId, new ParkedVehicle(vehicleEntity, car(), OWNER, 10, 100, 400, ExhaustSide.LEFT));
	}

	@AfterEach
	void tearDown() {
		interceptor.close();
		bukkit.close();
	}

	private static Car car() {
		return Car.builder().carId("car").displayName("Car").itemMaterial(Material.MINECART).maxDurability(500).build();
	}

	// ------------------------------------------------------------------ mountNpc

	@Test
	@DisplayName("mountNpc_registersAndStarts: NPC session registered before the passenger is added, task started, no Netty")
	void mountNpc_registersAndStarts() {
		AtomicBoolean registeredBeforeMount = new AtomicBoolean();
		doAnswer(invocation -> {
			registeredBeforeMount.set(vehicleRegistry.getByEntity(carId) != null);
			return null;
		}).when(vehicleEntity).mount(any(Entity.class));

		assertTrue(carService.mountNpc(body, carId));

		VehicleSession session = vehicleRegistry.getByEntity(carId);
		assertNotNull(session);
		assertTrue(session.isNpcDriven());
		assertNull(session.getDriver());
		assertSame(body, session.getBody());
		assertEquals(400, session.getCurrentDurability());
		assertEquals(10, session.getCurrentFuel());
		assertEquals(100, session.getMaxFuel());
		assertEquals(OWNER, session.getPlacerUUID());
		assertEquals(ExhaustSide.LEFT, session.getExhaustSide());
		assertNotNull(session.getTask(), "the movement task is attached");
		assertFalse(carService.isParkedVehicle(carId), "no longer parked");
		assertTrue(registeredBeforeMount.get(), "registered before addPassenger so the enter/dismount listeners see it");
		verify(vehicleEntity).mount((Entity) body);
		verify(scheduler, times(1)).runTaskTimer(any(Plugin.class), any(Runnable.class), eq(1L), eq(1L));
		interceptor.verify(() -> PlayerInputInterceptor.getChannel(any()), never());
		verify(repository, never()).loadAll();
	}

	@Test
	@DisplayName("mountNpc_modelToldOnceSeated: the model boards after the driver, and not at all for a body that was not seated")
	void mountNpc_modelToldOnceSeated() {
		List<UUID> told = new ArrayList<>();
		carService.setDrivenChange(id -> {
			assertNotNull(vehicleRegistry.getByEntity(id));
			verify(vehicleEntity).mount((Entity) body);
			told.add(id);
		});

		when(body.getVehicle()).thenReturn(null);
		assertFalse(carService.mountNpc(body, carId));
		assertEquals(List.of(), told);

		clearInvocations(vehicleEntity);
		when(body.getVehicle()).thenReturn(cart);
		assertTrue(carService.mountNpc(body, carId));
		assertEquals(List.of(carId), told);
	}

	@Test
	@DisplayName("mountCar_modelToldOnceSeated: a player is seated first, then the model boards")
	void mountCar_modelToldOnceSeated() {
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(bodyUuid);
		when(player.getLocation()).thenReturn(new Location(null, 1, 64, 1, 45f, 0f));
		List<UUID> told = new ArrayList<>();
		carService.setDrivenChange(id -> {
			verify(vehicleEntity).mount(player);
			told.add(id);
		});

		assertTrue(carService.mountCar(player, carId));

		assertEquals(List.of(carId), told);
	}

	@Test
	@DisplayName("mountNpc_notSeated_rollsBack: not in the car after addPassenger -> false, unregistered, parked again, no task")
	void mountNpc_notSeated_rollsBack() {
		when(body.getVehicle()).thenReturn(null);

		assertFalse(carService.mountNpc(body, carId));

		assertNull(vehicleRegistry.getByEntity(carId));
		assertFalse(vehicleRegistry.isPlayerDriving(bodyUuid));
		assertTrue(carService.isParkedVehicle(carId), "back where it was");
		verify(scheduler, never()).runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong());
		verify(vehicleEntity, never()).release();
	}

	@Test
	@DisplayName("mountNpc_alreadyDriving_false: a body that already drives a car changes nothing")
	void mountNpc_alreadyDriving_false() {
		VehicleEntity otherEntity = mock(VehicleEntity.class);
		when(otherEntity.getEntityUUID()).thenReturn(UUID.randomUUID());
		VehicleSession other = VehicleSession.npcDriven(otherEntity, car(), body, OWNER, 100, 10, 100, null);
		vehicleRegistry.register(other);

		assertFalse(carService.mountNpc(body, carId));

		assertTrue(carService.isParkedVehicle(carId));
		assertNull(vehicleRegistry.getByEntity(carId));
		verify(vehicleEntity, never()).mount(any(Entity.class));
		verify(scheduler, never()).runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong());
	}

	@Test
	@DisplayName("mountNpc_notParked_false: an unknown or already driven car id is refused")
	void mountNpc_notParked_false() {
		assertFalse(carService.mountNpc(body, UUID.randomUUID()));

		assertTrue(carService.mountNpc(body, carId));
		LivingEntity second = mock(LivingEntity.class);
		when(second.getUniqueId()).thenReturn(UUID.randomUUID());
		assertFalse(carService.mountNpc(second, carId), "it is no longer parked");
	}

	@Test
	@DisplayName("mountNpc_restoresFlatTyres_noNpe: a stored flat tyre multiplier is applied and logged with the body's name")
	void mountNpc_restoresFlatTyres_noNpe() {
		pdc.put(carService.getPdcFlat(), 0.5);

		assertTrue(carService.mountNpc(body, carId));

		VehicleSession session = vehicleRegistry.getByEntity(carId);
		assertTrue(session.isFlat());
		assertEquals(0.5, session.getSpeedMultiplier(), 1e-9);
	}

	// ------------------------------------------------------------------ drag release (C-88, R15)

	@Test
	@DisplayName("npcPark_releasesDrag: parkCar of an NPC session releases the entity once, right after the task cancel")
	void npcPark_releasesDrag() {
		assertTrue(carService.mountNpc(body, carId));

		carService.parkCar(carId);

		InOrder order = inOrder(scheduler, vehicleEntity);
		order.verify(scheduler).cancelTask(5);
		order.verify(vehicleEntity).release();
		verify(vehicleEntity, times(1)).release();
		interceptor.verify(() -> PlayerInputInterceptor.getChannel(any()), never());
	}

	@Test
	@DisplayName("npcForcePark_releasesDrag: forcePark of an NPC session releases the entity once, after the task cancel")
	void npcForcePark_releasesDrag() {
		assertTrue(carService.mountNpc(body, carId));

		carService.forcePark(carId, null);

		InOrder order = inOrder(scheduler, vehicleEntity);
		order.verify(scheduler).cancelTask(5);
		order.verify(vehicleEntity).release();
		verify(vehicleEntity, times(1)).release();
		assertNull(vehicleRegistry.getByEntity(carId));
	}

	// ------------------------------------------------------------------ sessionOf (R0)

	@Test
	@DisplayName("sessionOf_returnsSessionOrNull: the registry's session for an entity uuid, null for a parked or unknown car")
	void sessionOf_returnsSessionOrNull() {
		assertNull(carService.sessionOf(carId), "parked, not driven");
		assertNull(carService.sessionOf(UUID.randomUUID()));

		assertTrue(carService.mountNpc(body, carId));

		assertSame(vehicleRegistry.getByEntity(carId), carService.sessionOf(carId));
		assertNotNull(carService.sessionOf(carId));
	}
}
