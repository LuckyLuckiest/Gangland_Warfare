package org.luckyraven.gangland.gadget.car.npc;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.events.vehicle.CarExitEvent;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarManager;
import org.luckyraven.gangland.gadget.car.CarPaint;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.CarTyres;
import org.luckyraven.gangland.gadget.car.FakePdc;
import org.luckyraven.gangland.gadget.car.ParkedCar;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.gangland.gadget.listener.car.CarDismountListener;
import org.luckyraven.gangland.item.fuel.FuelService;
import org.luckyraven.keystone.nms.input.PlayerInputInterceptor;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.24.0 F3: the police put a driver out of his car. {@link CarService}, its registry, the movement task and the
 * {@link CarDismountListener} are real; the cart's {@code eject} publishes the exit event as the server does, and the
 * driver leaves only when nobody cancelled it.
 */
@DisplayName("GadgetNpcCars.putOut - the driver is taken out and the car stays parked")
class GadgetNpcCarsPutOutTest {

	private static final String   CAR_ID = "sports_car";
	private static final CarPaint BLUE   = new CarPaint("Body=BLUE_CONCRETE", "blue");

	private BukkitStatics                        bukkit;
	private MockedStatic<PlayerInputInterceptor> interceptor;
	private final List<Event>                    fired = new ArrayList<>();

	private World                  world;
	private Predicate<Location>    solid;
	private boolean                exitRefused;
	private Entity                 seat;
	private Minecart               cart;
	private UUID                   cartUuid;
	private Player                 driver;
	private IRepository<ParkedCar> repository;
	private CarService             carService;
	private GadgetNpcCars          npcCars;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() {
		BukkitRegistryFixture.install();
		bukkit      = BukkitStatics.install();
		interceptor = mockStatic(PlayerInputInterceptor.class);
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
		      .thenReturn(mock(BossBar.class));
		doAnswer(invocation -> fired.add(invocation.getArgument(0))).when(bukkit.pluginManager())
		                                                            .callEvent(any(Event.class));

		BukkitScheduler scheduler = mock(BukkitScheduler.class);
		BukkitTask      scheduled = mock(BukkitTask.class);
		when(scheduled.getTaskId()).thenReturn(5);
		when(scheduler.runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong())).thenReturn(scheduled);
		bukkit.statics().when(Bukkit::getScheduler).thenReturn(scheduler);

		// flat ground: everything under y 64 is solid
		solid = at -> at.getY() < 64;
		world = mock(World.class);
		when(world.getName()).thenReturn("world");
		when(world.getBlockAt(any(Location.class))).thenAnswer(invocation -> {
			Location at    = invocation.getArgument(0);
			Block    block = mock(Block.class);
			when(block.isPassable()).thenReturn(!solid.test(at));
			return block;
		});

		cartUuid = UUID.randomUUID();
		cart     = mock(Minecart.class);
		when(cart.getUniqueId()).thenReturn(cartUuid);
		when(cart.isValid()).thenReturn(true);
		when(cart.getVelocity()).thenReturn(new Vector(0, 0, 0));
		when(cart.getLocation()).thenAnswer(invocation -> new Location(world, 0.5, 64, 0.5));
		when(cart.getPersistentDataContainer()).thenReturn(FakePdc.create(new HashMap<>()));
		when(world.spawn(any(Location.class), eq(Minecart.class))).thenReturn(cart);

		driver = mock(Player.class);
		when(driver.getUniqueId()).thenReturn(UUID.randomUUID());
		when(driver.getName()).thenReturn("Driver");
		when(driver.isOnline()).thenReturn(true);
		when(driver.getLocation()).thenAnswer(invocation -> new Location(world, 0.5, 64, 0.5, 0f, 12f));
		when(driver.getVehicle()).thenAnswer(invocation -> seat);

		CarManager carManager = mock(CarManager.class);
		Car        car        = Car.builder().carId(CAR_ID).displayName("Sports Car").itemMaterial(Material.MINECART)
		                           .lore(List.of()).maxSpeed(0.8).acceleration(0.5).deceleration(0.02).turnSpeed(4.0)
		                           .maxHealth(100.0).fuelEnabled(true).maxDurability(500).build();
		when(carManager.getCar(CAR_ID)).thenReturn(car);
		JavaPlugin plugin = mock(JavaPlugin.class);
		when(plugin.getName()).thenReturn("Gangland");

		repository = mock(IRepository.class);
		carService = new CarService(carManager, new VehicleRegistry(), plugin, repository, mock(FuelService.class),
		                            mock(GadgetPhysicsConfig.class));
		npcCars    = new GadgetNpcCars(carService);

		CarDismountListener dismount = new CarDismountListener(carService);
		doAnswer(invocation -> {
			seat = cart;
			return true;
		}).when(cart).addPassenger(any(Entity.class));
		doAnswer(invocation -> {
			if (seat == null) return false;
			VehicleExitEvent exit = new VehicleExitEvent(cart, driver);
			dismount.onDismount(exit);
			if (exit.isCancelled() || exitRefused) return false;
			seat = null;
			return true;
		}).when(cart).eject();

