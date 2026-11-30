package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.luckyraven.keystone.logging.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Captures what {@link MountedUnits} logs: every line at DEBUG and above, and the WARN lines apart. */
final class MountedLog implements AutoCloseable {

	final List<String> lines    = new ArrayList<>();
	final List<String> warnings = new ArrayList<>();

	private final org.apache.logging.log4j.core.Logger logger;
	private final Level                                savedLevel;
	private final AbstractAppender                     capture;

	MountedLog() {
		logger     = (org.apache.logging.log4j.core.Logger) Logger.getLogger(MountedUnits.class);
		savedLevel = logger.getLevel();
		capture    = new AbstractAppender("mounted-capture-" + System.nanoTime(), null, null, true) {
			@Override
			public void append(LogEvent event) {
				String message = event.getMessage().getFormattedMessage();
				lines.add(message);
				if (event.getLevel().isMoreSpecificThan(Level.WARN)) warnings.add(message);
			}
		};
		capture.start();
		Configurator.setLevel(logger.getName(), Level.DEBUG);
		logger.addAppender(capture);
	}

	/** The captured lines that match {@code regex} (whole line). */
	List<String> matching(String regex) {
		Pattern      pattern = Pattern.compile(regex);
		List<String> found   = new ArrayList<>();
		for (String line : lines) {
			if (pattern.matcher(line).matches()) found.add(line);
		}
		return found;
	}

	@Override
	public void close() {
		logger.removeAppender(capture);
		Configurator.setLevel(logger.getName(), savedLevel);
	}
}
