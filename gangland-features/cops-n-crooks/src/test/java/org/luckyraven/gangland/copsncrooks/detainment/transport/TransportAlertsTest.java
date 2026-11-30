package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.patrol.PatrolFixture;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.station.Station;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.22.0 lane transport (P-TRANS-3): the gang alert. */
@DisplayName("TransportAlerts - the prisoner's gang hears where he is taken")
class TransportAlertsTest {

	private PatrolFixture    fx;
	private TransportMessages messages;
	private GangMembership   gangs;
	private List<Player>     online;
	private Player           prisoner;
	private Player           mate;
	private Player           ally;
	private Player           stranger;
	private TransportLeg     leg;
	private TransportSettings settings;
	private TransportAlerts  alerts;

	@BeforeEach
	void setUp() {
		fx       = new PatrolFixture();
		messages = mock(TransportMessages.class);
		gangs    = mock(GangMembership.class);
		online   = new ArrayList<>();
		settings = TransportFixture.SETTINGS;

		prisoner = fx.player(120, -40);
		mate     = fx.player(300, 300);
		ally     = fx.player(-300, 300);
		stranger = fx.player(10, 10);
		online.addAll(List.of(prisoner, mate, ally, stranger));
		for (Player player : online) {
			when(gangs.alliedOrSame(prisoner.getUniqueId(), player.getUniqueId())).thenReturn(player != stranger);
		}
		when(messages.format(any(), anyMap())).thenAnswer(inv -> "ALERT " + inv.getArgument(1));

		Station station = mock(Station.class);
		when(station.getName()).thenReturn("Northside Station");
		CopNpc driver = fx.cop(CopState.IDLE, 0, 0, fx.at(0, 0));
		leg = new TransportLeg(prisoner.getUniqueId(), driver, List.of(), station, fx.clock[0]);

		alerts = newAlerts();
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	private TransportAlerts newAlerts() {
		return new TransportAlerts(() -> settings, gangs, () -> online, id -> id.equals(prisoner.getUniqueId()) ?
		                                                                       prisoner : null,
		                           messages, () -> fx.clock[0]);
	}

	private void sentTo(Player player, int times) {
		verify(player, times(times)).sendMessage(anyString());
	}

	@Test
	@DisplayName("announce tells the gang mate and the ally, not the stranger and not the prisoner himself")
	void gangMatesAndAlliesOnly() {
		alerts.announce(leg);

		sentTo(mate, 1);
		sentTo(ally, 1);
		sentTo(stranger, 0);
		sentTo(prisoner, 0);
	}

	@Test
	@DisplayName("the line carries the prisoner's name, the station and his block x and z")
	void alertNamesPrisonerStationAndCoordinates() {
		when(prisoner.getName()).thenReturn("Steve");

		alerts.announce(leg);

		@SuppressWarnings("unchecked") ArgumentCaptor<Map<String, String>> values = ArgumentCaptor.forClass(Map.class);
		verify(messages, times(2)).format(eq(TransportFixture.key("ALERT")), values.capture());
		Map<String, String> map = values.getValue();
		assertEquals("Steve", map.get("player"));
		assertEquals("Northside Station", map.get("station"));
		assertEquals("120", map.get("x"));
		assertEquals("-40", map.get("z"));
	}

	@Test
	@DisplayName("it repeats every Alert.Interval_Seconds while the leg runs, and not in between")
	void repeatsEveryInterval() {
		alerts.announce(leg);

		fx.clock[0] += 5_000L;
		alerts.tick(leg);
		sentTo(mate, 1);

		fx.clock[0] += 5_000L;
		alerts.tick(leg);
		sentTo(mate, 2);

		fx.clock[0] += 9_999L;
		alerts.tick(leg);
		sentTo(mate, 2);

		fx.clock[0] += 1L;
		alerts.tick(leg);
		sentTo(mate, 3);
		assertEquals(fx.clock[0], leg.getLastAlertAt());
	}

	@Test
	@DisplayName("Alert.Interval_Seconds comes from the settings: at 3 the repeat is due after 3 s and not before")
	void intervalFromSettings() {
		settings = new TransportSettings(true, 2, 4.0, 300.0, 180, true, 3);
		alerts.announce(leg);

		fx.clock[0] += 2_999L;
		alerts.tick(leg);
		sentTo(mate, 1);

		fx.clock[0] += 1L;
		alerts.tick(leg);
		sentTo(mate, 2);
	}

	@Test
	@DisplayName("a tick before any announce sends the first alert")
	void tickWithoutAnnounce_sendsFirst() {
		alerts.tick(leg);

		sentTo(mate, 1);
	}

	@Test
	@DisplayName("Alert.Enabled false: nobody is told, at the start or later")
	void disabled_silent() {
		settings = new TransportSettings(true, 2, 4.0, 300.0, 180, false, 10);

		alerts.announce(leg);
		fx.clock[0] += 60_000L;
		alerts.tick(leg);

		sentTo(mate, 0);
		sentTo(ally, 0);
	}

	@Test
	@DisplayName("the gang module absent (nobody is anybody's mate): nobody is told and nothing throws")
	void noGangView_silent() {
		when(gangs.alliedOrSame(any(UUID.class), any(UUID.class))).thenReturn(false);

		alerts.announce(leg);

		sentTo(mate, 0);
		sentTo(ally, 0);
	}

	@Test
	@DisplayName("an offline prisoner has nobody to alert about: nothing is sent")
	void offlinePrisoner_nothingSent() {
		TransportAlerts gone = new TransportAlerts(() -> settings, gangs, () -> online, id -> null, messages,
		                                           () -> fx.clock[0]);

		gone.announce(leg);

		sentTo(mate, 0);
		verify(messages, never()).format(any(), anyMap());
	}

	@Test
	@DisplayName("a mate who left (not in the online list) is not told")
	void offlineMate_notTold() {
		online.remove(mate);

		alerts.announce(leg);

		sentTo(mate, 0);
		sentTo(ally, 1);
	}

	@Test
	@DisplayName("a prisoner whose location is in another world still yields x and z (no throw)")
	void prisonerLocationAnyWorld() {
		when(prisoner.getLocation()).thenReturn(new Location(null, 5, 64, 6));

		alerts.announce(leg);

		sentTo(mate, 1);
	}
}
