package org.luckyraven.gangland.turf.capture;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.turf.data.TurfRuntimeState;
import org.luckyraven.gangland.turf.state.TurfState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * T-1218: only SURVIVAL and ADVENTURE players count in a capture, on both sides, exactly like a dead player (no body
 * on the bar, and the presence clock restarts).
 */
@DisplayName("CaptureService - only survival and adventure players count (T-1218)")
class CaptureServiceGameModeTest {

	private static final long T0 = W2R2Harness.T0;

	private static Player joinAs(W2R2Harness h, int gangId, GameMode mode) {
		Player player = h.join(gangId);
		when(player.getGameMode()).thenReturn(mode);
		return player;
	}

	private static void contest(W2R2Harness h, double progress) {
		TurfRuntimeState state = h.state();
		state.setState(TurfState.CONTESTING);
		state.setChallengerGangId(2);
		state.setCaptureProgress(progress);
		state.setLastChallengerSeenAt(T0);
		state.setContestStartedAt(T0);
	}

	@Test
	@DisplayName("creativeAttacker_doesNotStartAContest")
	void creativeAttacker_doesNotStartAContest() {
		W2R2Harness h = new W2R2Harness(20, W2R2Harness.rules(0, 0, 0, 4));
		h.gang(1);
		h.gang(2);
		h.ownedBy(1);
		joinAs(h, 2, GameMode.CREATIVE);

		h.tick(T0);

		assertEquals(TurfState.IDLE, h.state().getState());
	}

	@Test
	@DisplayName("a spectator attacker does not start a contest on an unclaimed turf either")
	void spectatorAttacker_doesNotStartOnUnclaimed() {
		W2R2Harness h = new W2R2Harness(20, W2R2Harness.rules(0, 0, 0, 4));
		h.gang(2);
		h.unclaimed();
		joinAs(h, 2, GameMode.SPECTATOR);

		h.tick(T0);

		assertEquals(TurfState.IDLE, h.state().getState());
	}

	@Test
	@DisplayName("spectatorDefender_doesNotHoldTheBar")
	void spectatorDefender_doesNotHoldTheBar() {
		W2R2Harness h = new W2R2Harness(20, W2R2Harness.rules(0, 0, 0, 4));
		h.gang(1);
		h.gang(2);
		h.ownedBy(1);
		contest(h, 50.0);
		joinAs(h, 2, GameMode.SURVIVAL);
		joinAs(h, 1, GameMode.SPECTATOR);

		h.tick(T0);

		assertEquals(0, h.state().getDefendersInside());
		assertEquals(55.0, h.state().getCaptureProgress(), 1e-9);
	}

	@Test
	@DisplayName("a creative attacker inside a running contest adds nothing to the bar")
	void creativeAttacker_addsNothingToTheBar() {
		W2R2Harness h = new W2R2Harness(20, W2R2Harness.rules(0, 0, 0, 4));
		h.gang(1);
		h.gang(2);
		h.ownedBy(1);
		contest(h, 50.0);
		joinAs(h, 2, GameMode.SURVIVAL);
		joinAs(h, 2, GameMode.CREATIVE);

		h.tick(T0);

		assertEquals(55.0, h.state().getCaptureProgress(), 1e-9);
		assertEquals(1, (int) h.state().getChallengersInside().get(2));
	}

	@Test
	@DisplayName("adventurePlayer_counts: an ADVENTURE attacker starts a contest like a SURVIVAL one")
	void adventurePlayer_counts() {
		W2R2Harness h = new W2R2Harness(20, W2R2Harness.rules(0, 0, 0, 4));
		h.gang(1);
		h.gang(2);
		h.ownedBy(1);
		joinAs(h, 2, GameMode.ADVENTURE);

		h.tick(T0);

		assertEquals(TurfState.CONTESTING, h.state().getState());
		assertTrue(h.state().getChallengersInside().containsKey(2));
	}

	@Test
	@DisplayName("presence clock: time spent in creative does not count; the 15 s restart when he turns survival")
	void creativeTime_doesNotCountTowardPresence() {
		W2R2Harness h = new W2R2Harness(20, W2R2Harness.rules(15, 0, 0, 4));
		h.gang(1);
		h.gang(2);
		h.ownedBy(1);
		Player player = joinAs(h, 2, GameMode.CREATIVE);

		h.tick(T0);
		h.tick(T0 + 30_000L);
		when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
		h.tick(T0 + 31_000L);
		assertEquals(TurfState.IDLE, h.state().getState(), "just switched: still counting in");

		h.tick(T0 + 47_000L);
		assertEquals(TurfState.CONTESTING, h.state().getState(), "15 s of survival time passed");
	}
}
