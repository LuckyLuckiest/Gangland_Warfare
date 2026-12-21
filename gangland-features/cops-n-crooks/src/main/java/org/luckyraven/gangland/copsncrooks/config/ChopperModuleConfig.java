package org.luckyraven.gangland.copsncrooks.config;

import com.cryptomorin.xseries.XMaterial;
import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.ChopperBody;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.ChopperController;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.ChopperRayTargets;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.FlightChopperBody;
import org.luckyraven.gangland.copsncrooks.npc.police.config.ChopperSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.flight.FlightPart;
import org.luckyraven.keystone.flight.FlightProfile;
import org.luckyraven.keystone.flight.FlightService;
import org.luckyraven.keystone.flight.HoverPilot;
import org.luckyraven.keystone.model.ModelService;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * 0.23.0 chopper-bind: the {@link FlightService} bean (with its damage protection), the {@link ChopperController} bean
 * with a launcher that flies a {@code HoverPilot} helicopter, and the AI-tick, shutdown and air-unit hooks.
 *
 * @since 0.23.0
 */
@CustomLog
@Configuration
public class ChopperModuleConfig {

	/** The model a chopper with the shipped Parts and no {@code Model} key flies. */
	static final String DEFAULT_MODEL = "police_chopper";

	private final JavaPlugin          plugin;
	private final DependencyContainer container;

	/** The Bartizan ray-target provider while registered; typed as a Listener so this class names no Bartizan type. */
	private @Nullable Listener rayTargets;

