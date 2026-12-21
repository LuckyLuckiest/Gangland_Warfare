package org.luckyraven.gangland.config;

import org.bukkit.Bukkit;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

@DisplayName("ModelConfig builds the ModelService and holds no furniture bean")
class ModelConfigTest {

	@Test
	@DisplayName("ModelConfig has no bean that builds Keystone's FurnitureService: Gangland offers no furniture")
	void noFurnitureServiceBean() {
		for (Method method : ModelConfig.class.getDeclaredMethods()) {
			assertNotEquals("FurnitureService", method.getReturnType().getSimpleName(), method::toString);
		}
	}

	@Test
	@DisplayName("SC-8: the ModelService bean registers its listeners (hitbox protection, chunk unloads) once")
	void modelService_registersItsListeners() {
		JavaPlugin    plugin  = mock(JavaPlugin.class);
		PluginManager manager = mock(PluginManager.class);

		try (var bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(Bukkit::getPluginManager).thenReturn(manager);

			assertNotNull(new ModelConfig().modelService(plugin));

			verify(manager).registerEvents(org.mockito.ArgumentMatchers.any(org.bukkit.event.Listener.class),
			                               org.mockito.ArgumentMatchers.eq(plugin));
		}
	}
}
