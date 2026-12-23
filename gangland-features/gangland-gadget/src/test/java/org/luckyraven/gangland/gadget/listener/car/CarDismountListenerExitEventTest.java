package org.luckyraven.gangland.gadget.listener.car;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.events.vehicle.CarExitEvent;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleMovementTask;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * P-VEH-1: leaving a gadget car publishes {@link CarExitEvent} with the parked flag, after the car is parked. A
 * dismount that is cancelled (not sneaking) or belongs to no session fires nothing.
 */
@DisplayName("CarDismountListener - CarExitEvent")
class CarDismountListenerExitEventTest {

	private BukkitStatics       bukkit;
	private final List<Event>   fired = new ArrayList<>();
	private final List<String>  trace = new ArrayList<>();
	private CarService          carService;
	private VehicleRegistry     registry;
	private CarDismountListener listener;
	private UUID                carUuid;
	private Player              player;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		doAnswer(invocation -> {
			fired.add(invocation.getArgument(0));
			trace.add("event");
			return null;
		}).when(bukkit.pluginManager()).callEvent(any(Event.class));

		carService = mock(CarService.class);
		registry   = mock(VehicleRegistry.class);
		when(carService.getVehicleRegistry()).thenReturn(registry);
		doAnswer(invocation -> {
			trace.add("park");
			return null;
		}).when(carService).parkCar(any(UUID.class));
		when(carService.getPlugin()).thenReturn(mock(JavaPlugin.class));
		listener = new CarDismountListener(carService);

		carUuid = UUID.randomUUID();
		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private VehicleExitEvent exitFrom(Minecart cart) {
		VehicleExitEvent event = mock(VehicleExitEvent.class);
		when(event.getExited()).thenReturn(player);
		when(event.getVehicle()).thenReturn(cart);
		return event;
	}

	private VehicleSession session() {
		Car car = mock(Car.class);
		when(car.getCarId()).thenReturn("sedan");
		VehicleSession session = mock(VehicleSession.class);
		when(session.getCar()).thenReturn(car);
		return session;
	}

	private Minecart cart() {
		Minecart cart = mock(Minecart.class);
		when(cart.getUniqueId()).thenReturn(carUuid);
		when(cart.getLocation()).thenReturn(new Location(null, 1, 64, 1));
		return cart;
	}

	@Test
	@DisplayName("sneakingDismountFiresCarExitParkedAfterParking")
	void sneakingDismountFiresCarExitParkedAfterParking() {
		Minecart cart = cart();
		VehicleSession session = session();
		when(registry.getByEntity(carUuid)).thenReturn(session);
		when(player.isSneaking()).thenReturn(true);

		listener.onDismount(exitFrom(cart));

		assertEquals(1, fired.size());
		CarExitEvent event = (CarExitEvent) fired.get(0);
		assertSame(player, event.getPlayer());
		assertSame(cart, event.getVehicle());
		assertTrue(event.isParked());
		verify(carService).parkCar(carUuid);
		assertEquals(List.of("park", "event"), trace, "parked before the event is published");
	}

	@Test
	@DisplayName("sneakingDismount_standsBesideTheCar: at its door by the car's heading, not in its body, looking where he looked")
	void sneakingDismount_standsBesideTheCar() {
		World world = mock(World.class);
		when(world.getBlockAt(any(Location.class))).thenAnswer(invocation -> {
			Block block = mock(Block.class);
			when(block.isPassable()).thenReturn(invocation.<Location>getArgument(0).getY() >= 64);
			when(block.getType()).thenReturn(Material.AIR);
			return block;
		});
		Minecart cart = cart();
		when(cart.getLocation()).thenReturn(new Location(world, 0.5, 64, 0.5, 0, 0));
		VehicleMovementTask task = mock(VehicleMovementTask.class);
		when(task.getCurrentYaw()).thenReturn(90f);
		VehicleSession session = session();
		when(session.getTask()).thenReturn(task);
		when(registry.getByEntity(carUuid)).thenReturn(session);
		// parking ends the task, so its yaw has to be read before
		doAnswer(invocation -> {
			when(session.getTask()).thenReturn(null);
			return null;
		}).when(carService).parkCar(carUuid);
		when(player.isSneaking()).thenReturn(true);
		when(player.isOnline()).thenReturn(true);
		when(player.getLocation()).thenReturn(new Location(world, 0.5, 64, 0.5, 33, 12));

		listener.onDismount(exitFrom(cart));

		ArgumentCaptor<Runnable> later = ArgumentCaptor.forClass(Runnable.class);
		verify(bukkit.scheduler()).runTaskLater(any(), later.capture(), eq(1L));
		later.getValue().run();
		ArgumentCaptor<Location> exit = ArgumentCaptor.forClass(Location.class);
		verify(player).teleport(exit.capture());
		assertEquals(0.5, exit.getValue().getX(), 1e-6);
		assertEquals(2.4, exit.getValue().getZ(), 1e-6);
		assertEquals(33f, exit.getValue().getYaw());
		assertEquals(12f, exit.getValue().getPitch());
	}

