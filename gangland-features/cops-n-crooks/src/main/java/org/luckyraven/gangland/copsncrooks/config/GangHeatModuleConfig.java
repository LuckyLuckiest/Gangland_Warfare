package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatMessages;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatMeter;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatSettings;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.RaidService;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.turf.task.TurfIncomeDistributor;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.persistence.FileManager;

import java.util.UUID;
import java.util.function.Function;
import java.util.function.ObjLongConsumer;

/** Beans of gang heat and police raids (0.22.0, owner lane gangheat of SPEC-0.22.0). */
@Configuration(phase = Phase.CONFIG)
public class GangHeatModuleConfig {

	private final JavaPlugin          plugin;
	private final DependencyContainer container;

	public GangHeatModuleConfig(JavaPlugin plugin, DependencyContainer container) {
		this.plugin    = plugin;
		this.container = container;
	}

	@Bean
	public GangHeatSettings.Source gangHeatSettings(FileManager fileManager) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Bean
	public GangHeatMessages gangHeatMessages(FileManager fileManager) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Bean
	public TurfOwnerLookup turfOwnerLookup(PlaceNames places) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Bean
	public RaidService.Hooks raidHooks(GangMembership gangs, TurfOwnerLookup lookup,
	                                   @Qualifier("online") UserManager<Player> users, GangHeatMessages messages,
	                                   TurfIncomeDistributor distributor) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Bean
	public GangHeatMeter gangHeatMeter(GangHeatSettings.Source settings, RaidService.Hooks hooks) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Bean
	public RaidService raidService(GangHeatSettings.Source settings, GangHeatMeter meter, RaidService.Hooks hooks) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Starts the raid tick and the cooling tick. */
	@PostConstruct
	public void startRaids() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The live hooks over the given player lookup (Bukkit's by default), package-private for tests. */
	static RaidService.Hooks hooks(GangMembership gangs, TurfOwnerLookup lookup, UserManager<Player> users,
	                               GangHeatMessages messages, ObjLongConsumer<Integer> pauseIncome,
	                               Function<UUID, Player> players) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
