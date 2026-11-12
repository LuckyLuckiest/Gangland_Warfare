package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup.TurfPlace;
import org.luckyraven.keystone.logging.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Owner brief logLines of HEAT-1: the acceptance greps GANGHEAT / RAID start / RAID end lines by turf name. */
@DisplayName("Gang heat - brief log lines")
class GangHeatLogLinesTest {

	private static final int       GANG = 7;
	private static final TurfPlace EAST = new TurfPlace(1, GANG, "Eastside");

	private final List<String> lines = new ArrayList<>();
	private final List<org.apache.logging.log4j.core.Logger> loggers = new ArrayList<>();
	private final List<Level> saved = new ArrayList<>();
	private AbstractAppender capture;

	@BeforeEach
	void setUp() {
		capture = new AbstractAppender("heat-capture", null, null, true) {
			@Override
			public void append(LogEvent event) {
				lines.add(event.getMessage().getFormattedMessage());
			}
		};
		capture.start();
		for (Class<?> type : List.of(GangHeatMeter.class, RaidService.class)) {
			org.apache.logging.log4j.core.Logger logger = (org.apache.logging.log4j.core.Logger) Logger.getLogger(type);
			loggers.add(logger);
			saved.add(logger.getLevel());
			Configurator.setLevel(logger.getName(), Level.DEBUG);
			logger.addAppender(capture);
		}
	}

	@AfterEach
	void tearDown() {
		for (int i = 0; i < loggers.size(); i++) {
			loggers.get(i).removeAppender(capture);
			Configurator.setLevel(loggers.get(i).getName(), saved.get(i));
		}
	}

	private boolean logged(String regex) {
		return lines.stream().anyMatch(line -> line.matches(regex));
	}

	@Test
	@DisplayName("adding heat logs 'GANGHEAT Eastside +<n> = <total>' with the turf name")
	void heatLineNamesTheTurf() {
		GangHeatMeter meter = new GangHeatMeter(() -> GangHeatSettings.DEFAULT, () -> 1_000L, turf -> {
		});

		meter.add(EAST, 3);

		assertTrue(logged("GANGHEAT Eastside [+]3([.]0)? = 3([.]0)?"), "lines were " + lines);
	}

	@Test
	@DisplayName("an activating raid logs 'RAID start Eastside members=1' and its end 'RAID end Eastside result=LOST'")
	void raidLinesNameTurfMembersAndResult() {
		UUID alice = UUID.randomUUID();
		UUID bob   = UUID.randomUUID();
		RaidService.Hooks hooks = mock(RaidService.Hooks.class);
		when(hooks.onlineMembers(GANG)).thenReturn(List.of(alice, bob));
		when(hooks.inside(alice, 1)).thenReturn(true);
		when(hooks.inside(bob, 1)).thenReturn(false);
		when(hooks.gangOf(alice)).thenReturn(GANG);
		GangHeatMeter meter = new GangHeatMeter(() -> GangHeatSettings.DEFAULT, () -> 1_000L, turf -> {
		});
		RaidService raids = new RaidService(() -> GangHeatSettings.DEFAULT, () -> 1_000L, meter, hooks);

		meter.add(EAST, 2000);
		raids.onHeat(EAST);
		raids.onArrested(alice);

		assertTrue(logged("RAID start Eastside members=1"), "lines were " + lines);
		assertTrue(logged("RAID end Eastside result=LOST"), "lines were " + lines);
	}
}
