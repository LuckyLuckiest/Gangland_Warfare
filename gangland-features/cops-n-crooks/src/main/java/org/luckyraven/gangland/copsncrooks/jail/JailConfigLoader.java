package org.luckyraven.gangland.copsncrooks.jail;

import lombok.CustomLog;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.exception.PluginException;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileLoader;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.FileHandlerReader;
import org.luckyraven.keystone.persistence.config.MappingNode;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.IOException;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Loads {@code copsncrooks/jail.yml} into a {@link JailSettings}; modelled on {@code ChaseConfigLoader}. Before the first
 * load, or when the file is missing, it is {@link JailSettings#DEFAULT}.
 *
 * @since 0.22.0
 */
@CustomLog
public class JailConfigLoader extends FileLoader<JailSettings> {

	private static final String FILE_NAME = "jail";

	private volatile JailSettings loaded = JailSettings.DEFAULT;

	public JailConfigLoader(JavaPlugin plugin, FileManager fileManager) {
		super(plugin, false, null, fileManager);
	}

	/** The current settings, never null. */
	public JailSettings get() {
		return loaded;
	}

	@Override
	public void clear() {
		loaded = JailSettings.DEFAULT;
	}

	@Override
	protected FileHandler resolvePrimaryHandler(FileManager fileManager) {
		return fileManager.getFile(FILE_NAME);
	}

	@Override
	protected void loadData(Consumer<JailSettings> consumer, FileManager fileManager) {
		FileHandler handler;

		try {
			fileManager.checkFileLoaded(FILE_NAME);
			handler = Objects.requireNonNull(fileManager.getFile(FILE_NAME));
		} catch (IOException exception) {
			throw new PluginException(exception);
		}

		ConfigReport report  = new ConfigReport();
		NodeReader   reader  = FileHandlerReader.read(handler, report);
		MappingNode  section = reader.get("Jail").asMapping().orNull();

		loaded = JailSettings.parse(section == null ? null : NodeReader.of(section, report));

		if (!report.isEmpty()) report.log(log);

		if (consumer != null) {
			consumer.accept(loaded);
		}
	}
}
