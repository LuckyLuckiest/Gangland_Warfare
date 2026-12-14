package org.luckyraven.gangland.copsncrooks.detainment.sentence;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.util.ActionBarManager;
import org.luckyraven.keystone.util.ChatUtil;

import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * Ticks jailed players' sentence countdowns. Runs a repeating BukkitTask that walks the detainment registry every
 * second, updates the sentence-remaining action bar on each JAILED player, and auto-releases through the release
 * pipeline when the timer expires.
 */
@CustomLog
public class SentenceService implements BeanLifecycle {

	private static final long TICK_PERIOD_TICKS = 20L;

	private final JavaPlugin                plugin;
	private final DetainmentRegistry        detainmentRegistry;
	private final DetainmentService         detainmentService;
	private final ReleasePipeline           releasePipeline;
	private final DetainmentMessageContract messages;
	private final DetainmentSoundContract   sounds;
	private final LongSupplier              clock;

	private BukkitTask task;

	/** 0.23.2 way out: the line a cuffed player gets every second; null (unwired) sends nothing. */
	private Function<Player, String> cuffedLine;

	private Predicate<UUID> breakFreeAttempt = id -> false;

	/** @since 0.23.2 */
	public void setCuffedLine(Function<Player, String> cuffedLine) {
		this.cuffedLine = cuffedLine;
	}

	/** @since 0.23.2 */
	public void setBreakFreeAttempt(Predicate<UUID> breakFreeAttempt) {
		this.breakFreeAttempt = breakFreeAttempt;
	}

	public SentenceService(JavaPlugin plugin, DetainmentRegistry detainmentRegistry,
	                       DetainmentService detainmentService, ReleasePipeline releasePipeline,
	                       DetainmentMessageContract messages, DetainmentSoundContract sounds) {
		this(plugin, detainmentRegistry, detainmentService, releasePipeline, messages, sounds,
		     System::currentTimeMillis);
	}

	/** {@code clock} is the milliseconds source of every expiry read and write (a test passes a fixed one). @since 0.22.0 */
	public SentenceService(JavaPlugin plugin, DetainmentRegistry detainmentRegistry,
	                       DetainmentService detainmentService, ReleasePipeline releasePipeline,
	                       DetainmentMessageContract messages, DetainmentSoundContract sounds, LongSupplier clock) {
		this.plugin             = plugin;
		this.detainmentRegistry = detainmentRegistry;
		this.detainmentService  = detainmentService;
		this.releasePipeline    = releasePipeline;
		this.messages           = messages;
		this.sounds             = sounds;
		this.clock              = clock;
	}

	public long getRemainingSeconds(Player player) {
		return getRemainingSeconds(player.getUniqueId());
	}

	/**
	 * An identity token of the sentence {@code playerId} is serving: the same object for as long as the sentence lasts
	 * (a bribe or a reduce keeps it), a different one after a release and a new arrest; null for no sentence. Callers
	 * compare it with {@code ==} and must not keep anything else of it. @since 0.22.0
	 */
	public @Nullable Object sentenceKey(UUID playerId) {
		DetainedPlayer detained = detainmentRegistry.getDetainedPlayers().get(playerId);
		return detained == null || detained.getSentenceExpiresAt() == null ? null : detained;
	}

	/** The seconds left of {@code playerId}'s sentence; 0 for no row, no expiry or an expired one. @since 0.22.0 */
	public long getRemainingSeconds(UUID playerId) {
		DetainedPlayer detained = detainmentRegistry.getDetainedPlayers().get(playerId);
		if (detained == null || detained.getSentenceExpiresAt() == null) return 0L;
		long remainingMs = detained.getSentenceExpiresAt() - clock.getAsLong();
		return Math.max(0L, remainingMs / 1000L);
	}

	/**
	 * Moves the sentence expiry of {@code playerId} {@code seconds} earlier, but never so that fewer than
	 * {@code floorSeconds} remain (a sentence already below the floor is left alone, and no call makes a sentence
	 * longer), and saves the row through the registry.
	 *
	 * @return the seconds left now; 0 when the player has no sentence.
	 * @since 0.22.0
	 */
	public long reduceSentence(UUID playerId, long seconds, long floorSeconds) {
		DetainedPlayer detained = detainmentRegistry.getDetainedPlayers().get(playerId);
		if (detained == null || detained.getSentenceExpiresAt() == null) return 0L;

		long current = detained.getSentenceExpiresAt();
		long reduced = Math.max(current - seconds * 1000L, clock.getAsLong() + floorSeconds * 1000L);
		if (reduced < current) {
			detained.setSentenceExpiresAt(reduced);
			detainmentRegistry.save(detained);
		}
		return getRemainingSeconds(playerId);
	}

	public void tick(Player player) {
		if (detainmentService.isHandcuffed(player)) {
			tickCuffed(player);
			return;
		}
		if (!detainmentService.isJailed(player)) return;

		DetainedPlayer detained = detainmentRegistry.getDetainedPlayers().get(player.getUniqueId());
		if (detained == null || detained.getSentenceExpiresAt() == null) return;

		long remaining = detained.getSentenceExpiresAt() - clock.getAsLong();
		if (remaining > 0) {
			long secondsRemaining = Math.max(1, remaining / 1000L);
			ActionBarManager.send(plugin, player, messages.sentenceTickActionBar(secondsRemaining), 25L);
			return;
		}

		log.debug("Sentence served for {} - auto-releasing.", player.getName());
		sounds.playSentenceComplete(player);
		releasePipeline.release(player, ReleaseReason.SENTENCE_COMPLETE);
		ChatUtil.sendTitle(player, messages.sentenceCompleteTitle(), messages.sentenceCompleteSubtitle());
	}

	/** The cuffed countdown line, never over a live break-free bar and never for a player who cannot see it. */
	private void tickCuffed(Player player) {
		if (cuffedLine == null || !player.isOnline() || player.isDead()) return;
		if (DownedPlayerRegistry.isDowned(player.getUniqueId()) || player.getGameMode() == GameMode.SPECTATOR) return;
		if (breakFreeAttempt.test(player.getUniqueId())) return;

		String line = cuffedLine.apply(player);
		if (line != null) ActionBarManager.send(plugin, player, line, 25L);
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		if (task != null) return;
		task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, TICK_PERIOD_TICKS, TICK_PERIOD_TICKS);
	}

	@Override
	public void onClear() {
		if (task != null) {
			task.cancel();
			task = null;
		}
	}

	private void tickAll() {
		Map<UUID, DetainedPlayer> detained = detainmentRegistry.getDetainedPlayers();
		for (DetainedPlayer entry : detained.values()) {
			if (entry.getState() != DetainmentState.JAILED && entry.getState() != DetainmentState.HANDCUFFED) continue;
			Player player = Bukkit.getPlayer(entry.getPlayerId());
			if (player == null || !player.isOnline()) continue;
			tick(player);
		}
	}
}