		assertTrue(carService.placeCar(driver, CAR_ID, new Location(world, 0.5, 64, 0.5), 700, 1000, 321, null, BLUE,
		                               CarTyres.WHOLE));
		assertTrue(carService.mountCar(driver, cartUuid));
		assertEquals(cart, driver.getVehicle(), "he drives");
	}

	@AfterEach
	void tearDown() {
		interceptor.close();
		bukkit.close();
	}

	private Location landedAt() {
		ArgumentCaptor<Location> to = ArgumentCaptor.forClass(Location.class);
		verify(driver).teleport(to.capture());
		return to.getValue();
	}

	@Test
	@DisplayName("the same car stays parked with its fuel, durability and tyres, one saved record, and he is out of it")
	void parksTheSameCar() {
		VehicleSession session = carService.sessionOf(cartUuid);
		carService.markFlat(cart, 0.5);
		carService.applyStoredTyres(session);

		assertTrue(npcCars.putOut(driver));

		assertNull(driver.getVehicle(), "he is out");
		assertNull(carService.sessionOf(cartUuid), "the drive is over");
		ParkedVehicle parked = carService.getParkedVehicle(cartUuid);
		assertNotNull(parked, "the car is parked");
		assertEquals(cart, parked.getEntity().getBukkitEntity());
		assertEquals(700, parked.getFuel());
		assertEquals(1000, parked.getMaxFuel());
		assertEquals(321, parked.getDurability());
		assertEquals(0.5, parked.getTyreMultiplier());
		ArgumentCaptor<ParkedCar> saved = ArgumentCaptor.forClass(ParkedCar.class);
		verify(repository, atLeastOnce()).save(saved.capture());
		assertEquals(700, saved.getValue().getFuel());
		assertEquals(321, saved.getValue().getDurability());
		assertEquals(0.5, saved.getValue().getTyreMultiplier());
		assertEquals(1, saved.getAllValues().stream().map(ParkedCar::getDbId).distinct().count(), "one saved car");
		verify(cart, never()).remove();
		verify(world).spawn(any(Location.class), eq(Minecart.class)); // the one it was placed as: no second car
	}

	@Test
	@DisplayName("the car keeps its own paint, parked and in its saved row")
	void keepsItsPaint() {
		assertTrue(npcCars.putOut(driver));

		assertEquals(BLUE, carService.getParkedVehicle(cartUuid).getPaint());
		ArgumentCaptor<ParkedCar> saved = ArgumentCaptor.forClass(ParkedCar.class);
		verify(repository, atLeastOnce()).save(saved.capture());
		assertEquals(BLUE, saved.getValue().getPaint());
	}

	@Test
	@DisplayName("the exit is announced once, as parked, like his own exit")
	void firesOneCarExit() {
		npcCars.putOut(driver);

		List<Event> exits = fired.stream().filter(CarExitEvent.class::isInstance).toList();
		assertEquals(1, exits.size());
		assertTrue(((CarExitEvent) exits.get(0)).isParked());
	}

	@Test
	@DisplayName("he stands beside the car at once, and no later teleport can pull him back to it")
	void standsBesideAtOnce() {
		npcCars.putOut(driver);

		Location at = landedAt();
		assertEquals(2.4, at.getX(), 1e-6, "the driver's side of a car facing south");
		assertEquals(64, at.getY(), 1e-6);
		assertEquals(0.5, at.getZ(), 1e-6);
		assertEquals(12f, at.getPitch(), "his look is kept");
		verify(Bukkit.getScheduler(), never()).runTaskLater(any(Plugin.class), any(Runnable.class), anyLong());
	}

	@Test
	@DisplayName("a wall on the driver's side, one block thick: the other side; both sides blocked: at the car")
	void avoidsWalls() {
		solid = at -> at.getY() < 64 || at.getBlockX() == 1;
		npcCars.putOut(driver);
		assertEquals(-1.4, landedAt().getX(), 1e-6);
	}

	@Test
	@DisplayName("both sides blocked: at the car, as after his own exit")
	void fallsBackToTheCar() {
		solid = at -> at.getY() < 64 || at.getBlockX() == 1 || at.getBlockX() == -1;
		npcCars.putOut(driver);
		assertEquals(0.5, landedAt().getX(), 1e-6);
	}

	@Test
	@DisplayName("a refused exit: false, no announcement, and the car does not drive on")
	void refusedExit() {
		exitRefused = true;

		assertFalse(npcCars.putOut(driver));

		assertNull(carService.sessionOf(cartUuid));
		assertTrue(carService.isParkedVehicle(cartUuid));
		assertTrue(fired.stream().noneMatch(CarExitEvent.class::isInstance));
		verify(driver, never()).teleport(any(Location.class));
	}

	@Test
	@DisplayName("a player who drives nothing is left alone")
	void notADriver() {
		Player walker = mock(Player.class);
		when(walker.getUniqueId()).thenReturn(UUID.randomUUID());

		assertFalse(npcCars.putOut(walker));

		assertNotNull(carService.sessionOf(cartUuid));
	}
}
