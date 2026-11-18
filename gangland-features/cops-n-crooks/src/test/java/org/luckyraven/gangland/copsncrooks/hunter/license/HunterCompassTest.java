package org.luckyraven.gangland.copsncrooks.hunter.license;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.LastReported;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 P-LIC-3 and the compass end of P-LIC-6 (lane licence): {@link HunterCompass}. The compass points at the
 * target's LastReported spot, refreshed every Compass_Update_Seconds, NEVER at his live position; it is given on take
 * and removed when the contract ends.
 */
@DisplayName("HunterCompass (P-LIC-3)")
class HunterCompassTest {

	private final AtomicLong         now       = new AtomicLong(1_000_000L);
	private final World              world     = mock(World.class);
	private final LastReported       reported  = new LastReported(now::get);
	private final Contracts          contracts = mock(Contracts.class);
	private final HunterMessages     messages  = mock(HunterMessages.class);
	private final JavaPlugin         plugin    = mock(JavaPlugin.class);
	private final BukkitScheduler    scheduler = mock(BukkitScheduler.class);
	private final BukkitTask         task      = mock(BukkitTask.class);
	private final Map<UUID, Player>  onlineMap = new HashMap<>();
	private final PlayerInventory    inventory = mock(PlayerInventory.class);
	private final ItemStack          compass   = mock(ItemStack.class);
	private final ItemStack          other     = mock(ItemStack.class);
	private final CompassMeta        meta      = mock(CompassMeta.class);
	private final HunterCompass.Items items    = new HunterCompass.Items() {
		@Override
		public ItemStack create() {
			return compass;
		}

		@Override
		public boolean isCompass(ItemStack item) {
			return item == compass;
		}
	};
	private final Player             hunter    = mock(Player.class);
	private final Player             target    = mock(Player.class);
	private final UUID               hunterId  = UUID.randomUUID();
	private final UUID               targetId  = UUID.randomUUID();
	private final Contracts.Contract contract  = new Contracts.Contract(hunterId, targetId, 1_000_000L, 9_000_000L);
	private HunterCompass            hunterCompass;
	private MockedStatic<Bukkit>     bukkit;

