package org.luckyraven.gangland.data.wanted;

import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.core.user.IdentitySettings;
import org.luckyraven.gangland.core.user.IdentitySettingsContract;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.support.SettingsFixture;
import org.luckyraven.keystone.economy.Currency;
import org.luckyraven.keystone.economy.EconomyHandler;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * P-BOARD-1/2/4 (D-22-47): Active Bounties ranks by posted escrow (never {@code getAmount()}), Wanted List by stars,
 * online players only, the viewer never listed.
 */
@DisplayName("BountyBoardSources - phone bounty board rows")
class BountyBoardSourcesTest {

	@TempDir
	Path dir;

	private BukkitStatics            bukkit;
	private JavaPlugin               plugin;
	private final List<User<Player>> online = new ArrayList<>();
	private BountyBoardSources       sources;
	private Player                   viewer;

	@BeforeEach
	void setUp() {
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

		plugin  = mock(JavaPlugin.class);
		sources = new BountyBoardSources(() -> List.copyOf(online));
		viewer  = player("Viewer");
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	@Test
	@DisplayName("activeBounties: posted 100/5000/0 (notoriety 9000) -> rows 5000 then 100; notoriety-only user absent")
	void activeBounties_sortedByPostedDesc_onlinePostedOnly() {
		join("Low", 100, 0, 0);
		join("Rich", 5000, 0, 0);
		join("Notorious", 0, 9000, 0);

		List<Map<String, String>> rows = sources.entries(viewer, BountyBoardSources.BOUNTIES);

		assertEquals(List.of("Rich", "Low"), rows.stream().map(r -> r.get("player")).toList());
		assertTrue(rows.get(0).get("posted").contains(Settings.formatAmount(Currency.of(5000))),
		           "posted carries the formatted escrow, not the notoriety-inflated amount");
		assertTrue(rows.get(0).get("posted").startsWith(Settings.getMoneySymbol()), "posted carries the money symbol");
	}

	@Test
	@DisplayName("activeBounties ranks by posted escrow even when notoriety makes another total larger (D6)")
	void activeBounties_postedNotAmount() {
		join("PostedSmall", 300, 0, 0);
		join("NotorietyBig", 200, 9000, 0);

		List<Map<String, String>> rows = sources.entries(viewer, BountyBoardSources.BOUNTIES);

		assertEquals(List.of("PostedSmall", "NotorietyBig"), rows.stream().map(r -> r.get("player")).toList());
	}

	@Test
	@DisplayName("wantedList: levels 1,5,0,3 -> 5,3,1 (level 0 absent)")
	void wantedList_sortedByStarsDesc() {
		join("One", 0, 0, 1);
		join("Five", 0, 0, 5);
		join("Zero", 0, 0, 0);
		join("Three", 0, 0, 3);

		List<Map<String, String>> rows = sources.entries(viewer, BountyBoardSources.WANTED);

		assertEquals(List.of("Five", "Three", "One"), rows.stream().map(r -> r.get("player")).toList());
		assertFalse(rows.get(0).get("stars").isEmpty(), "stars placeholder is filled");
	}

	@Test
	@DisplayName("viewerExcluded: the viewer with posted 9999 and 4 stars is in neither of his own lists")
	void viewerExcluded() {
		User<Player> self = join("Viewer", 9999, 0, 4, viewer);
		join("Other", 10, 0, 1);

		assertEquals(List.of("Other"), names(sources.entries(viewer, BountyBoardSources.BOUNTIES)));
		assertEquals(List.of("Other"), names(sources.entries(viewer, BountyBoardSources.WANTED)));
		assertTrue(online.contains(self));
	}

	@Test
	@DisplayName("an empty server gives an empty list for both sources, no exception")
	void noOnlineUsers_emptyRows() {
		assertTrue(sources.entries(viewer, BountyBoardSources.BOUNTIES).isEmpty());
		assertTrue(sources.entries(viewer, BountyBoardSources.WANTED).isEmpty());
	}

	@Test
	@DisplayName("supports answers exactly the two board source ids")
	void supports_onlyBoardSources() {
		assertTrue(sources.supports("bounties"));
		assertTrue(sources.supports("wanted"));
		assertFalse(sources.supports("gangs"));
		assertFalse(sources.supports(null));
	}

	@Test
	@DisplayName("an unknown source yields no rows")
	void unknownSource_noRows() {
		join("Rich", 5000, 0, 3);

		assertTrue(sources.entries(viewer, "gangs").isEmpty());
	}

	// ---- fixtures ----

	private static List<String> names(List<Map<String, String>> rows) {
		return rows.stream().map(r -> r.get("player")).toList();
	}

	private User<Player> join(String name, int posted, int notoriety, int stars) {
		return join(name, posted, notoriety, stars, player(name));
	}

	private User<Player> join(String name, int posted, int notoriety, int stars, Player player) {
		User<Player> user = new User<>(plugin, player, (p, raw) -> raw);
		if (posted > 0) user.getBounty().addBounty(mock(ConsoleCommandSender.class), Currency.of(posted));
		if (notoriety > 0) user.getBounty().addNotoriety(Currency.of(notoriety));
		if (stars > 0) user.getWanted().setLevel(stars);
		online.add(user);
		return user;
	}

	private static Player player(String name) {
		Player player = mock(Player.class);
		when(player.getName()).thenReturn(name);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		return player;
	}

}
