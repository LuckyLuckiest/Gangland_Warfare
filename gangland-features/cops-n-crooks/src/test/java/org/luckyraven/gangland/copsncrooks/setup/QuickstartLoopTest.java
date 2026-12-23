package org.luckyraven.gangland.copsncrooks.setup;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportAlerts;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportMessages;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportService;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportSettings;
import org.luckyraven.gangland.copsncrooks.jail.Jail;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.record.RecordFixture;
import org.luckyraven.gangland.copsncrooks.station.Station;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 post-merge gate item 5 (LOOP-1): the station that {@code /glw cop setup quickstart} creates is the one the
 * transport takes an admin-cuffed prisoner to, and the jail it links is the jail the intake books into. Real
 * {@link org.luckyraven.gangland.copsncrooks.station.StationRegistry} and {@link org.luckyraven.gangland.copsncrooks.jail.JailRegistry}
 * (through {@link SetupFixture}); the spawn manager is a mock.
 */
@DisplayName("Quickstart then a cuff - the quickstart station takes the prisoner and links the jail booked")
class QuickstartLoopTest {

	@TempDir(cleanup = CleanupMode.NEVER)
	Path tempDir;

	private SetupFixture fx;
	private Player       admin;

	@BeforeAll
	static void primeMessageStatics() throws ReflectiveOperationException {
		RecordFixture.primeMessageStatics();
	}

	@BeforeEach
	void setUp() throws IOException {
		fx    = new SetupFixture(tempDir);
		admin = fx.admin(); // stands at (5, 64, 5) of "world"

		when(fx.spawns.unwatchedNear(any())).thenReturn(fx.at(6, 64, 7));
		when(fx.spawns.spawnAtLocation(any(), anyInt(), anyBoolean())).thenReturn(mock(CopNpc.class));
		when(fx.spawns.getTierForWantedLevel(anyInt())).thenReturn(1);
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	private Player prisoner(double x, double z) {
		Player prisoner = mock(Player.class);
		when(prisoner.getUniqueId()).thenReturn(UUID.randomUUID());
		when(prisoner.getName()).thenReturn("Runner");
		when(prisoner.getLocation()).thenReturn(fx.at(x, 64, z));
		return prisoner;
	}

	private TransportService transport() {
		return new TransportService(mock(JavaPlugin.class), () -> TransportSettings.DEFAULT, fx.stations, fx.spawns,
		                            mock(NpcMarkManager.class), mock(DetainmentRegistry.class),
		                            mock(DetainmentService.class), mock(TransportAlerts.class),
		                            mock(TransportMessages.class), id -> null, () -> true, () -> 0L,
		                            mock(TransportService.Exits.class));
	}

	@Test
	@DisplayName("the quickstart station is the nearest station with a jail, and the transport accepts a cuffed prisoner there")
	void quickstartStation_takesACuffedPrisonerStandingAtIt() {
		fx.commands.quickstart(admin, "Downtown");
		Station station = fx.stations.byName("Downtown");
		assertNotNull(station);

		Player prisoner = prisoner(6, 6);

		assertEquals(station, fx.stations.nearest(prisoner.getLocation()));
		TransportService.Outcome outcome = transport().start(prisoner);
		assertTrue(outcome.isStarted(), "fallback: " + outcome.fallbackReason());
	}

	@Test
	@DisplayName("the station links the jail the quickstart built, the jail the intake books a cuffed prisoner into")
	void quickstartStation_linksTheBuiltJail() {
		fx.commands.quickstart(admin, "Downtown");
		Jail    jail    = fx.jails.getCells().get(0);
		Station station = fx.stations.byName("Downtown");

		assertEquals(jail.getId(), station.getJailId());
	}
}
