package org.luckyraven.gangland.gadget.car.vehicle;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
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
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * S0 / P-SPD-5 pinning (council C-88): the speed other systems read (pull-over, roadblocks, CarTrail via
 * {@link CarMoveEvent}) is the commanded speed times the session multiplier times 20 ticks per second. The drag fix
 * makes that number true without touching it, so this test is green before and after the fix: it pins that the
 * lane did not "compensate" by changing the commanded or the reported number.
 */
@DisplayName("VehicleMovementTask - the reported speed is the commanded speed (x20), the number the drag fix makes true")
class VehicleMovementTaskReportedSpeedTest {

	private BukkitStatics              bukkit;
	private MockedStatic<ParticleUtil> particles;
	private final List<Event>          fired = new ArrayList<>();

	private VehicleSession      session;
	private VehicleEntity       entity;
	private GadgetPhysicsConfig config;
	private double              entityX;

	@BeforeEach
	void setUp() {
		bukkit    = BukkitStatics.install();
		particles = mockStatic(ParticleUtil.class);
		doAnswer(invocation -> {
			fired.add(invocation.getArgument(0));
			return null;
		}).when(bukkit.pluginManager()).callEvent(any(Event.class));

		World  world        = mock(World.class);
		Entity bukkitEntity = mock(Entity.class);
		Player driver       = mock(Player.class);
		when(driver.isOnline()).thenReturn(true);
		when(driver.getUniqueId()).thenReturn(UUID.randomUUID());
		when(driver.getLocation()).thenReturn(new Location(world, 0, 64, 0, 90f, 0f));
		when(driver.getVehicle()).thenReturn(bukkitEntity);

		entity = mock(VehicleEntity.class);
		when(entity.isAlive()).thenReturn(true);
		when(entity.getBukkitEntity()).thenReturn(bukkitEntity);
		when(entity.getLocation()).thenAnswer(invocation -> {
			entityX += 0.5;
			return new Location(world, entityX, 64, 0);
		});

		// acceleration 1.0 >= max speed 0.8: the first forward tick already runs at Max_Speed
		Car car = Car.builder()
		             .carId("sports_car")
		             .displayName("Sports Car")
		             .itemMaterial(Material.MINECART)
		             .lore(List.of())
		             .maxSpeed(0.8)
		             .acceleration(1.0)
		             .deceleration(0.02)
		             .turnSpeed(4.0)
		             .maxHealth(100.0)
		             .fuelEnabled(false)
		             .maxDurability(500)
		             .build();

		session = mock(VehicleSession.class);
		when(session.getEntity()).thenReturn(entity);
		when(session.getDriver()).thenReturn(driver);
		when(session.getCar()).thenReturn(car);
		when(session.getExhaustSide()).thenReturn(ExhaustSide.LEFT);
		when(session.getSpeedMultiplier()).thenReturn(1.0);
		when(session.isInputForward()).thenReturn(true);

		config = mock(GadgetPhysicsConfig.class);
		when(config.getCarMoveIntervalTicks()).thenReturn(1);
		when(config.getCarHardBrakeMultiplier()).thenReturn(3.0);
	}

	@AfterEach
	void tearDown() {
		particles.close();
		bukkit.close();
	}

	private List<CarMoveEvent> moveEvents() {
		return fired.stream().filter(CarMoveEvent.class::isInstance).map(CarMoveEvent.class::cast).toList();
	}

	@Test
	@DisplayName("moveEvent_atMaxSpeed: Max_Speed 0.8 forward -> entity gets 0.8 and the event reports 16.0 blocks/s")
	void moveEvent_atMaxSpeed() {
		new VehicleMovementTask(session, mock(CarService.class), config).run();

		ArgumentCaptor<Double> applied = ArgumentCaptor.forClass(Double.class);
		verify(entity).updateMovement(applied.capture(), anyFloat());
		assertEquals(0.8, applied.getValue(), 1e-9, "the commanded speed is not compensated");
		assertEquals(1, moveEvents().size());
		assertEquals(16.0, moveEvents().get(0).getBlocksPerSecond(), 1e-9);
	}

	@Test
	@DisplayName("moveEvent_flatTyreMultiplier: tyre multiplier 0.5 -> entity gets 0.4 and the event reports 8.0 blocks/s")
	void moveEvent_flatTyreMultiplier() {
		when(session.getSpeedMultiplier()).thenReturn(0.5);

		new VehicleMovementTask(session, mock(CarService.class), config).run();

		ArgumentCaptor<Double> applied = ArgumentCaptor.forClass(Double.class);
		verify(entity).updateMovement(applied.capture(), anyFloat());
		assertEquals(0.4, applied.getValue(), 1e-9);
		assertEquals(1, moveEvents().size());
		assertEquals(8.0, moveEvents().get(0).getBlocksPerSecond(), 1e-9);
	}

	@Test
	@DisplayName("moveEvent_pickupTruck: Max_Speed 0.5 -> 10.0 blocks/s (the second car of the live rows)")
	void moveEvent_pickupTruck() {
		Car truck = Car.builder()
		               .carId("pickup_truck")
		               .displayName("Pickup Truck")
		               .itemMaterial(Material.MINECART)
		               .lore(List.of())
		               .maxSpeed(0.5)
		               .acceleration(1.0)
		               .deceleration(0.02)
		               .turnSpeed(4.0)
		               .maxHealth(100.0)
		               .fuelEnabled(false)
		               .maxDurability(500)
		               .build();
		when(session.getCar()).thenReturn(truck);

		new VehicleMovementTask(session, mock(CarService.class), config).run();

		assertEquals(1, moveEvents().size());
		assertEquals(10.0, moveEvents().get(0).getBlocksPerSecond(), 1e-9);
	}
}
