package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatMessages;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatMeter;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatSettings;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.RaidService;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup.TurfPlace;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.WantedCause;
import org.luckyraven.gangland.core.wanted.WantedStars;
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

import java.util.List;
import java.util.Map;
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
		return new GangHeatSettings.Source(fileManager);
	}

	@Bean
	public GangHeatMessages gangHeatMessages(FileManager fileManager) {
		return new GangHeatMessages(fileManager);
	}

	@Bean
	public TurfOwnerLookup turfOwnerLookup(PlaceNames places) {
		return new TurfOwnerLookup(places);
	}

	@Bean
	public RaidService.Hooks raidHooks(GangMembership gangs, TurfOwnerLookup lookup,
	                                   @Qualifier("online") UserManager<Player> users, GangHeatMessages messages,
	                                   TurfIncomeDistributor distributor, DetainmentService detainment,
	                                   WantedStars wantedStars) {
		return hooks(gangs, lookup, users, messages,
		             (turfId, untilMillis) -> distributor.pauseIncome(turfId, untilMillis), Bukkit::getPlayer,
		             detainment::isJailed, wantedStars::startDecayClock);
	}

	@Bean
	public GangHeatMeter gangHeatMeter(GangHeatSettings.Source settings, RaidService.Hooks hooks) {
		return new GangHeatMeter(settings, System::currentTimeMillis,
		                         turf -> hooks.announce(turf.ownerGangId(), GangHeatMessages.Key.HEAT_WARNING, turf));
	}

	@Bean
	public RaidService raidService(GangHeatSettings.Source settings, GangHeatMeter meter, RaidService.Hooks hooks) {
		return new RaidService(settings, System::currentTimeMillis, meter, hooks);
	}

	/** Starts the raid tick and the cooling tick. */
	@PostConstruct
	public void startRaids() {
		container.getInstance(RaidService.class).start(plugin);
	}

	/** The live hooks over the given player lookup (Bukkit's by default), package-private for tests. */
	static RaidService.Hooks hooks(GangMembership gangs, TurfOwnerLookup lookup, UserManager<Player> users,
	                               GangHeatMessages messages, ObjLongConsumer<Integer> pauseIncome,
	                               Function<UUID, Player> players) {
		return hooks(gangs, lookup, users, messages, pauseIncome, players, p -> false, u -> {
		});
	}

	/** As above, plus the jail test and the callback run once a RAID raise took effect (the decay clock start). */
	static RaidService.Hooks hooks(GangMembership gangs, TurfOwnerLookup lookup, UserManager<Player> users,
	                               GangHeatMessages messages, ObjLongConsumer<Integer> pauseIncome,
	                               Function<UUID, Player> players, java.util.function.Predicate<Player> jailed,
	                               java.util.function.Consumer<User<Player>> raised) {
		return new RaidService.Hooks() {

			@Override
			public List<UUID> onlineMembers(int gangId) {
				return gangs.membersOf(gangId).stream().filter(id -> players.apply(id) != null).toList();
			}

			@Override
			public boolean inside(UUID player, int turfId) {
				Player online = players.apply(player);
				return online != null && !jailed.test(online) && lookup.at(online.getLocation()).filter(turf -> turf.turfId() == turfId).isPresent();
			}

			@Override
			public int wantedLevel(UUID player) {
				User<Player> user = userOf(player, users, players);
				return user == null ? 0 : user.getWanted().getLevel();
			}

			@Override
			public void raiseWanted(UUID player, int stars) {
				User<Player> user = userOf(player, users, players);
				if (user != null) {
					int before = user.getWanted().getLevel();
					user.getWanted().setLevel(stars, WantedCause.RAID);
					if (user.getWanted().getLevel() > before) {
						raised.accept(user);
					}
				}
			}

			@Override
			public int gangOf(UUID player) {
				return gangs.gangIdOf(player);
			}

			@Override
			public void announce(int gangId, GangHeatMessages.Key key, TurfPlace turf) {
				String line = messages.format(key, Map.of("turf", turf.name()));
				for (UUID member : onlineMembers(gangId)) {
					players.apply(member).sendMessage(line);
				}
			}

			@Override
			public void pauseIncome(int turfId, long untilMillis) {
				pauseIncome.accept(turfId, untilMillis);
			}
		};
	}

	private static User<Player> userOf(UUID uuid, UserManager<Player> users, Function<UUID, Player> players) {
		Player player = players.apply(uuid);
		return player == null ? null : users.getUser(player);
	}
}
