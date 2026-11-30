package org.luckyraven.gangland.copsncrooks.integration.detainment;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.settings.FriendBailSettings;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 bail: the {@code Detainment.Bail.Friend} keys. They never lived in settings.yml, so they are read straight from
 * detainment.yml, clamped, and fall back to the in-code defaults (which equal the shipped file) when the block is absent.
 */
@DisplayName("DetainmentSettings - Detainment.Bail.Friend")
class DetainmentSettingsFriendBailTest {

	private YamlConfiguration module;
	private FileManager       fileManager;

	private static YamlConfiguration shipped() {
		InputStream in = DetainmentSettingsFriendBailTest.class.getClassLoader()
				.getResourceAsStream("copsncrooks/detainment.yml");
		Objects.requireNonNull(in, "copsncrooks/detainment.yml must ship in the module jar");
		return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
	}

	private static FileHandler handler(YamlConfiguration config, String name) {
		FileHandler handler = mock(FileHandler.class);
		when(handler.getFileConfiguration()).thenReturn(config);
		when(handler.getName()).thenReturn(name);
		when(handler.getDirectory()).thenReturn("copsncrooks/" + name);
		when(handler.getFileType()).thenReturn(".yml");
		return handler;
	}

	@BeforeEach
	void setUp() {
		module      = shipped();
		fileManager = mock(FileManager.class);
		FileHandler settingsHandler   = handler(new YamlConfiguration(), "settings");
		FileHandler detainmentHandler = handler(module, "detainment");
		when(fileManager.getFile("settings")).thenReturn(settingsHandler);
		when(fileManager.getFile("detainment")).thenReturn(detainmentHandler);
	}

	private DetainmentSettings load() {
		DetainmentSettings settings = new DetainmentSettings(fileManager);
		settings.initialize();
		return settings;
	}

	@Test
	@DisplayName("the shipped detainment.yml carries Friend: Enabled true, Cooldown 300 s, cap 2 per 24 h")
	void shippedFile_carriesTheFriendBlock() {
		assertTrue(module.isConfigurationSection("Detainment.Bail.Friend"), "Detainment.Bail.Friend is not shipped");
		assertEquals(true, module.get("Detainment.Bail.Friend.Enabled"));
		assertEquals(300, module.get("Detainment.Bail.Friend.Cooldown_Seconds"));
		assertEquals(2, module.get("Detainment.Bail.Friend.Target_Cap"));
		assertEquals(24, module.get("Detainment.Bail.Friend.Target_Cap_Hours"));
	}

	@Test
	@DisplayName("the shipped Friend block loads as exactly the in-code defaults (DEFAULT == file)")
	void shippedFile_equalsTheDefaults() {
		assertEquals(FriendBailSettings.DEFAULT, load().getFriendBail());
		assertEquals(new FriendBailSettings(true, 300, 2, 24), FriendBailSettings.DEFAULT);
	}

	@Test
	@DisplayName("an owner's values are read key by key")
	void overrides_areRead() {
		module.set("Detainment.Bail.Friend.Enabled", false);
		module.set("Detainment.Bail.Friend.Cooldown_Seconds", 60);
		module.set("Detainment.Bail.Friend.Target_Cap", 5);
		module.set("Detainment.Bail.Friend.Target_Cap_Hours", 12);

		assertEquals(new FriendBailSettings(false, 60, 5, 12), load().getFriendBail());
	}

	@Test
	@DisplayName("nonsense is clamped: cooldown >= 0, cap >= 0, window >= 1 hour")
	void nonsense_isClamped() {
		module.set("Detainment.Bail.Friend.Cooldown_Seconds", -10);
		module.set("Detainment.Bail.Friend.Target_Cap", -1);
		module.set("Detainment.Bail.Friend.Target_Cap_Hours", 0);

		assertEquals(new FriendBailSettings(true, 0, 0, 1), load().getFriendBail());
	}

	@Test
	@DisplayName("migration: an existing detainment.yml without the Friend block gets the in-code defaults (enabled)")
	void missingBlock_usesDefaults() {
		module.set("Detainment.Bail.Friend", null);

		assertEquals(FriendBailSettings.DEFAULT, load().getFriendBail());
	}

	@Test
	@DisplayName("the self-bail keys are untouched by the Friend block")
	void selfBailKeysUntouched() {
		DetainmentSettings settings = load();

		assertEquals(2_500.0, settings.getBailBaseCost());
		assertEquals(1_000.0, settings.getBailPerLevel());
	}
}
