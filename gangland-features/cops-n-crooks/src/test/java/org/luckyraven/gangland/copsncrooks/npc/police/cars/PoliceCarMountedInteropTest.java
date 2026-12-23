package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.config.PoliceCarModuleConfig;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.config.MountedSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.mounted.CopHorse;
import org.luckyraven.gangland.copsncrooks.npc.police.mounted.MountedUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.perception.CopPerception;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.gangland.vehicle.NpcCars;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.1 gate fix (post-merge Phase A item 1, PCAR-2): a cop is never in both units, on REAL objects. The real
 * {@link MountedUnits} and the real {@link PoliceCarUnits} share one cop, wired exactly the way
 * {@link PoliceCarModuleConfig} wires them (the {@code horseOf} predicate is taken from the config's own {@code @Bean}
 * method over a container that holds the mounted unit, so it is the config's {@code MountedUnits.holds} lambda, not a stub). Only
 * the Citizens/Bukkit edges are mocked: the {@link PoliceCarFixture} scene for the car side, a mock horse NPC for the
 * mounted side. {@link MountedUnits}'s seam constructor is package-private (the public ones go through
 * {@code NpcSupport} statics), so it is reached by reflection.
 */
@DisplayName("PoliceCarUnits x MountedUnits (real objects, wired as PoliceCarModuleConfig)")
class PoliceCarMountedInteropTest {

	private PoliceCarFixture fx;
	private MountedUnits     mounted;
	private PoliceCarUnits   units;
	private CopNpc           cop;
	/** How many horse bodies {@link MountedUnits} asked for. */
	private final AtomicInteger horsesMade = new AtomicInteger();

	/** The suspect drives a gadget car. */
	private boolean drives;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() throws Exception {
		fx = new PoliceCarFixture();
		cop = fx.rider();
		when(fx.provider.getMountedSettings()).thenReturn(MountedSettings.DEFAULT);
		when(fx.provider.getSpawnerPreferenceRadius()).thenReturn(80.0);
		// a fresh ring dispatch for MountedUnits, whenever it looks
		when(cop.getSpawnedAt()).thenAnswer(inv -> fx.clock.get() - 200L);
		mounted = newMountedUnits();

		DependencyContainer container = mock(DependencyContainer.class);
		when(container.hasInstance(MountedUnits.class)).thenReturn(true);
		when(container.getInstance(MountedUnits.class)).thenReturn(mounted);
		when(container.getAllInstances(NpcCars.class)).thenReturn(List.of(fx.cars));
		CopLoader loader = mock(CopLoader.class);
		when(loader.getLoadedProvider()).thenReturn(fx.provider);
		PoliceCarUnits wired = new PoliceCarModuleConfig(fx.plugin, container).policeCarUnits(loader, fx.copManager,
		                                                                                      fx.spawns,
		                                                                                      mock(UserManager.class),
		                                                                              mock(CopPerception.class));
		// The bean hard-wires System::currentTimeMillis, which the 200 ms trail scene cannot run on: keep the config's own
		// horseOf (the MountedUnits.holds lambda over the container) and rebuild the unit around the fixture's clock.
		Field horseField = PoliceCarUnits.class.getDeclaredField("horseOf");
		horseField.setAccessible(true);
		Predicate<CopNpc> horseOf = (Predicate<CopNpc>) horseField.get(wired);
		units = new PoliceCarUnits(fx.plugin, () -> fx.provider, fx.copManager, fx.spawns, p -> fx.level.get(), fx.clock::get,
		                           () -> Optional.of(fx.cars), fx.handlers::contains, horseOf, (cop, player) -> false);
	}

