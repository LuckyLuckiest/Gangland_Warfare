package org.luckyraven.gangland.copsncrooks.listener.hunter;

import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.LastReported;
import org.luckyraven.gangland.copsncrooks.hunter.license.CaptureWindows;
import org.luckyraven.gangland.copsncrooks.hunter.license.Contracts;
import org.luckyraven.gangland.copsncrooks.hunter.license.HunterCompass;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.luckyraven.gangland.core.downed.PlayerUndownedEvent;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 C-99 / T-1157 (delta review 2, M1): {@link LicenseCompassListener}. Only the tagged contract compass points at
 * the target, so it must survive death (never dropped, given back on respawn) and a restart (stray tagged compasses of
 * a hunter with no contract are removed at join). Any other compass is never touched.
 */
@DisplayName("LicenseCompassListener (C-99, T-1157)")
class LicenseCompassListenerTest {

	private final UUID               hunterId  = UUID.randomUUID();
	private final Contracts          contracts = mock(Contracts.class);
	private final JavaPlugin         plugin    = mock(JavaPlugin.class);
	private final BukkitScheduler    scheduler = mock(BukkitScheduler.class);
	private final Player             hunter    = mock(Player.class);
	private final PlayerInventory    inventory = mock(PlayerInventory.class);
	private final World              world     = mock(World.class);
	private final ItemStack          tagged    = mock(ItemStack.class);
	private final ItemStack          plain     = mock(ItemStack.class);
	private final ItemStack          sword     = mock(ItemStack.class);
	private final Contracts.Contract contract  = new Contracts.Contract(hunterId, UUID.randomUUID(), 0L, 9_000_000L);
	private final CaptureWindows    windows   = mock(CaptureWindows.class);
	private LicenseCompassListener   listener;

	@BeforeEach
	void setUp() {
		when(hunter.getUniqueId()).thenReturn(hunterId);
		when(hunter.getInventory()).thenReturn(inventory);
		when(hunter.getWorld()).thenReturn(world);
		when(hunter.getLocation()).thenReturn(new Location(world, 0, 64, 0));
		when(inventory.addItem(any(ItemStack.class))).thenReturn(new HashMap<>());
		when(inventory.getContents()).thenReturn(new ItemStack[]{null, plain});
		when(contracts.all()).thenReturn(List.of());
		Server server = mock(Server.class);
		when(plugin.getServer()).thenReturn(server);
		when(server.getScheduler()).thenReturn(scheduler);

		HunterCompass.Items items = new HunterCompass.Items() {
			@Override
			public ItemStack create() {
				return tagged;
			}

			@Override
			public boolean isCompass(ItemStack item) {
				return item == tagged;
			}
		};
		HunterSettings.License settings = new HunterSettings.License(true, 5000, 7, 1800, 30, 5, 3, 0.25, 2500);
		HunterCompass compass = new HunterCompass(plugin, () -> settings, contracts, new LastReported(() -> 0L),
		                                          id -> hunter, mock(HunterMessages.class), items);
		listener = new LicenseCompassListener(plugin, contracts, compass, windows);
	}

	@AfterEach
	void clearDowned() {
		DownedPlayerRegistry.remove(hunterId);
	}

	private EntityDamageEvent damage(org.bukkit.entity.Entity entity, boolean cancelled) {
		EntityDamageEvent event = mock(EntityDamageEvent.class);
		when(event.getEntity()).thenReturn(entity);
		when(event.isCancelled()).thenReturn(cancelled);
		return event;
	}

	private PlayerDeathEvent death(boolean keepInventory, ItemStack... drops) {
		PlayerDeathEvent event = mock(PlayerDeathEvent.class);
		when(event.getEntity()).thenReturn(hunter);
		when(event.getKeepInventory()).thenReturn(keepInventory);
		when(event.getDrops()).thenReturn(new ArrayList<>(List.of(drops)));
		return event;
	}

	private PlayerRespawnEvent respawn() {
		PlayerRespawnEvent event = mock(PlayerRespawnEvent.class);
		when(event.getPlayer()).thenReturn(hunter);
		return event;
	}

