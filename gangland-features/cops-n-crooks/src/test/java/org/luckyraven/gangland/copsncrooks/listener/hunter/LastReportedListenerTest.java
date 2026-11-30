package org.luckyraven.gangland.copsncrooks.listener.hunter;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.hunter.LastReported;
import org.luckyraven.gangland.events.crime.CrimeCommittedEvent;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.22.0 D-22-61: only crimes that survived the witness gate feed the last reported spot. */
@DisplayName("LastReportedListener")
class LastReportedListenerTest {

	private final UUID         id       = UUID.randomUUID();
	private final World        world    = mock(World.class);
	private final LastReported reported = new LastReported(() -> 42L);
	private final LastReportedListener listener = new LastReportedListener(reported);
	private final Player       player   = mock(Player.class);

	LastReportedListenerTest() {
		when(player.getUniqueId()).thenReturn(id);
	}

	@Test
	@DisplayName("cancelledCrimeIgnored: a cancelled CrimeCommittedEvent does not update; an uncancelled one stores location and time")
	void cancelledCrimeIgnored() {
		CrimeCommittedEvent cancelled = new CrimeCommittedEvent(player, "Car_Theft", new Location(world, 1, 64, 1), false, 0);
		cancelled.setCancelled(true);

		listener.onCrime(cancelled);
		assertNull(reported.get(id), "a cancelled crime counts for nothing");

		listener.onCrime(new CrimeCommittedEvent(player, "Car_Theft", new Location(world, 7, 64, 9), false, 0));

		assertNotNull(reported.get(id));
		assertEquals(new Location(world, 7, 64, 9), reported.get(id).location());
		assertEquals(42L, reported.get(id).at());
	}

	@Test
	@DisplayName("the handler is MONITOR and ignoreCancelled, so Bukkit never delivers a cancelled crime")
	void monitorIgnoreCancelled() throws NoSuchMethodException {
		EventHandler annotation = LastReportedListener.class.getMethod("onCrime", CrimeCommittedEvent.class)
		                                                    .getAnnotation(EventHandler.class);

		assertEquals(EventPriority.MONITOR, annotation.priority());
		assertTrue(annotation.ignoreCancelled());
	}
}
