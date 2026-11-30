package org.luckyraven.gangland.copsncrooks.jail.quarry;

import org.luckyraven.gangland.copsncrooks.detainment.sentence.SentenceService;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The quarry credit rules: a mined block cuts {@code Seconds_Per_Block} off the sentence, at most one credit per
 * {@code Pace_Millis}, at most {@code Max_Share} of the original sentence in all. The
 * original sentence is the time left at the first credit of a sentence; a sentence that grows or is replaced starts
 * a fresh allowance.
 *
 * @since 0.22.0
 */
public class QuarryService {

	/** What one block was worth: seconds taken off and the time left; {@link #NONE} when nothing was credited. */
	public record Credit(long seconds, long remainingSeconds) {

		public static final Credit NONE = new Credit(0L, 0L);
	}

	/** What one player's sentence has already given: the sentence it belongs to, its original length, the credit so far. */
	private static final class Ledger {

		private final Object key;
		private final long   original;
		private long    credited;
		private long    lastMillis;
		private boolean any;

		private Ledger(Object key, long original) {
			this.key      = key;
			this.original = original;
		}
	}

	private final SentenceService        sentences;
	private final Supplier<JailSettings> settings;
	private final LongSupplier           clock;
	// Block breaks arrive on the main thread; the map is concurrent only so forget() from a quit is safe anywhere.
	private final Map<UUID, Ledger>      ledgers = new ConcurrentHashMap<>();

	public QuarryService(SentenceService sentences, Supplier<JailSettings> settings, LongSupplier clock) {
		this.sentences = sentences;
		this.settings  = settings;
		this.clock     = clock;
	}

	/** Credits one mined block to {@code playerId}; {@link Credit#NONE} when paced, capped, disabled or not serving. */
	public Credit credit(UUID playerId) {
		JailSettings.Quarry quarry = settings.get().quarry();
		if (!settings.get().quarryActive()) {
			return Credit.NONE;
		}
		long remaining = sentences.getRemainingSeconds(playerId);
		if (remaining <= 0) {
			return Credit.NONE;
		}

		Object key    = sentences.sentenceKey(playerId);
		Ledger ledger = ledgers.get(playerId);
		if (ledger == null || ledger.key != key || remaining > ledger.original - ledger.credited + 1) {
			ledger = new Ledger(key, remaining);
			ledgers.put(playerId, ledger);
		}

		long now = clock.getAsLong();
		if (ledger.any && now - ledger.lastMillis < quarry.paceMillis()) {
			return Credit.NONE;
		}

		long allowance = (long) Math.floor(quarry.maxShare() * ledger.original) - ledger.credited;
		long seconds   = Math.min(quarry.secondsPerBlock(), Math.min(allowance, remaining));
		if (seconds <= 0) {
			return Credit.NONE;
		}

		sentences.reduceSentence(playerId, seconds, 0);
		ledger.credited += seconds;
		ledger.lastMillis = now;
		ledger.any        = true;
		return new Credit(seconds, sentences.getRemainingSeconds(playerId));
	}

	/** Forgets the allowance of {@code playerId} (release, quit). */
	public void forget(UUID playerId) {
		ledgers.remove(playerId);
	}
}
