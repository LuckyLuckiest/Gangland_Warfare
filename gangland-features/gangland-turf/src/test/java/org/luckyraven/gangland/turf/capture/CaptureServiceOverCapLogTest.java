package org.luckyraven.gangland.turf.capture;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.turf.data.TurfRuntimeState;
import org.luckyraven.gangland.turf.state.TurfState;
import org.luckyraven.keystone.logging.Logger;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * cnc232-TURF-2 debug contract: an over-cap cancel logs {@code CAPTURE overcap turf=<id> gang=<id>}.
 */
@DisplayName("CaptureService - over-cap debug line (cnc232-TURF-2)")
class CaptureServiceOverCapLogTest {

	private final List<String> lines = new ArrayList<>();

	private org.apache.logging.log4j.core.Logger logger;
	private Level                                savedLevel;
	private AbstractAppender                     capture;

	@BeforeEach
	void setUp() {
		logger     = (org.apache.logging.log4j.core.Logger) Logger.getLogger(CaptureService.class);
		savedLevel = logger.getLevel();
		capture    = new AbstractAppender("capture-overcap", null, null, true, org.apache.logging.log4j.core.config.Property.EMPTY_ARRAY) {
			@Override
			public void append(LogEvent event) {
				lines.add(event.getMessage().getFormattedMessage());
			}
		};
		capture.start();
		Configurator.setLevel(logger.getName(), Level.DEBUG);
		logger.addAppender(capture);
	}

	@AfterEach
	void tearDown() {
		logger.removeAppender(capture);
		Configurator.setLevel(logger.getName(), savedLevel);
	}

	@Test
	@DisplayName("capFillsMidContest_logsOverCapLine: the cancel emits CAPTURE overcap turf=<id> gang=2")
	void capFillsMidContest_logsOverCapLine() {
		W2R2Harness h = new W2R2Harness(20, W2R2Harness.rules(0, 0, 0, 4));
		h.gang(1);
		h.gang(2);
		h.ownedBy(1);
		TurfRuntimeState state = h.state();
		state.setState(TurfState.CONTESTING);
		state.setChallengerGangId(2);
		state.setCaptureProgress(40.0);
		state.setLastChallengerSeenAt(W2R2Harness.T0);
		state.setContestStartedAt(W2R2Harness.T0);
		h.join(2);
		h.cap.put(2, 1);
		h.owned.put(2, 1);

		h.tick(W2R2Harness.T0);

		String expected = "CAPTURE overcap turf=" + h.turf.getId() + " gang=2";
		assertTrue(lines.contains(expected), "expected line '" + expected + "' in " + lines);
	}
}
