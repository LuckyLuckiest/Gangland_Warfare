package org.luckyraven.gangland.copsncrooks.listener.jail;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.breakfree.Lockpicks;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReasonJailbreakTest;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.breakout.JailbreakService;
import org.luckyraven.gangland.copsncrooks.jail.breakout.JailbreakService.Outcome;
import org.luckyraven.gangland.copsncrooks.jail.breakout.JailbreakService.Result;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.gangland.crime.Crimes;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * P-JBRK-2 / P-JBRK-3: the glue between the click and the service. A real hold finishing consumes one lockpick,
 * releases the inmate where he stands with {@code ESCAPED} and commits the {@code Jailbreak} crime at that spot; every
 * other click does nothing. The service, pipeline and crime service are mocks, {@link Lockpicks} is static-mocked.
 */
@DisplayName("JailbreakListener - hold on the loose wall, break out, crime")
class JailbreakListenerTest {

	private DetainmentService        detainment;
	private JailbreakService         service;
	private ReleasePipeline          pipeline;
	private CrimeService             crimes;
	private JailMessages             messages;
	private JailSettings             settings;
	private Supplier<JailSettings>   settingsSupplier;
	private List<String>             actionBars;
	private JailbreakListener        listener;
	private Player                   player;
	private UUID                     playerId;
	private Location                 standing;
	private Block                    wall;
	private MockedStatic<Lockpicks>  lockpicks;

	@BeforeEach
	void setUp() {
		detainment = mock(DetainmentService.class);
		service    = mock(JailbreakService.class);
		pipeline   = mock(ReleasePipeline.class);
		crimes     = mock(CrimeService.class);
		messages   = mock(JailMessages.class);
		settings         = JailTestSupport.shipped();
		settingsSupplier = () -> settings;
		actionBars       = new ArrayList<>();
		when(messages.format(any(JailMessages.Key.class), anyMap())).thenAnswer(
				call -> call.<JailMessages.Key>getArgument(0).name());

		listener = new JailbreakListener(detainment, service, pipeline, crimes, settingsSupplier, messages,
		                                 (p, text) -> actionBars.add(text));

		playerId = UUID.randomUUID();
		standing = new Location(null, 5, 65, 2);
		player   = mock(Player.class);
		when(player.getUniqueId()).thenReturn(playerId);
		when(player.getLocation()).thenReturn(standing);
		when(detainment.isJailed(player)).thenReturn(true);

		wall = mock(Block.class);
		when(wall.getLocation()).thenReturn(new Location(null, 5, 65, 0));
		when(service.isWall(player, wall)).thenReturn(true);

		lockpicks = mockStatic(Lockpicks.class);
		lockpicks.when(() -> Lockpicks.has(player)).thenReturn(true);
		lockpicks.when(() -> Lockpicks.consumeOne(player)).thenReturn(true);
	}

	@AfterEach
	void tearDown() {
		lockpicks.close();
	}

	private PlayerInteractEvent click(Action action, Block clicked) {
		PlayerInteractEvent event = mock(PlayerInteractEvent.class);
		when(event.getPlayer()).thenReturn(player);
		when(event.getAction()).thenReturn(action);
		when(event.getClickedBlock()).thenReturn(clicked);
		return event;
	}

	private PlayerInteractEvent clickWith(Action action, Block clicked, EquipmentSlot hand) {
		PlayerInteractEvent event = click(action, clicked);
		when(event.getHand()).thenReturn(hand);
		return event;
	}

	private void result(Outcome outcome, int secondsLeft) {
		when(service.interact(any(UUID.class), any(Location.class), any(Location.class))).thenReturn(
				new Result(outcome, secondsLeft));
	}

