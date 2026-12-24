package org.luckyraven.gangland.lootchest;

import lombok.CustomLog;
import lombok.Getter;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.luckyraven.keystone.timer.CountdownTimer;
import org.luckyraven.gangland.lootchest.database.LootChestRepository;
import org.luckyraven.keystone.exception.PluginException;
import org.luckyraven.keystone.hologram.HologramService;
import org.luckyraven.keystone.item.ItemParser;
import org.luckyraven.gangland.lootchest.config.LootChestMessagesProvider;
import org.luckyraven.gangland.lootchest.data.LootChestData;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.persistence.repository.RepositoryRegistry;

import java.util.Collection;

@CustomLog
public class LootChestManager extends LootChestService implements BeanLifecycle {

	private final JavaPlugin         gangland;
	private final RepositoryRegistry repositoryRegistry;

	// Threaded through to LootChestWand's config/preview menus so they can call ChestMenu.builder(inventoryService)
	// without their own constructor needing one (WS: gangland-ui/inventory-api → keystone-inventory migration).
	@Getter
	private final InventoryService inventoryService;

	@Getter
	private final TextPrompts textPrompts;

	private CountdownTimer pendingStartupTimer;

	public LootChestManager(JavaPlugin gangland, String prefix, HologramService hologramService,
	                        RepositoryRegistry repositoryRegistry,
	                        ItemParser itemParser,
	                        LootChestMessagesProvider messagesProvider,
	                        InventoryService inventoryService, TextPrompts prompts) {
		super(gangland, hologramService, prefix, itemParser, messagesProvider);

		this.gangland           = gangland;
		this.repositoryRegistry = repositoryRegistry;
		this.inventoryService   = inventoryService;
		this.textPrompts        = prompts;
	}

	public void initialize(LootChestRepository repository, boolean reload) {
		repository.setLootChestService(this);

		if (reload) {
			registerLootChests(repository);
		} else {
			// in seconds
			int timeToWait = 5;
			// Held on the instance so onClear() can cancel it if a reload lands
			// before the world-load grace period expires, otherwise the timer would
			// re-register every chest on top of the reload's fresh state.
			pendingStartupTimer = new CountdownTimer(gangland, timeToWait, null, null, timer -> {
				pendingStartupTimer = null;
				registerLootChests(repository);
			});

			// waits for the world to load to spawn the holograms
			pendingStartupTimer.start(false);
		}

		repository.setDataSupplier(this::getAllChests);
	}

	/**
	 * Clears chest instance data and active sessions, but preserves config data (tiers, loot tables) which are reloaded
	 * from YAML files by {@code filesReload()} before this method runs. The parent {@code clear()} wipes everything
	 * including tiers and loot tables — calling it here would destroy the config that was just reloaded.
	 */
	@Override
	public void onClear() {
		if (pendingStartupTimer != null) {
			pendingStartupTimer.stop();
			pendingStartupTimer = null;
		}

		cancelSessions();
		clearChests();
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		IRepository<LootChestData> repo = repositoryRegistry.getRepository(LootChestData.class);

		if (!(repo instanceof LootChestRepository castedRepo)) {
			String message = "LootChestData repository is not initialized!";
			log.error(message);
			throw new PluginException(message);
		}

		initialize(castedRepo, !firstLoad);
	}

	private void registerLootChests(IRepository<LootChestData> repository) {
		// Checked here, not in LootChestLoader: the loader runs in the CONFIG phase, before plugin item
		// vocabularies (weapon:, ammo:) are installed, so every such entry would be a false alarm there.
		findUnresolvedItems().forEach(entry -> log.warn("Loot table item does not resolve: {}", entry));

		Collection<LootChestData> chestDataList = repository.loadAll();

		for (LootChestData chestData : chestDataList) {
			registerChest(chestData);
		}
	}
}
