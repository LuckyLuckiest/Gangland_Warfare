package org.luckyraven.gangland.copsncrooks.config;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.ChopperBody;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.ChopperController;
import org.luckyraven.gangland.copsncrooks.npc.police.config.ChopperSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.flight.FlightPart;
import org.luckyraven.keystone.flight.FlightService;

import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * 0.23.0 chopper-bind: the {@link FlightService} bean (with its damage protection), the {@link ChopperController} bean
 * with a launcher that flies a {@code HoverPilot} helicopter, and the AI-tick, shutdown and air-unit hooks.
 *
 * @since 0.23.0
 */
@CustomLog
public class ChopperModuleConfig {

	private final JavaPlugin          plugin;
	private final DependencyContainer container;

	public ChopperModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin    = plugin;
		this.container = container;
	}

	/** The flight service: its beans lifecycle (onClear on reload, onShutdown on disable) removes every body. */
	@Bean
	public FlightService flightService() {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Bean
	public ChopperController chopperController(CopLoader copLoader, CopManager copManager, CopRadio radio,
	                                           ChaseArcs chaseArcs, CrimeService crimeService, WantedMessages messages,
	                                           @Qualifier("online") UserManager<Player> users, FlightService flight) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The loaded chopper settings, {@link ChopperSettings#DEFAULT} while no provider or no chopper section is loaded. */
	static ChopperSettings settingsOf(CopLoader copLoader) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The parts of the chopper: one item part per configured {@code Part}; hitbox-only when none is configured. */
	static List<FlightPart> parts(ChopperSettings settings) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** (centre, anchor) to a flying body; the settings are read on every launch. */
	static BiFunction<Location, Supplier<@Nullable Location>, Optional<ChopperBody>> launcher(FlightService flight,
	                                                                                           Supplier<ChopperSettings> settings) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@PostConstruct
	public void installChopper() {
		throw new UnsupportedOperationException("TDD stub");
	}
}
