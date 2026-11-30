package org.luckyraven.gangland.copsncrooks.hunter.license;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 C-72 (OWNER ruling): {@link CaptureWindows}. The window opens only for the licensed hunter's own contract
 * target and only when the core would not leave him capturable; one window per contract; frozen in the downed
 * registry; every exit but a capture is the postponed death credited to the hunter, and each payout happens once.
 */
@DisplayName("CaptureWindows (C-72)")
class CaptureWindowsTest {

	private final UUID hunterId = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
	private final UUID targetId = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
	private final UUID otherId  = UUID.fromString("00000000-0000-0000-0000-0000000000c3");

	private final Contracts      contracts = mock(Contracts.class);
	private final HunterMessages messages  = mock(HunterMessages.class);
	private final Player         hunter    = mock(Player.class);
	private final Player         target    = mock(Player.class);
	private final Player         other     = mock(Player.class);
	private final long[]         clock     = {1_000L};
	private final List<String>   calls     = new ArrayList<>();
	private final Set<UUID>      offline   = new HashSet<>();
	private final Set<UUID>      cuffed    = new HashSet<>();
	private final List<CaptureWindows.Exit> exits = new ArrayList<>();
	private boolean              coreCapturable;
	private int                  windowSeconds = 15;
	private CaptureWindows       windows;
	private BiConsumer<Contracts.Contract, Contracts.End> endListener;

