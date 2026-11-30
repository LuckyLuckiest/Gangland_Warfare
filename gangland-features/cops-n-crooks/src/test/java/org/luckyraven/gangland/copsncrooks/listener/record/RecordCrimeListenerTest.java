package org.luckyraven.gangland.copsncrooks.listener.record;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.record.RecordEntry;
import org.luckyraven.gangland.copsncrooks.record.RecordFixture;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfig;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfigLoader;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.events.crime.CrimeCommittedEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.STEVE;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link RecordCrimeListener} (0.22.0, P-REC-1, P-REC-2, D-22-24): an uncancelled crime is written with the heat
 * table's base weight and the district at the crime spot.
 */
@DisplayName("RecordCrimeListener - crimes onto the record")
class RecordCrimeListenerTest {

	private final RecordFixture fx = new RecordFixture();

	private Player player;
	private Location spot;

	@BeforeEach
	void setUp() {
		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(STEVE);
		when(player.getName()).thenReturn("Steve");
		spot = new Location(RecordFixture.world("world"), 10, 64, 10);
	}

	private RecordCrimeListener listener(PlaceNames places) {
		ChaseConfigLoader config = mock(ChaseConfigLoader.class);
		when(config.get()).thenReturn(ChaseConfig.DEFAULT);
		return new RecordCrimeListener(fx.record, () -> fx.settings, config, places);
	}

	private CrimeCommittedEvent crime(String id) {
		return new CrimeCommittedEvent(player, id, spot, true, 1);
	}

	private List<RecordEntry> written() {
		return fx.record.sheet(STEVE);
	}

	@Test
	@DisplayName("a write is logged at debug as 'RECORD write ... crime=<id> heat=<n> district=<name>' (sandbox rows grep it)")
	void writeIsLogged() {
		try (RecordLogCapture capture = new RecordLogCapture(RecordCrimeListener.class)) {
			listener(RecordFixture.placesWith(RecordFixture.district("Market", 500))).onCrime(crime("Store_Robbery"));
			listener(RecordFixture.placesWith(RecordFixture.district("Market", 500)))
					.onCrime(new CrimeCommittedEvent(player, "Not_A_Crime", spot, true, 1));

			List<String> lines = capture.lines("RECORD write");
			assertEquals(1, lines.size(), "a crime with no heat weight writes and logs nothing: " + lines);
			assertTrue(lines.get(0).contains("crime=Store_Robbery") && lines.get(0).contains("heat=200") &&
			           lines.get(0).contains("district=Market"), lines.get(0));
		}
	}

	@Test
	@DisplayName("Store_Robbery in Market: one OPEN entry, heat 200 (the heat table's base weight), district Market")
	void writesCrimeWithHeatAndDistrict() {
		listener(RecordFixture.placesWith(RecordFixture.district("Market", 500))).onCrime(crime("Store_Robbery"));

		assertEquals(1, written().size());
		RecordEntry entry = written().get(0);
		assertEquals("Store_Robbery", entry.crimeId());
		assertEquals(200, entry.heat());
		assertEquals("Market", entry.district());
		assertEquals(2000L, fx.record.districtBounty(STEVE, "Market"));
	}

	@Test
	@DisplayName("Kill_Cop weighs 150 (read from the shipped heat table, not copied)")
	void killCopHeat() {
		listener(RecordFixture.placesWith(RecordFixture.district("Market", 500))).onCrime(crime("Kill_Cop"));

		assertEquals(150, written().get(0).heat());
	}

	@Test
	@DisplayName("a smaller non-district region over the spot does not hide the district around it")
	void smallerNonDistrictRegionDoesNotHideTheDistrict() {
		listener(RecordFixture.placesWith(RecordFixture.plain("Alley", 5), RecordFixture.district("Market", 500)))
				.onCrime(crime("Car_Theft"));

		assertEquals("Market", written().get(0).district());
	}

	@Test
	@DisplayName("no district at the spot, or a district with a blank name: written under Record.No_District ('City')")
	void noDistrictUsesCity() {
		listener(new PlaceNames()).onCrime(crime("Car_Theft"));
		listener(RecordFixture.placesWith(RecordFixture.district("", 500))).onCrime(crime("Car_Theft"));

		assertEquals(List.of("City", "City"), written().stream().map(RecordEntry::district).toList());
	}

	@Test
	@DisplayName("a crime spot without a world is written under 'City' and does not throw")
	void nullWorldWritesCity() {
		CrimeCommittedEvent event = new CrimeCommittedEvent(player, "Car_Theft", new Location(null, 1, 2, 3), true, 1);

		listener(RecordFixture.placesWith(RecordFixture.district("Market", 500))).onCrime(event);

		assertEquals("City", written().get(0).district());
	}

	@Test
	@DisplayName("a cancelled crime writes nothing (and the handler is MONITOR with ignoreCancelled, so Bukkit never offers it one)")
	void cancelledCrimeNotWritten() {
		CrimeCommittedEvent event = crime("Kill_Cop");
		event.setCancelled(true);

		listener(RecordFixture.placesWith(RecordFixture.district("Market", 500))).onCrime(event);

		assertTrue(written().isEmpty());
	}

	@Test
	@DisplayName("Record.Enabled false writes nothing; turning it back on writes again")
	void disabledWritesNothing() {
		fx.settings = RecordFixture.with(false, 10.0, 1000, 10000, 0.25, 1.0);
		RecordCrimeListener listener = listener(RecordFixture.placesWith(RecordFixture.district("Market", 500)));

		listener.onCrime(crime("Kill_Cop"));
		assertTrue(written().isEmpty());

		fx.settings = RecordFixture.spec();
		listener.onCrime(crime("Kill_Cop"));
		assertEquals(1, written().size());
	}

	@Test
	@DisplayName("a crime id the heat table has no weight for (0) is not written")
	void unweightedCrimeNotWritten() {
		listener(RecordFixture.placesWith(RecordFixture.district("Market", 500))).onCrime(crime("Jaywalking"));

		assertTrue(written().isEmpty());
	}

	@Test
	@DisplayName("it is a @ListenerHandler with one @EventHandler on CrimeCommittedEvent: MONITOR, ignoreCancelled")
	void isAMonitorListener() throws NoSuchMethodException {
		assertNotNull(RecordCrimeListener.class.getAnnotation(ListenerHandler.class), "@ListenerHandler");

		Method       handler = RecordCrimeListener.class.getMethod("onCrime", CrimeCommittedEvent.class);
		EventHandler event   = handler.getAnnotation(EventHandler.class);

		assertNotNull(event, "@EventHandler");
		assertEquals(EventPriority.MONITOR, event.priority());
		assertTrue(event.ignoreCancelled());
	}
}