	@BeforeEach
	void setUp() {
		// Location.isWorldLoaded() asks Bukkit.getWorld(uid): the loaded test world is found, anything else is unloaded
		UUID worldId = UUID.randomUUID();
		when(world.getUID()).thenReturn(worldId);
		bukkit = mockStatic(Bukkit.class);
		bukkit.when(() -> Bukkit.getWorld(worldId)).thenReturn(world);
		when(hunter.getUniqueId()).thenReturn(hunterId);
		when(hunter.getInventory()).thenReturn(inventory);
		when(hunter.getWorld()).thenReturn(world);
		when(hunter.getLocation()).thenReturn(new Location(world, 0, 64, 0));
		when(target.getUniqueId()).thenReturn(targetId);
		when(target.getLocation()).thenReturn(new Location(world, 5000, 64, 5000));
		when(inventory.getContents()).thenReturn(new ItemStack[]{null, other});
		onlineMap.put(hunterId, hunter);
		onlineMap.put(targetId, target);

		Server server = mock(Server.class);
		when(plugin.getServer()).thenReturn(server);
		when(server.getScheduler()).thenReturn(scheduler);
		when(scheduler.runTaskTimer(any(JavaPlugin.class), any(Runnable.class), anyLong(), anyLong())).thenReturn(task);
		when(contracts.all()).thenReturn(List.of(contract));
		when(messages.format(any(HunterMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, HunterMessages.Key.class).name());

		HunterSettings.License settings = new HunterSettings.License(true, 5000, 7, 1800, 30, 5, 3, 0.25, 2500);
		hunterCompass = new HunterCompass(plugin, () -> settings, contracts, reported, onlineMap::get, messages, items);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	/** A reported spot whose world was unloaded since: getWorld() throws like Spigot 1.16.5, isWorldLoaded() is false. */
	private static final class UnloadedSpot extends Location {

		UnloadedSpot() {
			super(null, 1, 64, 1);
		}

		@Override
		public World getWorld() {
			throw new IllegalArgumentException("World unloaded");
		}

		@Override
		public boolean isWorldLoaded() {
			return false;
		}
	}

	/** The hunter carries the tagged compass item (C-95: the target lives on the item, not on the player). */
	private void carryCompass() {
		when(inventory.getContents()).thenReturn(new ItemStack[]{null, other, compass});
		when(compass.getItemMeta()).thenReturn(meta);
	}

	private Location lastCompassTarget() {
		ArgumentCaptor<Location> captor = ArgumentCaptor.forClass(Location.class);
		verify(meta, org.mockito.Mockito.atLeastOnce()).setLodestone(captor.capture());
		return captor.getValue();
	}

	@Test
	@DisplayName("the compass points at the last REPORTED spot; the live position of a target who moved is never read")
	void pointsAtLastReportedNotLive() {
		carryCompass();
		reported.report(targetId, new Location(world, 10, 64, 20));

		hunterCompass.tick();

		Location pointed = lastCompassTarget();
		assertEquals(10, pointed.getX());
		assertEquals(20, pointed.getZ());

		// he runs 200 blocks and commits no crime: nothing reported, so the compass stays where it was
		hunterCompass.tick();
		pointed = lastCompassTarget();
		assertEquals(10, pointed.getX());
		verify(target, never()).getLocation();

		// a new crime is reported: the next refresh follows it
		reported.report(targetId, new Location(world, 210, 64, 20));
		hunterCompass.tick();
		assertEquals(210, lastCompassTarget().getX());
	}

	@Test
	@DisplayName("a target with no reported spot leaves the compass alone (nothing to point at)")
	void noReportNoTarget() {
		carryCompass();

		hunterCompass.tick();

		verify(meta, never()).setLodestone(any(Location.class));
	}

	@Test
	@DisplayName("a tick expires contracts first, then points the compasses of those that are left")
	void tickExpiresFirst() {
		carryCompass();
		reported.report(targetId, new Location(world, 10, 64, 20));

		hunterCompass.tick();

		InOrder order = inOrder(contracts, meta);
		order.verify(contracts).expire();
		order.verify(meta).setLodestone(any(Location.class));
	}

	@Test
	@DisplayName("a hunter who went offline is skipped without error")
	void offlineHunterSkipped() {
		carryCompass();
		reported.report(targetId, new Location(world, 10, 64, 20));
		onlineMap.remove(hunterId);

		hunterCompass.tick();

		verify(meta, never()).setLodestone(any(Location.class));
	}

	@Test
	@DisplayName("the timer runs every Compass_Update_Seconds (5 s = 100 ticks), synchronously, and onClear cancels it")
	void timerPeriodAndCancel() {
		hunterCompass.onInitialize(true);

		verify(scheduler).runTaskTimer(any(JavaPlugin.class), any(Runnable.class), org.mockito.ArgumentMatchers.eq(100L),
		                               org.mockito.ArgumentMatchers.eq(100L));

		hunterCompass.onClear();

		verify(task).cancel();
	}

	@Test
	@DisplayName("give() adds the tagged compass once and points it at once when a spot is known")
	void giveAddsOnceAndPoints() {
		reported.report(targetId, new Location(world, 10, 64, 20));
		when(inventory.addItem(compass)).thenAnswer(invocation -> {
			carryCompass();
			return new HashMap<>();
		});

		hunterCompass.give(hunter);
		verify(inventory, times(1)).addItem(compass);
		assertEquals(10, lastCompassTarget().getX());

		// he already carries it: no second compass
		when(inventory.getContents()).thenReturn(new ItemStack[]{compass});
		hunterCompass.give(hunter);
		verify(inventory, times(1)).addItem(compass);
	}

	@Test
	@DisplayName("a full inventory drops the compass at his feet")
	void fullInventoryDrops() {
		when(inventory.addItem(compass)).thenReturn(new HashMap<>(Map.of(0, compass)));

		hunterCompass.give(hunter);

		verify(world).dropItemNaturally(any(Location.class), org.mockito.ArgumentMatchers.eq(compass));
	}

	@Test
	@DisplayName("remove() empties only the tagged compass slots")
	void removeOnlyTheCompass() {
		when(inventory.getContents()).thenReturn(new ItemStack[]{compass, other, compass});

		hunterCompass.remove(hunter);

		verify(inventory).setItem(0, null);
		verify(inventory).setItem(2, null);
		verify(inventory, never()).setItem(org.mockito.ArgumentMatchers.eq(1), any());
	}

	@Test
	@DisplayName("when a contract ends the compass is removed; EXPIRED and the other endings say so, CAPTURED stays quiet (the capture message already said it)")
	@SuppressWarnings("unchecked")
	void endingRemovesTheCompass() {
		ArgumentCaptor<BiConsumer<Contracts.Contract, Contracts.End>> listener = ArgumentCaptor.forClass(BiConsumer.class);
		verify(contracts).addEndListener(listener.capture());
		when(inventory.getContents()).thenReturn(new ItemStack[]{compass});

		listener.getValue().accept(contract, Contracts.End.EXPIRED);
		verify(inventory).setItem(0, null);
		verify(hunter).sendMessage("CONTRACT_EXPIRED");

		listener.getValue().accept(contract, Contracts.End.ARRESTED);
		verify(hunter).sendMessage("CONTRACT_ENDED");

		listener.getValue().accept(contract, Contracts.End.CAPTURED);
		verify(hunter, times(1)).sendMessage("CONTRACT_EXPIRED");
		verify(hunter, times(1)).sendMessage("CONTRACT_ENDED");
		verify(inventory, times(3)).setItem(0, null);
	}

	@Test
	@DisplayName("a contract ending for an offline hunter does not throw")
	@SuppressWarnings("unchecked")
	void endingOfflineHunter() {
		ArgumentCaptor<BiConsumer<Contracts.Contract, Contracts.End>> listener = ArgumentCaptor.forClass(BiConsumer.class);
		verify(contracts).addEndListener(listener.capture());
		onlineMap.remove(hunterId);

		listener.getValue().accept(contract, Contracts.End.QUIT);

		verify(hunter, never()).sendMessage(any(String.class));
	}

	@Test
	@DisplayName("judge-fix r1 B2: the end line is filled with the target's name as 'player'")
	@SuppressWarnings("unchecked")
	void endingNamesTheTarget() {
		when(target.getName()).thenReturn("Steve");
		ArgumentCaptor<BiConsumer<Contracts.Contract, Contracts.End>> listener = ArgumentCaptor.forClass(BiConsumer.class);
		verify(contracts).addEndListener(listener.capture());

		listener.getValue().accept(contract, Contracts.End.EXPIRED);

		ArgumentCaptor<Map<String, String>> values = ArgumentCaptor.forClass(Map.class);
		verify(messages).format(org.mockito.ArgumentMatchers.eq(HunterMessages.Key.CONTRACT_EXPIRED), values.capture());
		assertEquals("Steve", values.getValue().get("player"));
	}

	@Test
	@DisplayName("C-95 / T-1156: point() writes the target to the carried compass ITEM (untracked lodestone, meta set back, item put back) and never calls Player.setCompassTarget")
	void pointWritesTheItemNotThePlayer() {
		carryCompass();
		// m2: the untagged stack has real compass meta, so only the isCompass guard keeps it out of setLodestone
		when(other.getItemMeta()).thenReturn(mock(org.bukkit.inventory.meta.CompassMeta.class));
		reported.report(targetId, new Location(world, 10, 64, 20));

		hunterCompass.tick();

		assertEquals(10, lastCompassTarget().getX());
		verify(meta).setLodestoneTracked(false);
		verify(compass).setItemMeta(meta);
		verify(inventory).setItem(2, compass);
		verify(inventory, never()).setItem(org.mockito.ArgumentMatchers.eq(1), any());
		verify(other, never()).setItemMeta(any());
		verify(hunter, never()).setCompassTarget(any(Location.class));
	}

	@Test
	@DisplayName("C-95 / T-1156: ticks never call Player.setCompassTarget (WantedHud owns it while he is searched for) and keep writing the item target")
	void ticksLeaveThePlayerTargetToWantedHud() {
		carryCompass();
		reported.report(targetId, new Location(world, 10, 64, 20));

		hunterCompass.tick();
		hunterCompass.tick();

		verify(hunter, never()).setCompassTarget(any(Location.class));
		assertEquals(10, lastCompassTarget().getX());
		verify(compass, times(2)).setItemMeta(meta);
	}

	@Test
	@DisplayName("T-1158 (M8): a reported spot in an UNLOADED world is skipped without error and the next contract is still pointed")
	void unloadedWorldSpotDoesNotAbortTheTick() {
		UUID   hunter2Id = UUID.randomUUID();
		UUID   target2Id = UUID.randomUUID();
		Player hunter2   = mock(Player.class);
		PlayerInventory inventory2 = mock(PlayerInventory.class);
		ItemStack compass2 = mock(ItemStack.class);
		CompassMeta meta2  = mock(CompassMeta.class);
		when(hunter2.getUniqueId()).thenReturn(hunter2Id);
		when(hunter2.getInventory()).thenReturn(inventory2);
		when(inventory2.getContents()).thenReturn(new ItemStack[]{compass2});
		when(compass2.getItemMeta()).thenReturn(meta2);
		onlineMap.put(hunter2Id, hunter2);
		HunterCompass.Items both = new HunterCompass.Items() {
			@Override
			public ItemStack create() {
				return compass;
			}

			@Override
			public boolean isCompass(ItemStack item) {
				return item == compass || item == compass2;
			}
		};
		HunterSettings.License settings = new HunterSettings.License(true, 5000, 7, 1800, 30, 5, 3, 0.25, 2500);
		HunterCompass two = new HunterCompass(plugin, () -> settings, contracts, reported, onlineMap::get, messages, both);
		Contracts.Contract first  = new Contracts.Contract(hunterId, targetId, 1_000_000L, 9_000_000L);
		Contracts.Contract second = new Contracts.Contract(hunter2Id, target2Id, 1_000_000L, 9_000_000L);
		when(contracts.all()).thenReturn(List.of(first, second));
		carryCompass();
		reported.report(targetId, new UnloadedSpot());
		reported.report(target2Id, new Location(world, 30, 64, 40));

		two.tick();

		verify(meta, never()).setLodestone(any(Location.class));
		ArgumentCaptor<Location> pointed = ArgumentCaptor.forClass(Location.class);
		verify(meta2).setLodestone(pointed.capture());
		assertEquals(30, pointed.getValue().getX());
	}

	@Test
	@DisplayName("C-95 / T-1156: when the contract ends the compass item's lodestone is cleared and the player target is not touched")
	@SuppressWarnings("unchecked")
	void endingClearsTheLodestone() {
		carryCompass();
		ArgumentCaptor<BiConsumer<Contracts.Contract, Contracts.End>> listener = ArgumentCaptor.forClass(BiConsumer.class);
		verify(contracts).addEndListener(listener.capture());

		listener.getValue().accept(contract, Contracts.End.CAPTURED);

		verify(meta).setLodestone(null);
		verify(hunter, never()).setCompassTarget(any(Location.class));
	}
}
