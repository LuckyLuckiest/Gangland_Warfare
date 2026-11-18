package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.logging.Logger;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pre-gate r15 minor m1 (council C-109): the stuck-teleport and stuck-recall debug lines must be written. */
class K9ControllerStuckLogTest {

	private final List<String> lines = new ArrayList<>();

	private K9Fixture                            fx;
	private org.apache.logging.log4j.core.Logger logger;
	private Level                                savedLevel;
	private AbstractAppender                     capture;

	@BeforeEach
	void setUp() {
		fx         = new K9Fixture();
		logger     = (org.apache.logging.log4j.core.Logger) Logger.getLogger(K9Controller.class);
		savedLevel = logger.getLevel();
		capture    = new AbstractAppender("k9-stuck-capture", null, null, true) {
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

	private boolean logged(String text) {
		return lines.stream().anyMatch((String l) -> l.contains(text));
	}

	@Test
	@DisplayName("m1 heel, a frozen unwatched dog is teleported to its handler: the stuck-teleport line is written")
	void teleportToHandler_isLogged() {
		fx.spawnPair();
		fx.moveDog(20);

		for (int i = 0; i < 6; i++) {
			fx.tick();
		}

		assertTrue(logged("stuck-teleport to handler"), "lines: " + lines);
	}

	@Test
	@DisplayName("m1 track, a frozen dog on a far goal is recalled: the stuck-recall line is written")
	void recallFromTrack_isLogged() {
		fx.sendTrack();
		fx.moveTarget(80);
		fx.moveDog(20);

		for (int i = 0; i < 6; i++) {
			fx.tick();
		}

		assertTrue(logged("stuck-teleport recall from TRACK"), "lines: " + lines);
	}
}
