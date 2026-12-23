package org.luckyraven.gangland.gadget.car.npc;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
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
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarManager;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.FakePdc;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.gangland.item.fuel.FuelService;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ParticleUtil;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Post-merge phase A item 7 (council C-88, docket T-1059): the drag release through the {@link NpcCars} seam with real
 * objects. {@link GadgetNpcCars}, {@link CarService}, {@link VehicleRegistry}, the {@code VehicleMovementTask} and the
 * {@code MinecartVehicle} are real; only the Bukkit entities, the scheduler and the persistence are mocks.
 *
 * <p>The cart is a stateful mock: {@code setDerailedVelocityMod} really changes what {@code getDerailedVelocityMod}
 * returns, so the tests read the modifier the server would apply.
 */
@DisplayName("GadgetNpcCars - drag release through the seam, real CarService and MinecartVehicle")
class GadgetNpcCarsReleaseTest {

	private static final double EPS     = 1e-9;
	private static final String CAR_ID  = "sports_car";
	private static final UUID   OWNER   = UUID.randomUUID();
	private static final int    DRIVEN_TICKS = 20;

	private BukkitStatics              bukkit;
	private MockedStatic<ParticleUtil> particles;
	private Runnable                   movementTask;

	private Minecart     cart;
	private Vector       modifier;
	private List<Vector> sets;
	private UUID         cartUuid;
	private LivingEntity body;
	private CarService   carService;
	private GadgetNpcCars npcCars;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() {
		BukkitRegistryFixture.install();

		bukkit    = BukkitStatics.install();
		particles = mockStatic(ParticleUtil.class);
		bukkit.statics()
		      .when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
		      .thenReturn(mock(BossBar.class));

		BukkitScheduler scheduler = mock(BukkitScheduler.class);
		BukkitTask      scheduled = mock(BukkitTask.class);
		when(scheduled.getTaskId()).thenReturn(5);
		when(scheduler.runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong())).thenAnswer(invocation -> {
			movementTask = invocation.getArgument(1);
			return scheduled;
		});
		bukkit.statics().when(Bukkit::getScheduler).thenReturn(scheduler);

		World world = mock(World.class);
		Block here  = mock(Block.class);
		Block probe = mock(Block.class);
		when(world.getBlockAt(any(Location.class))).thenReturn(here);
		when(here.getRelative(any(BlockFace.class))).thenReturn(probe);
		when(probe.getBlockData()).thenReturn(mock(BlockData.class));
		when(probe.getType()).thenReturn(Material.AIR);

		cartUuid = UUID.randomUUID();
		modifier = new Vector(0.5, 0.5, 0.5);
		sets     = new ArrayList<>();
		cart     = mock(Minecart.class);
		when(cart.getUniqueId()).thenReturn(cartUuid);
		when(cart.isDead()).thenReturn(false);
		when(cart.isValid()).thenReturn(true);
		when(cart.getVelocity()).thenReturn(new Vector(0, 0, 0));
		when(cart.getLocation()).thenAnswer(invocation -> new Location(world, 0, 64, 0));
		when(cart.getPersistentDataContainer()).thenReturn(FakePdc.create(new HashMap<>()));
		when(cart.getDerailedVelocityMod()).thenAnswer(invocation -> modifier.clone());
		doAnswer(invocation -> {
			Vector value = ((Vector) invocation.getArgument(0)).clone();
			modifier = value;
			sets.add(value);
			return null;
		}).when(cart).setDerailedVelocityMod(any(Vector.class));
		when(world.spawn(any(Location.class), eq(Minecart.class))).thenReturn(cart);

		body = mock(LivingEntity.class);
		when(body.getUniqueId()).thenReturn(UUID.randomUUID());
		when(body.isValid()).thenReturn(true);
		when(body.isDead()).thenReturn(false);
		when(body.getVehicle()).thenReturn(cart);
		when(body.getName()).thenReturn("Officer");
		when(body.getLocation()).thenAnswer(invocation -> new Location(world, 0, 64, 0, 0f, 0f));
		when(cart.getPassengers()).thenReturn(List.of(body));

		Car car = Car.builder()
		             .carId(CAR_ID)
		             .displayName("Sports Car")
		             .itemMaterial(Material.MINECART)
		             .lore(List.of())
		             .maxSpeed(0.8)
		             .acceleration(0.5)
		             .deceleration(0.02)
		             .turnSpeed(4.0)
		             .maxHealth(100.0)
		             .fuelEnabled(false)
		             .maxDurability(500)
		             .build();
		CarManager carManager = mock(CarManager.class);
		when(carManager.getCar(CAR_ID)).thenReturn(car);

