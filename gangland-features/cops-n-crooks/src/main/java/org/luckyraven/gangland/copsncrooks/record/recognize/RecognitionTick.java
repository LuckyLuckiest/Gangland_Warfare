package org.luckyraven.gangland.copsncrooks.record.recognize;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.Wanted;
import org.luckyraven.gangland.core.wanted.WantedCause;
import org.luckyraven.gangland.core.wanted.WantedStars;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.data.region.PlaceRegion;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.util.ChatUtil;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 0.22.0 lane recognized (P-RECOG-1): once a second, a player at zero stars in a district where the record bounty is at
 * least {@code Record.Recognized} is started at one star (cause {@code RECOGNIZED}) by a live cop that sees him.
 *
 * @since 0.22.0
 */
@CustomLog
public class RecognitionTick implements BeanLifecycle {

	/** What the pure core decides for one player. */
	public enum Decision {
		RECOGNIZE,
		NONE
	}

	private final JavaPlugin                             plugin;
	private final Supplier<Collection<? extends Player>> players;
	private final UserManager<Player>                    users;
	private final WantedStars                            stars;
	private final CriminalRecord                         record;
	private final RecordSettings.Source                  settings;
	private final RecordMessages                         messages;
	private final PlaceNames                             places;
	private final Supplier<List<CopNpc>>                 cops;
	private final Predicate<UUID>                        held;
	private final LongSupplier                           clock;
	private final Map<UUID, Long>                        cooldownUntil = new HashMap<>();
	private       BukkitTask                             task;

	public RecognitionTick(JavaPlugin plugin, Supplier<Collection<? extends Player>> players, UserManager<Player> users,
	                       WantedStars stars, CriminalRecord record, RecordSettings.Source settings,
	                       RecordMessages messages, PlaceNames places, Supplier<List<CopNpc>> cops,
	                       Predicate<UUID> held, LongSupplier clock) {
		this.plugin   = plugin;
		this.players  = players;
		this.users    = users;
		this.stars    = stars;
		this.record   = record;
		this.settings = settings;
		this.messages = messages;
		this.places   = places;
		this.cops     = cops;
		this.held     = held;
		this.clock    = clock;
	}

	/** The pure rule: RECOGNIZE only when every condition holds; a threshold <= 0 or a disabled record never does. */
	public static Decision decide(RecordSettings settings, int stars, long districtBounty, boolean cooling,
	                              boolean seenByCop) {
		if (!settings.enabled() || settings.recognized() <= 0 || stars > 0 || cooling || !seenByCop
		    || districtBounty < settings.recognized()) {
			return Decision.NONE;
		}
		return Decision.RECOGNIZE;
	}

	/** One pass over every online player (main thread). */
	public void tick() {
		RecordSettings cfg = settings.get();
		if (!cfg.enabled() || cfg.recognized() <= 0) {
			return;
		}

		long         now  = clock.getAsLong();
		List<CopNpc> live = null;
		for (Player player : players.get()) {
			UUID         id     = player.getUniqueId();
			User<Player> user   = users.getUser(player);
			Wanted       wanted = user == null ? null : user.getWanted();
			if (wanted == null || wanted.getLevel() > 0 || held.test(id) || now < cooldownUntil.getOrDefault(id, 0L)) {
				continue;
			}
			GameMode mode = player.getGameMode();
			if (player.isDead() || DownedPlayerRegistry.isDowned(id) || mode == GameMode.SPECTATOR
			    || mode == GameMode.CREATIVE) {
				continue;
			}

			Location at    = player.getLocation();
			World    world = at == null ? null : at.getWorld();
			if (world == null) {
				continue;
			}

			String district = places.withTag(at, PlaceRegion.TAG_DISTRICT)
			                        .map(PlaceRegion::name)
			                        .filter(name -> !name.isBlank())
			                        .orElse(cfg.noDistrict());
			long bounty = record.districtBounty(id, district);
			if (bounty < cfg.recognized()) {
				continue;
			}

			if (live == null) {
				live = cops.get();
			}
			CopNpc seen = seenBy(live, player, world, cfg.recognizeSightRange());
			if (decide(cfg, wanted.getLevel(), bounty, false, seen != null) != Decision.RECOGNIZE) {
				continue;
			}
			if (stars.raise(user, 1, WantedCause.RECOGNIZED) <= 0) {
				continue;
			}

			cooldownUntil.put(id, now + cfg.recognizeCooldownSeconds() * 1000L);
			ChatUtil.sendTitle(player, messages.format(RecordMessages.Key.RECOGNIZED_TITLE, Map.of("district", district)),
			                   "");
			String callsign = seen.getCallsign();
			log.debug("RECORD recognized {} district={} cop={}", player.getName(), district,
			          callsign == null ? "unknown" : callsign);
		}
	}

	/** The first cop with a clear line from his eyes to the player's within {@code range}, or null. */
	private static CopNpc seenBy(List<CopNpc> cops, Player player, World world, double range) {
		for (CopNpc cop : cops) {
			LivingEntity entity = cop.getEntity();
			if (entity == null || entity.getWorld() == null || !entity.getWorld().equals(world)) {
				continue;
			}

			Location copEyes    = entity.getEyeLocation();
			Location playerEyes = player.getEyeLocation();
			double   distance   = copEyes.distance(playerEyes);
			if (distance > range) {
				continue;
			}

			Vector toward = playerEyes.toVector().subtract(copEyes.toVector());
			if (distance == 0 || world.rayTraceBlocks(copEyes, toward.normalize(), distance, FluidCollisionMode.NEVER,
			                                          true) == null) {
				return cop;
			}
		}
		return null;
	}

	/** An arrest (jail intake) starts the cooldown so a released player is not recognized at the jail exit. */
	public void onArrest(UUID playerId) {
		cooldownUntil.put(playerId, clock.getAsLong() + settings.get().recognizeCooldownSeconds() * 1000L);
	}

	/** A player left: drop his cooldown. */
	public void forget(UUID playerId) {
		cooldownUntil.remove(playerId);
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		if (task == null) {
			task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
		}
	}

	@Override
	public void onClear() {
		if (task != null) {
			task.cancel();
			task = null;
		}
		cooldownUntil.clear();
	}
}
