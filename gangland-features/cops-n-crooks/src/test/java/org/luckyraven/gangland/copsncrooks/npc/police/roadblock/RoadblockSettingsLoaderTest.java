package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.FileManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

/** 0.22.0: before the first load, and after a clear, the loader answers the in-code default, never null. */
@DisplayName("RoadblockSettings.Loader")
class RoadblockSettingsLoaderTest {

	@Test
	@DisplayName("get() is the default before a load, and again after clear()")
	void getIsNeverNull() {
		RoadblockSettings.Loader loader = new RoadblockSettings.Loader(mock(JavaPlugin.class), mock(FileManager.class));

		assertEquals(RoadblockFixture.SHIPPED, loader.get());

		loader.clear();

		assertEquals(RoadblockFixture.SHIPPED, loader.get());
	}
}
