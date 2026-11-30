package org.luckyraven.gangland.copsncrooks.jail;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.testkit.PluginMocks;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** {@code JailConfigLoader}: DEFAULT before the first load, the file's {@code Jail} section after it, DEFAULT again after clear. */
@DisplayName("JailConfigLoader")
class JailConfigLoaderTest {

	@TempDir
	Path tempDir;

	@Test
	@DisplayName("the loader exposes DEFAULT before the first load, then reads jail.yml, and clear() goes back to DEFAULT")
	void readsTheFileAndClears() throws IOException {
		JailConfigLoader before = new JailConfigLoader(mock(JavaPlugin.class), mock(FileManager.class));
		assertEquals(JailSettings.DEFAULT, before.get());

		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		Files.writeString(tempDir.resolve("jail.yml"), """
				Jail:
				   Visuals:
				      Blind_In_Jail: true
				   Quarry:
				      Seconds_Per_Block: 9
				""", StandardCharsets.UTF_8);
		fileManager.addFile(new FileHandler(plugin, tempDir.resolve("jail.yml").toFile()), false);
		JailConfigLoader loader = new JailConfigLoader(plugin, fileManager) {
			{
				loadData(null, fileManager);
			}
		};

		assertTrue(loader.get().blindInJail());
		assertEquals(9, loader.get().quarry().secondsPerBlock());
		assertEquals(JailSettings.DEFAULT.quarry().maxShare(), loader.get().quarry().maxShare(), "unset keys keep DEFAULT");

		loader.clear();

		assertEquals(JailSettings.DEFAULT, loader.get());
		assertFalse(loader.get().blindInJail());
	}
}
