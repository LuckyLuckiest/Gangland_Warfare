package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.cars.PoliceCarUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.k9.K9Controller;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.mounted.MountedUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.perception.CopPerception;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.patrol.PullOverTracker;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.ChaseCalls;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.wanted.disguise.SuspectDescriptions;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.vehicle.NpcCars;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.mockito.ArgumentCaptor;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.1 police cars: {@link PoliceCarModuleConfig}, the {@link PoliceCarUnits} bean and the hooks that feed it (AI
 * tick) and stop it (shutdown). Shaped like {@code MountedModuleConfigTest}; no cop-attacked hook (a police car has no
 * knock-off).
 */
@DisplayName("PoliceCarModuleConfig")
class PoliceCarModuleConfigTest {

	private final DependencyContainer container = mock(DependencyContainer.class);
	private final CopManager          manager   = mock(CopManager.class);
	private final PoliceCarUnits      units     = mock(PoliceCarUnits.class);
	private final PoliceCarModuleConfig config  = new PoliceCarModuleConfig(mock(JavaPlugin.class), container);

	private void wire() {
		when(container.getInstance(CopManager.class)).thenReturn(manager);
		when(container.getInstance(PoliceCarUnits.class)).thenReturn(units);
	}

	@Test
	@DisplayName("policeCarUnits_isABean: a @Bean taking the online UserManager by qualifier, producing a unit")
	@SuppressWarnings("unchecked")
	void policeCarUnits_isABean() throws Exception {
		assertTrue(PoliceCarModuleConfig.class.isAnnotationPresent(Configuration.class));
		var bean = PoliceCarModuleConfig.class.getMethod("policeCarUnits", CopLoader.class, CopManager.class,
		                                                 CopSpawnManager.class, UserManager.class,
		                                                 CopPerception.class);
		assertTrue(bean.isAnnotationPresent(Bean.class));
		Annotation[] usersAnnotations = bean.getParameterAnnotations()[3];
		assertTrue(Arrays.stream(usersAnnotations).anyMatch(a -> a instanceof Qualifier q && q.value().equals("online")),
		           "the online UserManager must be named, two UserManager beans exist");
		assertNotNull(config.policeCarUnits(mock(CopLoader.class), manager, mock(CopSpawnManager.class),
		                                    mock(UserManager.class), mock(CopPerception.class)));
	}

	/** The values of every instance field of {@code target} whose declared type is a {@code type} (the hooks the bean was built with). */
	private static List<Object> fieldValues(Object target, Class<?> type) throws Exception {
		List<Object> found = new ArrayList<>();
		for (Field field : target.getClass().getDeclaredFields()) {
			if (!Modifier.isStatic(field.getModifiers()) && type.isAssignableFrom(field.getType())) {
				field.setAccessible(true);
				found.add(field.get(target));
			}
		}
		return found;
	}

