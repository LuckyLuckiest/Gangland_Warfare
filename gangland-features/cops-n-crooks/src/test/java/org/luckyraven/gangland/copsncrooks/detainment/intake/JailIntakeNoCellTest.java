package org.luckyraven.gangland.copsncrooks.detainment.intake;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.detainment.wanted.WantedClearContract;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.setup.SetupSelections;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChargeSheetSettings;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfig;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfigLoader;
import org.luckyraven.gangland.copsncrooks.wanted.heat.HeatLedger;
import org.luckyraven.gangland.core.wanted.WantedCause;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.luckyraven.keystone.util.ChatUtil;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 lane cnc232-arrest, QP-01 (T-1177): an arrest that finds no free cell (no jail, or every jail full) charges
 * the sheet from the wallet, clears the stars (ARREST), fires {@link ArrestedEvent}, releases through the pipeline with
 * {@link ReleaseReason#NO_CELL}, tells the player and the staff, and returns false. Nothing is seized (D-02).
 */
@DisplayName("JailIntakeService - an arrest with no free cell is a fine and a release")
class JailIntakeNoCellTest {

	private static final UUID ID     = UUID.fromString("00000000-0000-0000-0000-00000000c232");
	private static final UUID CAPTOR = UUID.fromString("00000000-0000-0000-0000-00000000d232");

	@TempDir
	Path tempDir;

	private final List<String> events = new ArrayList<>();
	private final List<Event>  fired  = new ArrayList<>();

	private DetainmentEconomyContract economy;
	private WantedClearContract       wanted;
	private DetainmentService         detainment;
	private DetainmentRegistry        registry;
	private JailRegistry              jails;
	private JailService               jailService;
	private SeizedInventoryService    seized;
	private ReleasePipeline           pipeline;
	private DetainmentCostsContract   costs;
	private ChaseConfigLoader         chase;
	private WantedMessages            messages;
	private JailIntakeService         intake;
	private Player                    player;
	private Player                    staff;
	private Player                    plain;
	private final List<String>        staffChat = new ArrayList<>();
	private final List<String>        plainChat = new ArrayList<>();
	private BukkitStatics             bukkit;
	private MockedStatic<ChatUtil>    chat;

	@BeforeAll
	static void primeMoneySymbol() throws ReflectiveOperationException {
		Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		if (field.get(null) == null) {
			field.set(null, "$");
		}
	}

	@BeforeEach
	void setUp() throws IOException {
		bukkit = BukkitStatics.install();
		doAnswer(call -> fired.add(call.getArgument(0))).when(bukkit.pluginManager()).callEvent(any());
		// the real ChatUtil does the colouring; only the title is recorded (so its place among the other steps shows)
		chat = mockStatic(ChatUtil.class, call -> {
			if (call.getMethod().getName().equals("sendTitle")) {
				events.add("title:" + ChatColor.stripColor(String.valueOf((Object) call.getArgument(1))) + "|" +
				           ChatColor.stripColor(String.valueOf((Object) call.getArgument(2))));
				return null;
			}
			return call.callRealMethod();
		});

		player = mock(Player.class);
		when(player.isOnline()).thenReturn(true);
		when(player.getUniqueId()).thenReturn(ID);
		when(player.getName()).thenReturn("Runner");
		doAnswer(call -> events.add("chat:" + ChatColor.stripColor(call.getArgument(0)))).when(player)
				.sendMessage(any(String.class));
		staff = mock(Player.class);
		when(staff.getName()).thenReturn("Chief");
		when(staff.hasPermission(SetupSelections.PERMISSION)).thenReturn(true);
		doAnswer(call -> staffChat.add(ChatColor.stripColor(call.getArgument(0)))).when(staff)
				.sendMessage(any(String.class));
		plain = mock(Player.class);
		when(plain.getName()).thenReturn("Bystander");
		doAnswer(call -> plainChat.add(ChatColor.stripColor(call.getArgument(0)))).when(plain)
				.sendMessage(any(String.class));

		jails       = new JailRegistry();
		registry    = new DetainmentRegistry(mock(IRepository.class), jails);
		detainment  = mock(DetainmentService.class);
		jailService = mock(JailService.class);
		seized      = mock(SeizedInventoryService.class);
		pipeline    = mock(ReleasePipeline.class);
		doAnswer(call -> {
			events.add("release:" + call.getArgument(1));
			return "spawn";
		}).when(pipeline).releaseWithExit(any(), any());

		wanted = mock(WantedClearContract.class);
		// stateful stars: clearing them zeroes the level, so a fine computed AFTER the clear would be $0 (B1)
		int[] stars = {2};
		when(wanted.getWantedLevel(ID)).thenAnswer(call -> stars[0]);
		doAnswer(call -> {
			stars[0] = 0;
			return events.add("clear:" + call.getArgument(1));
		}).when(wanted).clearWanted(any(), any());

		costs = mock(DetainmentCostsContract.class);
		when(costs.computeSentenceSeconds(any(int.class))).thenReturn(300);
		when(costs.getSentenceMultiplier(any())).thenReturn(1.0);
		when(costs.getFineMultiplier(any())).thenReturn(1.0);
		when(costs.getFineMultiplier(ArrestOrigin.SURRENDERED)).thenReturn(0.5);
		when(costs.getBailMultiplier(any())).thenReturn(1.0);

		HeatLedger ledger = mock(HeatLedger.class);
		when(ledger.chaseCrimes(ID)).thenReturn(List.of());
		chase = mock(ChaseConfigLoader.class);
		sheet(ChargeSheetSettings.DEFAULT);

		economy = mock(DetainmentEconomyContract.class);
		wallet(1000.0);
		when(economy.tryCharge(any(), any(double.class))).thenReturn(DetainmentEconomyContract.ChargeResult.SUCCESS);

		messages = messages();
		intake   = new JailIntakeService(detainment, registry, jailService, jails, seized, wanted,
		                                 mock(PaperworkItemFactory.class), costs, mock(DetainmentSoundContract.class),
		                                 economy, chase, ledger, messages, pipeline,
		                                 () -> List.of(player, staff, plain));
	}

	@AfterEach
	void tearDown() {
		chat.close();
		bukkit.close();
	}

	private void sheet(ChargeSheetSettings sheet) {
		when(chase.get()).thenReturn(new ChaseConfig(ChaseConfig.DEFAULT.heat(), ChaseConfig.DEFAULT.evasion(),
		                                             ChaseConfig.DEFAULT.hud(), sheet));
	}

	private void wallet(double balance) {
		when(economy.getBalance(player)).thenReturn(balance);
	}

	private WantedMessages messages() throws IOException {
		Path file = tempDir.resolve("wanted_messages.yml");
		Files.writeString(file, "# fallbacks only\n", StandardCharsets.UTF_8);
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		fileManager.addFile(new FileHandler(plugin, file.toFile()), false);
		return new WantedMessages(fileManager);
	}

	private String line(WantedMessages.Key key, Map<String, String> values) {
		return ChatColor.stripColor(messages.format(key, values));
	}

	private Map<String, String> money(double amount) {
		return Map.of("money_symbol", Settings.getMoneySymbol(), "amount",
		              Settings.formatAmount(BigDecimal.valueOf(amount)));
	}

	private DetainedPlayer cuffedRow(ArrestOrigin origin, UUID captor) {
		DetainedPlayer row = new DetainedPlayer(ID, null, DetainmentState.HANDCUFFED);
		row.setOrigin(origin);
		row.setCaptor(captor);
		registry.getDetainedPlayers().put(ID, row);
		return row;
	}

	private ArrestedEvent arrested() {
		List<ArrestedEvent> arrests = fired.stream().filter(ArrestedEvent.class::isInstance)
		                                   .map(ArrestedEvent.class::cast).toList();
		assertEquals(1, arrests.size(), fired.toString());
		return arrests.get(0);
	}

	private void assertNoCellRelease() {
		verify(pipeline, times(1)).releaseWithExit(player, ReleaseReason.NO_CELL);
		verify(detainment, never()).release(any());
		verify(detainment, never()).jail(any(), any(int.class));
		verify(jailService, never()).detainPlayer(any(int.class), any());
		verify(seized, never()).snapshot(any());
	}

	// ------------------------------------------------------------------ the fine

	@Test
	@DisplayName("no jail: the sheet is charged from the wallet (2 stars, $700, wallet $1000), never more, and printed")
	void noJail_chargesTheSheet_fromTheWallet() {
		cuffedRow(null, null);

		assertFalse(intake.admit(player, false));

		verify(economy, times(1)).tryCharge(player, 700.0);
		assertTrue(events.contains("chat:" + line(WantedMessages.Key.SHEET_HEADER, Map.of())), events.toString());
		assertTrue(events.contains("chat:" + line(WantedMessages.Key.SHEET_TOTAL, money(700))), events.toString());
		assertTrue(events.contains("chat:" + line(WantedMessages.Key.SHEET_PAID, money(700))), events.toString());
		assertNoCellRelease();
	}

	@Test
	@DisplayName("the stars are cleared with cause ARREST exactly once")
	void noJail_clearsStarsWithArrestCause() {
		cuffedRow(null, null);

		intake.admit(player, false);

		verify(wanted, times(1)).clearWanted(ID, WantedCause.ARREST);
	}

	@Test
	@DisplayName("ArrestedEvent carries the row's origin and captor and the fine paid (surrender halves the sheet: $350)")
	void noJail_firesArrestedEvent_withOriginCaptorAndFine() {
		cuffedRow(ArrestOrigin.SURRENDERED, CAPTOR);

		intake.admit(player, false);

		ArrestedEvent event = arrested();
		assertEquals(ArrestOrigin.SURRENDERED, event.getOrigin());
		assertEquals(CAPTOR, event.getCaptor());
		assertEquals(350.0, event.getFinePaid());
		assertEquals(player, event.getPlayer());
		verify(economy).tryCharge(player, 350.0);
	}

	@Test
	@DisplayName("the release goes through the pipeline with NO_CELL, never straight to DetainmentService")
	void noJail_releasesThroughThePipeline_NO_CELL() {
		cuffedRow(null, null);

		intake.admit(player, false);

		assertNoCellRelease();
	}

	@Test
	@DisplayName("the title comes after the pipeline's release and the chat line names what was paid")
	void noJail_titleAfterRelease_andChatNamesThePaid() {
		cuffedRow(null, null);

		intake.admit(player, false);

		String title = "title:" + line(WantedMessages.Key.NO_CELL_TITLE, Map.of()) + "|" +
		               line(WantedMessages.Key.NO_CELL_SUBTITLE, Map.of());
		String paid  = "chat:" + line(WantedMessages.Key.NO_CELL_CHAT, money(700));
		assertTrue(events.contains(title), events.toString());
		assertTrue(events.contains(paid), events.toString());
		assertTrue(events.indexOf("release:" + ReleaseReason.NO_CELL) < events.indexOf(title), events.toString());
		assertTrue(events.indexOf("release:" + ReleaseReason.NO_CELL) < events.indexOf(paid), events.toString());
		assertTrue(paid.contains("700"), paid);
	}

	@Test
	@DisplayName("a broke player pays nothing and gets no extra time; the chat line is the no-fine one")
	void noJail_brokePlayer_paysNothing_noExtraTime() {
		DetainedPlayer row = cuffedRow(null, null);
		wallet(0.0);

		intake.admit(player, false);

		verify(economy, never()).tryCharge(any(), any(double.class));
		assertTrue(row.getFineExtraSeconds() == null || row.getFineExtraSeconds() == 0, "" + row.getFineExtraSeconds());
		assertTrue(events.contains("chat:" + line(WantedMessages.Key.NO_CELL_CHAT_NO_FINE, Map.of())), events.toString());
		assertEquals(0.0, arrested().getFinePaid());
		assertNoCellRelease();
	}

	@Test
	@DisplayName("a wallet that covers only part pays what it has; the unpaid rest is forgiven (D-05)")
	void noJail_partialWallet_forgivesTheRest() {
		DetainedPlayer row = cuffedRow(null, null);
		wallet(300.0);

		intake.admit(player, false);

		verify(economy).tryCharge(player, 300.0);
		assertTrue(row.getFineExtraSeconds() == null || row.getFineExtraSeconds() == 0, "" + row.getFineExtraSeconds());
		assertTrue(events.contains("chat:" + line(WantedMessages.Key.NO_CELL_CHAT, money(300))), events.toString());
		assertEquals(300.0, arrested().getFinePaid());
	}

	private boolean printedExtraLine(double unpaid, int seconds) {
		Map<String, String> values = new java.util.LinkedHashMap<>(money(unpaid));
		values.put("time", WantedMessages.duration(seconds));
		return events.contains("chat:" + line(WantedMessages.Key.SHEET_EXTRA, values));
	}

	@Test
	@DisplayName("a partial wallet (300 of 700) prints no Extra_Time line: the unpaid rest adds no time without a cell (B1)")
	void noJail_partialWallet_printsNoExtraTimeLine() {
		cuffedRow(null, null);
		wallet(300.0);

		intake.admit(player, false);

		assertFalse(printedExtraLine(400, 40), events.toString());
	}

	@Test
	@DisplayName("a broke wallet prints no Extra_Time line either (B1)")
	void noJail_brokeWallet_printsNoExtraTimeLine() {
		cuffedRow(null, null);
		wallet(0.0);

		intake.admit(player, false);

		assertFalse(printedExtraLine(700, 70), events.toString());
	}

	@Test
	@DisplayName("a disabled charge sheet charges nothing but still clears, fires and releases")
	void noJail_sheetDisabled_noCharge_stillReleases() {
		cuffedRow(null, null);
		sheet(new ChargeSheetSettings(false, 200, 250, 10000, 0.1, 600));

		intake.admit(player, false);

		verify(economy, never()).tryCharge(any(), any(double.class));
		verify(wanted).clearWanted(ID, WantedCause.ARREST);
		assertEquals(0.0, arrested().getFinePaid());
		assertNoCellRelease();
	}

	// ------------------------------------------------------------------ who is told

	@Test
	@DisplayName("one staff line to the online holder of the setup node only, and one console WARN")
	void noJail_staffLine_onlyToSetupHolders_once() {
		cuffedRow(null, null);

		try (RecordLogCapture capture = new RecordLogCapture(JailIntakeService.class)) {
			intake.admit(player, false);

			List<String> warns = capture.lines("No jail has a free cell for Runner");
			assertEquals(1, warns.size(), warns.toString());
		}
		assertEquals(List.of(line(WantedMessages.Key.NO_CELL_STAFF, Map.of("player", "Runner"))), staffChat);
		assertTrue(plainChat.isEmpty(), plainChat.toString());
	}

	@Test
	@DisplayName("the debug line NOCELL names the player, fine, stars, origin, death and the exit the pipeline reported")
	void noJail_logsTheNoCellLine() {
		cuffedRow(null, null);

		try (RecordLogCapture capture = new RecordLogCapture(JailIntakeService.class)) {
			intake.admit(player, false);

			List<String> lines = capture.lines("NOCELL");
			assertEquals(1, lines.size(), lines.toString());
			assertEquals("NOCELL Runner fine=700.0 stars=2 origin=CUFFED death=false exit=spawn", lines.get(0));
		}
	}

	// ------------------------------------------------------------------ which arrests are no-cell

	@Test
	@DisplayName("every jail at Max_Capacity is the same path as no jail")
	void allJailsFull_isNoCell() {
		jails.setJailLocation(1, new Location(null, 0, 0, 0), 1);
		jails.getJail(1).addPlayer(UUID.randomUUID());
		cuffedRow(null, null);

		assertFalse(intake.admit(player, false));

		verify(economy).tryCharge(player, 700.0);
		assertNoCellRelease();
	}

	@Test
	@DisplayName("a death-commit charges no sheet but still clears the stars, fires the event with fine 0 and takes no snapshot")
	void deathCommit_noSheet_butStarsClearAndEvent() {
		cuffedRow(null, null);

		assertFalse(intake.admit(player, true));

		verify(economy, never()).tryCharge(any(), any(double.class));
		verify(wanted).clearWanted(ID, WantedCause.ARREST);
		assertEquals(0.0, arrested().getFinePaid());
		assertFalse(events.contains("chat:" + line(WantedMessages.Key.SHEET_HEADER, Map.of())), events.toString());
		assertTrue(events.contains("chat:" + line(WantedMessages.Key.NO_CELL_CHAT_NO_FINE, Map.of())), events.toString());
		assertNoCellRelease();
	}

	@Test
	@DisplayName("an admin throw of a free player with no detained row still fines and releases; no row is written")
	void noJail_noDetainedRow_stillFinesAndReleases() {
		assertFalse(intake.admit(player, false));

		verify(economy).tryCharge(player, 700.0);
		assertNull(registry.getDetainedPlayers().get(ID));
		ArrestedEvent event = arrested();
		assertEquals(ArrestOrigin.CUFFED, event.getOrigin());
		assertNull(event.getCaptor());
		assertEquals(700.0, event.getFinePaid());
		assertNoCellRelease();
	}

	@Test
	@DisplayName("an offline player is skipped: no charge, no event, no release (guard)")
	void offlinePlayer_isSkipped() {
		when(player.isOnline()).thenReturn(false);

		assertFalse(intake.admit(player, false));

		verify(economy, never()).tryCharge(any(), any(double.class));
		verify(pipeline, never()).releaseWithExit(any(), any());
		assertTrue(fired.isEmpty());
	}

	// ------------------------------------------------------------------ shipped text

	private static YamlConfiguration yaml(String name) throws IOException {
		try (InputStream in = JailIntakeNoCellTest.class.getClassLoader().getResourceAsStream(name)) {
			assertNotNull(in, name);
			return YamlConfiguration.loadConfiguration(
					new StringReader(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
		}
	}

	@Test
	@DisplayName("wanted_messages.yml (en and es) ship No_Cell.* and Seized.Restore_Failed; the en text equals the code fallback")
	void shippedYamlCarriesTheNewSections() throws IOException {
		YamlConfiguration en = yaml("copsncrooks/wanted_messages.yml");
		YamlConfiguration es = yaml("copsncrooks/wanted_messages_es.yml");

		for (WantedMessages.Key key : List.of(WantedMessages.Key.NO_CELL_TITLE, WantedMessages.Key.NO_CELL_SUBTITLE,
		                                      WantedMessages.Key.NO_CELL_CHAT, WantedMessages.Key.NO_CELL_CHAT_NO_FINE,
		                                      WantedMessages.Key.NO_CELL_STAFF,
		                                      WantedMessages.Key.SEIZED_RESTORE_FAILED)) {
			assertEquals(key.fallback, en.getString(key.path), "en " + key.path);
			String spanish = es.getString(key.path);
			assertNotNull(spanish, "es " + key.path);
			assertFalse(spanish.isBlank(), "es " + key.path);
		}
	}
}