	@Test
	@DisplayName("DONE: the lockpick is used up, he is released ESCAPED, and the Jailbreak crime is committed where he stands")
	void doneConsumesLockpickReleasesAndCommitsCrime() {
		result(Outcome.DONE, 0);

		listener.onInteract(click(Action.RIGHT_CLICK_BLOCK, wall));

		InOrder order = inOrder(pipeline, crimes);
		lockpicks.verify(() -> Lockpicks.consumeOne(player));
		order.verify(pipeline).release(player, ReleaseReasonJailbreakTest.escaped());
		order.verify(crimes).commit(player, Crimes.JAILBREAK, standing);
		assertEquals("Jailbreak", Crimes.JAILBREAK);
	}

	@Test
	@DisplayName("DONE: the crime location is the spot he stood on before the release, and he is told he is out")
	void doneTellsThePlayer() {
		result(Outcome.DONE, 0);

		listener.onInteract(click(Action.RIGHT_CLICK_BLOCK, wall));

		verify(player).sendMessage("JAILBREAK_DONE");
		assertTrue(actionBars.isEmpty(), "no progress bar after the break-out");
	}

	@Test
	@DisplayName("DONE but the lockpick is gone by now: nobody is released and no crime is committed")
	void lockpickGoneNoRelease() {
		result(Outcome.DONE, 0);
		lockpicks.when(() -> Lockpicks.consumeOne(player)).thenReturn(false);

		listener.onInteract(click(Action.RIGHT_CLICK_BLOCK, wall));

		verifyNoInteractions(pipeline, crimes);
	}

	@Test
	@DisplayName("STARTED and HOLDING show the seconds left on the action bar; nothing is released")
	void progressShowsSecondsLeft() {
		result(Outcome.STARTED, 8);
		listener.onInteract(click(Action.RIGHT_CLICK_BLOCK, wall));
		result(Outcome.HOLDING, 7);
		listener.onInteract(click(Action.RIGHT_CLICK_BLOCK, wall));

		@SuppressWarnings("unchecked") ArgumentCaptor<Map<String, String>> values = ArgumentCaptor.forClass(Map.class);
		verify(messages, org.mockito.Mockito.times(2)).format(any(JailMessages.Key.class), values.capture());
		assertEquals("8", values.getAllValues().get(0).get("seconds"));
		assertEquals("7", values.getAllValues().get(1).get("seconds"));
		assertEquals(List.of("JAILBREAK_PROGRESS", "JAILBREAK_PROGRESS"), actionBars);
		verifyNoInteractions(pipeline, crimes);
	}

	@Test
	@DisplayName("CANCELLED: the cancelled line is shown, no release, no crime, the lockpick is kept")
	void cancelledShowsMessage() {
		result(Outcome.CANCELLED, 0);

		listener.onInteract(click(Action.RIGHT_CLICK_BLOCK, wall));

		assertEquals(List.of("JAILBREAK_CANCELLED"), actionBars);
		verifyNoInteractions(pipeline, crimes);
		lockpicks.verify(() -> Lockpicks.consumeOne(any()), never());
	}

	@Test
	@DisplayName("a block that is not the loose wall of his cell block (stone wall): no progress")
	void wrongBlock_nothing() {
		Block stone = mock(Block.class);
		when(service.isWall(player, stone)).thenReturn(false);

		PlayerInteractEvent event = click(Action.RIGHT_CLICK_BLOCK, stone);
		listener.onInteract(event);

		verify(service).isWall(player, stone);
		verify(service, never()).interact(any(), any(), any());
		verify(event, never()).setUseItemInHand(any());
		verifyNoInteractions(pipeline, crimes);
		assertTrue(actionBars.isEmpty());
	}

	@Test
	@DisplayName("cracked bricks outside his cell block (the service says no): no progress")
	void outsideCellBlock_nothing() {
		Block bricksOutside = mock(Block.class);
		when(service.isWall(player, bricksOutside)).thenReturn(false);

		PlayerInteractEvent event = click(Action.RIGHT_CLICK_BLOCK, bricksOutside);
		listener.onInteract(event);

		verify(service, never()).interact(any(), any(), any());
		verify(event, never()).setUseItemInHand(any());
		verifyNoInteractions(pipeline, crimes);
	}

