package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.keystone.persistence.FileManager;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

class HunterModuleConfigLoaderTest {

	@Test
	void settingsLoaderIsRegisteredAndLoaded() {
		FileManager fileManager = mock(FileManager.class);

		HunterSettings.Loader loader = new HunterModuleConfig().hunterSettingsLoader(mock(JavaPlugin.class), fileManager);

		var order = inOrder(fileManager);
		order.verify(fileManager).registerInitializer(loader);
		order.verify(fileManager).initializeAll();
	}
}
