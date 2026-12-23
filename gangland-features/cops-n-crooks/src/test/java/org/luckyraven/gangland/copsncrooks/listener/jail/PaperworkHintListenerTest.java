package org.luckyraven.gangland.copsncrooks.listener.jail;

import org.bukkit.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.testkit.PluginMocks;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-CR04-2: at intake the Paperwork is selected in the hotbar and a hint names its prices; a player who died cuffed
 * gets the same at his respawn, one tick later.
 */
@DisplayName("PaperworkHintListener - the Paperwork in hand with its prices")
class PaperworkHintListenerTest {

	private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b9");

	@TempDir
	Path tempDir;

	private BukkitStatics         bukkit;
	private BukkitScheduler       scheduler;
	private JavaPlugin            plugin;
	private DetainmentService     detainment;
	private PaperworkItemFactory  factory;
	private PaperworkView         view;
	private BailService           bail;
	private BribeService          bribe;
	private PaperworkHintListener listener;
	private Player                player;
	private PlayerInventory       inventory;

	@BeforeAll
	static void primeMoneySymbol() throws ReflectiveOperationException {
		Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		if (field.get(null) == null) field.set(null, "$");
	}

	@BeforeEach
	void setUp() throws IOException {
		bukkit    = BukkitStatics.install();
		scheduler = mock(BukkitScheduler.class);
		bukkit.statics().when(Bukkit::getScheduler).thenReturn(scheduler);
		plugin     = mock(JavaPlugin.class);
		detainment = mock(DetainmentService.class);
		factory    = mock(PaperworkItemFactory.class);
		view       = mock(PaperworkView.class);
		bail       = mock(BailService.class);
		bribe      = mock(BribeService.class);
		Path file = tempDir.resolve("jail_messages.yml");
		Files.writeString(file, "Jail:\n", StandardCharsets.UTF_8);
		JavaPlugin  filePlugin  = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(filePlugin);
		fileManager.addFile(new FileHandler(filePlugin, file.toFile()), false);
		listener = new PaperworkHintListener(plugin, detainment, factory, view, bail, bribe,
		                                     new JailMessages(fileManager));
		inventory = mock(PlayerInventory.class);
		player    = mock(Player.class);
		when(player.getUniqueId()).thenReturn(PLAYER_ID);
		when(player.getInventory()).thenReturn(inventory);
		when(view.hasCommissaryButton()).thenReturn(true);
		when(bail.computeCost(player)).thenReturn(500.0);
		when(bribe.computeJailBribeCost(player)).thenReturn(1200.0);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	/** Puts the Paperwork in a hotbar slot; every other slot holds something that is not Paperwork. */
	private void paperworkInSlot(int slot) {
		ItemStack paperwork = mock(ItemStack.class);
		when(factory.isPaperwork(paperwork)).thenReturn(true);
		for (int i = 0; i < 9; i++) {
			when(inventory.getItem(i)).thenReturn(i == slot ? paperwork : mock(ItemStack.class));
		}
	}

	private String onlyMessage() {
		ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
		verify(player, times(1)).sendMessage(sent.capture());
		return ChatColor.stripColor(sent.getValue());
	}

	@Test
	@DisplayName("arrested with the Paperwork in slot 3: slot 3 is selected and one hint line is sent")
	void arrested_paperworkInHotbar_selectedAndHinted() {
		paperworkInSlot(3);

		listener.onArrested(new ArrestedEvent(player));

		verify(inventory).setHeldItemSlot(3);
		String hint = onlyMessage();
		assertTrue(hint.contains("Paperwork"), hint);
		assertTrue(hint.contains("commissary"), "the commissary button is on: " + hint);
	}

	@Test
	@DisplayName("with the commissary button off the short hint is sent, without the commissary")
	void noCommissary_usesTheShortHint() {
		paperworkInSlot(0);
		when(view.hasCommissaryButton()).thenReturn(false);

		listener.onArrested(new ArrestedEvent(player));

		String hint = onlyMessage();
		assertTrue(hint.contains("Paperwork"), hint);
		assertFalse(hint.contains("commissary"), hint);
	}

	@Test
	@DisplayName("no Paperwork in slots 0-8 (a no-cell arrest): nothing is selected and nothing is said")
	void noPaperwork_noHint() {
		for (int i = 0; i < 9; i++) when(inventory.getItem(i)).thenReturn(mock(ItemStack.class));

		listener.onArrested(new ArrestedEvent(player));

		verify(inventory, never()).setHeldItemSlot(anyInt());
		verify(player, never()).sendMessage(anyString());
	}

	@Test
	@DisplayName("the hint names the bail and the bribe price, formatted as the Paperwork menu formats them")
	void hint_namesBailAndBribePrices() {
		paperworkInSlot(1);

		listener.onArrested(new ArrestedEvent(player));

		String hint = onlyMessage();
		assertTrue(hint.contains(PaperworkView.formatMoney(500.0)), hint);
		assertTrue(hint.contains(PaperworkView.formatMoney(1200.0)), hint);
		assertFalse(hint.contains("%"), "every placeholder is filled: " + hint);
	}

	@Test
	@DisplayName("a player dead at the arrest: nothing now; at the respawn, one tick later, the Paperwork is selected and the hint sent once")
	void deadAtArrest_hintAtRespawnNextTick() {
		when(player.isDead()).thenReturn(true);
		paperworkInSlot(2);

		listener.onArrested(new ArrestedEvent(player));

		verify(player, never()).sendMessage(anyString());
		verify(inventory, never()).setHeldItemSlot(anyInt());

		when(player.isDead()).thenReturn(false);
		when(detainment.isJailed(player)).thenReturn(true);
		listener.onRespawn(new PlayerRespawnEvent(player, mock(Location.class), false));

		verify(player, never()).sendMessage(anyString()); // nothing on the respawn tick itself
		ArgumentCaptor<Runnable> next = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTask(any(Plugin.class), next.capture());
		next.getValue().run();

		verify(inventory).setHeldItemSlot(2);
		onlyMessage();

		listener.onRespawn(new PlayerRespawnEvent(player, mock(Location.class), false));

		verify(scheduler, times(1)).runTask(any(Plugin.class), any(Runnable.class)); // pending was cleared
	}

	@Test
	@DisplayName("a pending player who is no longer jailed at the next tick gets no hint")
	void respawnNextTick_notJailedAnymore_noHint() {
		when(player.isDead()).thenReturn(true);
		paperworkInSlot(2);
		listener.onArrested(new ArrestedEvent(player));
		when(player.isDead()).thenReturn(false);
		when(detainment.isJailed(player)).thenReturn(false);

		listener.onRespawn(new PlayerRespawnEvent(player, mock(Location.class), false));
		ArgumentCaptor<Runnable> next = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTask(any(Plugin.class), next.capture());
		next.getValue().run();

		verify(player, never()).sendMessage(anyString());
		verify(inventory, never()).setHeldItemSlot(anyInt());
	}

	@Test
	@DisplayName("a pending player whose hotbar no longer holds the Paperwork at the next tick gets no hint and no slot change")
	void respawnNextTick_paperworkGone_noHint() {
		when(player.isDead()).thenReturn(true);
		paperworkInSlot(2);
		listener.onArrested(new ArrestedEvent(player));
		when(player.isDead()).thenReturn(false);
		when(detainment.isJailed(player)).thenReturn(true);
		for (int i = 0; i < 9; i++) when(inventory.getItem(i)).thenReturn(mock(ItemStack.class)); // death dropped it

		listener.onRespawn(new PlayerRespawnEvent(player, mock(Location.class), false));
		ArgumentCaptor<Runnable> next = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTask(any(Plugin.class), next.capture());
		next.getValue().run();

		verify(player, never()).sendMessage(anyString());
		verify(inventory, never()).setHeldItemSlot(anyInt());
	}

	@Test
	@DisplayName("quitting clears the pending mark: a later respawn schedules nothing")
	void quit_clearsPending() {
		when(player.isDead()).thenReturn(true);
		paperworkInSlot(2);
		listener.onArrested(new ArrestedEvent(player));

		listener.onQuit(new PlayerQuitEvent(player, "bye"));
		listener.onRespawn(new PlayerRespawnEvent(player, mock(Location.class), false));

		verify(scheduler, never()).runTask(any(Plugin.class), any(Runnable.class));
	}

	@Test
	@DisplayName("a respawn of a player who was never pending schedules nothing")
	void respawnOfAnyoneElse_nothing() {
		listener.onRespawn(new PlayerRespawnEvent(player, mock(Location.class), false));

		verify(scheduler, never()).runTask(any(Plugin.class), any(Runnable.class));
		verify(player, never()).sendMessage(anyString());
	}
}
