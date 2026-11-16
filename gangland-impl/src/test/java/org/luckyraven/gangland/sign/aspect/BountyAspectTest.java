package org.luckyraven.gangland.sign.aspect;

import org.luckyraven.keystone.sign.aspect.AspectResult;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.luckyraven.gangland.core.user.IdentitySettings;
import org.luckyraven.gangland.core.user.IdentitySettingsContract;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.sign.type.BountySign;
import org.luckyraven.keystone.sign.model.ParsedSign;
import org.luckyraven.gangland.support.FakeMessageProvider;
import org.luckyraven.gangland.support.SettingsFixture;
import org.luckyraven.keystone.economy.Currency;
import org.luckyraven.keystone.economy.EconomyHandler;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * The {@code [BOUNTY]} sign: unreadable sign content fails the sign instead of throwing out of the interact handler
 * (docket WB-21 / LS-22, the bounty half), and the pay-off lines (line 2 {@code pay}, and the legacy {@code clear})
 * pay the whole bounty off with configured text: no raw economy exception, no generic "missing something" refusal.
 * Real {@link User}s, so every assertion about money is about money that actually moved.
 */
@DisplayName("BountyAspect - the [BOUNTY] sign")
class BountyAspectTest {

	private static final String INVALID = "SIGN-INVALID-STUB";
	private static final String PAID    = "BOUNTY-PAID-STUB %amount%";
	private static final String NO_MONEY = "PAY-NO-MONEY-STUB %amount%";
	private static final String NO_BOUNTY = "NO-BOUNTY-SELF-STUB";

	@TempDir
	Path dir;

	private BukkitStatics       bukkit;
	private Player              player;
	private User<Player>        user;
	private BountyAspect        aspect;

	@org.junit.jupiter.api.BeforeAll
	static void bootstrapBukkitRegistry() {
		org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture.install();
		org.bukkit.Server server = org.bukkit.Bukkit.getServer();
		if (server != null) {
			when(server.getVersion()).thenReturn("git-Paper-1 (MC: 1.21.1)");
		}
		com.cryptomorin.xseries.XMaterial.STONE.get();
	}

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		SettingsFixture.initializeMinimal(dir);
		Messages.init(new FakeMessageProvider().withString("Signs.Invalid", INVALID)
		                                       .withString("Commands.Bounty.Paid", PAID)
		                                       .withString("Errors.Bounty.Pay_No_Money", NO_MONEY)
		                                       .withString("Errors.Bounty.No_Bounty_Self", NO_BOUNTY));
		EconomyHandler.setVaultEconomy(null);

		IdentitySettingsContract identity = mock(IdentitySettingsContract.class);
		when(identity.getBountyEachKillValue()).thenReturn(BigDecimal.ZERO);
		when(identity.getBountyTimerMultiple()).thenReturn(2.0);
		IdentitySettings.bind(identity);

		JavaPlugin plugin = mock(JavaPlugin.class);
		player = mock(Player.class);
		when(player.getName()).thenReturn("Payer");
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		user = new User<>(plugin, player, (p, raw) -> raw);

		UserManager<Player> online = mock(UserManager.class);
		when(online.getUser(player)).thenReturn(user);

