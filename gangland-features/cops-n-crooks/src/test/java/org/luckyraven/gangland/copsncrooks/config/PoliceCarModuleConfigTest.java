package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.cars.PoliceCarUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.mockito.ArgumentCaptor;

import java.lang.annotation.Annotation;
import java.util.Arrays;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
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
		                                                 CopSpawnManager.class, UserManager.class);
		assertTrue(bean.isAnnotationPresent(Bean.class));
		Annotation[] usersAnnotations = bean.getParameterAnnotations()[3];
		assertTrue(Arrays.stream(usersAnnotations).anyMatch(a -> a instanceof Qualifier q && q.value().equals("online")),
		           "the online UserManager must be named, two UserManager beans exist");
		assertNotNull(config.policeCarUnits(mock(CopLoader.class), manager, mock(CopSpawnManager.class),
		                                    mock(UserManager.class)));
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
