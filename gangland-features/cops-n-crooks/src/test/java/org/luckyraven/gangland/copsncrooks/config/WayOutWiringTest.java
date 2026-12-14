package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.gangland.copsncrooks.detainment.breakfree.BreakFreeService;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.MoneyIconProvider;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.sentence.SentenceService;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.luckyraven.keystone.util.ActionBarManager;
import org.luckyraven.keystone.util.ChatUtil;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 way out: the {@code sentenceService} and {@code paperworkView} beans are wired with the cuffed countdown, the
 * break-free yield and the quarry lookup. An unwired bean passes every unit test of the lane and is dead live, so the
 * bean methods themselves are pinned here (same pattern as {@code BailServiceWiringTest}).
 */
@DisplayName("CopsNCrooksModuleConfig - the way-out wiring of sentenceService and paperworkView")
class WayOutWiringTest {

	private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000c6");
	private static final int  JAIL_ID   = 7;

	@TempDir
	Path tempDir;

	private BukkitStatics                  bukkit;
	private MockedStatic<ActionBarManager> actionBar;
	private MockedStatic<ChatUtil>         chat;
	private CopsNCrooksModuleConfig        config;
	private DetainmentRegistry             registry;
	private DetainmentService              detainment;
	private TransitService                 transit;
	private BreakFreeService               breakFree;
	private JailMessages                   jailMessages;
	private Player                        player;

	@BeforeAll
	static void primeMoneySymbol() throws ReflectiveOperationException {
		Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		if (field.get(null) == null) field.set(null, "$");
	}

	@BeforeEach
	void setUp() throws IOException {
		bukkit    = BukkitStatics.install();
		actionBar = mockStatic(ActionBarManager.class);
		chat      = mockStatic(ChatUtil.class);
		config    = new CopsNCrooksModuleConfig(mock(JavaPlugin.class), new DependencyContainer());
		registry  = new DetainmentRegistry(new FakeRepository<>(), new JailRegistry());
		detainment = mock(DetainmentService.class);
		transit    = mock(TransitService.class);
		breakFree  = mock(BreakFreeService.class);

		Path file = tempDir.resolve("jail_messages.yml");
		Files.writeString(file, "Jail:\n", StandardCharsets.UTF_8);
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		fileManager.addFile(new FileHandler(plugin, file.toFile()), false);
		jailMessages = new JailMessages(fileManager);

		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(PLAYER_ID);
		when(player.isOnline()).thenReturn(true);
		when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
		registry.setState(PLAYER_ID, DetainmentState.HANDCUFFED);
		when(detainment.isHandcuffed(player)).thenReturn(true);
	}

	@AfterEach
	void tearDown() {
		chat.close();
		actionBar.close();
		bukkit.close();
	}

	private SentenceService sentenceBean() {
		return config.sentenceService(registry, detainment, mock(ReleasePipeline.class),
		                              mock(DetainmentMessageContract.class), mock(DetainmentSoundContract.class),
		                              transit, breakFree, jailMessages);
	}

	private String lastBar() {
		ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), text.capture(), eq(25L)), times(1));
		return ChatColor.stripColor(text.getValue());
	}

	@Test
	@DisplayName("sentenceService: a cuffed player with a transit timer of 9 s is shown the countdown by the bean's tick")
	void sentenceServiceWiresTheCountdown() {
		when(transit.timerSecondsLeft(PLAYER_ID)).thenReturn(OptionalLong.of(9));
		when(breakFree.isAttempting(PLAYER_ID)).thenReturn(false);

		sentenceBean().tick(player);

		assertTrue(lastBar().contains("jail in 9s"), "the countdown text");
	}

	@Test
	@DisplayName("sentenceService: a player mid break-free attempt is sent no countdown (the progress bar owns the slot)")
	void sentenceServiceYieldsToBreakFree() {
		when(transit.timerSecondsLeft(PLAYER_ID)).thenReturn(OptionalLong.of(9));
		when(breakFree.isAttempting(PLAYER_ID)).thenReturn(true);

		sentenceBean().tick(player);

		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), any(), anyLong()), never());
	}

	@Test
	@DisplayName("sentenceService: the same line is installed on DetainmentService, with the countdown, the escort wording and null while attempting")
	@SuppressWarnings("unchecked")
	void detainmentGetsTheSameLine() {
		sentenceBean();

		ArgumentCaptor<Function<Player, String>> line = ArgumentCaptor.forClass(Function.class);
		verify(detainment).setCuffedLine(line.capture());
		Function<Player, String> wired = line.getValue();

		when(transit.timerSecondsLeft(PLAYER_ID)).thenReturn(OptionalLong.of(9));
		when(breakFree.isAttempting(PLAYER_ID)).thenReturn(false);
		assertTrue(ChatColor.stripColor(wired.apply(player)).contains("jail in 9s"), "countdown");

		when(transit.timerSecondsLeft(PLAYER_ID)).thenReturn(OptionalLong.empty());
		assertTrue(ChatColor.stripColor(wired.apply(player)).contains("being taken in"), "escorted, no timer");

		when(breakFree.isAttempting(PLAYER_ID)).thenReturn(true);
		assertNull(wired.apply(player), "mid break-free the line yields");
	}

	@Test
	@DisplayName("paperworkView: the Serve Sentence lore is the explaining one, and names the quarry only when the jail has that volume")
	void paperworkViewWiresServeLore() {
		DetainedPlayer jailed = new DetainedPlayer(PLAYER_ID, JAIL_ID, DetainmentState.JAILED);
		registry.getDetainedPlayers().put(PLAYER_ID, jailed);
		JailVolumes volumes = mock(JailVolumes.class);
		PaperworkView view = config.paperworkView(mock(InventoryService.class), registry,
		                                          mock(DetainmentCostsContract.class),
		                                          mock(DetainmentEconomyContract.class), mock(BailService.class),
		                                          mock(BribeService.class), mock(SentenceService.class),
		                                          mock(MoneyIconProvider.class), mock(DetainmentMessageContract.class),
		                                          mock(WantedMessages.class), jailMessages, volumes);
		assertNotNull(view);

		when(volumes.list(JAIL_ID)).thenReturn(List.of(JailVolumes.Part.QUARRY));
		String withQuarry = ChatColor.stripColor(String.join("\n", view.sentenceLore(PLAYER_ID, 90)));
		assertTrue(withQuarry.contains("already running"), withQuarry);
		assertTrue(withQuarry.contains("quarry"), withQuarry);

		when(volumes.list(JAIL_ID)).thenReturn(List.of());
		String without = ChatColor.stripColor(String.join("\n", view.sentenceLore(PLAYER_ID, 90)));
		assertTrue(without.contains("already running"), without);
		assertTrue(!without.contains("quarry"), without);
	}
}