	@Test
	@DisplayName("policeCarUnits_wiresLookupsPerCall (T-1055): handlerOf and horseOf answer from the live K9Controller / MountedUnits beans, the cars supplier from getAllInstances(NpcCars), each looked up per call")
	@SuppressWarnings("unchecked")
	void policeCarUnits_wiresLookupsPerCall() throws Exception {
		CopNpc         dog     = mock(CopNpc.class);
		CopNpc         rider   = mock(CopNpc.class);
		CopNpc         plain   = mock(CopNpc.class);
		K9Controller   k9      = mock(K9Controller.class);
		MountedUnits   mounted = mock(MountedUnits.class);
		NpcCars        api     = mock(NpcCars.class);
		when(k9.isHandler(dog)).thenReturn(true);
		when(mounted.holds(rider)).thenReturn(true);

		PoliceCarUnits u = config.policeCarUnits(mock(CopLoader.class), manager, mock(CopSpawnManager.class),
		                                         mock(UserManager.class), mock(CopPerception.class));
		verify(container, never()).getInstance(MountedUnits.class);
		verify(container, never()).getInstance(K9Controller.class);

		when(container.hasInstance(K9Controller.class)).thenReturn(true);
		when(container.getInstance(K9Controller.class)).thenReturn(k9);
		when(container.hasInstance(MountedUnits.class)).thenReturn(true);
		when(container.getInstance(MountedUnits.class)).thenReturn(mounted);
		List<Object> predicates = fieldValues(u, Predicate.class);
		assertEquals(2, predicates.size(), "handlerOf and horseOf are the two predicates the unit holds");
		assertTrue(predicates.stream().anyMatch(p -> ((Predicate<CopNpc>) p).test(dog) && !((Predicate<CopNpc>) p).test(plain)),
		           "handlerOf must answer from the K9Controller bean, per call");
		assertTrue(predicates.stream().anyMatch(p -> ((Predicate<CopNpc>) p).test(rider) && !((Predicate<CopNpc>) p).test(plain)),
		           "horseOf must answer from the MountedUnits bean, per call");

		when(container.hasInstance(K9Controller.class)).thenReturn(false);
		when(container.hasInstance(MountedUnits.class)).thenReturn(false);
		assertTrue(predicates.stream().noneMatch(p -> ((Predicate<CopNpc>) p).test(dog) || ((Predicate<CopNpc>) p).test(rider)),
		           "a module that is not installed claims no cop");

		List<Object> suppliers = fieldValues(u, Supplier.class);
		assertEquals(Optional.empty(), carsNow(suppliers), "no NpcCars bean: no cars");
		when(container.getAllInstances(NpcCars.class)).thenReturn(List.of(api));
		assertEquals(Optional.of(api), carsNow(suppliers), "the NpcCars bean registered after the build is found per call");
		when(container.getAllInstances(NpcCars.class)).thenReturn(List.of());
		assertEquals(Optional.empty(), carsNow(suppliers), "the bean going away is seen per call");
	}

	@Test
	@DisplayName("policeCarUnits_seesAsTheCopsDo: the cop in the car sees the suspect when he recognises him and has him in sight within Visibility_Check_Distance, scaled as every cop's sight is")
	@SuppressWarnings("unchecked")
	void policeCarUnits_seesAsTheCopsDo() throws Exception {
		CopLoader         loader     = mock(CopLoader.class);
		CopConfigProvider provider   = mock(CopConfigProvider.class);
		CopPerception     perception = new CopPerception();
		CopNpc            cop        = mock(CopNpc.class);
		Player            suspect    = mock(Player.class);
		AtomicBoolean     known      = new AtomicBoolean(true);
		perception.addLockOnFilter((c, p) -> known.get());
		perception.addSightFactor((c, p) -> 0.5);
		when(loader.getLoadedProvider()).thenReturn(provider);
		PoliceCarUnits u = config.policeCarUnits(loader, manager, mock(CopSpawnManager.class), mock(UserManager.class),
		                                         perception);
		List<Object> seams = fieldValues(u, BiPredicate.class);
		assertEquals(1, seams.size());
		BiPredicate<CopNpc, Player> sees = (BiPredicate<CopNpc, Player>) seams.get(0);

		when(provider.getVisibilityCheckDistance()).thenReturn(48.0);
		assertFalse(sees.test(cop, suspect), "out of his sight");
		when(cop.canSee(suspect, 24.0)).thenReturn(true);
		assertTrue(sees.test(cop, suspect));
		known.set(false);
		assertFalse(sees.test(cop, suspect), "a disguise fools the cop in the car too");
	}

