package org.luckyraven.gangland.lootchest.config;

import org.bukkit.Bukkit;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.lootchest.LootChestManager;
import org.luckyraven.keystone.permission.PermissionManager;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.config.ConfigDocument;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;

import org.bukkit.Server;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.io.StringReader;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * O-04 P4 (0.23.2): the {@code lootChestLoader} bean hands {@code OpenPermissions.registrar(permissionManager)} to
 * the loader, so the legendary tier node is registered open when the loader runs. Without this wiring the node stays
 * op-only although the loader supports it.
 */
@DisplayName("LootChestModuleConfig - lootChestLoader bean opens PERMISSION tier nodes (O-04 P4, T-1211)")
class LootChestModuleConfigTest {

	private static final String TIERS = String.join("\n",
	                                                "Tiers:",
	                                                "   legendary:",
	                                                "      Display_Name: \"&6Legendary\"",
	                                                "      Level: 25",
	                                                "      Unlock_Requirement: PERMISSION") + "\n";

	private MockedStatic<Bukkit> bukkit;
	private PluginManager        plugins;

	@BeforeEach
	void bukkit() {
		plugins = mock(PluginManager.class);
		Server server = mock(Server.class);
		when(server.getPluginManager()).thenReturn(plugins);
		bukkit = mockStatic(Bukkit.class);
		bukkit.when(Bukkit::getServer).thenReturn(server);
		bukkit.when(Bukkit::getPluginManager).thenReturn(plugins);
	}

	@AfterEach
	void closeBukkit() {
		bukkit.close();
	}

	private static FileHandler handler(String name, String yaml) {
		ConfigDocument document = new ConfigParser().parse(Path.of(name), new StringReader(yaml), new ConfigReport());
		FileHandler    handler  = mock(FileHandler.class);
		when(handler.getParsedDocument()).thenReturn(document);
		return handler;
	}

	@Test
	@DisplayName("the bean's loader registers lootchest.tier.legendary through the PermissionManager when it loads")
	void moduleBean_wiresOpenRegistrar() {
		FileManager       fileManager       = mock(FileManager.class);
		PermissionManager permissionManager = mock(PermissionManager.class);
		when(permissionManager.resolve("lootchest.tier.legendary")).thenReturn("gangland.lootchest.tier.legendary");
		FileHandler       lootChests        = handler("loot_chests.yml", "");
		FileHandler       tiers             = handler("tiers.yml", TIERS);
		when(fileManager.getFile("loot_chests")).thenReturn(lootChests);
		when(fileManager.getFile("tiers")).thenReturn(tiers);

		LootChestModuleConfig config = new LootChestModuleConfig(mock(JavaPlugin.class));
		LootChestLoader loader = config.lootChestLoader(mock(LootChestManager.class), fileManager,
		                                                mock(LootChestSettingsProvider.class), permissionManager);

		loader.load(false, null, fileManager);

		assertNotNull(loader.getLoadedConfig());
		verify(permissionManager).addPermission("lootchest.tier.legendary");
		ArgumentCaptor<Permission> added = ArgumentCaptor.forClass(Permission.class);
		verify(plugins).addPermission(added.capture());
		assertEquals("gangland.lootchest.tier.legendary", added.getValue().getName());
		assertEquals(PermissionDefault.TRUE, added.getValue().getDefault(),
		             "T-1211: the legendary tier node must be open to everyone, not op");
	}
}
