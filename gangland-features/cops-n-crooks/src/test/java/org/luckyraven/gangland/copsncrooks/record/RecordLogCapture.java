package org.luckyraven.gangland.copsncrooks.record;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.luckyraven.keystone.logging.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * Collects the formatted lines a class logs at DEBUG (the {@code @CustomLog} logger of that class), so a test can pin
 * the {@code RECORD ...} lines the sandbox rows grep. Close it to detach and restore the level.
 */
public final class RecordLogCapture implements AutoCloseable {

	private final List<String>                           lines = new ArrayList<>();
	private final org.apache.logging.log4j.core.Logger  logger;
	private final Level                                  savedLevel;
	private final AbstractAppender                       appender;

	public RecordLogCapture(Class<?> source) {
		logger     = (org.apache.logging.log4j.core.Logger) Logger.getLogger(source);
		savedLevel = logger.getLevel();
		appender   = new AbstractAppender("record-capture", null, null, true) {
			@Override
			public void append(LogEvent event) {
				lines.add(event.getMessage().getFormattedMessage());
			}
		};
		appender.start();
		Configurator.setLevel(logger.getName(), Level.DEBUG);
		logger.addAppender(appender);
	}

	/** Every line logged since construction that starts with {@code prefix}. */
	public List<String> lines(String prefix) {
		return lines.stream().filter(line -> line.startsWith(prefix)).toList();
	}

	@Override
	public void close() {
		logger.removeAppender(appender);
		Configurator.setLevel(logger.getName(), savedLevel);
	}
}