	private PlayerJoinEvent join() {
		PlayerJoinEvent event = mock(PlayerJoinEvent.class);
		when(event.getPlayer()).thenReturn(hunter);
		return event;
	}

	@Test
	@DisplayName("death with a contract: the tagged compass is taken out of the drops, every other drop stays")
	void deathStripsTheTaggedCompass() {
		when(contracts.active(hunterId)).thenReturn(contract);
		PlayerDeathEvent event = death(false, tagged, sword, tagged);

		listener.onDeath(event);

		assertEquals(List.of(sword), event.getDrops());
	}

	@Test
	@DisplayName("death WITHOUT a contract: a stray tagged compass (left from before a restart) is not dropped either")
	void deathStripsAStrayTaggedCompass() {
		when(contracts.active(hunterId)).thenReturn(null);
		PlayerDeathEvent event = death(false, tagged, sword);

		listener.onDeath(event);

		assertEquals(List.of(sword), event.getDrops());
	}

	@Test
	@DisplayName("a player without a contract who dies drops his plain compasses untouched")
	void deathLeavesPlainCompasses() {
		when(contracts.active(hunterId)).thenReturn(null);
		PlayerDeathEvent event = death(false, plain, sword);

		listener.onDeath(event);

		assertEquals(List.of(plain, sword), event.getDrops());
	}

	@Test
	@DisplayName("respawn with a contract: one tick later he gets a fresh tagged compass")
	void respawnGivesTheCompassOneTickLater() {
		when(contracts.active(hunterId)).thenReturn(contract);
		when(hunter.isOnline()).thenReturn(true);

		listener.onRespawn(respawn());

		ArgumentCaptor<Runnable> later = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTaskLater(eq(plugin), later.capture(), eq(1L));
		verify(inventory, never()).addItem(any(ItemStack.class));
		later.getValue().run();
		verify(inventory, times(1)).addItem(tagged);
	}

	@Test
	@DisplayName("respawn without a contract: nothing is scheduled and nothing is given")
	void respawnWithoutContractGivesNothing() {
		when(contracts.active(hunterId)).thenReturn(null);

		listener.onRespawn(respawn());

		verify(scheduler, never()).runTaskLater(any(JavaPlugin.class), any(Runnable.class), anyLong());
		verify(inventory, never()).addItem(any(ItemStack.class));
	}

	@Test
	@DisplayName("keepInventory true: the compass stays in his inventory, so the respawn give adds no duplicate")
	void keepInventoryGivesNoDuplicate() {
		when(contracts.active(hunterId)).thenReturn(contract);
		when(hunter.isOnline()).thenReturn(true);
		when(inventory.getContents()).thenReturn(new ItemStack[]{tagged, plain});
		PlayerDeathEvent event = death(true);

		listener.onDeath(event);
		listener.onRespawn(respawn());

		assertTrue(event.getDrops().isEmpty());
		ArgumentCaptor<Runnable> later = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTaskLater(eq(plugin), later.capture(), eq(1L));
		later.getValue().run();
		verify(inventory, never()).addItem(any(ItemStack.class));
		verify(inventory, never()).setItem(anyInt(), any());
	}

	@Test
	@DisplayName("join with NO contract: a tagged compass saved in the player file is removed")
	void joinRemovesAStrayTaggedCompass() {
		when(contracts.active(hunterId)).thenReturn(null);
		when(inventory.getContents()).thenReturn(new ItemStack[]{tagged, plain});

		listener.onJoin(join());

		verify(inventory).setItem(0, null);
		verify(inventory, never()).setItem(eq(1), any());
	}

	@Test
	@DisplayName("join with a contract: his tagged compass stays")
	void joinKeepsTheCompassOfALiveContract() {
		when(contracts.active(hunterId)).thenReturn(contract);
		when(inventory.getContents()).thenReturn(new ItemStack[]{tagged, plain});

		listener.onJoin(join());

		verify(inventory, never()).setItem(anyInt(), any());
	}

