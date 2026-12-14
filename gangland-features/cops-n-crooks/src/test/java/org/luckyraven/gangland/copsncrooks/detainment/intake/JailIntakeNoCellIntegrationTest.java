package org.luckyraven.gangland.copsncrooks.detainment.intake;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.combo.KillCombo;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseExitContract;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.detainment.wanted.WantedClearContract;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.listener.jail.PaperworkHintListener;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChargeSheetSettings;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfig;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfigLoader;
import org.luckyraven.gangland.copsncrooks.wanted.heat.HeatLedger;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.luckyraven.keystone.util.ChatUtil;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 post-merge gate item 3 (NOCELL-1): one no-cell arrest through the REAL {@link ReleasePipeline} and the REAL
 * {@link PaperworkHintListener} on the same {@link ArrestedEvent}. The release title comes first, the No_Cell title
 * last, and the way-out hint says nothing: the player is released, not booked, so there is no bail or bribe to name.
 */
@DisplayName("No-cell arrest through the real pipeline and the Paperwork hint - title order, no hint")
class JailIntakeNoCellIntegrationTest {

	private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-00000000c233");
	private static final String HINT = "HINT";

	@TempDir
	Path tempDir;

	private final List<String> events = new ArrayList<>();

	private BukkitStatics           bukkit;
	private MockedStatic<ChatUtil>  chat;
	private Player                  player;
	private PlayerInventory         inventory;
	private ItemStack               paperworkStack;
	private PaperworkItemFactory    paperwork;
	private PaperworkHintListener   hint;
	private JailIntakeService       intake;
	private JailMessages            jailMessages;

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
		// the real arrest event reaches the real hint listener, as Bukkit would deliver it
		doAnswer(call -> {
			Event event = call.getArgument(0);
			events.add("event:" + event.getClass().getSimpleName());
			if (event instanceof ArrestedEvent arrested) hint.onArrested(arrested);
			return null;
		}).when(bukkit.pluginManager()).callEvent(any());

		chat = mockStatic(ChatUtil.class, call -> {
			if (call.getMethod().getName().equals("sendTitle")) {
				events.add("title:" + ChatColor.stripColor(String.valueOf((Object) call.getArgument(1))));
				return null;
			}
			return call.callRealMethod();
		});

		// a stateful hotbar: the pipeline's strip really empties the slot the hint would read
		paperworkStack = mock(ItemStack.class);
		ItemStack[] slots = new ItemStack[36];
		slots[0]  = paperworkStack;
		inventory = mock(PlayerInventory.class);
		when(inventory.getContents()).thenReturn(slots);
		when(inventory.getItem(anyInt())).thenAnswer(call -> slots[call.<Integer>getArgument(0)]);
		doAnswer(call -> {
			slots[call.<Integer>getArgument(0)] = call.getArgument(1);
			events.add("strip");
			return null;
		}).when(inventory).setItem(anyInt(), any());

		player = mock(Player.class);
		when(player.isOnline()).thenReturn(true);
		when(player.isDead()).thenReturn(false);
		when(player.getUniqueId()).thenReturn(ID);
		when(player.getName()).thenReturn("Runner");
		when(player.getInventory()).thenReturn(inventory);
		World world = mock(World.class);
		when(world.getSpawnLocation()).thenReturn(mock(Location.class));
		when(player.getWorld()).thenReturn(world);

		paperwork = mock(PaperworkItemFactory.class);
		when(paperwork.isPaperwork(paperworkStack)).thenReturn(true);

		jailMessages = mock(JailMessages.class);
		when(jailMessages.format(any(JailMessages.Key.class), any())).thenReturn(HINT);
		PaperworkView view = mock(PaperworkView.class);
		hint = new PaperworkHintListener(mock(JavaPlugin.class), mock(DetainmentService.class), paperwork, view,
		                                 mock(BailService.class), mock(BribeService.class), jailMessages);

