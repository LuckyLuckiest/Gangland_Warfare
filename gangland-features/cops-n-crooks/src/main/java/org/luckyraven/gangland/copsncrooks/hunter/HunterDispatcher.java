package org.luckyraven.gangland.copsncrooks.hunter;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.civilians.npc.CivilianState;
import org.luckyraven.gangland.civilians.npc.combat.DownedTargetFilter;
import org.luckyraven.gangland.civilians.npc.npc.CivilianNpc;
import org.luckyraven.gangland.civilians.npc.spawn.CivilianSpawnManager;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.wanted.WantedClearContract;
import org.luckyraven.gangland.copsncrooks.wanted.escape.PostEscapeSearch;
import org.luckyraven.gangland.core.bounty.Bounty;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.npc.NpcSquad;
import org.luckyraven.keystone.npc.NpcSupport;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 0.22.0 NPC bounty hunters (P-HUNT-1..8): a one-second synchronous tick that sends a posse of hunters after an online
 * player with a big bounty and no stars, walks it to the last reported spot, switches a hunter to combat only once it
 * sees the mark, and ends the posse (capture, death, give-up, stand-down, quit, wiped) with a fixed cooldown.
 * <p>Spike result (CivilianCombatBehavior:91): a tip-only squad reads {@code millisSinceSighting() == Long.MAX_VALUE},
 * so a hunter put into COMBAT without a sighting would drop to IDLE on its first tick. The dispatcher therefore drives
 * the walk itself ({@code navigateTo(tip)}) and enters COMBAT only after {@code canSee}.
 *
 * @since 0.22.0
 */
@CustomLog
public final class HunterDispatcher implements BeanLifecycle {

	/** Why a posse ended; the {@code reason=} of the {@code HUNTERS end} log line. */
	public enum End {
		CAPTURE,
		DEATH,
		GAVE_UP,
		STOOD_DOWN,
		QUIT,
		WIPED
	}

	/** The outside world of the tick, injectable so tests need no server. */
	public record Hooks(LongSupplier clock, BooleanSupplier citizens, Supplier<Collection<? extends Player>> online,
	                    BiConsumer<Player, String> tell, Consumer<String> debug) {

		/** Real clock, NpcSupport.available(), Bukkit.getOnlinePlayers(), chat and the module's DEBUG log. */
		public static Hooks live() {
			return new Hooks(System::currentTimeMillis, NpcSupport::available, Bukkit::getOnlinePlayers,
			                 Player::sendMessage, log::debug);
		}
	}

	/** One posse: the hunters sent after one target and their squad. */
	private static final class Posse {

		final Player            player;
		final HunterSquads      squads;
		final List<CivilianNpc> hunters;
		boolean                 sighted;

		Posse(Player player, HunterSquads squads, List<CivilianNpc> hunters) {
			this.player  = player;
			this.squads  = squads;
			this.hunters = hunters;
		}
	}

	/** A hunter of an ended posse, walking away from the mark until no player can see it. */
	private record Retiree(CivilianNpc hunter, Player mark) {
	}

	/** How far past where it stands a retiring hunter is sent, in the direction away from the mark. */
	private static final double WALK_OFF_BLOCKS = 40.0;

	private final JavaPlugin               plugin;
	private final Supplier<HunterSettings> settings;
	private final LastReported             lastReported;
	private final WantedClearContract      wanted;
	private final PostEscapeSearch         search;
	private final DetainmentService        detainment;
	private final UserManager<Player>      users;
	private final HunterSpawnLocator       locator;
	private final CivilianSpawnManager     spawner;
	private final NpcMarkManager           markManager;
	private final HunterMessages           messages;
	private final Hooks                    hooks;
	private final Map<UUID, Posse>         posses        = new HashMap<>();
	/** Per hunter (keyed by its entity id): the filter that lets it fight its mark and whoever damaged it. */
	private final Map<UUID, HunterTargetFilter> filters  = new HashMap<>();
	private final Map<UUID, Long>          cooldownUntil = new HashMap<>();
	private final List<Retiree>            retiring      = new ArrayList<>();
	private       BukkitTask               timer;

