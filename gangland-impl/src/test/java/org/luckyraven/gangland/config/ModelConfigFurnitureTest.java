package org.luckyraven.gangland.config;

import org.bukkit.Bukkit;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.file.configuration.ModelsFile;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.model.furniture.Furniture;
import org.luckyraven.keystone.model.furniture.FurnitureService;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.persistence.repository.RepositoryRegistry;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("ModelConfig builds the FurnitureService from the repository DatabaseConfig registered")
class ModelConfigFurnitureTest {

	@Test
	@DisplayName("the bean asks the registry for the Furniture repository and registers its listeners")
	@SuppressWarnings("unchecked")
	void furnitureService_isBuiltFromTheRegisteredRepository() {
		JavaPlugin         plugin     = mock(JavaPlugin.class);
		RepositoryRegistry registry   = mock(RepositoryRegistry.class);
		IRepository<Furniture> repo   = mock(IRepository.class);
		PluginManager      manager    = mock(PluginManager.class);
		ModelsFile         modelsFile = mock(ModelsFile.class);
		when(registry.getRepository(Furniture.class)).thenReturn(repo);

		try (var bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(Bukkit::getPluginManager).thenReturn(manager);

			FurnitureService service = new ModelConfig().furnitureService(plugin, registry, mock(ModelService.class), modelsFile);

			assertNotNull(service);
			verify(registry).getRepository(Furniture.class);
			// models.yml is read before the service first initializes, or every saved piece warns model.unknown
			verify(modelsFile).initialize();
			verify(manager).registerEvents(org.mockito.ArgumentMatchers.any(org.bukkit.event.Listener.class),
			                               org.mockito.ArgumentMatchers.eq(plugin));
		}
	}

	@Test
	@DisplayName("SC-8: the ModelService bean registers its listeners (hitbox protection, chunk unloads) once")
	void modelService_registersItsListeners() {
		JavaPlugin    plugin  = mock(JavaPlugin.class);
		PluginManager manager = mock(PluginManager.class);

		try (var bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(Bukkit::getPluginManager).thenReturn(manager);

			assertNotNull(new ModelConfig().modelService(plugin));

			verify(manager).registerEvents(org.mockito.ArgumentMatchers.any(org.bukkit.event.Listener.class),
			                               org.mockito.ArgumentMatchers.eq(plugin));
		}
	}
}
