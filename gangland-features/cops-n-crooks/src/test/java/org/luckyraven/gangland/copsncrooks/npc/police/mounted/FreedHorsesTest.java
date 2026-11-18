package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.config.MountedSettings;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-MNT-4/5: the freed vanilla horse. A player found riding it (passenger poll on the 1 Hz sweep, D-23-07: no mount
 * event) commits {@code Horse_Theft} once and keeps the horse; an untaken one is removed after
 * {@code Free_Horse_Seconds}; an invalid one is dropped (D-23-23).
 */
@DisplayName("MountedUnits - freed horses: theft poll, expiry")
class FreedHorsesTest {

	private MountedFixture fx;
	private MountedLog     log;

	@BeforeEach
	void setUp() {
		fx  = new MountedFixture();
		log = new MountedLog();
	}

	@AfterEach
	void tearDown() {
		log.close();
	}

	private Player rides(Horse horse, String name) {
		Player thief = fx.player(name);
		when(horse.getPassengers()).thenReturn(List.<Entity>of(thief));
		return thief;
	}

	@Test
	@DisplayName("playerPassenger_commitsTheftOnce: a player riding a freed horse -> Horse_Theft committed once at the horse, the horse becomes persistent (P-MNT-4)")
	void playerPassenger_commitsTheftOnce() {
		Horse  free  = fx.knockOffByDeath();
		Player thief = rides(free, "Thief");
		fx.sweep();
		fx.sweepTask().run();
		Location at = free.getLocation();
		verify(fx.crimes, times(1)).commit(eq(thief), eq("Horse_Theft"), eq(at));
		verify(free).setPersistent(true);
		assertEquals(1, log.matching("MOUNTED Thief cop=\\d+ horse=\\d+ state=stolen at=\\d+,\\d+,\\d+").size(), log.lines.toString());
	}

	@Test
	@DisplayName("the stolen horse is his: never removed by the expiry, and endAll leaves it alone")
	void stolenHorse_neverRemoved() {
		Horse free = fx.knockOffByDeath();
		rides(free, "Thief");
		fx.sweep();
		fx.advanceSeconds(500);
		fx.sweepTask().run();
		fx.units.endAll();
		verify(free, never()).remove();
	}

	@Test
	@DisplayName("npcPassenger_noTheft: a Citizens NPC riding the freed horse commits nothing and does not claim it")
	void npcPassenger_noTheft() {
		Horse  free = fx.knockOffByDeath();
		Player npc  = fx.player("Npc");
		when(npc.hasMetadata("NPC")).thenReturn(true);
		when(free.getPassengers()).thenReturn(List.<Entity>of(npc));
		fx.sweep();
		verify(fx.crimes, never()).commit(any(), anyString(), any(Location.class));
		verify(fx.crimes, never()).commit(any(), anyString(), any(Location.class), anyBoolean(), anyInt());
		verify(free, never()).setPersistent(true);
	}

	@Test
	@DisplayName("a non-player passenger (a mob) commits nothing")
	void mobPassenger_noTheft() {
		Horse free = fx.knockOffByDeath();
		when(free.getPassengers()).thenReturn(List.<Entity>of(mock(Entity.class)));
		fx.sweep();
		verify(fx.crimes, never()).commit(any(), anyString(), any(Location.class));
	}

	@Test
	@DisplayName("untakenExpires: a freed horse nobody took is removed at freedAt + 120 s, kept at 119 s (P-MNT-5)")
	void untakenExpires() {
		Horse free = fx.knockOffByDeath();
		fx.sweep();
		fx.advanceSeconds(119);
		fx.sweepTask().run();
		verify(free, never()).remove();
		fx.advanceSeconds(1);
		fx.sweepTask().run();
		verify(free, times(1)).remove();
		fx.sweepTask().run();
		verify(free, times(1)).remove();
		assertEquals(1, log.matching("MOUNTED Bandit cop=\\d+ horse=\\d+ state=expired at=\\d+,\\d+,\\d+").size(), log.lines.toString());
	}