	@Test
	@DisplayName("join: a plain or player-made lodestone compass is never removed")
	void joinNeverRemovesAPlainCompass() {
		when(contracts.active(hunterId)).thenReturn(null);
		when(inventory.getContents()).thenReturn(new ItemStack[]{plain, sword});

		listener.onJoin(join());

		verify(inventory, never()).setItem(anyInt(), any());
	}

	@Test
	@DisplayName("C-100 B1: a damage event of a downed player takes only the tagged compass out of his inventory")
	void downedDamageRemovesTheTaggedCompass() {
		DownedPlayerRegistry.add(hunterId);
		when(inventory.getContents()).thenReturn(new ItemStack[]{tagged, plain, sword});

		listener.onDamage(damage(hunter, false));

		verify(inventory).setItem(0, null);
		verify(inventory, never()).setItem(eq(1), any());
		verify(inventory, never()).setItem(eq(2), any());
	}

	@Test
	@DisplayName("C-100 B1: the core cancels the lethal hit, and a cancelled event still counts")
	void cancelledDownedDamageStillCounts() {
		DownedPlayerRegistry.add(hunterId);
		when(inventory.getContents()).thenReturn(new ItemStack[]{tagged, plain});

		listener.onDamage(damage(hunter, true));

		verify(inventory).setItem(0, null);
	}

	@Test
	@DisplayName("C-100 B1: a damage event of a player who is not downed touches nothing")
	void notDownedDamageIsUntouched() {
		when(inventory.getContents()).thenReturn(new ItemStack[]{tagged, plain});

		listener.onDamage(damage(hunter, false));

		verify(inventory, never()).setItem(anyInt(), any());
	}

	@Test
	@DisplayName("C-100 B1: a damage event of a non-player entity is ignored")
	void nonPlayerDamageIsIgnored() {
		DownedPlayerRegistry.add(hunterId);
		org.bukkit.entity.Entity zombie = mock(org.bukkit.entity.Entity.class);

		listener.onDamage(damage(zombie, false));

		verify(inventory, never()).setItem(anyInt(), any());
	}

	@Test
	@DisplayName("T-1160 (m1): downed again in the tick he stood up - the delayed give adds no compass")
	void delayedGiveSkipsADownedHunter() {
		when(contracts.active(hunterId)).thenReturn(contract);
		when(hunter.isOnline()).thenReturn(true);

		listener.onUndowned(new PlayerUndownedEvent(hunter));

		ArgumentCaptor<Runnable> later = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTaskLater(eq(plugin), later.capture(), eq(1L));
		DownedPlayerRegistry.add(hunterId);
		later.getValue().run();
		verify(inventory, never()).addItem(any(ItemStack.class));
	}

	@Test
	@DisplayName("T-1161 (m2): a downed mark with an open capture window keeps the compass")
	void openCaptureWindowKeepsTheCompass() {
		DownedPlayerRegistry.add(hunterId);
		when(windows.isOpen(hunterId)).thenReturn(true);
		when(inventory.getContents()).thenReturn(new ItemStack[]{tagged, plain});

		listener.onDamage(damage(hunter, false));

		verify(inventory, never()).setItem(anyInt(), any());
	}

	@Test
	@DisplayName("T-1161 (m2): a downed mark with no capture window still removes the compass")
	void noCaptureWindowRemovesTheCompass() {
		DownedPlayerRegistry.add(hunterId);
		when(windows.isOpen(hunterId)).thenReturn(false);
		when(inventory.getContents()).thenReturn(new ItemStack[]{tagged, plain});

		listener.onDamage(damage(hunter, false));

		verify(inventory).setItem(0, null);
	}

	@Test
	@DisplayName("m4: the damage handler listens at MONITOR and does not ignore cancelled events")
	void damageHandlerAnnotationIsPinned() throws NoSuchMethodException {
		EventHandler handler = LicenseCompassListener.class.getMethod("onDamage", EntityDamageEvent.class)
		                                                   .getAnnotation(EventHandler.class);

		assertEquals(EventPriority.MONITOR, handler.priority());
		assertFalse(handler.ignoreCancelled());
	}

