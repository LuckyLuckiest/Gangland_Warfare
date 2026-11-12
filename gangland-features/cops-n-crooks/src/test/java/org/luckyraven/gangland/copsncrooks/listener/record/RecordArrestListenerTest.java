package org.luckyraven.gangland.copsncrooks.listener.record;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.record.RecordEntry;
import org.luckyraven.gangland.copsncrooks.record.RecordFixture;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.record.RecordStatus;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.ALEX;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.STEVE;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** {@link RecordArrestListener} (0.22.0, P-REC-4, D-22-25): jail intake serves every OPEN crime; death and escape do not. */
@DisplayName("RecordArrestListener - arrest serves the record")
class RecordArrestListenerTest {

	private final RecordFixture fx = new RecordFixture();

	private Player player(java.util.UUID id, String name) {
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(id);
		when(player.getName()).thenReturn(name);
		return player;
	}

	@Test
	@DisplayName("an arrest marks every OPEN entry of that player SERVED, in every district; other players keep theirs")
	void arrestServesOpenEntries() {
		fx.record.write(STEVE, "Kill_Cop", 150, "Market");
		fx.record.write(STEVE, "Store_Robbery", 200, "Docks");
		fx.record.write(ALEX, "Car_Theft", 60, "Docks");

		new RecordArrestListener(fx.record).onArrested(new ArrestedEvent(player(STEVE, "Steve")));

		assertEquals(0L, fx.record.districtBounty(STEVE, "Market"));
		assertEquals(0L, fx.record.districtBounty(STEVE, "Docks"));
		assertTrue(fx.record.sheet(STEVE).stream().allMatch(e -> e.status() == RecordStatus.SERVED));
		assertEquals(2, fx.record.sheet(STEVE).size(), "kept on the sheet");
		assertEquals(600L, fx.record.districtBounty(ALEX, "Docks"));
	}

	@Test
	@DisplayName("a serve is logged at debug as 'RECORD served ... n=<count>'; an arrest with nothing open logs nothing")
	void serveIsLogged() {
		fx.record.write(STEVE, "Kill_Cop", 150, "Market");
		fx.record.write(STEVE, "Store_Robbery", 200, "Docks");

		try (RecordLogCapture capture = new RecordLogCapture(RecordArrestListener.class)) {
			RecordArrestListener listener = new RecordArrestListener(fx.record);
			listener.onArrested(new ArrestedEvent(player(STEVE, "Steve")));
			listener.onArrested(new ArrestedEvent(player(ALEX, "Alex")));

			List<String> lines = capture.lines("RECORD served");
			assertEquals(1, lines.size(), lines.toString());
			assertTrue(lines.get(0).contains("n=2"), lines.get(0));
		}
	}

	@Test
	@DisplayName("an arrest of a player with no record does nothing and does not throw")
	void arrestWithNothingOpen() {
		new RecordArrestListener(fx.record).onArrested(new ArrestedEvent(player(STEVE, "Steve")));

		assertTrue(fx.record.sheet(STEVE).isEmpty());
		assertTrue(fx.repo.saved.isEmpty());
	}

	@Test
	@DisplayName("death keeps the crimes OPEN: the listener handles ArrestedEvent only")
	void deathLeavesThemOpen() {
		fx.record.write(STEVE, "Kill_Cop", 150, "Market");

		List<Method> handlers = Arrays.stream(RecordArrestListener.class.getMethods())
		                              .filter(m -> m.isAnnotationPresent(EventHandler.class)).toList();

		assertEquals(1, handlers.size(), "one @EventHandler");
		assertEquals(ArrestedEvent.class, handlers.get(0).getParameterTypes()[0]);
		assertEquals(1500L, fx.record.districtBounty(STEVE, "Market"));
	}

	@Test
	@DisplayName("it is a @ListenerHandler")
	void isAListener() {
		assertNotNull(RecordArrestListener.class.getAnnotation(ListenerHandler.class), "@ListenerHandler");
	}

	@Test
	@DisplayName("the entries written after an arrest start OPEN again")
	void laterCrimeIsOpen() {
		RecordArrestListener listener = new RecordArrestListener(fx.record);
		fx.record.write(STEVE, "Kill_Cop", 150, "Market");
		listener.onArrested(new ArrestedEvent(player(STEVE, "Steve")));

		RecordEntry later = fx.record.write(STEVE, "Car_Theft", 60, "Market");

		assertEquals(RecordStatus.OPEN, later.status());
		assertEquals(600L, fx.record.districtBounty(STEVE, "Market"));
	}
}
