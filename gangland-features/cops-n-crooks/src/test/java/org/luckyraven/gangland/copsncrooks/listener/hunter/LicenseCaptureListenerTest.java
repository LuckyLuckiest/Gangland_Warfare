package org.luckyraven.gangland.copsncrooks.listener.hunter;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.license.CaptureWindows;
import org.luckyraven.gangland.copsncrooks.hunter.license.Contracts;
import org.luckyraven.gangland.copsncrooks.wanted.report.CopCrimeReports;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.luckyraven.keystone.util.ActionBarManager;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 P-LIC-4 (lane licence): {@link LicenseCaptureListener}. A licensed hunter holding right-click on his DOWNED
 * contract target for Capture_Hold_Seconds stands him up through the core respawn, then cuffs him DEAD_OR_ALIVE,
 * records himself as captor and schedules the transit. Nobody else, nobody standing, no capture.
 */
@DisplayName("LicenseCaptureListener (P-LIC-4)")
class LicenseCaptureListenerTest {

	private final UUID hunterId = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
	private final UUID targetId = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

	private final long[]              clock       = {0L};
	private final List<String>        order       = new ArrayList<>();
	private final Contracts           contracts   = mock(Contracts.class);
	private final HunterSettings.Loader loader    = mock(HunterSettings.Loader.class);
	private final DetainmentService   detainment  = mock(DetainmentService.class);
	private final DetainmentRegistry  registry    = mock(DetainmentRegistry.class);
	private final TransitService      transit     = mock(TransitService.class);
	private final CopCrimeReports     reports     = mock(CopCrimeReports.class);
	private final HunterMessages      messages    = mock(HunterMessages.class);
	private final CaptureWindows      windows     = mock(CaptureWindows.class);
	private final Player              hunter      = mock(Player.class);
	private final Player              target      = mock(Player.class);
	private MockedStatic<ActionBarManager> bar;
	private LicenseCaptureListener    listener;
	private boolean                   reviveWorks = true;

	private static HunterSettings settings(boolean enabled, int holdSeconds) {
		HunterSettings.License license = new HunterSettings.License(enabled, 5000, 7, 1800, 30, 5, holdSeconds, 0.25,
		                                                            2500);
		return new HunterSettings(true, "bounty_hunter", List.of(), new HunterSettings.Spawn(60, 90, 70), 600, 180, 4.0,
		                          license);
	}

