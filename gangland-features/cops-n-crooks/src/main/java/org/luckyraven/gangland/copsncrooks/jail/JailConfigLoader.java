package org.luckyraven.gangland.copsncrooks.jail;

import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileLoader;
import org.luckyraven.keystone.persistence.FileManager;

import java.util.function.Consumer;

/**
 * Loads {@code copsncrooks/jail.yml} into a {@link JailSettings} (TDD skeleton, cnc22 jail; modelled on
 * {@code ChaseConfigLoader}).
 *
 * @since 0.22.0
 */
public class JailConfigLoader extends FileLoader<JailSettings> {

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
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	protected void loadData(Consumer<JailSettings> consumer, FileManager fileManager) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
