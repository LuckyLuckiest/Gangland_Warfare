package org.luckyraven.gangland.file.configuration;

import lombok.Getter;
import org.bukkit.configuration.ConfigurationSection;
import org.luckyraven.keystone.diagnostics.Fault;
import org.luckyraven.keystone.exception.PluginException;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileInitializer;
import org.luckyraven.keystone.persistence.FileManager;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Feeds {@code models.yml} to the {@link ModelService}. The service reads the file through Keystone's config layer, so
 * this class only decides what the pack switch is and hands over the {@link FileHandler} itself.
 */
public class ModelsFile implements FileInitializer {

	private static final String FILE_NAME = "models";

	@Getter
	private final FileHandler  fileHandler;
	private final ModelService models;

	public ModelsFile(FileManager fileManager, ModelService models) {
		this.models = models;

		try {
			fileManager.checkFileLoaded(FILE_NAME);

			this.fileHandler = Objects.requireNonNull(fileManager.getFile(FILE_NAME));
		} catch (IOException exception) {
			throw new PluginException(exception);
		}
	}

	/** Set after a load, reset by {@link #clear()}: the furniture bean and {@code initializeAll} both call initialize. */
	private boolean loaded;

	@Override
	public void initialize() {
		if (loaded) return;
		models.load(fileHandler, Settings.isResourcePackEnabled());
		loaded = true;
	}

	/** FileManager calls this before a reload, so the next initialize reads the file again. */
	@Override
	public void clear() {
		loaded = false;
	}

	/**
	 * Reads the file from disk again and redraws; the faults of the load are returned (and already reported to
	 * Diagnostics by the service).
	 */
	public List<Fault> reload() throws IOException {
		fileHandler.reloadData();

		return models.load(fileHandler, Settings.isResourcePackEnabled());
	}

	/** How many ids of the file's {@code Models} section the service holds after the last load. */
	public int loadedCount() {
		ConfigurationSection section = fileHandler.getFileConfiguration().getConfigurationSection("Models");
		if (section == null) return 0;

		return (int) section.getKeys(false).stream().filter(models::has).count();
	}

	/** The ids of the file's {@code Models} section that the service holds, sorted: what a command offers on TAB. */
	public Set<String> ids() {
		ConfigurationSection section = fileHandler.getFileConfiguration().getConfigurationSection("Models");
		if (section == null) return Set.of();

		Set<String> ids = new TreeSet<>();
		for (String id : section.getKeys(false)) {
			if (models.has(id)) ids.add(id);
		}
		return ids;
	}
}
