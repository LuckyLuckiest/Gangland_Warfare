package org.luckyraven.gangland.gadget.listener.car;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.events.vehicle.CarSpikedEvent;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.ExhaustSide;
import org.luckyraven.gangland.gadget.car.message.TyreMessages;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.keystone.bean.autowire.AutowireTarget;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.sound.SoundEffect;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ActionBarManager;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-SPIKE-1 / P-SPIKE-2 (gadget side): a {@link CarSpikedEvent} makes the driven car limp with an absolute
 * multiplier, costs durability, flags the session flat and tells the driver on the action bar.
 */
@DisplayName("CarSpikeListener - spike strip makes the car limp")
class CarSpikeListenerTest {

	private BukkitStatics                  bukkit;
	private MockedStatic<ActionBarManager> bar;
	private VehicleRegistry                registry;
	private CarService                     carService;
	private TyreMessages                   messages;
	private CarSpikeListener               listener;
	private SoundEffect                    burstSound;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
		      .thenReturn(mock(BossBar.class));
		bar = mockStatic(ActionBarManager.class);

		registry   = new VehicleRegistry();
		carService = mock(CarService.class);
		when(carService.getVehicleRegistry()).thenReturn(registry);
		messages = mock(TyreMessages.class);
		when(messages.tyresShredded()).thenReturn("shredded");
		GadgetPhysicsConfig settings = mock(GadgetPhysicsConfig.class);
		burstSound = mock(SoundEffect.class);
		when(settings.getCarTyreBurstSound()).thenReturn(burstSound);
		listener = new CarSpikeListener(carService, messages, settings);
	}

	@AfterEach
	void tearDown() {
		bar.close();
		bukkit.close();
	}

	private Player driver() {
		Player driver = mock(Player.class);
		when(driver.getUniqueId()).thenReturn(UUID.randomUUID());
		return driver;
	}

	private VehicleSession drive(UUID entityUuid, Player driver, int durability) {
		Car car = Car.builder()
		             .carId("test_car")
		             .displayName("Test Car")
		             .itemMaterial(Material.MINECART)
		             .lore(List.of())
		             .maxSpeed(0.8)
		             .maxHealth(100.0)
		             .fuelEnabled(false)
		             .maxDurability(500)
		             .build();
		VehicleEntity entity = mock(VehicleEntity.class);
		when(entity.getEntityUUID()).thenReturn(entityUuid);
		VehicleSession session = new VehicleSession(entity, car, driver, driver.getUniqueId(), durability, 0, 0,
		                                            ExhaustSide.LEFT);
		registry.register(session);
		return session;
	}

	private Entity vehicle(UUID entityUuid) {
		Entity vehicle = mock(Entity.class);
		when(vehicle.getUniqueId()).thenReturn(entityUuid);
		return vehicle;
	}

	private CarSpikedEvent spike(Player driver, Entity vehicle, double multiplier, int cost) {
		return new CarSpikedEvent(driver, vehicle, new Location(null, 0, 64, 0), multiplier, cost);
	}

	@Test
	@DisplayName("appliesMultiplierAndDamage: multiplier 0.5, durability -50, session flagged flat, action bar sent")
	void appliesMultiplierAndDamage() {
		UUID           uuid    = UUID.randomUUID();
		Player         driver  = driver();
		VehicleSession session = drive(uuid, driver, 500);

		listener.onCarSpiked(spike(driver, vehicle(uuid), 0.5, 50));

		assertEquals(0.5, session.getSpeedMultiplier(), 1e-9);
		assertEquals(450, session.getCurrentDurability());
		assertTrue(session.isFlat());
		bar.verify(() -> ActionBarManager.send(driver, "shredded"), times(1));
	}

	@Test
	@DisplayName("stripTakesEveryTyre: a driven car with one shot tyre keeps no list of parts, so all its tyres are gone")
	void stripTakesEveryTyre() {
		UUID           uuid    = UUID.randomUUID();
		Player         driver  = driver();
		VehicleSession session = drive(uuid, driver, 500);
		session.setFlat(true);
		session.setHiddenParts(List.of("Front_Tyre_Left"));

		listener.onCarSpiked(spike(driver, vehicle(uuid), 0.5, 50));

		assertTrue(session.isFlat());
		assertEquals(Set.of(), session.getHiddenParts());
	}

	@Test
	@DisplayName("oneBurstSoundPerCar: also with one tyre shot and one damaged; a car with no tyre left bursts none")
	void oneBurstSoundPerCar() {
		UUID           uuid    = UUID.randomUUID();
		Player         driver  = driver();
		VehicleSession session = drive(uuid, driver, 500);
		session.setFlat(true);
		session.setHiddenParts(List.of("Front_Tyre_Left", "Rear_Tyre_Left:1"));
		CarSpikedEvent event = spike(driver, vehicle(uuid), 0.5, 50);

		listener.onCarSpiked(event);
		listener.onCarSpiked(event);

		verify(burstSound, times(1)).playAtLocation(event.getAt());
		assertEquals(Set.of(), session.getHiddenParts());
	}

	@Test
	@DisplayName("oneByOne_noSound: every tyre of the drawn model already shot off, so the strip bursts none")
	void oneByOne_noSound() {
		UUID           uuid    = UUID.randomUUID();
		Player         driver  = driver();
		VehicleSession session = drive(uuid, driver, 500);
		session.setFlat(true);
		session.setHiddenParts(List.of("Front_Tyre_Left", "Rear_Tyre_Left"));
		when(carService.drawnTyres(uuid)).thenReturn(Set.of("Front_Tyre_Left", "Rear_Tyre_Left"));

		listener.onCarSpiked(spike(driver, vehicle(uuid), 0.5, 50));

		verify(burstSound, never()).playAtLocation(any());
	}

	@Test
	@DisplayName("parkedCar_burstSound: a parked car's tyres burst with one sound; a damaged tyre's entry goes too")
	void parkedCar_burstSound() {
		UUID          uuid   = UUID.randomUUID();
		ParkedVehicle parked = new ParkedVehicle(mock(VehicleEntity.class), null, uuid, 0, 0, 500, null);
		parked.setHiddenParts(List.of("Rear_Tyre_Left:1"));
		when(carService.getParkedVehicle(uuid)).thenReturn(parked);
		CarSpikedEvent event = spike(null, vehicle(uuid), 0.5, 50);

		listener.onCarSpiked(event);

		verify(burstSound, times(1)).playAtLocation(event.getAt());
		assertEquals(Set.of(), parked.getHiddenParts());
	}

	@Test
	@DisplayName("secondSpikeDoesNotStack: two events at 0.5 -> multiplier 0.5 (not 0.25), durability -100")
	void secondSpikeDoesNotStack() {
		UUID           uuid    = UUID.randomUUID();
		Player         driver  = driver();
		VehicleSession session = drive(uuid, driver, 500);

		listener.onCarSpiked(spike(driver, vehicle(uuid), 0.5, 50));
		listener.onCarSpiked(spike(driver, vehicle(uuid), 0.5, 50));

		assertEquals(0.5, session.getSpeedMultiplier(), 1e-9);
		assertEquals(400, session.getCurrentDurability());
	}

	@Test
	@DisplayName("laterSpikeValueWins: a strip at 0.3 after one at 0.5 sets 0.3 (absolute, not multiplied)")
	void laterSpikeValueWins() {
		UUID           uuid    = UUID.randomUUID();
		Player         driver  = driver();
		VehicleSession session = drive(uuid, driver, 500);

		listener.onCarSpiked(spike(driver, vehicle(uuid), 0.5, 10));
		listener.onCarSpiked(spike(driver, vehicle(uuid), 0.3, 10));

		assertEquals(0.3, session.getSpeedMultiplier(), 1e-9);
	}

	@Test
	@DisplayName("fallsBackToDriverSession: vehicle uuid unknown but the driver has a session -> applied")
	void fallsBackToDriverSession() {
		Player         driver  = driver();
		VehicleSession session = drive(UUID.randomUUID(), driver, 500);

		listener.onCarSpiked(spike(driver, vehicle(UUID.randomUUID()), 0.5, 50));

		assertEquals(0.5, session.getSpeedMultiplier(), 1e-9);
		assertEquals(450, session.getCurrentDurability());
	}

	@Test
	@DisplayName("unknownVehicleIgnored: entity is not a car -> no exception, nothing changes, no action bar")
	void unknownVehicleIgnored() {
		Entity stranger = vehicle(UUID.randomUUID());
		when(carService.getParkedVehicle(any(UUID.class))).thenReturn(null);

		listener.onCarSpiked(spike(driver(), stranger, 0.5, 50));

		verify(carService, never()).markFlat(any(Entity.class), anyDouble());
		verify(carService, never()).damageParkedCar(any(UUID.class), anyInt());
		bar.verifyNoInteractions();
	}

	@Test
	@DisplayName("parkedCarFlaggedViaCarService: no session but a parked car -> flagged flat, damaged, no action bar")
	void parkedCarFlaggedViaCarService() {
		UUID          uuid    = UUID.randomUUID();
		Entity        vehicle = vehicle(uuid);
		ParkedVehicle parked  = mock(ParkedVehicle.class);
		when(carService.getParkedVehicle(uuid)).thenReturn(parked);

		listener.onCarSpiked(spike(null, vehicle, 0.5, 50));

		verify(carService).markFlat(vehicle, 0.5);
		verify(carService).damageParkedCar(uuid, 50);
		bar.verifyNoInteractions();
	}

	@Test
	@DisplayName("offlineDriverDoesNotThrow: a null driver with an unknown vehicle is ignored")
	void offlineDriverDoesNotThrow() {
		listener.onCarSpiked(spike(null, vehicle(UUID.randomUUID()), 0.5, 50));

		verify(carService, never()).markFlat(any(Entity.class), anyDouble());
	}

	@Test
	@DisplayName("spikeThatEmptiesDurabilityDestroysCar: 30 durability, cost 50 -> destroyCar(uuid, false) like CarDamageMath")
	void spikeThatEmptiesDurabilityDestroysCar() {
		UUID           uuid    = UUID.randomUUID();
		Player         driver  = driver();
		VehicleSession session = drive(uuid, driver, 30);

		listener.onCarSpiked(spike(driver, vehicle(uuid), 0.5, 50));

		assertEquals(0, session.getCurrentDurability());
		verify(carService).destroyCar(uuid, false);
	}

	@Test
	@DisplayName("fallbackSpikeDestroysSessionCar: session found via driver (uuid differs from event vehicle) -> destroyCar(session entity uuid, false)")
	void fallbackSpikeDestroysSessionCar() {
		UUID           sessionUuid = UUID.randomUUID();
		UUID           eventUuid   = UUID.randomUUID();
		Player         driver      = driver();
		VehicleSession session     = drive(sessionUuid, driver, 30);

		listener.onCarSpiked(spike(driver, vehicle(eventUuid), 0.5, 50));

		assertEquals(0, session.getCurrentDurability());
		verify(carService).destroyCar(sessionUuid, false);
		verify(carService, never()).destroyCar(eventUuid, false);
	}

	@Test
	@DisplayName("survivingSpikeDoesNotDestroyCar: durability left above zero -> destroyCar never called")
	void survivingSpikeDoesNotDestroyCar() {
		UUID   uuid   = UUID.randomUUID();
		Player driver = driver();
		drive(uuid, driver, 500);

		listener.onCarSpiked(spike(driver, vehicle(uuid), 0.5, 50));

		verify(carService, never()).destroyCar(any(UUID.class), org.mockito.ArgumentMatchers.anyBoolean());
	}

	@Test
	@DisplayName("isScannedListener: @ListenerHandler plus @AutowireTarget naming CarService, TyreMessages and the settings")
	void isScannedListener() {
		assertNotNull(CarSpikeListener.class.getAnnotation(ListenerHandler.class),
		              "without @ListenerHandler the listener is never registered");
		AutowireTarget target = CarSpikeListener.class.getAnnotation(AutowireTarget.class);
		assertNotNull(target);
		assertEquals(Set.of(CarService.class, TyreMessages.class, GadgetPhysicsConfig.class), Set.of(target.value()));
	}

	// ------------------------------------------------------------------ NPC driver (lane gadget-npc-drive, R13)

	@Test
	@DisplayName("npcSpiked_noActionBarNoNpe: a third-party spike on an NPC session limps the car and tells nobody")
	void npcSpiked_noActionBarNoNpe() {
		UUID          uuid   = UUID.randomUUID();
		LivingEntity  body   = mock(LivingEntity.class);
		when(body.getUniqueId()).thenReturn(UUID.randomUUID());
		VehicleEntity entity = mock(VehicleEntity.class);
		when(entity.getEntityUUID()).thenReturn(uuid);
		Car car = Car.builder()
		             .carId("police_sports_car")
		             .displayName("Police Car")
		             .itemMaterial(Material.MINECART)
		             .lore(List.of())
		             .maxSpeed(0.8)
		             .maxHealth(100.0)
		             .fuelEnabled(false)
		             .maxDurability(500)
		             .build();
		VehicleSession session = VehicleSession.npcDriven(entity, car, body, UUID.randomUUID(), 500, 0, 0,
		                                                  ExhaustSide.LEFT);
		registry.register(session);

		assertDoesNotThrow(() -> listener.onCarSpiked(spike(driver(), vehicle(uuid), 0.5, 50)));

		assertEquals(0.5, session.getSpeedMultiplier(), 1e-9, "the car still limps");
		assertEquals(450, session.getCurrentDurability());
		assertTrue(session.isFlat());
		bar.verifyNoInteractions();
	}
}
