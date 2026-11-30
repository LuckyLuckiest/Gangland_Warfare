package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.mounted.MountedUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.gangland.turf.manager.TurfManager;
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
 * 0.23.0 mounted: {@link MountedModuleConfig}, the {@link MountedUnits} bean and the hooks that feed it (AI tick, cop
 * attacked) and stop it (shutdown); no police-unit predicate (the horse carries no mark, D-23-06).
 */
@DisplayName("MountedModuleConfig")
class MountedModuleConfigTest {

	private final DependencyContainer container = mock(DependencyContainer.class);
	private final CopManager          manager   = mock(CopManager.class);
	private final MountedUnits        mounted   = mock(MountedUnits.class);
	private final MountedModuleConfig config    = new MountedModuleConfig(mock(JavaPlugin.class), container);

	private void wire() {
		when(container.getInstance(CopManager.class)).thenReturn(manager);
		when(container.getInstance(MountedUnits.class)).thenReturn(mounted);
	}

	@Test
	@DisplayName("installsHooksOnce: mountedUnits is a @Bean (online UserManager named) and installMounted, a @PostConstruct, adds one AI tick hook, one shutdown hook, one cop-attacked hook and starts the sweep once")
	@SuppressWarnings("unchecked")
	void installsHooksOnce() throws Exception {
		assertTrue(MountedModuleConfig.class.isAnnotationPresent(Configuration.class));
		var bean = MountedModuleConfig.class.getMethod("mountedUnits", CopLoader.class, CopManager.class,
		                                               CopSpawnManager.class, CrimeService.class, TurfManager.class,
		                                               UserManager.class);
		assertTrue(bean.isAnnotationPresent(Bean.class));
		Annotation[] usersAnnotations = bean.getParameterAnnotations()[5];
		assertTrue(Arrays.stream(usersAnnotations).anyMatch(a -> a instanceof Qualifier q && q.value().equals("online")),
		           "the online UserManager must be named, two UserManager beans exist");
		assertNotNull(config.mountedUnits(mock(CopLoader.class), manager, mock(CopSpawnManager.class),
		                                  mock(CrimeService.class), mock(TurfManager.class), mock(UserManager.class)));

		assertTrue(MountedModuleConfig.class.getMethod("installMounted").isAnnotationPresent(PostConstruct.class));
		wire();
		config.installMounted();
		verify(manager, times(1)).addAiTickHook(any());
		verify(manager, times(1)).addShutdownHook(any());
		verify(manager, times(1)).addCopAttackedHook(any());
		verify(manager, never()).addPoliceUnit(any());
		verify(mounted, times(1)).start();
	}

	@Test
	@DisplayName("the hooks are the unit's own methods: a (player, group) tick reaches tick, a hit reaches onRiderHit, shutdown reaches endAll")
	@SuppressWarnings("unchecked")
	void hooksDelegateToTheUnit() {
		wire();
		config.installMounted();
		ArgumentCaptor<BiConsumer<Player, CopGroup>> tick = ArgumentCaptor.forClass(BiConsumer.class);
		verify(manager).addAiTickHook(tick.capture());
		Player   player = mock(Player.class);
		CopGroup group  = mock(CopGroup.class);
		tick.getValue().accept(player, group);
		verify(mounted).tick(player, group);

		ArgumentCaptor<BiConsumer<CopNpc, Player>> hit = ArgumentCaptor.forClass(BiConsumer.class);
		verify(manager).addCopAttackedHook(hit.capture());
		CopNpc cop = mock(CopNpc.class);
		hit.getValue().accept(cop, player);
		verify(mounted).onRiderHit(cop, player);

		ArgumentCaptor<Runnable> shutdown = ArgumentCaptor.forClass(Runnable.class);
		verify(manager).addShutdownHook(shutdown.capture());
		verify(mounted, never()).endAll();
		shutdown.getValue().run();
		verify(mounted).endAll();
	}
}