	@Test
	@DisplayName("cancelledDismountFiresNothing: not sneaking, alive, not downed -> physics eject is cancelled")
	void cancelledDismountFiresNothing() {
		Minecart cart = cart();
		VehicleSession session = session();
		when(registry.getByEntity(carUuid)).thenReturn(session);
		when(player.isSneaking()).thenReturn(false);
		when(player.isDead()).thenReturn(false);

		VehicleExitEvent event = exitFrom(cart);
		listener.onDismount(event);

		assertTrue(fired.isEmpty());
	}

	@Test
	@DisplayName("vehicleWithoutSessionFiresNothing: a plain minecart exit is not a car exit")
	void vehicleWithoutSessionFiresNothing() {
		Minecart cart = cart();
		when(registry.getByEntity(carUuid)).thenReturn(null);
		when(player.isSneaking()).thenReturn(true);

		listener.onDismount(exitFrom(cart));

		assertTrue(fired.isEmpty());
	}

	@Test
	@DisplayName("deathDismountStillFiresOnce: a dead driver is let out and counts as one exit")
	void deathDismountStillFiresOnce() {
		Minecart cart = cart();
		VehicleSession session = session();
		when(registry.getByEntity(carUuid)).thenReturn(session);
		when(player.isSneaking()).thenReturn(false);
		when(player.isDead()).thenReturn(true);

		listener.onDismount(exitFrom(cart));

		assertEquals(1, fired.size());
	}

	// ------------------------------------------------------------------ NPC driver (lane gadget-npc-drive, R11)

	@Test
	@DisplayName("npcExit_notCancelled: an NPC session exit is never cancelled, never parks, never fires CarExitEvent")
	void npcExit_notCancelled() {
		Minecart cart = cart();
		VehicleSession session = session();
		when(session.isNpcDriven()).thenReturn(true);
		when(registry.getByEntity(carUuid)).thenReturn(session);
		// The Citizens PLAYER body is a Player that is neither sneaking, dead nor downed: a player would be cancelled.
		when(player.isSneaking()).thenReturn(false);
		when(player.isDead()).thenReturn(false);

		VehicleExitEvent event = exitFrom(cart);
		listener.onDismount(event);

		verify(event, never()).setCancelled(anyBoolean());
		verify(carService, never()).parkCar(any(UUID.class));
		assertTrue(fired.isEmpty());
	}

	@Test
	@DisplayName("npcExit_sneaking_stillNothing: even a sneaking NPC body is not parked and fires no CarExitEvent")
	void npcExit_sneaking_stillNothing() {
		Minecart cart = cart();
		VehicleSession session = session();
		when(session.isNpcDriven()).thenReturn(true);
		when(registry.getByEntity(carUuid)).thenReturn(session);
		when(player.isSneaking()).thenReturn(true);

		VehicleExitEvent event = exitFrom(cart);
		listener.onDismount(event);

		verify(event, never()).setCancelled(anyBoolean());
		verify(carService, never()).parkCar(any(UUID.class));
		assertTrue(fired.isEmpty());
	}
}