	private final CaptureWindows.Stage stage = new CaptureWindows.Stage() {

		@Override
		public void freeze(Player player) {
			calls.add("freeze:" + player.getUniqueId());
		}

		@Override
		public void standUp(Player player) {
			calls.add("standUp:" + player.getUniqueId() + ":downed=" + DownedPlayerRegistry.isDowned(player.getUniqueId()));
		}

		@Override
		public void kill(Player player, UUID by, CaptureWindows.Exit exit) {
			exits.add(exit);
			calls.add("kill:" + player.getUniqueId() + ":by=" + by + ":downed="
			          + DownedPlayerRegistry.isDowned(player.getUniqueId()));
		}

		@Override
		public boolean online(UUID player) {
			return !offline.contains(player);
		}

		@Override
		public boolean restrained(UUID player) {
			return cuffed.contains(player);
		}
	};

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() {
		when(hunter.getUniqueId()).thenReturn(hunterId);
		when(hunter.getName()).thenReturn("Rex");
		when(target.getUniqueId()).thenReturn(targetId);
		when(target.getName()).thenReturn("Steve");
		when(other.getUniqueId()).thenReturn(otherId);
		when(other.getName()).thenReturn("Alex");
		when(messages.format(any(HunterMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, HunterMessages.Key.class).name());
		when(contracts.active(hunterId)).thenReturn(new Contracts.Contract(hunterId, targetId, 0L, 1_800_000L));

		windows = new CaptureWindows(contracts, () -> windowSeconds, () -> clock[0], () -> coreCapturable, stage, messages);

		ArgumentCaptor<BiConsumer<Contracts.Contract, Contracts.End>> captor = ArgumentCaptor.forClass(BiConsumer.class);
		verify(contracts).addEndListener(captor.capture());
		endListener = captor.getValue();
	}

	@AfterEach
	void tearDown() {
		DownedPlayerRegistry.remove(targetId);
		DownedPlayerRegistry.remove(otherId);
	}

	private long kills() {
		return calls.stream().filter(call -> call.startsWith("kill:")).count();
	}

	@Test
	@DisplayName("the hunter's own contract target, core not capturable: the window opens, the target is frozen and counts as downed, both are told")
	void opensForTheContractTarget() {
		assertTrue(windows.open(hunter, target));

		assertTrue(windows.isOpen(targetId));
		assertTrue(DownedPlayerRegistry.isDowned(targetId), "cops, rescue, recognition and the posse see a downed player");
		assertEquals(List.of("freeze:" + targetId), calls);
		verify(hunter).sendMessage("WINDOW_OPENED_HUNTER");
		verify(target).sendMessage("WINDOW_OPENED_TARGET");
	}

	@Test
	@DisplayName("point 5: the core would leave him capturable, so no window and nothing frozen (today's behaviour)")
	void capturableCoreSettingsOpenNothing() {
		coreCapturable = true;

		assertFalse(windows.open(hunter, target));

		assertFalse(windows.isOpen(targetId));
		assertFalse(DownedPlayerRegistry.isDowned(targetId));
		assertEquals(List.of(), calls);
	}

	@Test
	@DisplayName("point 6: not the contract target of this hunter (another player, or a hunter without a contract): no window")
	void onlyTheContractTarget() {
		assertFalse(windows.open(hunter, other), "a player who is not his target");
		assertFalse(windows.open(other, target), "a player with no contract of his own, hitting someone else's target");

		assertFalse(windows.isOpen(otherId));
		assertFalse(windows.isOpen(targetId));
		assertEquals(List.of(), calls);
	}

	@Test
	@DisplayName("point 6: one window per contract: a second open while it runs does nothing, and none opens after it closed")
	void oneWindowPerContract() {
		assertTrue(windows.open(hunter, target));
		assertFalse(windows.open(hunter, target), "already open");

		windows.close(targetId, CaptureWindows.Exit.TIMEOUT);
		assertFalse(windows.open(hunter, target), "the contract's window is spent");

		assertEquals(1, calls.stream().filter(call -> call.startsWith("freeze:")).count());
	}

	@Test
	@DisplayName("a capture inside the window stands him up (registry already clear for the core flow), never kills, and the window is gone")
	void captureStandsUpAndNeverKills() {
		windows.open(hunter, target);
		calls.clear();

		assertTrue(windows.close(targetId, CaptureWindows.Exit.CAPTURED));

		assertEquals(List.of("standUp:" + targetId + ":downed=false"), calls);
		assertFalse(windows.isOpen(targetId));
		assertFalse(DownedPlayerRegistry.isDowned(targetId));
	}

	@ParameterizedTest(name = "exit {0} is the postponed death, credited to the hunter, with the target already out of the registry")
	@EnumSource(value = CaptureWindows.Exit.class, mode = EnumSource.Mode.EXCLUDE, names = "CAPTURED")
	void everyOtherExitIsThePostponedDeath(CaptureWindows.Exit exit) {
		windows.open(hunter, target);
		calls.clear();

		assertTrue(windows.close(targetId, exit));

		assertEquals(List.of("kill:" + targetId + ":by=" + hunterId + ":downed=false"), calls);
		assertFalse(windows.isOpen(targetId));
	}

	@ParameterizedTest(name = "exit {0}: closing again pays nothing more")
	@EnumSource(CaptureWindows.Exit.class)
	void eachPayoutExactlyOnce(CaptureWindows.Exit exit) {
		windows.open(hunter, target);
		windows.close(targetId, exit);
		calls.clear();

		assertFalse(windows.close(targetId, exit));
		assertFalse(windows.close(targetId, CaptureWindows.Exit.TIMEOUT));
		windows.closeAll(CaptureWindows.Exit.SHUTDOWN);
		windows.expire();

		assertEquals(List.of(), calls, "no second kill, no second stand-up");
	}

	@Test
	@DisplayName("time runs out: before Capture_Window_Seconds nothing, at it the target dies, credited to the hunter, once")
	void expires() {
		windows.open(hunter, target); // opened at 1 000 ms
		calls.clear();

		clock[0] = 1_000L + 14_999L;
		windows.expire();
		assertTrue(windows.isOpen(targetId));
		assertEquals(0, kills());

		clock[0] = 1_000L + 15_000L;
		windows.expire();
		windows.expire();

		assertFalse(windows.isOpen(targetId));
		assertEquals(List.of("kill:" + targetId + ":by=" + hunterId + ":downed=false"), calls);
	}

	@Test
	@DisplayName("the window length is the setting, read when it opens")
	void windowLengthFromSettings() {
		windowSeconds = 40;
		windows.open(hunter, target);
		calls.clear();

		clock[0] = 1_000L + 39_999L;
		windows.expire();
		assertTrue(windows.isOpen(targetId));

		clock[0] = 1_000L + 40_000L;
		windows.expire();
		assertFalse(windows.isOpen(targetId));
	}

	@Test
	@DisplayName("the tick: target offline is TARGET_QUIT, hunter offline is HUNTER_QUIT, hunter restrained is HUNTER_RESTRAINED; each one death")
	void tickWatchesBothPlayers() {
		windows.open(hunter, target);
		offline.add(targetId);
		windows.expire();
		assertEquals(1, kills());
		assertFalse(windows.isOpen(targetId));
		DownedPlayerRegistry.remove(targetId);
		offline.clear();
		calls.clear();

		// a fresh contract on another pair
		UUID hunter2 = UUID.fromString("00000000-0000-0000-0000-0000000000d4");
		Player second = mock(Player.class);
		when(second.getUniqueId()).thenReturn(hunter2);
		when(contracts.active(hunter2)).thenReturn(new Contracts.Contract(hunter2, otherId, 0L, 1_800_000L));
		assertTrue(windows.open(second, other));
		calls.clear();

		cuffed.add(hunter2);
		windows.expire();
		assertEquals(List.of("kill:" + otherId + ":by=" + hunter2 + ":downed=false"), calls);
	}

	@Test
	@DisplayName("hunter offline at the tick ends the window with the postponed death")
	void hunterOfflineAtTheTick() {
		windows.open(hunter, target);
		calls.clear();

		offline.add(hunterId);
		windows.expire();

		assertEquals(List.of("kill:" + targetId + ":by=" + hunterId + ":downed=false"), calls);
	}

	@Test
	@DisplayName("closeByHunter ends the window of the hunter's contract (the hunter quit or died); false without one")
	void closeByHunter() {
		assertFalse(windows.closeByHunter(hunterId, CaptureWindows.Exit.HUNTER_QUIT));
		windows.open(hunter, target);
		calls.clear();

		assertTrue(windows.closeByHunter(hunterId, CaptureWindows.Exit.HUNTER_QUIT));

		assertEquals(List.of("kill:" + targetId + ":by=" + hunterId + ":downed=false"), calls);
	}

	@Test
	@DisplayName("the contract ends (expiry, arrest, quit): the window ends with the postponed death; a capture closes the window first so it never double-pays")
	void contractEndClosesTheWindow() {
		Contracts.Contract contract = new Contracts.Contract(hunterId, targetId, 0L, 1_800_000L);
		windows.open(hunter, target);
		calls.clear();

		endListener.accept(contract, Contracts.End.EXPIRED);
		assertEquals(List.of("kill:" + targetId + ":by=" + hunterId + ":downed=false"), calls);

		calls.clear();
		endListener.accept(contract, Contracts.End.QUIT);
		assertEquals(List.of(), calls, "an ended window is not ended twice");
	}

	@Test
	@DisplayName("capture order: close(CAPTURED) first, then contracts.end(CAPTURED) fires the end listener, which finds no window and kills nobody")
	void captureThenContractEndKillsNobody() {
		Contracts.Contract contract = new Contracts.Contract(hunterId, targetId, 0L, 1_800_000L);
		windows.open(hunter, target);
		windows.close(targetId, CaptureWindows.Exit.CAPTURED);
		calls.clear();

		endListener.accept(contract, Contracts.End.CAPTURED);

		assertEquals(0, kills());
	}

	@Test
	@DisplayName("reload and shutdown end every open window with the postponed death, once each")
	void closeAllIsThePostponedDeath() {
		windows.open(hunter, target);
		calls.clear();

		windows.closeAll(CaptureWindows.Exit.RELOAD);

		assertEquals(List.of("kill:" + targetId + ":by=" + hunterId + ":downed=false"), calls);
		assertFalse(windows.isOpen(targetId));
		assertFalse(DownedPlayerRegistry.isDowned(targetId));
	}

	@Test
	@DisplayName("nobody is paid at the downing: opening the window kills nothing")
	void openingPaysNothing() {
		windows.open(hunter, target);

		assertEquals(0, kills());
	}

	@Test
	@DisplayName("closing tells both players when the window ends")
	void endMessages() {
		windows.open(hunter, target);

		windows.close(targetId, CaptureWindows.Exit.TIMEOUT);

		verify(hunter).sendMessage("WINDOW_ENDED_HUNTER");
		verify(target).sendMessage("WINDOW_ENDED_TARGET");
	}

	@Test
	@DisplayName("the postponed death is told how the window ended, so the Bukkit side can tell a quit from a timeout")
	void killReceivesTheExit() {
		windows.open(hunter, target);
		windows.close(targetId, CaptureWindows.Exit.TARGET_QUIT);

		assertEquals(List.of(CaptureWindows.Exit.TARGET_QUIT), exits);
	}
}
