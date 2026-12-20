package org.luckyraven.gangland.config;

import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.file.configuration.ModelsFile;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.model.furniture.Furniture;
import org.luckyraven.keystone.model.furniture.FurnitureService;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.repository.RepositoryRegistry;

/**
 * The display-entity model service of Keystone's {@code keystone-model}, one per plugin, and the {@code models.yml}
 * file that feeds it. Every module that draws a model asks the container for the {@link ModelService}.
 */
@Configuration
public class ModelConfig {

	@Bean
	public ModelService modelService(JavaPlugin plugin) {
		ModelService service = new ModelService(plugin);
		service.registerListeners();
		return service;
	}

	@Bean
	public ModelsFile modelsFile(FileManager fileManager, ModelService models) {
		ModelsFile file = new ModelsFile(fileManager, models);
		fileManager.registerInitializer(file);
		return file;
	}

	/**
	 * Keystone's furniture service over the repository {@code DatabaseConfig} registered before the schema pass. The
	 * rows are read, and every piece placed again, by the service's own lifecycle.
	 */
	@Bean
	public FurnitureService furnitureService(JavaPlugin plugin, RepositoryRegistry repositories, ModelService models,
	                                       ModelsFile modelsFile) {
		// models.yml is otherwise loaded only after every phase; the service places its rows on first initialize
		modelsFile.initialize();

		FurnitureService service = new FurnitureService(plugin, repositories.getRepository(Furniture.class), models);
		service.registerListeners();
		return service;
	}
}
