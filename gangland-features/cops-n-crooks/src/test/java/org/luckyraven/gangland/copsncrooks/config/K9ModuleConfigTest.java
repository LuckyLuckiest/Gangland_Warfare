package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.civilians.npc.combat.DownedTargetFilter;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.k9.K9Controller;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;
import org.mockito.ArgumentCaptor;

import java.util.function.BiConsumer;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.0 k9-bind: {@link K9ModuleConfig}, the controller bean and the hooks that feed it (AI tick), stop it (shutdown),
 * name its dog a police unit (so a dog's death never books Kill_Cop, T-1050) and start the 1 Hz task.
 */
@DisplayName("K9ModuleConfig")
class K9ModuleConfigTest {

	private final DependencyContainer container = mock(DependencyContainer.class);
	private final CopManager          manager   = mock(CopManager.class);
	private final K9Controller        k9        = mock(K9Controller.class);
	private final K9ModuleConfig      config    = new K9ModuleConfig(mock(JavaPlugin.class), container);

	private void wire() {
		when(container.getInstance(CopManager.class)).thenReturn(manager);
		when(container.getInstance(K9Controller.class)).thenReturn(k9);
	}

	@Test
	@DisplayName("k9Controller is a @Bean on a @Configuration class and builds a controller from the module beans")
	@SuppressWarnings("unchecked")
	void k9Controller_isABean() throws Exception {
		assertTrue(K9ModuleConfig.class.isAnnotationPresent(Configuration.class));
		assertTrue(K9ModuleConfig.class.getMethod("k9Controller", CopLoader.class, CopManager.class,
		                                          CopSpawnManager.class, CopRadio.class, NpcMarkManager.class,
		                                          DownedTargetFilter.class, UserManager.class)
		                               .isAnnotationPresent(Bean.class));
		java.lang.annotation.Annotation[] usersAnnotations = K9ModuleConfig.class.getMethod("k9Controller", CopLoader.class,
				CopManager.class, CopSpawnManager.class, CopRadio.class, NpcMarkManager.class, DownedTargetFilter.class,
				UserManager.class).getParameterAnnotations()[6];
		assertTrue(java.util.Arrays.stream(usersAnnotations)
		                           .anyMatch(a -> a instanceof Qualifier q && q.value().equals("online")),
		           "the online UserManager must be named, two UserManager beans exist");

		assertNotNull(config.k9Controller(mock(CopLoader.class), manager, mock(CopSpawnManager.class),
		                                  mock(CopRadio.class), mock(NpcMarkManager.class),
		                                  mock(DownedTargetFilter.class), mock(UserManager.class)));
	}

	@Test
	@DisplayName("installsHooksAndStartsOnce: installK9 is a @PostConstruct: one AI tick hook, one shutdown hook, one police unit, start() once")
	void installsHooksAndStartsOnce() throws Exception {
		assertTrue(K9ModuleConfig.class.getMethod("installK9").isAnnotationPresent(PostConstruct.class));
		wire();

		config.installK9();

		verify(manager, times(1)).addAiTickHook(any());
		verify(manager, times(1)).addShutdownHook(any());
		verify(manager, times(1)).addPoliceUnit(any());
		verify(k9, times(1)).start();
	}

	@Test
	@DisplayName("the AI tick hook is k9.tick: a (player, group) tick reaches the controller")
	@SuppressWarnings("unchecked")
	void aiTickHook_isK9Tick() {
		wire();
		config.installK9();
		ArgumentCaptor<BiConsumer<Player, CopGroup>> tick = ArgumentCaptor.forClass(BiConsumer.class);
		verify(manager).addAiTickHook(tick.capture());
		Player   player = mock(Player.class);
		CopGroup group  = mock(CopGroup.class);

		tick.getValue().accept(player, group);

		verify(k9).tick(player, group);
	}

	@Test
	@DisplayName("shutdownHook_destroysEveryDog: the shutdown hook is k9.endAll (the dogs' destroy is pinned by K9ControllerSweepTest)")
	void shutdownHook_destroysEveryDog() {
		wire();
		config.installK9();
		ArgumentCaptor<Runnable> shutdown = ArgumentCaptor.forClass(Runnable.class);
		verify(manager).addShutdownHook(shutdown.capture());
		verify(k9, never()).endAll();

		shutdown.getValue().run();

		verify(k9).endAll();
	}

	@Test
	@DisplayName("policeUnitPredicate_isDog: the registered predicate is k9.isDog: true for a dog entity, false for a cop or a cow")
	@SuppressWarnings("unchecked")
	void policeUnitPredicate_isDog() {
		wire();
		Entity dog = mock(Entity.class);
		Entity cop = mock(Entity.class);
		when(k9.isDog(dog)).thenReturn(true);
		when(k9.isDog(cop)).thenReturn(false);
		config.installK9();
		ArgumentCaptor<Predicate<Entity>> unit = ArgumentCaptor.forClass(Predicate.class);
		verify(manager).addPoliceUnit(unit.capture());

		assertTrue(unit.getValue().test(dog));
		assertFalse(unit.getValue().test(cop));
		assertFalse(unit.getValue().test(mock(Entity.class)));
	}
}
