package org.luckyraven.gangland.config;

import org.bukkit.Bukkit;
import org.bukkit.event.Listener;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.gangland.bootstrap.GanglandContext;
import org.luckyraven.keystone.sign.service.SignInformation;
import org.luckyraven.keystone.sign.service.SignInteraction;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/**
 * GL-T3 (DESIGN-sign P9/P11, D-22-08): the sign listeners can no longer be found by Gangland's {@code @ListenerHandler}
 * scan once they live in keystone-sign, so the {@code bulkActionManager} bean registers them with one explicit
 * {@code SignListeners.register} call: exactly one {@code PlayerSignInteract}, one {@code SignCreation} and one
 * {@code SignProtection}, all under the Gangland plugin, all Keystone's classes (compared by class name so the test
 * reads the same before and after the import repoint).
 */
@DisplayName("Sign listeners - registered once, explicitly, from the bulkActionManager bean (GL-T3, P9/P11)")
class SignListenerWiringTest {

	private static final String KEYSTONE_LISTENERS = "org.luckyraven.keystone.sign.listener.";

	private static List<String> registeredUnder(Gangland gangland) {
		PluginManager pluginManager = mock(PluginManager.class);
		SignInteraction interaction = mock(SignInteraction.class);
		SignInformation information = mock(SignInformation.class);

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);

			Object bulk = new GameplayConfig(gangland, mock(GanglandContext.class)).bulkActionManager(interaction,
			                                                                                           information);
			assertNotNull(bulk, "the bean still returns the BulkActionManager");

			ArgumentCaptor<Listener> listeners = ArgumentCaptor.forClass(Listener.class);
			verify(pluginManager, times(3)).registerEvents(listeners.capture(), eq(gangland));
			verifyNoMoreInteractions(pluginManager);

			List<String> names = new ArrayList<>();
			for (Listener listener : listeners.getAllValues()) {
				names.add(listener.getClass().getName());
			}
			return names;
		}
	}

	@Test
	@DisplayName("exactlyOneOfEachListenerUnderGangland")
	void exactlyOneOfEachListenerUnderGangland() {
		List<String> names = registeredUnder(mock(Gangland.class));

		assertEquals(3, names.size(), "three registerEvents calls, no duplicates");
		assertEquals(Set.of(KEYSTONE_LISTENERS + "PlayerSignInteract", KEYSTONE_LISTENERS + "SignCreation",
		                    KEYSTONE_LISTENERS + "SignProtection"), new HashSet<>(names));
	}

	@Test
	@DisplayName("a mocked Gangland (getName() null) registers the same three: the wiring never reads the plugin name")
	void wiringNeverNeedsThePluginName() {
		Gangland gangland = mock(Gangland.class);

		assertEquals(3, registeredUnder(gangland).size());
		verify(gangland, never()).getName();
	}
}