		JavaPlugin plugin = mock(JavaPlugin.class);
		when(plugin.getName()).thenReturn("Gangland");
		GadgetPhysicsConfig config = mock(GadgetPhysicsConfig.class);
		when(config.getCarMoveIntervalTicks()).thenReturn(4);
		when(config.getCarHardBrakeMultiplier()).thenReturn(3.0);

		carService = new CarService(carManager, new VehicleRegistry(), plugin, mock(IRepository.class),
		                            mock(FuelService.class), config);
		npcCars    = new GadgetNpcCars(carService);

		Location at = new Location(world, 0, 64, 0);
		assertTrue(npcCars.spawn(CAR_ID, at, OWNER).isPresent(), "the transient car is placed");
		assertTrue(npcCars.seat(cart, body), "the NPC body is seated and the movement task is scheduled");
		assertNotNull(movementTask);
	}

	@AfterEach
	void tearDown() {
		particles.close();
		bukkit.close();
	}

	/**
	 * Steers straight ahead along a far path and lets the real movement task run {@link #DRIVEN_TICKS} ticks.
	 */
	private void drive() {
		npcCars.steer(cart, true, List.of(new Location(cart.getLocation().getWorld(), 0, 64, 100)));
		for (int i = 0; i < DRIVEN_TICKS; i++) {
			movementTask.run();
		}
	}

	private static void assertVector(double x, double y, double z, Vector actual) {
		assertEquals(x, actual.getX(), EPS, "x");
		assertEquals(y, actual.getY(), EPS, "y");
		assertEquals(z, actual.getZ(), EPS, "z");
	}

	@Test
	@DisplayName("steer_20ticks_carriesDrivenModifier: every tick sets (1, y, 1); the cart keeps its own y")
	void steer_20ticks_carriesDrivenModifier() {
		drive();

		verify(cart, times(DRIVEN_TICKS)).setDerailedVelocityMod(any(Vector.class));
		for (Vector set : sets) {
			assertVector(1.0, 0.5, 1.0, set);
		}
		assertVector(1.0, 0.5, 1.0, modifier);
	}

	@Test
	@DisplayName("park_afterDriving_restoresVanillaDrag: NpcCars.park puts the cart's own modifier back, before the eject")
	void park_afterDriving_restoresVanillaDrag() {
		drive();
		assertVector(1.0, 0.5, 1.0, modifier);

		npcCars.park(cart);

		assertVector(0.5, 0.5, 0.5, modifier);
		assertEquals(DRIVEN_TICKS + 1, sets.size(), "one restore on top of the driven ticks");
		InOrder order = inOrder(cart);
		order.verify(cart).setDerailedVelocityMod(eq(new Vector(0.5, 0.5, 0.5)));
		order.verify(cart).eject();
		assertNull(carService.sessionOf(cartUuid), "the session is over");
		assertTrue(carService.isParkedVehicle(cartUuid), "the car is parked, not removed");
	}

	@Test
	@DisplayName("remove_afterDriving_restoresBeforeDespawn: NpcCars.remove restores the modifier, then the cart is removed")
	void remove_afterDriving_restoresBeforeDespawn() {
		drive();
		assertVector(1.0, 0.5, 1.0, modifier);

		npcCars.remove(cart);

		assertVector(0.5, 0.5, 0.5, modifier);
		InOrder order = inOrder(cart);
		order.verify(cart).setDerailedVelocityMod(eq(new Vector(0.5, 0.5, 0.5)));
		order.verify(cart).remove();
		assertNull(carService.sessionOf(cartUuid), "the session is gone");
		assertFalse(carService.isTransient(cartUuid), "the transient mark is cleared");
	}

	@Test
	@DisplayName("remove_playerInside_factsOfTells: refused while a player sits in the car and factsOf still answers; empty once he is out and the car is removed")
	void remove_playerInside_factsOfTells() {
		npcCars.park(cart);
		Player thief = mock(Player.class);
		when(thief.isValid()).thenReturn(true);
		when(cart.getPassengers()).thenReturn(List.of(thief));

		npcCars.remove(cart);
		assertTrue(npcCars.factsOf(cart).isPresent(), "refused: the car still stands");

		when(cart.getPassengers()).thenReturn(List.of());
		npcCars.remove(cart);
		assertTrue(npcCars.factsOf(cart).isEmpty(), "gone");
		verify(cart).remove();
	}
}