		aspect = new BountyAspect(plugin, mock(UserManager.class), online, mock(InventoryService.class));
	}

	@AfterEach
	void tearDown() {
		EconomyHandler.setVaultEconomy(null);
		bukkit.close();
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"bogus", "  "})
	@DisplayName("content that is not an operation fails the sign instead of throwing")
	void unknownContent_failsInsteadOfThrowing(String content) {
		ParsedSign garbage = sign(content);

		AspectResult result = assertDoesNotThrow(() -> aspect.execute(player, garbage));
		assertFalse(result.isSuccess());
		assertFalse(assertDoesNotThrow(() -> aspect.canExecute(player, garbage)));
		assertTrue(assertDoesNotThrow(() -> aspect.failureReason(player, garbage)).contains(INVALID),
		           "the refusal is the configured Signs.Invalid text");
	}

	@Test
	@DisplayName("pay withdraws the whole bounty, notoriety included, clears it and answers with the unprefixed Paid text")
	void payContent_paysOffWholeBounty() {
		fund(1000);
		bounty(500, 100);

		AspectResult result = aspect.execute(player, sign("pay"));

		assertTrue(result.isSuccess(), result.getMessage());
		assertEquals(0, Currency.of(400).compareTo(user.getEconomy().getAmount()), "1000 - (500 + 100)");
		assertFalse(user.getBounty().hasBounty());
		assertTrue(result.getMessage().contains("BOUNTY-PAID-STUB"), result.getMessage());
		assertFalse(result.getMessage().contains("Prefix"), "the sign adds the prefix itself: " + result.getMessage());
	}

	@Test
	@DisplayName("the legacy clear content is the same pay-off")
	void clearContent_isTheSamePayoff() {
		fund(1000);
		bounty(500, 100);

		AspectResult result = aspect.execute(player, sign("clear"));

		assertTrue(result.isSuccess(), result.getMessage());
		assertEquals(0, Currency.of(400).compareTo(user.getEconomy().getAmount()));
		assertFalse(user.getBounty().hasBounty());
		assertTrue(result.getMessage().contains("BOUNTY-PAID-STUB"), result.getMessage());
		assertFalse(result.getMessage().contains("Prefix"), result.getMessage());
	}

	@ParameterizedTest
	@ValueSource(strings = {"clear", "pay"})
	@DisplayName("a short balance is refused with the configured text, never the raw economy exception")
	void shortBalance_refusesWithConfiguredText(String content) {
		fund(100);
		bounty(500, 0);

		AspectResult result = aspect.execute(player, sign(content));

		assertFalse(result.isSuccess());
		assertTrue(result.getMessage().contains("PAY-NO-MONEY-STUB"), result.getMessage());
		assertFalse(result.getMessage().contains("exceeding"), result.getMessage());
		assertFalse(result.getMessage().contains("Prefix"), result.getMessage());
		assertEquals(0, Currency.of(100).compareTo(user.getEconomy().getAmount()), "wallet untouched");
		assertEquals(0, Currency.of(500).compareTo(user.getBounty().getAmount()), "bounty untouched");
	}

	@ParameterizedTest
	@ValueSource(strings = {"clear", "pay"})
	@DisplayName("no bounty is a configured refusal from execute, not a failed precondition")
	void noBounty_refusesWithConfiguredText(String content) {
		fund(1000);

		assertTrue(aspect.canExecute(player, sign(content)),
		           "canExecute must not gate on hasBounty: that shows the generic 'Might be missing something!'");

		AspectResult result = aspect.execute(player, sign(content));

		assertFalse(result.isSuccess());
		assertTrue(result.getMessage().contains("NO-BOUNTY-SELF-STUB"), result.getMessage());
		assertFalse(result.getMessage().contains("Prefix"), result.getMessage());
		assertEquals(0, Currency.of(1000).compareTo(user.getEconomy().getAmount()), "wallet untouched");
	}

	// ---- 0.22.0 wanted posters: [glw-bounty] / poster ----

	private static final String VIEW_TITLE   = "VIEW-TITLE-STUB";
	private static final String POSTER_TITLE = "POSTER-TITLE-STUB";

	@Test
	@DisplayName("poster board: heats 500, 1500, 9000 with minimum 1000 -> 9000 then 1500")
	void posterFiltersByMinimum() throws IOException {
		settings("1000", false);
		User<Player> low  = online(0, 500);
		User<Player> mid  = online(0, 1500);
		User<Player> high = online(0, 9000);

		List<BountyAspect.Face> faces = BountyAspect.posterFaces(List.of(low, mid, high), List.of());

		assertEquals(List.of(id(high), id(mid)), ids(faces));
		assertEquals(0, new BigDecimal("9000").compareTo(faces.get(0).heat()));
	}

	@Test
	@DisplayName("poster board: a heat exactly at the minimum is on the board")
	void posterMinimumIsInclusive() throws IOException {
		settings("1000", false);
		User<Player> exact = online(1000, 0);
		User<Player> under = online(999, 0);

		assertEquals(List.of(id(exact)), ids(BountyAspect.posterFaces(List.of(under, exact), List.of())));
	}

	@Test
	@DisplayName("poster board: online and offline players share one list, richest first, with the online flag")
	void posterMergesOnlineAndOfflineByHeat() throws IOException {
		settings("1000", false);
		User<Player>        on  = online(0, 1500);
		User<OfflinePlayer> off = offline(0, 9000);

		List<BountyAspect.Face> faces = BountyAspect.posterFaces(List.of(on), List.of(off));

		assertEquals(List.of(id(off), id(on)), ids(faces));
		assertFalse(faces.get(0).online());
		assertTrue(faces.get(1).online());
	}

	@Test
	@DisplayName("poster board: nobody over the line is an empty board, not an error")
	void posterEmptyWhenNobodyQualifies() throws IOException {
		settings("1000", false);
		User<Player> quiet = online(0, 10);

		assertTrue(assertDoesNotThrow(() -> BountyAspect.posterFaces(List.of(quiet), List.of())).isEmpty());
	}

	@Test
	@DisplayName("poster lore: posted 2000 + notoriety 7000 shows 2,000 with Pay_Notoriety false, 9,000 with true")
	void posterLoreShowsPayable() throws IOException {
		User<Player> target = online(2000, 7000);

		settings("1000", false);
		BountyAspect.Face posted = BountyAspect.posterFaces(List.of(target), List.of()).get(0);
		assertEquals(0, new BigDecimal("2000").compareTo(posted.payable()));
		assertTrue(String.join("|", BountyAspect.faceLore(posted)).contains(Settings.formatAmount(new BigDecimal("2000"))));

		settings("1000", true);
		BountyAspect.Face all = BountyAspect.posterFaces(List.of(target), List.of()).get(0);
		assertEquals(0, new BigDecimal("9000").compareTo(all.payable()));
		assertTrue(String.join("|", BountyAspect.faceLore(all)).contains(Settings.formatAmount(new BigDecimal("9000"))));
	}

	@Test
	@DisplayName("VIEW board is unchanged: every hasBounty user, online first then offline, the whole amount")
	void viewUnchanged() throws IOException {
		settings("1000", false);
		User<Player>        none = online(0, 0);
		User<Player>        a    = online(50, 0);
		User<Player>        b    = online(0, 8000);
		User<OfflinePlayer> c    = offline(300, 0);

		List<BountyAspect.Face> faces = BountyAspect.viewFaces(List.of(none, a, b), List.of(c));

		assertEquals(List.of(id(a), id(b), id(c)), ids(faces), "below the poster line still shows; manager order kept");
		assertEquals(0, new BigDecimal("8000").compareTo(faces.get(1).payable()));
		assertTrue(faces.get(0).online());
		assertFalse(faces.get(2).online());
		assertEquals(List.of("&7&lBounty: &a$&e" + Settings.formatAmount(new BigDecimal("8000")), "&7&lStatus: &aONLINE"),
		             BountyAspect.faceLore(faces.get(1)), "online face lore is exactly the 0.21.8 text");
		assertEquals(List.of("&7&lBounty: &a$&e" + Settings.formatAmount(new BigDecimal("300")), "&7&lStatus: &cOFFLINE"),
		             BountyAspect.faceLore(faces.get(2)), "offline face lore is exactly the 0.21.8 text");
	}

	@Test
	@DisplayName("sign wiring: the POSTER board is the filtered, sorted faces under the Messages poster title")
	@SuppressWarnings("unchecked")
	void boardPoster_filtersSortsAndTitles() throws IOException {
		settings("1000", false);
		Messages.init(new FakeMessageProvider().withString("Signs.Bounty.View_Title", VIEW_TITLE)
		                                       .withString("Signs.Poster.Title", POSTER_TITLE));
		User<Player>        low  = online(0, 500);
		User<Player>        mid  = online(0, 1500);
		User<OfflinePlayer> high = offline(0, 9000);
		BountyAspect wired = wired(List.of(low, mid), List.of(high));

		BountyAspect.Board board = wired.board(poster());

		assertEquals(List.of(id(high), id(mid)), ids(board.faces()));
		assertTrue(board.title().contains(POSTER_TITLE), board.title());
	}

	@Test
	@DisplayName("sign wiring: the VIEW board is every face in view order under the Messages view title")
	@SuppressWarnings("unchecked")
	void boardView_allFacesViewTitle() throws IOException {
		settings("1000", false);
		Messages.init(new FakeMessageProvider().withString("Signs.Bounty.View_Title", VIEW_TITLE)
		                                       .withString("Signs.Poster.Title", POSTER_TITLE));
		User<Player>        low  = online(0, 500);
		User<Player>        none = online(0, 0);
		User<Player>        mid  = online(0, 1500);
		User<OfflinePlayer> high = offline(0, 9000);
		BountyAspect wired = wired(List.of(low, none, mid), List.of(high));

		BountyAspect.Board board = wired.board(BountySign.BountyType.VIEW);

		assertEquals(List.of(id(low), id(mid), id(high)), ids(board.faces()));
		assertTrue(board.title().contains(VIEW_TITLE), board.title());
	}

	@Test
	@DisplayName("minimum 0: the poster lists the same set as VIEW (richest first)")
	void minimumZeroEqualsView() throws IOException {
		settings("0", false);
		User<Player>        none = online(0, 0);
		User<Player>        a    = online(50, 0);
		User<Player>        b    = online(0, 8000);
		User<OfflinePlayer> c    = offline(300, 0);

		List<UUID> poster = ids(BountyAspect.posterFaces(List.of(none, a, b), List.of(c)));

		assertEquals(List.of(id(b), id(c), id(a)), poster);
		assertEquals(new java.util.HashSet<>(ids(BountyAspect.viewFaces(List.of(none, a, b), List.of(c)))),
		             new java.util.HashSet<>(poster));
	}

	@Test
	@DisplayName("VIEW and POSTER titles come from Messages, not hard-coded English (T-839)")
	void titlesFromMessages() {
		Messages.init(new FakeMessageProvider().withString("Signs.Bounty.View_Title", VIEW_TITLE)
		                                       .withString("Signs.Poster.Title", POSTER_TITLE));

		assertTrue(BountyAspect.viewTitle().contains(VIEW_TITLE), BountyAspect.viewTitle());
		assertTrue(BountyAspect.posterTitle().contains(POSTER_TITLE), BountyAspect.posterTitle());
		assertEquals("Signs.Poster.Title", Messages.SIGN_POSTER_TITLE.getPath());
		assertEquals("Signs.Bounty.View_Title", Messages.SIGN_BOUNTY_VIEW_TITLE.getPath());
	}

	@Test
	@DisplayName("the opened chat lines come from Messages, not hard-coded English (T-839)")
	void openedTextFromMessages() {
		Messages.init(new FakeMessageProvider().withString("Signs.Bounty.View_Opened", "VIEW-OPENED-X")
		                                       .withString("Signs.Poster.Opened", "POSTER-OPENED-X"));

		assertEquals("Signs.Bounty.View_Opened", Messages.valueOf("SIGN_BOUNTY_VIEW_OPENED").getPath());
		assertEquals("Signs.Poster.Opened", Messages.valueOf("SIGN_POSTER_OPENED").getPath());
		assertTrue(BountyAspect.openedText(BountySign.BountyType.VIEW).contains("VIEW-OPENED-X"));
		assertTrue(BountyAspect.openedText(poster()).contains("POSTER-OPENED-X"));
	}

	@Test
	@DisplayName("both bundled languages carry the two opened lines (T-839)")
	void bundledMessages_carryOpenedLines() throws IOException {
		for (String file : List.of("/message/message_en.yml", "/message/message_es.yml")) {
			org.bukkit.configuration.file.YamlConfiguration yaml;
			try (java.io.Reader reader = new java.io.InputStreamReader(
					BountyAspectTest.class.getResourceAsStream(file), java.nio.charset.StandardCharsets.UTF_8)) {
				yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(reader);
			}
			assertTrue(yaml.isString("Signs.Bounty.View_Opened"), file + " lacks Signs.Bounty.View_Opened");
			assertTrue(yaml.isString("Signs.Poster.Opened"), file + " lacks Signs.Poster.Opened");
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {"poster", "POSTER", " Poster "})
	@DisplayName("poster is an operation the aspect recognises, in any case")
	void posterContent_isRecognised(String content) {
		ParsedSign poster = sign(content);

		assertTrue(aspect.canExecute(player, poster));
		assertNull(aspect.failureReason(player, poster));
	}

	@Test
	@DisplayName("BountyType.POSTER is appended last; the older operations keep their order")
	void posterTypeAppendedLast() {
		BountySign.BountyType[] types = BountySign.BountyType.values();

		assertEquals("POSTER", types[types.length - 1].name());
		assertEquals(List.of("VIEW", "PAY", "CLEAR"),
		             java.util.Arrays.stream(types).limit(3).map(Enum::name).toList());
	}

	@Test
	@DisplayName("both bundled languages carry the poster and bounty-view titles; English keeps today's wording")
	void bundledMessages_carryTheTitles() throws IOException {
		for (String file : List.of("/message/message_en.yml", "/message/message_es.yml")) {
			org.bukkit.configuration.file.YamlConfiguration yaml;
			try (java.io.Reader reader = new java.io.InputStreamReader(
					BountyAspectTest.class.getResourceAsStream(file), java.nio.charset.StandardCharsets.UTF_8)) {
				yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(reader);
			}
			assertTrue(yaml.isString("Signs.Poster.Title"), file + " lacks Signs.Poster.Title");
			assertTrue(yaml.isString("Signs.Bounty.View_Title"), file + " lacks Signs.Bounty.View_Title");
			if (file.endsWith("_en.yml")) {
				assertEquals("&4Wanted", yaml.getString("Signs.Poster.Title"));
				assertEquals("&c&lBounties", yaml.getString("Signs.Bounty.View_Title"));
			}
		}
	}

	private void settings(String minimum, boolean payNotoriety) throws IOException {
		SettingsFixture.write(dir, "Money_Symbol: '$'\nDatabase:\n  Auto_Save:\n    Debug: false\nBounty:\n  Pay_Notoriety: "
		                           + payNotoriety + "\n  Poster:\n    Minimum: " + minimum + "\n");
		SettingsFixture.initialize(dir);
	}

	@Test
	@DisplayName("POST-1: a head whose profile lookup throws still opens the poster window (plain head fallback)")
	void posterOpensWhenHeadLookupThrows() throws IOException {
		settings("1000", false);
		Messages.init(new FakeMessageProvider().withString("Signs.Bounty.View_Title", VIEW_TITLE)
		                                       .withString("Signs.Poster.Title", POSTER_TITLE)
		                                       .withString("Signs.Poster.Opened", "POSTER-OPENED-X"));
		User<Player> target = online(0, 2000);
		BountyAspect wired  = wired(List.of(target), List.of());
		Player       viewer = target.getUser();
		org.bukkit.inventory.ItemStack stack = mock(org.bukkit.inventory.ItemStack.class);
		org.bukkit.OfflinePlayer offline = mock(org.bukkit.OfflinePlayer.class);
		when(offline.getName()).thenReturn("Target");
		when(org.bukkit.Bukkit.getOfflinePlayer(any(UUID.class))).thenReturn(offline);

		try (org.mockito.MockedConstruction<org.luckyraven.keystone.item.ItemBuilder> builders =
				     mockConstruction(org.luckyraven.keystone.item.ItemBuilder.class, (builder, context) -> {
					     when(builder.customHead(any(UUID.class))).thenThrow(new IllegalStateException("profile lookup failed"));
					     when(builder.setDisplayName(anyString())).thenReturn(builder);
					     when(builder.setLore(anyList())).thenReturn(builder);
					     when(builder.build()).thenReturn(stack);
				     });
		     org.mockito.MockedStatic<org.luckyraven.gangland.menu.SimplePagedMenu> menu =
				     mockStatic(org.luckyraven.gangland.menu.SimplePagedMenu.class)) {
			AspectResult result = assertDoesNotThrow(() -> wired.execute(viewer, sign("poster")));

			assertTrue(result.isSuccess(), result.getMessage());
			menu.verify(() -> org.luckyraven.gangland.menu.SimplePagedMenu.open(any(), any(), argThat(l -> l.size() == 1),
			                                                                    any(), any(), any(), any()));
		}
	}

	/** The POSTER type by name so this file compiles before the skeleton declares it (the stub fails, not the build). */
	private static BountySign.BountyType poster() {
		return BountySign.BountyType.valueOf("POSTER");
	}

	@SuppressWarnings("unchecked")
	private BountyAspect wired(List<User<Player>> onlineUsers, List<User<OfflinePlayer>> offlineUsers) {
		UserManager<Player>        onlineManager  = mock(UserManager.class);
		UserManager<OfflinePlayer> offlineManager = mock(UserManager.class);
		java.util.Map<UUID, User<Player>> onMap = new java.util.LinkedHashMap<>();
		java.util.Map<UUID, User<OfflinePlayer>> offMap = new java.util.LinkedHashMap<>();
		onlineUsers.forEach(u -> onMap.put(id(u), u));
		onlineUsers.forEach(u -> when(onlineManager.getUser(u.getUser())).thenReturn(u));
		offlineUsers.forEach(u -> offMap.put(id(u), u));
		when(onlineManager.getUsers()).thenReturn(onMap);
		when(offlineManager.getUsers()).thenReturn(offMap);

		return new BountyAspect(mock(JavaPlugin.class), offlineManager, onlineManager, mock(InventoryService.class));
	}

	private final java.util.Map<User<?>, UUID> userIds = new java.util.HashMap<>();

	private UUID id(User<?> u) {
		return userIds.get(u);
	}

	private static List<UUID> ids(List<BountyAspect.Face> faces) {
		return faces.stream().map(BountyAspect.Face::id).toList();
	}

	private User<Player> online(int posted, int notoriety) {
		Player p    = mock(Player.class);
		UUID   uuid = UUID.randomUUID();
		when(p.getUniqueId()).thenReturn(uuid);
		when(p.getName()).thenReturn("P" + userIds.size());
		User<Player> u = new User<>(mock(JavaPlugin.class), p, (pl, raw) -> raw);
		userIds.put(u, uuid);
		book(u, posted, notoriety);
		return u;
	}

	private User<OfflinePlayer> offline(int posted, int notoriety) {
		OfflinePlayer p    = mock(OfflinePlayer.class);
		UUID          uuid = UUID.randomUUID();
		when(p.getUniqueId()).thenReturn(uuid);
		when(p.getName()).thenReturn("O" + userIds.size());
		User<OfflinePlayer> u = new User<>(mock(JavaPlugin.class), p, (pl, raw) -> raw);
		userIds.put(u, uuid);
		book(u, posted, notoriety);
		return u;
	}

	private static void book(User<?> u, int posted, int notoriety) {
		if (posted > 0) {
			u.getBounty().addBounty(mock(org.bukkit.command.ConsoleCommandSender.class), Currency.of(posted));
		}
		if (notoriety > 0) u.getBounty().addNotoriety(Currency.of(notoriety));
	}

	private void fund(int amount) {
		user.getEconomy().setAmount(Currency.of(amount));
	}

	/** {@code posted} escrowed by a console poster (key {@code console}), plus {@code notoriety} on top. */
	private void bounty(int posted, int notoriety) {
		org.bukkit.command.ConsoleCommandSender console = mock(org.bukkit.command.ConsoleCommandSender.class);

		user.getBounty().addBounty(console, Currency.of(posted));
		if (notoriety > 0) user.getBounty().addNotoriety(Currency.of(notoriety));
	}

	private static ParsedSign sign(String content) {
		ParsedSign sign = mock(ParsedSign.class);
		when(sign.getContent()).thenReturn(content);
		return sign;
	}

}