	@Test
	@DisplayName("freshCop_whileSuspectDrives_getsTheCar (F1): both units on at level 2, mounted ticks first: no horse, a police car")
	void freshCop_whileSuspectDrives_getsTheCar() {
		chase();
		drives = true;
		mountedTick();
		carTick();
		assertEquals(0, horsesMade.get());
		assertFalse(mounted.holds(cop));
		assertEquals(1, fx.carsMade.size());
		assertEquals(1, fx.log.state("spawned").size());
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	@SuppressWarnings("unchecked")
	private MountedUnits newMountedUnits() throws Exception {
		Constructor<MountedUnits> seam = MountedUnits.class.getDeclaredConstructor(JavaPlugin.class, Supplier.class,
		                                                                           CopManager.class, CopSpawnManager.class,
		                                                                           CrimeService.class, ToIntFunction.class,
		                                                                           Predicate.class, LongSupplier.class,
		                                                                           DoubleSupplier.class, Supplier.class,
		                                                                           BiPredicate.class, Consumer.class,
		                                                                           BiFunction.class, Predicate.class,
		                                                                           Predicate.class);
		seam.setAccessible(true);
		Supplier<CopConfigProvider>             provider  = () -> fx.provider;
		ToIntFunction<Player>                   level     = p -> fx.level.get();
		Predicate<Location>                     turf      = l -> false;
		LongSupplier                            clock     = fx.clock::get;
		DoubleSupplier                          roll      = () -> 0.99;
		Supplier<Optional<NPC>>                 horseNpcs = this::newHorseNpc;
		BiPredicate<NPC, NPC>                   mount     = (rider, horse) -> true;
		Consumer<NPC>                           dismount  = npc -> {
		};
		BiFunction<NPC, Location, CopHorse>     horseOf   = (npc, at) -> newHorse(npc);
		Predicate<CopNpc>                       handler   = fx.handlers::contains;
		return seam.newInstance(fx.plugin, provider, fx.copManager, fx.spawns, mock(CrimeService.class), level, turf, clock,
		                        roll, horseNpcs, mount, dismount, horseOf, handler, (Predicate<Player>) p -> drives);
	}

	private Optional<NPC> newHorseNpc() {
		NPC npc = mock(NPC.class);
		when(npc.getId()).thenReturn(900 + horsesMade.incrementAndGet());
		when(npc.spawn(any(Location.class))).thenReturn(true);
		when(npc.isSpawned()).thenReturn(true);
		return Optional.of(npc);
	}

	private static CopHorse newHorse(NPC npc) {
		CopHorse horse = mock(CopHorse.class);
		when(horse.getNpc()).thenReturn(npc);
		when(horse.isValid()).thenReturn(true);
		return horse;
	}

	// -- the scene, driven through THIS test's police-car unit (the fixture's own unit is not the one under test) --

	/** The standard scene of {@link PoliceCarFixture}: x=0..60, a trail point every 3 blocks, 200 ms apart. */
	private void chase() {
		double x = fx.targetPos[0];
		while (x < 60) {
			x = Math.min(x + 3.0, 60);
			fx.clock.addAndGet(200);
			fx.targetPos[0] = x;
			units.onCarMove(fx.target, new Location(fx.world, x, 64, 0));
		}
	}

	private void carTick() {
		units.tick(fx.target, fx.currentGroup.get());
	}

	private void mountedTick() {
		mounted.tick(fx.target, fx.currentGroup.get());
	}

	private void verifyNoSpawn() {
		verify(fx.cars, never()).spawn(anyString(), any(Location.class), any());
	}

	// -- (i) ---------------------------------------------------------------------------------------------------------

	@Test
	@DisplayName("(i) a rider whose horse waits (off the horse, cop.isMounted false) is held by MountedUnits and never converted")
	void waitingRider_isNotConverted() {
		chase();
		mountedTick();
		assertTrue(mounted.holds(cop), "precondition: the cop got a horse");
		fx.setState(cop, CopState.CUFFING);
		mountedTick();
		fx.setState(cop, CopState.PURSUING);
		assertTrue(mounted.holds(cop), "precondition: his horse waits, he is still held");
		assertFalse(cop.isMounted(), "precondition: off the horse, so only holds() can keep him out of a car");

		carTick();

		verifyNoSpawn();
		verify(cop, never()).navigateTo(any(Location.class));
		assertEquals(1, horsesMade.get());
	}

	// -- (ii) --------------------------------------------------------------------------------------------------------

	@Test
	@DisplayName("(ii) MountedUnits seats a WAITING car cop: the next car tick removes the car (abandoned), never navigateTo(car), never setMounted")
	void mountedSeatsWaitingCarCop_carIsAbandoned() {
		chase();
		carTick();
		Entity car = fx.car();
		assertTrue(cop.isMounted(), "precondition: the cop drives the police car");
		fx.setState(cop, CopState.CUFFING);
		carTick();
		fx.setState(cop, CopState.PURSUING);
		assertFalse(cop.isMounted(), "precondition: he got out, the car waits");

		mountedTick();

		assertTrue(mounted.holds(cop), "MountedUnits seats a car cop who is on foot");
		assertTrue(cop.isMounted(), "he is on a horse now: the shared mounted flag is up");
		assertEquals(1, horsesMade.get());
		clearInvocations(cop, fx.cars);

		carTick();

		verify(fx.cars).remove(car);
		assertEquals(1, fx.log.state("abandoned").size());
		verify(cop, never()).navigateTo(any(Location.class));
		verify(cop, never()).setMounted(anyBoolean());
		verify(fx.cars, never()).seat(any(Entity.class), any());
		verify(fx.cars, never()).park(any(Entity.class));
		assertTrue(cop.isMounted(), "the horse rider is left mounted");
		// the car is gone: another tick has nothing of his to do
		carTick();
		verify(fx.cars, times(1)).remove(car);
		verify(cop, never()).setMounted(anyBoolean());
	}

	// -- (iii) -------------------------------------------------------------------------------------------------------

	@Test
	@DisplayName("(iii) a DRIVEN car cop is skipped by MountedUnits.tryMount: no horse body is made and he is never held")
	void drivenCarCop_isSkippedByTryMount() {
		chase();
		carTick();
		Entity car = fx.car();
		assertTrue(cop.isMounted(), "precondition: driving the police car");

		mountedTick();

		assertEquals(0, horsesMade.get());
		assertFalse(mounted.holds(cop));
		verify(cop, times(1)).setMounted(true);
		verify(cop, never()).setMounted(false);
		// and the car side is untouched by the mounted tick
		fx.advance(50);
		carTick();
		verify(fx.cars, never()).remove(car);
		assertEquals(1, fx.log.state("spawned").size());
	}
}