	public HunterDispatcher(JavaPlugin plugin, Supplier<HunterSettings> settings, LastReported lastReported,
	                        WantedClearContract wanted, PostEscapeSearch search, DetainmentService detainment,
	                        UserManager<Player> users, HunterSpawnLocator locator, CivilianSpawnManager spawner,
	                        NpcMarkManager markManager, HunterMessages messages, Hooks hooks) {
		this.plugin       = plugin;
		this.settings     = settings;
		this.lastReported = lastReported;
		this.wanted       = wanted;
		this.search       = search;
		this.detainment   = detainment;
		this.users        = users;
		this.locator      = locator;
		this.spawner      = spawner;
		this.markManager  = markManager;
		this.messages     = messages;
		this.hooks        = hooks;
	}

	/** The one-second tick: evaluates P-HUNT-1 per online player, steers live posses, retires ended ones. */
	public void tick() {
		retireTick();

		HunterSettings config = settings.get();

		if (!config.enabled() || !hooks.citizens().getAsBoolean()) return;

		long now = hooks.clock().getAsLong();

		for (Player player : new ArrayList<>(hooks.online().get())) {
			UUID  id    = player.getUniqueId();
			Posse posse = posses.get(id);

			if (posse != null) {
				steer(posse);
				continue;
			}

			if (cooldownUntil.getOrDefault(id, 0L) > now) continue;

			// ponytail: a sendPosse that finds no hidden spot starts no cooldown (noSpotNoPosseNoCooldown pins it), so the
			// locator is retried every tick per eligible player; add a short back-off if that ever shows in a profile
			int size = sizeFor(player, config);
			if (size > 0) sendPosse(player, size, tipOf(id));
		}
	}

	/** The posse size P-HUNT-1 gives this player; 0 when he is not a target right now. */
	private int sizeFor(Player player, HunterSettings config) {
		UUID id = player.getUniqueId();

		if (!player.isOnline() || player.isDead() || DownedPlayerRegistry.isDowned(id)) return 0;
		if (wanted.getWantedLevel(id) != 0 || search.isSearching(id) || detainment.isRestrained(player)) return 0;
		if (tipOf(id) == null) return 0;

		User<Player> user = users.getUser(player);
		if (user == null) return 0;

		Bounty bounty = user.getBounty();
		// his own escrow is no heat (WB-24): he could otherwise post on himself to farm the hunters
		BigDecimal heat = bounty.getNotoriety().add(bounty.getPostedAmountExcluding(Bounty.posterId(player)));

		return config.sizeFor(heat);
	}

	/** The last reported spot of the player, or null when none or when its world is not loaded. */
	@Nullable
	private Location tipOf(UUID id) {
		LastReported.Entry entry = lastReported.get(id);

		return entry == null || !inLoadedWorld(entry.location()) ? null : entry.location();
	}

	/** False when the location's world is unloaded (getWorld() is null, or throws on 1.16.5). */
	private static boolean inLoadedWorld(Location location) {
		try {
			return location.getWorld() != null;
		} catch (IllegalArgumentException exception) {
			return false;
		}
	}

	/**
	 * One second of a live posse: an invalid hunter counts as dead, a hunter that sees the mark reports it to the squad
	 * and (once) enters COMBAT, a posse silent for Give_Up_Seconds gives up, and every other idle hunter walks to where
	 * the squad last SAW the mark.
	 */
	private void steer(Posse posse) {
		UUID id = posse.player.getUniqueId();

		posse.hunters.removeIf(hunter -> {
			if (hunter.isValid()) return false;

			dropFilter(hunter);
			return true;
		});
		if (posse.hunters.isEmpty()) {
			end(id, End.WIPED);
			return;
		}

		NpcSquad          squad  = posse.squads.squad();
		List<CivilianNpc> seeing = new ArrayList<>();

		for (CivilianNpc hunter : posse.hunters) {
			if (!hunter.canSee(posse.player, NpcSquad.DEFAULT_SIGHT_RANGE)) continue;

			seeing.add(hunter);
			squad.reportSighting(hunter, posse.player.getLocation());
		}

		if (!seeing.isEmpty()) {
			posse.squads.noteSighting();
			if (!posse.sighted) hooks.debug().accept("HUNTERS sighting " + posse.player.getName());
		}
		posse.sighted = !seeing.isEmpty();

		if (posse.squads.gaveUp(settings.get().giveUpSeconds() * 1000L)) {
			end(id, End.GAVE_UP);
			return;
		}

		// ponytail: lastKnown is null only when the tip's world unloaded mid-posse (T-1006); nothing to walk to, the posse
		// idles until Give_Up_Seconds ends it. A stale tip is not re-validated each tick.
		Location lastKnown = squad.lastKnownLocation();

		for (CivilianNpc hunter : posse.hunters) {
			boolean fighting = hunter.getCurrentState() == CivilianState.COMBAT;

			if (seeing.contains(hunter)) {
				if (!fighting) {
					hunter.setTargetPlayerId(id);
					hunter.transitionTo(CivilianState.COMBAT);
				}
			} else if (!fighting && lastKnown != null) {
				hunter.navigateTo(lastKnown);
			}
		}
	}

