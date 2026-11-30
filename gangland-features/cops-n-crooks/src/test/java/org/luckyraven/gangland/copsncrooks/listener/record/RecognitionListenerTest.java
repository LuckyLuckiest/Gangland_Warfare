package org.luckyraven.gangland.copsncrooks.listener.record;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.record.recognize.DeadOrAlive;
import org.luckyraven.gangland.copsncrooks.record.recognize.RecognitionTick;
import org.luckyraven.gangland.core.events.wanted.WantedEndEvent;
import org.luckyraven.gangland.core.wanted.Wanted;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link RecognitionListener} (0.22.0 lane recognized): the three events the polling ticks cannot see. An arrest starts
 * the recognition cooldown (a released player is not recognized at the jail exit) and ends the Dead-or-Alive chase; a
 * wanted end ends the chase; a quit drops both.
 */
@DisplayName("RecognitionListener - arrest, wanted end and quit")
class RecognitionListenerTest {

	private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

	private RecognitionTick    recognition;
	private DeadOrAlive        deadOrAlive;
	private RecognitionListener listener;
	private Player             player;

	@BeforeEach
	void setUp() {
		recognition = mock(RecognitionTick.class);
		deadOrAlive = mock(DeadOrAlive.class);
		listener    = new RecognitionListener(recognition, deadOrAlive);
		player      = mock(Player.class);
		when(player.getUniqueId()).thenReturn(STEVE);
	}

	@Test
	@DisplayName("an arrest starts the recognition cooldown and ends the Dead-or-Alive chase")
	void arrest_startsCooldownAndEndsChase() {
		listener.onArrested(new ArrestedEvent(player));

		verify(recognition).onArrest(STEVE);
		verify(deadOrAlive).endChase(STEVE);
		verifyNoMoreInteractions(recognition, deadOrAlive);
	}

	@Test
	@DisplayName("a wanted end ends the chase and touches nothing else (no cooldown: the player was not arrested)")
	void wantedEnd_endsChase() {
		listener.onWantedEnd(new WantedEndEvent(player, mock(Wanted.class)));

		verify(deadOrAlive).endChase(STEVE);
		verifyNoMoreInteractions(recognition, deadOrAlive);
	}

	@Test
	@DisplayName("a quit drops both ticks' state for the player")
	void quit_forgetsBoth() {
		listener.onQuit(new PlayerQuitEvent(player, "bye"));

		verify(recognition).forget(STEVE);
		verify(deadOrAlive).forget(STEVE);
		verifyNoMoreInteractions(recognition, deadOrAlive);
	}

	@Test
	@DisplayName("it is a @ListenerHandler")
	void isAListener() {
		assertNotNull(RecognitionListener.class.getAnnotation(ListenerHandler.class), "@ListenerHandler");
	}

	@Test
	@DisplayName("exactly three @EventHandler methods (ArrestedEvent, WantedEndEvent, PlayerQuitEvent), all at MONITOR")
	void threeMonitorHandlers() {
		List<Method> handlers = Arrays.stream(RecognitionListener.class.getMethods())
		                              .filter(method -> method.isAnnotationPresent(EventHandler.class)).toList();

		assertEquals(3, handlers.size(), "three @EventHandler");
		assertEquals(List.of(ArrestedEvent.class, PlayerQuitEvent.class, WantedEndEvent.class),
		             handlers.stream().map(method -> method.getParameterTypes()[0])
		                     .sorted((a, b) -> a.getSimpleName().compareTo(b.getSimpleName())).toList());
		for (Method handler : handlers) {
			assertEquals(EventPriority.MONITOR, handler.getAnnotation(EventHandler.class).priority(), handler.getName());
		}
	}
}