	@Test
	@DisplayName("no lockpick on him: no progress")
	void noLockpick_nothing() {
		lockpicks.when(() -> Lockpicks.has(player)).thenReturn(false);

		PlayerInteractEvent event = click(Action.RIGHT_CLICK_BLOCK, wall);
		listener.onInteract(event);

		verify(service, never()).interact(any(), any(), any());
		verifyNoInteractions(pipeline, crimes);
		assertTrue(actionBars.isEmpty());
		verify(event, never()).setUseItemInHand(any());
	}

	@Test
	@DisplayName("a free or merely handcuffed player on a loose wall: nothing")
	void notJailed_nothing() {
		when(detainment.isJailed(player)).thenReturn(false);

		PlayerInteractEvent event = click(Action.RIGHT_CLICK_BLOCK, wall);
		listener.onInteract(event);

		verifyNoInteractions(service, pipeline, crimes);
		verify(event, never()).setUseItemInHand(any());
	}

	@Test
	@DisplayName("only a right click on a block counts: left click, air click and a missing block do nothing")
	void otherActions_nothing() {
		List<PlayerInteractEvent> events = List.of(click(Action.LEFT_CLICK_BLOCK, wall),
		                                           click(Action.RIGHT_CLICK_AIR, null),
		                                           click(Action.RIGHT_CLICK_BLOCK, null),
		                                           click(Action.PHYSICAL, wall));
		events.forEach(listener::onInteract);

		verifyNoInteractions(service, pipeline, crimes);
		events.forEach(event -> verify(event, never()).setUseItemInHand(any()));
	}

	@Test
	@DisplayName("Jailbreak.Enabled false (read live): nothing; switched on again: it works")
	void disabledJailbreak_nothing() {
		JailSettings on = settings;
		settings = new JailSettings(true, false, on.quarry(), on.commissary(), on.yard(),
		                            new JailSettings.Jailbreak(false, "CRACKED_STONE_BRICKS", 8, true));

		PlayerInteractEvent off = click(Action.RIGHT_CLICK_BLOCK, wall);
		listener.onInteract(off);
		verifyNoInteractions(service, pipeline, crimes);
		verify(off, never()).setUseItemInHand(any());

		settings = on;
		result(Outcome.STARTED, 8);
		listener.onInteract(click(Action.RIGHT_CLICK_BLOCK, wall));
		verify(service).interact(any(UUID.class), any(Location.class), any(Location.class));
	}

	@Test
	@DisplayName("the service is asked with his uuid, the clicked block's location and where he stands")
	void serviceGetsTheThreeFacts() {
		result(Outcome.HOLDING, 5);

		listener.onInteract(click(Action.RIGHT_CLICK_BLOCK, wall));

		verify(service).interact(playerId, wall.getLocation(), standing);
	}

	@Test
	@DisplayName("the lockpick is a tripwire hook: all four outcomes deny the item use so the click cannot place it")
	void everyOutcomeDeniesItemUse() {
		for (Outcome outcome : Outcome.values()) {
			PlayerInteractEvent event = click(Action.RIGHT_CLICK_BLOCK, wall);
			result(outcome, outcome == Outcome.DONE ? 0 : 5);

			listener.onInteract(event);

			verify(event).setUseItemInHand(Event.Result.DENY);
		}
	}

	@Test
	@DisplayName("DONE with the lockpick already gone still denies the item use (nothing is placed)")
	void doneWithoutLockpickStillDenies() {
		result(Outcome.DONE, 0);
		lockpicks.when(() -> Lockpicks.consumeOne(player)).thenReturn(false);
		PlayerInteractEvent event = click(Action.RIGHT_CLICK_BLOCK, wall);

		listener.onInteract(event);

		verify(event).setUseItemInHand(Event.Result.DENY);
	}

