package org.luckyraven.gangland.lootchest;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.permission.OpenPermissions;
import org.luckyraven.gangland.lootchest.config.LootChestConfig;
import org.luckyraven.gangland.lootchest.config.LootChestLoader;
import org.luckyraven.gangland.lootchest.config.LootChestSettingsProvider;
import org.luckyraven.keystone.permission.PermissionManager;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.config.ConfigDocument;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * O-04 P4 (0.23.2): a PERMISSION tier's node ({@code gangland.lootchest.tier.<id>}) is opened to every player when
 * the tiers load, so the shipped legendary tier is reachable at its level instead of needing a node nobody holds.
 */
@DisplayName("LootChestLoader - PERMISSION tier nodes are registered open (O-04 P4, T-1211)")
class LootChestTierPermissionTest {

	private static final String TIERS = String.join("\n",
	                                                    "Tiers:",
	                                                    "   common:",
	                                                    "      Display_Name: \"&7Common\"",
	                                                    "      Level: 1",
	                                                    "      Unlock_Requirement: NONE",
	                                                    "   legendary:",
	                                                    "      Display_Name: \"&6Legendary\"",
	                                                    "      Level: 25",
	                                                    "      Unlock_Requirement: PERMISSION") + "\n";

	private FileManager fileManager;

	private LootChestLoader loader(String tiersYaml, Consumer<String> registrar) throws IOException {
		fileManager = mock(FileManager.class);
		FileHandler lootChests = handler("loot_chests.yml", "");
		FileHandler tiers      = handler("tiers.yml", tiersYaml);
		when(fileManager.getFile("loot_chests")).thenReturn(lootChests);
		when(fileManager.getFile("tiers")).thenReturn(tiers);

		return new LootChestLoader(mock(JavaPlugin.class), mock(LootChestService.class),
		                           mock(LootChestSettingsProvider.class), false, null, fileManager, registrar);
	}

	private static FileHandler handler(String name, String yaml) {
		ConfigDocument document = new ConfigParser().parse(Path.of(name), new StringReader(yaml), new ConfigReport());
		FileHandler    handler  = mock(FileHandler.class);
		when(handler.getParsedDocument()).thenReturn(document);
		return handler;
	}

	private void load(LootChestLoader loader) {
		loader.load(false, null, fileManager);
	}

	@Test
	@DisplayName("tiers [legendary PERMISSION, common NONE] register lootchest.tier.legendary once and nothing for common")
	void permissionTier_registeredOpen() throws IOException {
		List<String> registered = new ArrayList<>();
		LootChestLoader loader = loader(TIERS, registered::add);

		load(loader);

		assertNotNull(loader.getLoadedConfig());
		assertEquals(List.of("lootchest.tier.legendary"), registered);
	}

	@Test
	@DisplayName("no Tiers section (the built-in NONE default tier) registers nothing")
	void noTiersSection_registersNothing() throws IOException {
		List<String> registered = new ArrayList<>();

		load(loader("", registered::add));

		assertEquals(List.of(), registered);
	}

	@Test
	@DisplayName("a loader built without a registrar (the 6-argument constructor) loads and registers nothing")
	void noRegistrar_stillLoads() throws IOException {
		LootChestLoader loader = loader(TIERS, null);

		assertDoesNotThrow(() -> load(loader));
		assertNotNull(loader.getLoadedConfig());
	}

	@Test
	@DisplayName("reload: a second load registers again through OpenPermissions without throwing, once per load")
	void reload_doesNotThrowOnKnownNode() throws IOException {
		PermissionManager manager = mock(PermissionManager.class);
		LootChestLoader   loader  = loader(TIERS, OpenPermissions.registrar(manager));

		assertDoesNotThrow(() -> load(loader));
		assertDoesNotThrow(() -> load(loader));

		verify(manager, times(2)).addPermission("lootchest.tier.legendary");
	}

	@Test
	@DisplayName("the registered node and the node the service asks the player for are the same string")
	void serviceAndRegistrationUseTheSameNode() {
		assertEquals("lootchest.tier.legendary", LootChestService.tierNode("legendary"));
		assertEquals("gangland.lootchest.tier.legendary", LootChestService.tierPermission("gangland", "legendary"));
		assertEquals("glw." + LootChestService.tierNode("vip"), LootChestService.tierPermission("glw", "vip"));
	}
}