	/** Walks the hunters of ended posses away from their mark and removes each once no player can see it. */
	private void retireTick() {
		for (Iterator<Retiree> it = retiring.iterator(); it.hasNext(); ) {
			Retiree      retiree = it.next();
			CivilianNpc  hunter  = retiree.hunter();
			LivingEntity entity  = hunter.isValid() ? hunter.getEntity() : null;

			if (entity == null) {
				it.remove();
				continue;
			}

			Location at = entity.getLocation();

			if (locator.unseenByAll(at)) {
				despawn(hunter);
				it.remove();
				continue;
			}

			hunter.navigateTo(walkOff(at, retiree.mark().getLocation()));
		}
	}

	/** {@link #WALK_OFF_BLOCKS} past {@code at}, in the direction from {@code mark} to {@code at} (east when none). */
	private static Location walkOff(Location at, Location mark) {
		double dx = at.getX() - mark.getX();
		double dz = at.getZ() - mark.getZ();

		if (!Objects.equals(at.getWorld(), mark.getWorld()) || Math.hypot(dx, dz) < 1.0E-6) {
			dx = 1.0;
			dz = 0.0;
		}

		double length = Math.hypot(dx, dz);

		return at.clone().add(dx / length * WALK_OFF_BLOCKS, 0.0, dz / length * WALK_OFF_BLOCKS);
	}

	private void despawn(CivilianNpc hunter) {
		try {
			hunter.destroy(markManager::removeMark);
		} catch (RuntimeException exception) {
			log.warn("Could not despawn a bounty hunter: {}", exception.getMessage());
		}
	}

	/**
	 * Spawns {@code size} hunters at hidden ring spots, puts them in one tip-seeded squad against the target and sends
	 * them to the tip. Never enters COMBAT at spawn: a tip-only squad would drop it to IDLE on its first tick.
	 *
	 * @return whether any hunter spawned (no cooldown, message or log otherwise)
	 */
	private boolean sendPosse(Player player, int size, Location tip) {
		UUID              id      = player.getUniqueId();
		List<CivilianNpc> hunters = new ArrayList<>();

		for (int i = 0; i < size; i++) {
			Location spot = locator.locate(player);
			if (spot == null) break;

			CivilianNpc npc = spawner.spawnCivilian(spot, settings.get().type());
			if (npc != null) hunters.add(npc);
		}

		if (hunters.isEmpty()) return false;

		HunterSquads squads = new HunterSquads(id, tip, hooks.clock());

		for (CivilianNpc npc : hunters) {
			npc.setFactionSquads(squads);
			HunterTargetFilter filter = new HunterTargetFilter(id, new DownedTargetFilter());

			filters.put(npc.getEntity().getUniqueId(), filter);
			npc.setTargetFilter(filter);
			npc.joinSquad(squads.squad(), id);
			npc.navigateTo(tip);
		}

		posses.put(id, new Posse(player, squads, hunters));
		hooks.tell().accept(player, messages.format(HunterMessages.Key.POSSE_OUT, Map.of()));
		hooks.debug().accept("HUNTERS dispatch " + player.getName() + " size=" + hunters.size() + " tip="
		                     + tip.getBlockX() + "," + tip.getBlockY() + "," + tip.getBlockZ());
		return true;
	}

	/**
	 * {@code /glw hunter send}: a tier-1 sized posse now, ignoring cooldown, tier, heat and stars; still needs
	 * {@code Hunters.Enabled}, Citizens and a spawn spot, and uses the player's own location as the tip when none was reported.
	 *
	 * @return whether a posse went out
	 */
	public boolean dispatchNow(Player target) {
		List<HunterSettings.Tier> tiers = settings.get().tiers();

		if (!settings.get().enabled() || !hooks.citizens().getAsBoolean() || tiers.isEmpty()
		    || posses.containsKey(target.getUniqueId())) return false;

		Location tip = tipOf(target.getUniqueId());

		return sendPosse(target, tiers.get(0).size(), tip != null ? tip : target.getLocation());
	}

