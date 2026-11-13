package org.luckyraven.gangland.copsncrooks.record.recognize;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.data.region.PlaceRegion;
import org.luckyraven.keystone.bean.BeanLifecycle;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 0.22.0 lane recognized (P-RECOG-2, D-22-30, D-22-70): while a player is wanted inside a district where his record
 * bounty is at least {@code Record.Dead_Or_Alive}, the cops chasing him are forced into combat once a second through
 * the existing {@code CopNpc.setCombatForced(true)}; no cop-AI file changes. The flags this class raised are lowered when
 * the cops cease fire, stand off, or the chase ends (wanted end, arrest) or the rule is switched off.
 *
 * @since 0.22.0
 */
@CustomLog
public class DeadOrAlive implements BeanLifecycle {

	private final JavaPlugin                             plugin;
	private final Supplier<Collection<? extends Player>> players;
	private final UserManager<Player>                    users;
	private final CriminalRecord                         record;
	private final RecordSettings.Source                  settings;
	private final RecordMessages                         messages;
	private final PlaceNames                             places;
	private final CopManager                             copManager;
	private final LongSupplier                           radioClock;

	/** Players already told about this chase. */
	private final Set<UUID>               told   = new HashSet<>();
	/** Per player, the cops whose flag this class flipped false to true (the only ones it may lower). */
	private final Map<UUID, Set<CopNpc>> raised = new HashMap<>();
	private       BukkitTask              task;

	public DeadOrAlive(JavaPlugin plugin, Supplier<Collection<? extends Player>> players, UserManager<Player> users,
	                   CriminalRecord record, RecordSettings.Source settings, RecordMessages messages, PlaceNames places,
	                   CopManager copManager, LongSupplier radioClock) {
		this.plugin     = plugin;
		this.players    = players;
		this.users      = users;
		this.record     = record;
		this.settings   = settings;
		this.messages   = messages;
		this.places     = places;
		this.copManager = copManager;
		this.radioClock = radioClock;
	}

	/** The pure rule: wanted, in a district whose bounty reaches a positive threshold, with the record enabled. */
	public static boolean applies(RecordSettings settings, boolean wanted, long districtBounty) {
		return wanted && settings.enabled() && settings.deadOrAlive() > 0 && districtBounty >= settings.deadOrAlive();
	}

	/** One pass over every online player (main thread). */
	public void tick() {
		RecordSettings cfg = settings.get();
		if (!cfg.enabled() || cfg.deadOrAlive() <= 0) {
			for (UUID id : new ArrayList<>(raised.keySet())) {
				release(id);
			}
			return;
		}

		for (Player player : players.get()) {
			var user = users.getUser(player);
			if (user == null || !user.getWanted().isWanted()) {
				continue;
			}

			Location at = player.getLocation();
			if (at == null || at.getWorld() == null) {
				continue;
			}

			String district = places.withTag(at, PlaceRegion.TAG_DISTRICT).map(PlaceRegion::name)
			                        .filter(name -> !name.isBlank()).orElse(cfg.noDistrict());
			UUID id = player.getUniqueId();
			CopGroup group = copManager.groupOf(id);
			if (group != null && (group.isCeaseFire() || group.isStandoff(radioClock.getAsLong()))) {
				release(id);
				continue;
			}

			if (!applies(cfg, true, record.districtBounty(id, district))) {
				continue;
			}

			if (copManager.isSearching(id)) {
				continue;
			}

			if (told.add(id)) {
				player.sendMessage(messages.format(RecordMessages.Key.DEAD_OR_ALIVE_MESSAGE, Map.of("district", district)));
				log.debug("RECORD deadoralive {} district={}", player.getName(), district);
			}

			flag(id);
		}
	}

	private void flag(UUID id) {
		for (CopNpc cop : copManager.getCopsForPlayer(id)) {
			if (cop.getCurrentState() == CopState.CUFFING) {
				continue;
			}

			// A group cop hunting another player must not be forced onto this one
			UUID target = cop.getTargetPlayerId();
			if (target != null && !target.equals(id)) {
				continue;
			}

			boolean wasForced = cop.isCombatForced();
			cop.setCombatForced(true);
			if (!wasForced) {
				raised.computeIfAbsent(id, key -> new HashSet<>()).add(cop);
			}
		}
	}

	/** Lowers exactly the flags this class raised; a flag another system set is never touched. */
	private void release(UUID id) {
		Set<CopNpc> mine = raised.remove(id);
		if (mine == null) {
			return;
		}

		for (CopNpc cop : mine) {
			cop.setCombatForced(false);
		}
	}

	/** The chase ended (wanted end, arrest): the next chase gets its message again. */
	public void endChase(UUID playerId) {
		told.remove(playerId);
		release(playerId);
	}

	/** A player left: drop his chase state. */
	public void forget(UUID playerId) {
		endChase(playerId);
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

		told.clear();
		raised.clear();
	}
}