		DetainmentRegistry registry   = new DetainmentRegistry(mock(IRepository.class), new JailRegistry());
		DetainmentService  detainment = mock(DetainmentService.class);
		doAnswer(call -> events.add("released")).when(detainment).release(any());
		ReleasePipeline pipeline = new ReleasePipeline(detainment, registry, mock(SeizedInventoryService.class),
		                                               mock(TransitService.class), paperwork,
		                                               mock(ReleaseExitContract.class), mock(KillCombo.class),
		                                               messages());

		WantedClearContract wanted = mock(WantedClearContract.class);
		int[]               stars  = {2};
		when(wanted.getWantedLevel(ID)).thenAnswer(call -> stars[0]);
		doAnswer(call -> {
			stars[0] = 0;
			return events.add("clear");
		}).when(wanted).clearWanted(any(), any());

		DetainmentCostsContract costs = mock(DetainmentCostsContract.class);
		when(costs.getFineMultiplier(any())).thenReturn(1.0);
		when(costs.getSentenceMultiplier(any())).thenReturn(1.0);
		ChaseConfigLoader chase = mock(ChaseConfigLoader.class);
		when(chase.get()).thenReturn(new ChaseConfig(ChaseConfig.DEFAULT.heat(), ChaseConfig.DEFAULT.evasion(),
		                                             ChaseConfig.DEFAULT.hud(), ChargeSheetSettings.DEFAULT));
		DetainmentEconomyContract economy = mock(DetainmentEconomyContract.class);
		when(economy.getBalance(player)).thenReturn(1000.0);
		when(economy.tryCharge(any(), any(double.class))).thenReturn(DetainmentEconomyContract.ChargeResult.SUCCESS);
		HeatLedger ledger = mock(HeatLedger.class);
		when(ledger.chaseCrimes(ID)).thenReturn(List.of());

		intake = new JailIntakeService(detainment, registry, mock(JailService.class), new JailRegistry(),
		                               mock(SeizedInventoryService.class), wanted, paperwork, costs,
		                               mock(DetainmentSoundContract.class), economy, chase, ledger, messages(),
		                               pipeline, () -> List.of(player));
	}

	@AfterEach
	void tearDown() {
		chat.close();
		bukkit.close();
	}

	private WantedMessages messages() throws IOException {
		Path file = tempDir.resolve("wanted_messages.yml");
		Files.writeString(file, "# fallbacks only\n", StandardCharsets.UTF_8);
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		fileManager.addFile(new FileHandler(plugin, file.toFile()), false);
		return new WantedMessages(fileManager);
	}

	@Test
	@DisplayName("the arrest releases the player: the released title precedes the No_Cell title")
	void releasedTitle_thenNoCellTitle() {
		intake.admit(player, false);

		int released = events.indexOf("released");
		int noCell   = indexOfTitle();
		assertTrue(released >= 0, events.toString());
		assertTrue(noCell > released, events.toString());
	}

	@Test
	@DisplayName("a player still holding Paperwork at the arrest gets no Paperwork hint: he is released, not booked")
	void noHint_whenNoCellArrest() {
		intake.admit(player, false);

		verify(player, never()).sendMessage(eq(HINT));
		verify(inventory, never()).setHeldItemSlot(anyInt());
		verify(jailMessages, never()).format(any(JailMessages.Key.class), any());
	}

	@Test
	@DisplayName("the arrest event still fires once, with the no-cell release already done (pipeline before the event)")
	void arrestEvent_firesAfterRelease() {
		intake.admit(player, false);

		assertEquals(1, events.stream().filter(e -> e.equals("event:ArrestedEvent")).count(), events.toString());
		assertTrue(events.indexOf("released") < events.indexOf("event:ArrestedEvent"), events.toString());
	}

	private int indexOfTitle() {
		for (int i = 0; i < events.size(); i++) {
			if (events.get(i).startsWith("title:")) return i;
		}
		return -1;
	}
}