	@Test
	@DisplayName("the item use is denied before the service is asked (so a throwing service cannot leak a placement)")
	void denyComesBeforeService() {
		result(Outcome.HOLDING, 5);
		PlayerInteractEvent event = click(Action.RIGHT_CLICK_BLOCK, wall);

		listener.onInteract(event);

		InOrder order = inOrder(event, service);
		order.verify(event).setUseItemInHand(Event.Result.DENY);
		order.verify(service).interact(any(UUID.class), any(Location.class), any(Location.class));
	}

	@Test
	@DisplayName("the block use itself is not cancelled: only the item use is denied")
	void blockUseNotCancelled() {
		result(Outcome.HOLDING, 5);
		PlayerInteractEvent event = click(Action.RIGHT_CLICK_BLOCK, wall);

		listener.onInteract(event);

		verify(event, never()).setCancelled(true);
		verify(event, never()).setUseInteractedBlock(any());
	}

	@Test
	@DisplayName("one right click fires the main-hand and the off-hand event: the hold counts it once")
	void offHandDuplicateCountsOnce() {
		result(Outcome.HOLDING, 5);
		PlayerInteractEvent main = clickWith(Action.RIGHT_CLICK_BLOCK, wall, EquipmentSlot.HAND);
		PlayerInteractEvent off  = clickWith(Action.RIGHT_CLICK_BLOCK, wall, EquipmentSlot.OFF_HAND);

		listener.onInteract(main);
		listener.onInteract(off);

		verify(service, times(1)).interact(any(UUID.class), any(Location.class), any(Location.class));
		assertEquals(1, actionBars.size(), "one progress line per click");
	}

	@Test
	@DisplayName("the off-hand event of a wall click still denies the item use (a lockpick in the off hand is not placed)")
	void offHandStillDenies() {
		PlayerInteractEvent off = clickWith(Action.RIGHT_CLICK_BLOCK, wall, EquipmentSlot.OFF_HAND);

		listener.onInteract(off);

		verify(off).setUseItemInHand(Event.Result.DENY);
		verify(service, never()).interact(any(), any(), any());
		verifyNoInteractions(pipeline, crimes);
	}

	@Test
	@DisplayName("an off-hand DONE cannot finish the break-out twice: the pipeline and the crime are not reached")
	void offHandNeverReleases() {
		result(Outcome.DONE, 0);

		listener.onInteract(clickWith(Action.RIGHT_CLICK_BLOCK, wall, EquipmentSlot.OFF_HAND));

		verifyNoInteractions(pipeline, crimes);
	}

	@Test
	@DisplayName("quitting drops the attempt")
	void quitCancelsTheHold() {
		listener.onQuit(new PlayerQuitEvent(player, "bye"));

		verify(service).cancel(playerId);
	}

	@Test
	@DisplayName("the interact handler does not use ignoreCancelled (the restraint listener cancels the click first)")
	void handlerSeesCancelledEvents() throws NoSuchMethodException {
		EventHandler handler = JailbreakListener.class.getMethod("onInteract", PlayerInteractEvent.class)
		                                             .getAnnotation(EventHandler.class);

		assertNotNull(handler);
		assertFalse(handler.ignoreCancelled());
		assertTrue(handler.priority().ordinal() <= EventPriority.HIGH.ordinal(), "runs no later than HIGH");
	}

	@Test
	@DisplayName("a @ListenerHandler class under the scanned listener package")
	void isScannedListener() {
		assertNotNull(JailbreakListener.class.getAnnotation(ListenerHandler.class));
		assertTrue(JailbreakListener.class.getPackageName().startsWith("org.luckyraven.gangland.copsncrooks.listener"));
	}

	@Test
	@DisplayName("ESCAPED is a ReleaseReason (the listener releases with it)")
	void escapedExists() {
		assertNotNull(ReleaseReasonJailbreakTest.escaped());
	}
}