	@Test
	@DisplayName("Free_Horse_Seconds is read from Cops.Mounted: 30 s expires at 30 s")
	void expiryFollowsSettings() {
		fx.settings.set(new MountedSettings(true, 2, 1.6, 0.25, 30, 24.0));
		Horse free = fx.knockOffByDeath();
		fx.sweep();
		fx.advanceSeconds(29);
		fx.sweepTask().run();
		verify(free, never()).remove();
		fx.advanceSeconds(1);
		fx.sweepTask().run();
		verify(free).remove();
	}

	@Test
	@DisplayName("a freed horse that died or was removed is dropped: no remove, and a later passenger commits nothing")
	void deadFreedHorse_untracked() {
		Horse free = fx.knockOffByDeath();
		when(free.isValid()).thenReturn(false);
		when(free.isDead()).thenReturn(true);
		fx.sweep();
		rides(free, "Late");
		fx.sweepTask().run();
		fx.advanceSeconds(500);
		fx.sweepTask().run();
		verify(free, never()).remove();
		verify(fx.crimes, never()).commit(any(), anyString(), any(Location.class));
	}

	@Test
	@DisplayName("T-1073 (C-101) a freed horse found dead or removed is dropped with one 'state=gone valid=<isValid>' line, never silently")
	void deadFreedHorse_logsGoneOnce() {
		Horse free = fx.knockOffByDeath();
		when(free.isValid()).thenReturn(false);
		when(free.isDead()).thenReturn(true);
		fx.sweep();
		fx.sweepTask().run();
		fx.sweepTask().run();
		assertEquals(1, log.matching("MOUNTED Bandit cop=\\d+ horse=\\d+ state=gone valid=false at=-?\\d+,-?\\d+,-?\\d+").size(),
		             log.lines.toString());
	}

	@Test
	@DisplayName("C-90 D-231-11 T-1060: a freed horse whose chunk unloaded (not valid, not dead) stays tracked and is removed through the server lookup at expiry")
	void unloadedFreedHorse_keptThenRemovedOnHeldReference() {
		Horse free = fx.knockOffByDeath();
		when(free.isValid()).thenReturn(false);
		when(free.isDead()).thenReturn(false);
		Entity live = mock(Entity.class);
		when(fx.server.getEntity(free.getUniqueId())).thenReturn(live);
		fx.sweep();
		fx.advanceSeconds(60);
		fx.sweepTask().run();
		verify(free, never()).remove();
		fx.advanceSeconds(60);
		fx.sweepTask().run();
		verify(free, times(1)).remove();
		fx.sweepTask().run();
		verify(free, times(1)).remove();
		assertEquals(1, log.matching("MOUNTED Bandit cop=\\d+ horse=\\d+ state=expired at=\\d+,\\d+,\\d+").size(), log.lines.toString());
	}

	@Test
	@DisplayName("C-90 T-1060: a freed horse that was briefly not valid and is valid again before expiry is still stealable")
	void unloadedFreedHorse_reloadedStillStolen() {
		Horse free = fx.knockOffByDeath();
		when(free.isValid()).thenReturn(false);
		fx.sweep();
		fx.sweepTask().run();
		when(free.isValid()).thenReturn(true);
		Player thief = rides(free, "Thief");
		fx.sweepTask().run();
		verify(fx.crimes, times(1)).commit(eq(thief), eq("Horse_Theft"), any(Location.class));
	}

	@Test
	@DisplayName("C-90 T-1060: an unloaded freed horse the server no longer knows expires without an exception, once")
	void unloadedFreedHorse_gone_expiresQuietly() {
		Horse free = fx.knockOffByDeath();
		when(free.isValid()).thenReturn(false);
		when(fx.server.getEntity(free.getUniqueId())).thenReturn(null);
		fx.sweep();
		fx.advanceSeconds(500);
		org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> fx.sweepTask().run());
		org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> fx.sweepTask().run());
		verify(free, times(1)).remove();
	}

	@Test
	@DisplayName("endAll removes untaken freed horses (the stolen one is covered above)")
	void endAll_removesUntaken() {
		Horse free = fx.knockOffByDeath();
		fx.units.endAll();
		verify(free).remove();
	}
}
