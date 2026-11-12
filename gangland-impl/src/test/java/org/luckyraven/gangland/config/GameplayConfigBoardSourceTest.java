package org.luckyraven.gangland.config;

import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.gangland.bootstrap.GanglandContext;
import org.luckyraven.gangland.core.user.IdentitySettings;
import org.luckyraven.gangland.core.user.IdentitySettingsContract;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.placeholder.PlaceholderService;
import org.luckyraven.gangland.file.configuration.inventory.InventoryDefinitionStore;
import org.luckyraven.gangland.file.configuration.inventory.InventoryRuntimeContext;
import org.luckyraven.gangland.menu.condition.BooleanExpressionEvaluator;
import org.luckyraven.gangland.menu.multi.ItemSourceEntry;
import org.luckyraven.gangland.menu.multi.ItemSourceProvider;
import org.luckyraven.gangland.support.SettingsFixture;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.economy.Currency;
import org.luckyraven.keystone.economy.EconomyHandler;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.item.ItemParser;
import org.luckyraven.keystone.permission.PermissionManager;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Lane board: the item-source provider {@code GameplayConfig.inventoryRuntimeContext} builds answers the {@code bounties}
 * and {@code wanted} sources through {@code BountyBoardSources} before the gang contributions; unknown ids keep today's
 * path (gang contributions).
 */
@DisplayName("GameplayConfig item-source provider - bounty board sources")
class GameplayConfigBoardSourceTest {

	@TempDir
	Path dir;

	private BukkitStatics         bukkit;
	private JavaPlugin            plugin;
	private final Map<UUID, User<Player>> users = new HashMap<>();
	private Player                viewer;
	private ItemSourceProvider    provider;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() throws Exception {
		bukkit = BukkitStatics.install();
		SettingsFixture.initializeMinimal(dir);
		EconomyHandler.setVaultEconomy(null);
		bukkit.statics().when(Bukkit::isPrimaryThread).thenReturn(true);
		bukkit.statics().when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));

		IdentitySettingsContract identity = mock(IdentitySettingsContract.class);
		when(identity.getBountyEachKillValue()).thenReturn(BigDecimal.ZERO);
		when(identity.getBountyTimerMultiple()).thenReturn(2.0);
		when(identity.getWantedMaximumLevel()).thenReturn(5);
		when(identity.getWantedLevelIncrement()).thenReturn(1);
		IdentitySettings.bind(identity);

		plugin = mock(JavaPlugin.class);
		viewer = player("Viewer");

		Gangland gangland = mock(Gangland.class);
		PluginDescriptionFile description = mock(PluginDescriptionFile.class);
		when(description.getVersion()).thenReturn("0.22.0");
		when(gangland.getDataFolder()).thenReturn(dir.toFile());
		when(gangland.getDescription()).thenReturn(description);

		UserManager<Player> userManager = mock(UserManager.class);
		when(userManager.getUsers()).thenReturn(users);

		DependencyContainer container = mock(DependencyContainer.class);

		GameplayConfig config = new GameplayConfig(gangland, mock(GanglandContext.class));
		InventoryRuntimeContext context = config.inventoryRuntimeContext(
				mock(InventoryDefinitionStore.class), mock(BooleanExpressionEvaluator.class),
				mock(PlaceholderService.class), mock(PermissionManager.class), userManager, mock(ItemParser.class),
				mock(InventoryService.class), container);

		Field field = InventoryRuntimeContext.class.getDeclaredField("itemSourceProvider");
		field.setAccessible(true);
		provider = (ItemSourceProvider) field.get(context);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	@Test
	@DisplayName("bounties: online posted users, richest first, viewer excluded, rows carry player/posted")
	void bounties_routedToBoardSources() {
		join("Low", 100, 0);
		join("Rich", 5000, 0);
		join("Calm", 0, 3);

		List<ItemSourceEntry> rows = provider.getEntries(viewer, "bounties");

		assertEquals(List.of("Rich", "Low"), rows.stream().map(r -> r.placeholders().get("player")).toList());
		assertTrue(rows.get(0).placeholders().containsKey("posted"));
	}

	@Test
	@DisplayName("wanted: online starred users, most stars first")
	void wanted_routedToBoardSources() {
		join("One", 0, 1);
		join("Four", 0, 4);
		join("Calm", 500, 0);

		List<ItemSourceEntry> rows = provider.getEntries(viewer, "wanted");

		assertEquals(List.of("Four", "One"), rows.stream().map(r -> r.placeholders().get("player")).toList());
		assertTrue(rows.get(0).placeholders().containsKey("stars"));
	}

	@Test
	@DisplayName("the viewer is never in his own board rows")
	void viewerNeverListed() {
		User<Player> self = new User<>(plugin, viewer, (p, raw) -> raw);
		self.getBounty().addBounty(mock(ConsoleCommandSender.class), Currency.of(9999));
		self.getWanted().setLevel(4);
		users.put(viewer.getUniqueId(), self);
		join("Other", 10, 1);

		assertEquals(List.of("Other"), provider.getEntries(viewer, "bounties").stream()
		                                       .map(r -> r.placeholders().get("player")).toList());
		assertEquals(List.of("Other"), provider.getEntries(viewer, "wanted").stream()
		                                       .map(r -> r.placeholders().get("player")).toList());
	}

	@Test
	@DisplayName("an unknown source still goes through the gang contributions (none registered -> no rows)")
	void unknownSource_keepsGangPath() {
		join("Rich", 5000, 3);

		assertTrue(provider.getEntries(viewer, "gangs").isEmpty());
	}

	private void join(String name, int posted, int stars) {
		Player player = player(name);
		User<Player> user = new User<>(plugin, player, (p, raw) -> raw);
		if (posted > 0) user.getBounty().addBounty(mock(ConsoleCommandSender.class), Currency.of(posted));
		if (stars > 0) user.getWanted().setLevel(stars);
		users.put(player.getUniqueId(), user);
	}

	private static Player player(String name) {
		Player player = mock(Player.class);
		when(player.getName()).thenReturn(name);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		return player;
	}

}
