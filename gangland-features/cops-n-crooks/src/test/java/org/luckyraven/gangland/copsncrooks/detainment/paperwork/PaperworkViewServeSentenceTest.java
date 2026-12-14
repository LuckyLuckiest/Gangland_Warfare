package org.luckyraven.gangland.copsncrooks.detainment.paperwork;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.detainment.sentence.SentenceService;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** P-CR04-3 (D-06): the Serve Sentence button explains the running clock and confirms in chat; it stays. */
@DisplayName("PaperworkView - the Serve Sentence button explains")
class PaperworkViewServeSentenceTest {

	private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a7");

	@TempDir
	Path tempDir;

	private PaperworkView   view;
	private SentenceService sentenceService;
	private AtomicBoolean   hasQuarry;
	private Player          player;

	@BeforeAll
	static void primeMoneySymbol() throws ReflectiveOperationException {
		Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		if (field.get(null) == null) field.set(null, "$");
	}

	@BeforeEach
	void setUp() throws IOException {
		sentenceService = mock(SentenceService.class);
		view = new PaperworkView(mock(JavaPlugin.class), mock(InventoryService.class), mock(DetainmentRegistry.class),
		                         mock(DetainmentCostsContract.class), mock(DetainmentEconomyContract.class),
		                         mock(BailService.class), mock(BribeService.class), sentenceService,
		                         mock(MoneyIconProvider.class), mock(DetainmentMessageContract.class),
		                         mock(WantedMessages.class));
		Path file = tempDir.resolve("jail_messages.yml");
		Files.writeString(file, "Jail:\n", StandardCharsets.UTF_8);
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		fileManager.addFile(new FileHandler(plugin, file.toFile()), false);
		hasQuarry = new AtomicBoolean(false);
		view.setJailMessages(new JailMessages(fileManager));
		view.setHasQuarry(id -> hasQuarry.get());
		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(PLAYER_ID);
	}

	private String lore(long remainingSec) {
		List<String> lines = view.sentenceLore(PLAYER_ID, remainingSec);
		return ChatColor.stripColor(String.join("\n", lines));
	}

	@Test
	@DisplayName("the lore says the sentence is already running with the time left, and that offline time counts")
	void lore_explainsRunningClock_andOffline() {
		String lore = lore(90);

		assertTrue(lore.contains("already running"), lore);
		assertTrue(lore.contains("1m 30s"), "the time left: " + lore);
		assertTrue(lore.contains("offline"), lore);
		assertFalse(lore.contains("Click to confirm"), "the old lore is gone: " + lore);
		assertFalse(lore.contains("%time%"), lore);
	}

	@Test
	@DisplayName("the quarry line shows only when the player's jail has a quarry volume")
	void quarryLine_onlyWithAQuarryVolume() {
		hasQuarry.set(true);
		assertTrue(lore(90).contains("quarry"), "with a quarry volume");

		hasQuarry.set(false);
		assertFalse(lore(90).contains("quarry"), "without one");
	}

	@Test
	@DisplayName("click closes the menu and tells him the time left in chat")
	void click_closesAndConfirms() {
		when(sentenceService.getRemainingSeconds(player)).thenReturn(75L);

		view.confirmServe(player);

		verify(player).closeInventory();
		ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
		verify(player).sendMessage(sent.capture());
		String text = ChatColor.stripColor(sent.getValue());
		assertTrue(text.contains("1m 15s"), text);
		assertTrue(text.contains("offline"), text);
	}

	/**
	 * The menu has no render harness in this module (PAPER-1 opens it live), so the button wiring of {@code open()} is
	 * pinned on the source: the Serve Sentence lore comes from {@code sentenceLore} and a click runs {@code confirmServe}.
	 */
	@Test
	@DisplayName("open() builds the Serve Sentence lore with sentenceLore and runs confirmServe on a click")
	void open_wiresTheServeButtonToTheHelpers() throws IOException {
		String source = Files.readString(Path.of(
				"src/main/java/org/luckyraven/gangland/copsncrooks/detainment/paperwork/PaperworkView.java"));

		assertTrue(source.contains("sentenceLore(player.getUniqueId(), remainingSec)"), "the lore helper is used in open()");
		assertTrue(source.contains("confirmServe(ctx.player())"), "the click runs the confirm helper");
	}
}