	@Test
	@DisplayName("C-100 B1: a later hit while still downed is idempotent (plain compass stays)")
	void secondDownedHitIsIdempotent() {
		DownedPlayerRegistry.add(hunterId);
		when(inventory.getContents()).thenReturn(new ItemStack[]{null, plain});

		listener.onDamage(damage(hunter, false));

		verify(inventory, never()).setItem(anyInt(), any());
	}

	@Test
	@DisplayName("C-100 B1: standing up with a contract gives one compass one tick later")
	void undownedWithContractGivesTheCompass() {
		when(contracts.active(hunterId)).thenReturn(contract);
		when(hunter.isOnline()).thenReturn(true);

		listener.onUndowned(new PlayerUndownedEvent(hunter));

		ArgumentCaptor<Runnable> later = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTaskLater(eq(plugin), later.capture(), eq(1L));
		later.getValue().run();
		verify(inventory, times(1)).addItem(tagged);
	}

	@Test
	@DisplayName("C-100 B1: standing up without a contract gives nothing")
	void undownedWithoutContractGivesNothing() {
		when(contracts.active(hunterId)).thenReturn(null);

		listener.onUndowned(new PlayerUndownedEvent(hunter));

		verify(scheduler, never()).runTaskLater(any(JavaPlugin.class), any(Runnable.class), anyLong());
		verify(inventory, never()).addItem(any(ItemStack.class));
	}

	@Test
	@DisplayName("C-100 B1: keepInventory (compass still carried) - standing up adds no duplicate")
	void undownedWithCompassStillThereAddsNoDuplicate() {
		when(contracts.active(hunterId)).thenReturn(contract);
		when(hunter.isOnline()).thenReturn(true);
		when(inventory.getContents()).thenReturn(new ItemStack[]{tagged, plain});

		listener.onUndowned(new PlayerUndownedEvent(hunter));

		ArgumentCaptor<Runnable> later = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTaskLater(eq(plugin), later.capture(), eq(1L));
		later.getValue().run();
		verify(inventory, never()).addItem(any(ItemStack.class));
	}

	@Test
	@DisplayName("m1: respawn - the contract ends between the event and the 1-tick task, so nothing is given")
	void respawnContractEndedBeforeTheTaskGivesNothing() {
		when(contracts.active(hunterId)).thenReturn(contract);
		when(hunter.isOnline()).thenReturn(true);

		listener.onRespawn(respawn());
		when(contracts.active(hunterId)).thenReturn(null);

		ArgumentCaptor<Runnable> later = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTaskLater(eq(plugin), later.capture(), eq(1L));
		later.getValue().run();
		verify(inventory, never()).addItem(any(ItemStack.class));
	}

	@Test
	@DisplayName("m1: respawn - the player went offline before the 1-tick task, so nothing is given")
	void respawnOfflineBeforeTheTaskGivesNothing() {
		when(contracts.active(hunterId)).thenReturn(contract);
		when(hunter.isOnline()).thenReturn(false);

		listener.onRespawn(respawn());

		ArgumentCaptor<Runnable> later = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTaskLater(eq(plugin), later.capture(), eq(1L));
		later.getValue().run();
		verify(inventory, never()).addItem(any(ItemStack.class));
	}

	@Test
	@DisplayName("m1: the 1-tick task still gives when he is online and the contract is live")
	void respawnTaskStillGivesWhenLive() {
		when(contracts.active(hunterId)).thenReturn(contract);
		when(hunter.isOnline()).thenReturn(true);

		listener.onRespawn(respawn());

		ArgumentCaptor<Runnable> later = ArgumentCaptor.forClass(Runnable.class);
		verify(scheduler).runTaskLater(eq(plugin), later.capture(), eq(1L));
		later.getValue().run();
		verify(inventory, times(1)).addItem(tagged);
	}
}