	/** The nearest living member of the target's posse within Capture_Radius of him; null when none. */
	@Nullable
	public CivilianNpc captor(Player target) {
		Posse posse = posses.get(target.getUniqueId());
		Location at = target.getLocation();

		if (posse == null || at.getWorld() == null) return null;

		CivilianNpc captor  = null;
		double      nearest = Double.MAX_VALUE;
		double      radius  = settings.get().captureRadius();

		for (CivilianNpc hunter : posse.hunters) {
			if (!hunter.isValid() || hunter.getEntity() == null) continue;

			Location spot = hunter.getEntity().getLocation();
			if (spot.getWorld() != at.getWorld()) continue;

			double distance = spot.distance(at);
			if (distance <= radius && distance < nearest) {
				captor  = hunter;
				nearest = distance;
			}
		}
		return captor;
	}

	/**
	 * Ends the posse for the reason: message, log, cooldown, hunters retire or despawn. No posse: no-op. QUIT removes the
	 * hunters at once; every other ending disarms them and lets them walk away until out of view.
	 */
	public void end(UUID targetId, End reason) {
		Posse posse = posses.remove(targetId);

		if (posse == null) return;

		cooldownUntil.put(targetId, hooks.clock().getAsLong() + settings.get().cooldownSeconds() * 1000L);
		hooks.debug().accept("HUNTERS end " + posse.player.getName() + " reason=" + reason.name());

		HunterMessages.Key line = switch (reason) {
			case GAVE_UP -> HunterMessages.Key.POSSE_GAVE_UP;
			case STOOD_DOWN -> HunterMessages.Key.POSSE_STOOD_DOWN;
			default -> null;
		};
		if (line != null) hooks.tell().accept(posse.player, messages.format(line, Map.of()));

		for (CivilianNpc hunter : posse.hunters) {
			dropFilter(hunter);
			if (reason == End.QUIT || !hunter.isValid()) {
				despawn(hunter);
				continue;
			}

			disarm(hunter);
			retiring.add(new Retiree(hunter, posse.player));
		}
	}

	/** Forgets the hunter's target filter; null-safe for a hunter whose entity is already gone. */
	private void dropFilter(CivilianNpc hunter) {
		LivingEntity entity = hunter.getEntity();

		if (entity != null) filters.remove(entity.getUniqueId());
	}

	/** The hunter stops fighting: a filter that attacks nobody, no target, and COMBAT back to IDLE. */
	private void disarm(CivilianNpc hunter) {
		hunter.setTargetFilter(target -> false);
		hunter.setTargetPlayerId(null);
		hunter.setTargetEntity(null);
		if (hunter.getCurrentState() == CivilianState.COMBAT) hunter.transitionTo(CivilianState.IDLE);
	}

	/** A hunter died or was removed; when it was the last one of its posse the posse ends WIPED. */
	public void onHunterDeath(CivilianNpc hunter) {
		for (Posse posse : new ArrayList<>(posses.values())) {
			if (!posse.hunters.remove(hunter)) continue;

			dropFilter(hunter);
			if (posse.hunters.isEmpty()) end(posse.player.getUniqueId(), End.WIPED);
			return;
		}
	}

	/** The attacker damaged a hunter: that hunter may now fight back against it. */
	public void onHunterDamaged(Entity hunterEntity, Entity attacker) {
		HunterTargetFilter filter = filters.get(hunterEntity.getUniqueId());

		if (filter != null) filter.noteAttacker(attacker.getUniqueId());
	}

	/** Whether the target has a posse out. */
	public boolean hasPosse(UUID targetId) {
		return posses.containsKey(targetId);
	}

	/** Starts the one-second SYNC tick timer (a reload starts it again after {@link #onPreClear()} cancelled it). */
	@Override
	public void onInitialize(boolean firstLoad) {
		stopTimer();
		timer = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
	}

	@Override
	public void onPreClear() {
		stop();
	}

	@Override
	public void onShutdown() {
		stop();
	}

	/** Cancels the timer and despawns every posse and every retiring hunter. */
	private void stop() {
		stopTimer();

		for (Posse posse : posses.values()) {
			posse.hunters.forEach(this::despawn);
		}
		retiring.forEach(retiree -> despawn(retiree.hunter()));
		posses.clear();
		retiring.clear();
		filters.clear();
	}

	private void stopTimer() {
		if (timer == null) return;

		timer.cancel();
		timer = null;
	}
}