	public ChopperModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin    = plugin;
		this.container = container;
	}

	/** The flight service: its beans lifecycle (onClear on reload, onShutdown on disable) removes every body. */
	@Bean
	public FlightService flightService() {
		FlightService service = new FlightService(plugin);
		service.registerProtection(plugin);
		return service;
	}

	@Bean
	public ChopperController chopperController(CopLoader copLoader, CopManager copManager, CopRadio radio,
	                                           ChaseArcs chaseArcs, CrimeService crimeService, WantedMessages messages,
	                                           @Qualifier("online") UserManager<Player> users, FlightService flight,
	                                           ModelService models) {
		return new ChopperController(plugin, copLoader::getLoadedProvider, copManager, radio, chaseArcs, crimeService,
		                             messages, OverwatchModuleConfig.levelOf(users), System::currentTimeMillis,
		                             launcher(flight, models, () -> settingsOf(copLoader)));
	}

	/**
	 * The loaded chopper settings, {@link ChopperSettings#DEFAULT} while no provider or no chopper section is
	 * loaded.
	 */
	static ChopperSettings settingsOf(CopLoader copLoader) {
		CopConfigProvider provider = copLoader.getLoadedProvider();
		ChopperSettings   settings = provider == null ? null : provider.getChopperSettings();
		return settings == null ? ChopperSettings.DEFAULT : settings;
	}

	/** The parts of the chopper: one item part per configured {@code Part}; hitbox-only when none is configured. */
	static List<FlightPart> parts(ChopperSettings settings) {
		return parts(settings, new HashSet<>());
	}

	/**
	 * As {@link #parts(ChopperSettings)}; warns once per unknown material name, the names already in
	 * {@code warned}.
	 */
	static List<FlightPart> parts(ChopperSettings settings, Set<String> warned) {
		List<FlightPart> built = new ArrayList<>();

		for (ChopperSettings.Part part : settings.parts()) {
			String name = part.material().toUpperCase(Locale.ROOT);
			Material material = XMaterial.matchXMaterial(name).map(XMaterial::parseMaterial).orElse(null);
			if (material == null || !material.isItem()) {
				if (warned.add(name)) {
					log.warn("Cops.Chopper.Parts: unknown material '{}', part skipped", part.material());
				}
				continue;
			}

			ItemStack item = new ItemStack(material);
			ItemMeta meta = item.getItemMeta();
			if (part.customModelData() > 0 && meta != null) {
				meta.setCustomModelData(part.customModelData());
				item.setItemMeta(meta);
			}
			built.add(new FlightPart(item, part.right(), part.up(), part.forward(), part.small()));
		}

		if (built.isEmpty()) {
			built.add(new FlightPart(null, 0, 0, 0, false));
		}
		return built;
	}

	/** The custom model data of a built part (0 when none, or for the hitbox-only part). */
	static int modelData(FlightPart part) {
		ItemMeta meta = part.item() == null ? null : part.item().getItemMeta();
		return meta != null && meta.hasCustomModelData() ? meta.getCustomModelData() : 0;
	}

	/**
	 * The model to fly, or empty for {@code Parts}: an explicit {@code Model} when the service has it; an absent key when
	 * the Parts are the shipped defaults; never when the service is unavailable. Warns once per unknown id.
	 */
	static Optional<String> modelOf(ChopperSettings settings, ModelService models, Set<String> warned) {
		if (!models.available()) {
			return Optional.empty();
		}

		String id = settings.model();
		if (id == null) {
			id = settings.parts().equals(ChopperSettings.DEFAULT.parts()) ? DEFAULT_MODEL : "";
			return id.isEmpty() || !models.has(id) ? Optional.empty() : Optional.of(id);
		}
		if (id.isEmpty()) {
			return Optional.empty();
		}
		if (!models.has(id)) {
			if (warned.add(id)) {
				log.warn("Cops.Chopper.Model: unknown model '{}', the Parts are used", id);
			}
			return Optional.empty();
		}
		return Optional.of(id);
	}

	/** (centre, anchor) to a flying body; the settings are read on every launch. */
	static BiFunction<Location, Supplier<@Nullable Location>, Optional<ChopperBody>> launcher(
			FlightService flight, ModelService models, Supplier<ChopperSettings> settings) {
		AtomicBoolean warned = new AtomicBoolean();
		Set<String>   unknown = new HashSet<>();
		Set<String>   unknownModels = new HashSet<>();

		return (centre, anchor) -> {
			ChopperSettings s     = settings.get();
			HoverPilot      pilot = new HoverPilot(anchor, s.above(), s.orbitRadius(), s.orbitSeconds());

			Optional<String> model = modelOf(s, models, unknownModels);
			if (model.isPresent()) {
				return flight.spawn(centre, FlightProfile.helicopter(), models, model.get(), pilot)
				             .map(body -> new FlightChopperBody(body, List.of()));
			}

			List<FlightPart> parts = parts(s, unknown);
			try {
				return flight.spawn(centre, FlightProfile.helicopter(), parts, pilot)
				             .map(body -> new FlightChopperBody(body, parts.stream().map(ChopperModuleConfig::modelData)
				                                                           .toList()));
			} catch (IllegalArgumentException exception) {
				if (warned.compareAndSet(false, true)) {
					log.warn("Cops.Chopper: the chopper cannot be built ({}); retrying every launch",
					         exception.getMessage());
				}
				return Optional.empty();
			}
		};
	}

	@PostConstruct
	public void installChopper() {
		ChopperController controller = container.getInstance(ChopperController.class);
		CopManager        manager    = container.getInstance(CopManager.class);
		manager.addAiTickHook(controller::tick);
		manager.addShutdownHook(controller::endAll);
		manager.addAirUnitSource(controller::locationsOf);
		controller.start();
		registerRayTargets(controller);
	}

	/**
	 * Bartizan 0.6.3 only: older Bartizan or none leaves the look-ray shot test as it is. A configuration is not
	 * reached by the bean reload/shutdown hooks, so nothing unregisters the provider: it survives {@code /glw reload}
	 * (it targets the same controller bean) and Bukkit drops it when the plugin is disabled.
	 */
	private void registerRayTargets(ChopperController controller) {
		try {
			Class.forName("org.luckyraven.bartizan.api.raytrace.RayTargetProvider");
		} catch (ClassNotFoundException | LinkageError exception) {
			log.info("Helicopter hitboxes are off: Bartizan 0.6.3 or newer was not found");
			return;
		}

		unregisterRayTargets();
		ChopperRayTargets targets = new ChopperRayTargets(controller);
		targets.register(plugin, Bukkit.getServicesManager());
		rayTargets = targets;
	}

	private void unregisterRayTargets() {
		if (rayTargets instanceof ChopperRayTargets targets) {
			targets.unregister(Bukkit.getServicesManager());
		}
		rayTargets = null;
	}
}
