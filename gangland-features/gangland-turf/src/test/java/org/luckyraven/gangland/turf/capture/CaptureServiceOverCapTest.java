package org.luckyraven.gangland.turf.capture;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.turf.data.TurfRuntimeState;
import org.luckyraven.gangland.turf.events.TurfCaptureFailedEvent;
import org.luckyraven.gangland.turf.state.TurfState;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * T-1216 over-cap half: a contest whose attacking gang fills its turf cap stops at once with OVER_CAP, so the
 * attackers can be told why instead of reading a silent CANCELLED at 100. A disbanded challenger stays CANCELLED.
 */
@DisplayName("CaptureService - the cap filling mid-contest ends it at once (T-1216)")
class CaptureServiceOverCapTest {

	private static final long T0 = W2R2Harness.T0;

	private static void contest(W2R2Harness h, double progress) {
		TurfRuntimeState state = h.state();
		state.setState(TurfState.CONTESTING);
		state.setChallengerGangId(2);
		state.setCaptureProgress(progress);
		state.setLastChallengerSeenAt(T0);
		state.setContestStartedAt(T0);
	}

	private static W2R2Harness setUp() {
		W2R2Harness h = new W2R2Harness(20, W2R2Harness.rules(0, 0, 0, 4));
		h.gang(1);
		h.gang(2);
		h.ownedBy(1);
		return h;
	}

	@Test
	@DisplayName("capFillsMidContest_endsAtOnceOverCap: at 40 % the next tick fails OVER_CAP and the turf is IDLE")
	void capFillsMidContest_endsAtOnceOverCap() {
		W2R2Harness h = setUp();
		contest(h, 40.0);
		h.join(2);
		h.tick(T0);
		assertEquals(TurfState.CONTESTING, h.state().getState(), "cap not full yet");

		h.cap.put(2, 1);
		h.owned.put(2, 1);
		h.tick(T0 + 1_000L);

		assertEquals(List.of(TurfCaptureFailedEvent.Reason.OVER_CAP), h.failedReasons());
		assertEquals(TurfState.IDLE, h.state().getState());
		assertEquals(0.0, h.state().getCaptureProgress(), 1e-9, "the bar is reset, it never reaches 100");
		assertEquals(1, (int) h.turf.getOwnerGangId(), "the owner keeps the turf");
	}

	@Test
	@DisplayName("the failed event names the challenger so the notifier can tell the attackers")
	void overCap_eventCarriesTheChallenger() {
		W2R2Harness h = setUp();
		contest(h, 40.0);
		h.join(2);
		h.cap.put(2, 1);
		h.owned.put(2, 1);

		h.tick(T0);

		assertEquals(List.of(TurfCaptureFailedEvent.Reason.OVER_CAP), h.failedReasons());
		TurfCaptureFailedEvent failed = (TurfCaptureFailedEvent) h.lastEvents.get(0);
		assertEquals(TurfCaptureFailedEvent.Reason.OVER_CAP, failed.getReason());
		assertEquals(2, failed.getChallengerGangId());
	}

	@Test
	@DisplayName("the cap filling when the bar would reach 100 also ends OVER_CAP, never CANCELLED")
	void capFilledAtOneHundred_isOverCap() {
		W2R2Harness h = setUp();
		contest(h, 99.0);
		h.join(2);
		h.cap.put(2, 1);
		h.owned.put(2, 1);

		h.tick(T0);

		assertEquals(List.of(TurfCaptureFailedEvent.Reason.OVER_CAP), h.failedReasons());
		assertEquals(1, (int) h.turf.getOwnerGangId());
	}

	@Test
	@DisplayName("a cap that still has room lets the contest run on")
	void capWithRoom_contestRunsOn() {
		W2R2Harness h = setUp();
		contest(h, 40.0);
		h.join(2);
		h.cap.put(2, 3);
		h.owned.put(2, 2);

		h.tick(T0);

		assertEquals(TurfState.CONTESTING, h.state().getState());
		assertEquals(List.of(), h.failedReasons());
		assertEquals(45.0, h.state().getCaptureProgress(), 1e-9);
	}

	@Test
	@DisplayName("disbandedChallenger_staysCancelled: a challenger gang that is gone cancels silently as before")
	void disbandedChallenger_staysCancelled() {
		W2R2Harness h = new W2R2Harness(20, W2R2Harness.rules(0, 0, 0, 4));
		h.gang(1);
		h.ownedBy(1);
		contest(h, 99.0);
		h.join(2);
		h.cap.put(2, 0); // production cap of a missing gang is 0 (TurfModuleConfig:197)

		h.tick(T0);

		assertEquals(List.of(TurfCaptureFailedEvent.Reason.CANCELLED), h.failedReasons());
		assertEquals(TurfState.IDLE, h.state().getState());
	}

	@Test
	@DisplayName("disbandedChallenger_midContest_isNotOverCap: a missing gang has cap 0 but is not a cap failure")
	void disbandedChallenger_midContest_isNotOverCap() {
		W2R2Harness h = new W2R2Harness(20, W2R2Harness.rules(0, 0, 0, 4));
		h.gang(1);
		h.ownedBy(1);
		contest(h, 40.0);
		h.join(2);
		h.cap.put(2, 0); // production cap of a missing gang is 0 (TurfModuleConfig:197)

		h.tick(T0);

		assertEquals(List.of(), h.failedReasons());
		assertEquals(TurfState.CONTESTING, h.state().getState());
	}
}