	@BeforeEach
	void setUp() {
		when(hunter.getUniqueId()).thenReturn(hunterId);
		when(hunter.getName()).thenReturn("Rex");
		when(target.getUniqueId()).thenReturn(targetId);
		when(target.getName()).thenReturn("Steve");
		when(loader.get()).thenReturn(settings(true, 3));
		when(contracts.active(hunterId)).thenReturn(new Contracts.Contract(hunterId, targetId, 0L, 1_800_000L));
		when(messages.format(any(HunterMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, HunterMessages.Key.class).name());
		doAnswer(invocation -> order.add("handcuff:" + invocation.getArgument(1))).when(detainment)
		                                                                          .handcuff(eq(target), any(ArrestOrigin.class));
		doAnswer(invocation -> order.add("captor:" + invocation.getArgument(1))).when(registry)
		                                                                       .setCaptor(eq(targetId), any());
		doAnswer(invocation -> order.add("transit")).when(transit).schedule(target);
		doAnswer(invocation -> order.add("end:" + invocation.getArgument(1))).when(contracts)
		                                                                    .end(eq(hunterId), any(Contracts.End.class));

		bar = mockStatic(ActionBarManager.class);
		DownedPlayerRegistry.add(targetId);

		listener = new LicenseCaptureListener(mock(JavaPlugin.class), contracts, loader, detainment, registry, transit,
		                                      reports, messages, windows);
		listener.setClock(() -> clock[0]);
		listener.setRevival(player -> {
			order.add("revive");
			if (reviveWorks) DownedPlayerRegistry.remove(targetId);
			return reviveWorks;
		});
	}

	@AfterEach
	void tearDown() {
		DownedPlayerRegistry.remove(targetId);
		bar.close();
	}

	private PlayerInteractEntityEvent click(Player by, Entity on, EquipmentSlot hand) {
		PlayerInteractEntityEvent event = mock(PlayerInteractEntityEvent.class);
		when(event.getPlayer()).thenReturn(by);
		when(event.getRightClicked()).thenReturn(on);
		when(event.getHand()).thenReturn(hand);
		return event;
	}

	private void clickAt(long ms) {
		clock[0] = ms;
		listener.onInteract(click(hunter, target, EquipmentSlot.HAND));
	}

	private void holdFrom(long fromMs, long toMs) {
		for (long t = fromMs; t <= toMs; t += 500) clickAt(t);
	}

	@Test
	@DisplayName("3 s hold on the downed contract target: revive, handcuff(DEAD_OR_ALIVE), captor = hunter, transit scheduled, contract ended CAPTURED, in that order")
	void holdOnDownedTargetCaptures() {
		holdFrom(0, 2500);
		verify(detainment, never()).handcuff(any(Player.class), any(ArrestOrigin.class));

		clickAt(3000);

		assertEquals(List.of("revive", "handcuff:DEAD_OR_ALIVE", "captor:" + hunterId, "transit", "end:CAPTURED"), order);
		verify(reports).drop(target, "captured");
		verify(hunter).sendMessage("CAPTURE_DONE");
	}

	@Test
	@DisplayName("P-LIC-6: the capture ends the hunter's contract as CAPTURED, once, so the payout never depends on it")
	void captureEndsTheContract() {
		holdFrom(0, 3000);
		holdFrom(3500, 5000);

		verify(contracts, times(1)).end(hunterId, Contracts.End.CAPTURED);
		verify(contracts, never()).end(eq(hunterId), eq(Contracts.End.QUIT));
	}

	@Test
	@DisplayName("a hold shows its progress and the capture happens once: a click after it does nothing more")
	void captureHappensOnce() {
		holdFrom(0, 3000);
		holdFrom(3500, 5000);

		verify(detainment).handcuff(target, ArrestOrigin.DEAD_OR_ALIVE);
		verify(transit).schedule(target);
		bar.verify(() -> ActionBarManager.send(any(JavaPlugin.class), eq(hunter), any(String.class),
		                                       org.mockito.ArgumentMatchers.anyLong()), org.mockito.Mockito.atLeastOnce());
	}

	@Test
	@DisplayName("a pause longer than a second breaks the hold: it starts over")
	void gapRestartsTheHold() {
		clickAt(0);
		clickAt(500);
		clickAt(2000); // 1.5 s gap: a new hold starts here

		holdFrom(2500, 4500); // 2.5 s into the new hold: a hold that had not restarted would have finished at 3000
		verify(detainment, never()).handcuff(any(Player.class), any(ArrestOrigin.class));

		clickAt(5000);
		assertEquals(List.of("revive", "handcuff:DEAD_OR_ALIVE", "captor:" + hunterId, "transit", "end:CAPTURED"), order,
		             "2000 + 3000 = 5000: the restarted hold completes");
	}

	@Test
	@DisplayName("Capture_Hold_Seconds comes from the settings: 1 s captures at one second")
	void holdSecondsFromSettings() {
		when(loader.get()).thenReturn(settings(true, 1));

		clickAt(0);
		verify(detainment, never()).handcuff(any(Player.class), any(ArrestOrigin.class));
		clickAt(1000);

		verify(detainment).handcuff(target, ArrestOrigin.DEAD_OR_ALIVE);
	}

	@Test
	@DisplayName("a standing target is not captured, however long he is held")
	void standingTargetNothing() {
		DownedPlayerRegistry.remove(targetId);

		holdFrom(0, 6000);

		assertTrue(order.isEmpty());
	}

	@Test
	@DisplayName("a player who is not the hunter's contract target, or a hunter with no contract, captures nothing")
	void notTheContractTargetNothing() {
		Player other   = mock(Player.class);
		UUID   otherId = UUID.randomUUID();
		when(other.getUniqueId()).thenReturn(otherId);
		DownedPlayerRegistry.add(otherId);
		try {
			for (long t = 0; t <= 6000; t += 500) {
				clock[0] = t;
				listener.onInteract(click(hunter, other, EquipmentSlot.HAND));
			}
			when(contracts.active(hunterId)).thenReturn(null);
			holdFrom(7000, 13000);
		} finally {
			DownedPlayerRegistry.remove(otherId);
		}

		assertTrue(order.isEmpty());
		verify(detainment, never()).handcuff(any(Player.class), any(ArrestOrigin.class));
	}

	@Test
	@DisplayName("an off-hand click, a non-player entity and a restrained hunter or target do not count")
	void ignoredClicks() {
		for (long t = 0; t <= 6000; t += 500) {
			clock[0] = t;
			listener.onInteract(click(hunter, target, EquipmentSlot.OFF_HAND));
			listener.onInteract(click(hunter, mock(Entity.class), EquipmentSlot.HAND));
		}
		when(detainment.isRestrained(hunter)).thenReturn(true);
		holdFrom(7000, 13000);
		when(detainment.isRestrained(hunter)).thenReturn(false);
		when(detainment.isRestrained(target)).thenReturn(true);
		holdFrom(14000, 20000);

		assertTrue(order.isEmpty());
	}

	@Test
	@DisplayName("Hunters.License.Enabled false: no capture")
	void disabledNothing() {
		when(loader.get()).thenReturn(settings(false, 3));

		holdFrom(0, 6000);

		assertTrue(order.isEmpty());
	}

	@Test
	@DisplayName("a revive that fails (he is still downed) cuffs nobody and tells the hunter")
	void reviveFailureCapturesNothing() {
		reviveWorks = false;

		holdFrom(0, 3000);

		assertEquals(List.of("revive"), order);
		verify(detainment, never()).handcuff(any(Player.class), any(ArrestOrigin.class));
		verify(hunter).sendMessage("CAPTURE_FAILED");
		verify(contracts, never()).end(any(UUID.class), any(Contracts.End.class));
	}

	@Test
	@DisplayName("judge-fix r1 M5: a hunter who quits loses his hold; coming back inside the gap does not resume it")
	void quitClearsTheHold() {
		holdFrom(0, 2500);
		org.bukkit.event.player.PlayerQuitEvent quit = mock(org.bukkit.event.player.PlayerQuitEvent.class);
		when(quit.getPlayer()).thenReturn(hunter);
		listener.onQuit(quit);

		clickAt(3000);

		verify(detainment, never()).handcuff(any(Player.class), any(ArrestOrigin.class));
	}

	@Test
	@DisplayName("C-72: inside an open capture window the hold stands him up through the window (core respawn is off), never the core revival, then the existing flow runs")
	void captureInsideTheWindowStandsUpThroughTheWindow() {
		when(windows.isOpen(targetId)).thenReturn(true);
		when(windows.close(targetId, CaptureWindows.Exit.CAPTURED)).thenAnswer(invocation -> {
			order.add("window-captured");
			DownedPlayerRegistry.remove(targetId);
			return true;
		});

		holdFrom(0, 3000);

		assertEquals(List.of("window-captured", "handcuff:DEAD_OR_ALIVE", "captor:" + hunterId, "transit", "end:CAPTURED"),
		             order, "no 'revive' (the core respawn button) in the window path");
		verify(windows, times(1)).close(targetId, CaptureWindows.Exit.CAPTURED);
		verify(hunter).sendMessage("CAPTURE_DONE");
	}

	@Test
	@DisplayName("C-72: a window that closed under the hold (close() false) captures nothing and tells the hunter it failed")
	void windowClosedUnderTheHold() {
		when(windows.isOpen(targetId)).thenReturn(true);
		when(windows.close(targetId, CaptureWindows.Exit.CAPTURED)).thenReturn(false);

		holdFrom(0, 3000);

		verify(detainment, never()).handcuff(any(Player.class), any(ArrestOrigin.class));
		verify(contracts, never()).end(eq(hunterId), any(Contracts.End.class));
		verify(hunter).sendMessage("CAPTURE_FAILED");
	}

	@Test
	@DisplayName("C-72 point 5: with no window open (capturable core settings) the capture is the old flow through the core revival")
	void noWindowKeepsTheCoreRevival() {
		when(windows.isOpen(targetId)).thenReturn(false);

		holdFrom(0, 3000);

		assertEquals(List.of("revive", "handcuff:DEAD_OR_ALIVE", "captor:" + hunterId, "transit", "end:CAPTURED"), order);
		verify(windows, never()).close(any(), any());
	}
}