	@Test
	@DisplayName("0.24.0: installChaseCalls, a @PostConstruct, hands the radio lines to the police cars, the roadblocks and the pull-overs")
	@SuppressWarnings("unchecked")
	void installChaseCalls_wiresTheThree() throws Exception {
		assertTrue(PoliceCarModuleConfig.class.getMethod("installChaseCalls").isAnnotationPresent(PostConstruct.class));
		assertTrue(PoliceCarModuleConfig.class.getMethod("chaseCalls", CopRadio.class, CopManager.class,
		                                                 SuspectDescriptions.class, CopPerception.class, CopLoader.class)
		                                      .isAnnotationPresent(Bean.class));
		CopRadio            radio        = mock(CopRadio.class);
		SuspectDescriptions descriptions = mock(SuspectDescriptions.class);
		CopLoader           loader       = mock(CopLoader.class);
		Player              suspect      = mock(Player.class);
		CopGroup            group        = mock(CopGroup.class);
		UUID                id           = UUID.randomUUID();
		when(suspect.getUniqueId()).thenReturn(id);
		when(manager.groupOf(id)).thenReturn(group);
		when(descriptions.vehicleName(suspect)).thenReturn("red Sports Car");
		when(radio.compassWord(any(), any())).thenReturn("east");
		ChaseCalls calls = config.chaseCalls(radio, manager, descriptions, new CopPerception(), loader);

		RoadblockService roadblocks = mock(RoadblockService.class);
		PullOverTracker  pullOvers  = mock(PullOverTracker.class);
		wire();
		when(container.getInstance(ChaseCalls.class)).thenReturn(calls);
		when(container.getInstance(RoadblockService.class)).thenReturn(roadblocks);
		when(container.getInstance(PullOverTracker.class)).thenReturn(pullOvers);
		config.installChaseCalls();

		verify(units).setCalls(calls);
		ArgumentCaptor<BiConsumer<Player, Location>> barrier = ArgumentCaptor.forClass(BiConsumer.class);
		ArgumentCaptor<Function<Player, Runnable>>   ordered = ArgumentCaptor.forClass(Function.class);
		verify(roadblocks).setOnBarrier(barrier.capture());
		verify(pullOvers).setOnOrder(ordered.capture());
		Location spot = new Location(null, 1, 2, 3);
		barrier.getValue().accept(suspect, spot);
		verify(radio).dispatchLater(eq(group), eq(spot), eq(suspect), eq("Roadblock_Set"), any(), eq(1), any());
		ordered.getValue().apply(suspect).run();
		verify(radio).dispatchLater(eq(group), isNull(), eq(suspect), eq("Pull_Over_Fled"),
		                            eq(Map.of("vehicle", "red Sports Car", "direction", "east")), eq(1), any());
	}

	/** What the unit's cars supplier (the one that answers an Optional) says right now. */
	private static Object carsNow(List<Object> suppliers) {
		List<Object> optionals = new ArrayList<>();
		for (Object supplier : suppliers) {
			Object value = ((Supplier<?>) supplier).get();
			if (value instanceof Optional<?>) {
				optionals.add(value);
			}
		}
		assertEquals(1, optionals.size(), "exactly one supplier answers an Optional: the cars lookup");
		return optionals.get(0);
	}

	@Test
	@DisplayName("installsHooksOnce: installPoliceCars, a @PostConstruct, adds one AI tick hook, one shutdown hook and starts the sweep once")
	void installsHooksOnce() throws Exception {
		assertTrue(PoliceCarModuleConfig.class.getMethod("installPoliceCars").isAnnotationPresent(PostConstruct.class));
		wire();
		config.installPoliceCars();
		verify(manager, times(1)).addAiTickHook(any());
		verify(manager, times(1)).addShutdownHook(any());
		verify(manager, never()).addCopAttackedHook(any());
		verify(units, times(1)).start();
	}

	@Test
	@DisplayName("hooksDelegateToTheUnit: a (player, group) tick reaches tick, shutdown reaches endAll")
	@SuppressWarnings("unchecked")
	void hooksDelegateToTheUnit() {
		wire();
		config.installPoliceCars();
		ArgumentCaptor<BiConsumer<Player, CopGroup>> tick = ArgumentCaptor.forClass(BiConsumer.class);
		verify(manager).addAiTickHook(tick.capture());
		Player   player = mock(Player.class);
		CopGroup group  = mock(CopGroup.class);
		tick.getValue().accept(player, group);
		verify(units).tick(player, group);

		ArgumentCaptor<Runnable> shutdown = ArgumentCaptor.forClass(Runnable.class);
		verify(manager).addShutdownHook(shutdown.capture());
		verify(units, never()).endAll();
		shutdown.getValue().run();
		verify(units).endAll();
	}
}
