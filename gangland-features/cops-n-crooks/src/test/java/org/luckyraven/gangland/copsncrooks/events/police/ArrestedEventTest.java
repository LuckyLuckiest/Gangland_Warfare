package org.luckyraven.gangland.copsncrooks.events.police;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

/** 0.22.0 licence lane: {@link ArrestedEvent} carries the origin, the captor and the fine paid; the old constructor stays. */
@DisplayName("ArrestedEvent - origin, captor, fine")
class ArrestedEventTest {

	private final Player player = mock(Player.class);

	@Test
	@DisplayName("the one-argument constructor (RecordArrestListener and friends) reads CUFFED, no captor, 0")
	void oneArgConstructorIsCuffed() {
		ArrestedEvent event = new ArrestedEvent(player);

		assertSame(player, event.getPlayer());
		assertEquals(ArrestOrigin.CUFFED, event.getOrigin());
		assertNull(event.getCaptor());
		assertEquals(0.0, event.getFinePaid());
	}

	@Test
	@DisplayName("the four-argument constructor carries the origin, the captor and the fine paid")
	void fourArgConstructorCarriesEverything() {
		UUID hunter = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

		ArrestedEvent event = new ArrestedEvent(player, ArrestOrigin.DEAD_OR_ALIVE, hunter, 2500.5);

		assertSame(player, event.getPlayer());
		assertEquals(ArrestOrigin.DEAD_OR_ALIVE, event.getOrigin());
		assertEquals(hunter, event.getCaptor());
		assertEquals(2500.5, event.getFinePaid());
	}

	@Test
	@DisplayName("a null captor is allowed (a cop arrest)")
	void nullCaptorAllowed() {
		ArrestedEvent event = new ArrestedEvent(player, ArrestOrigin.BUSTED_DOWNED, null, 0);

		assertNull(event.getCaptor());
		assertEquals(ArrestOrigin.BUSTED_DOWNED, event.getOrigin());
	}
}
