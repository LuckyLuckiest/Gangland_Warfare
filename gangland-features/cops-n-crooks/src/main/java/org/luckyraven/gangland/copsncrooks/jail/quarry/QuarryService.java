package org.luckyraven.gangland.copsncrooks.jail.quarry;

import org.luckyraven.gangland.copsncrooks.detainment.sentence.SentenceService;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;

import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The quarry credit rules: a mined block cuts {@code Seconds_Per_Block} off the sentence, at most one credit per
 * {@code Pace_Millis}, at most {@code Max_Share} of the original sentence in all (TDD skeleton, cnc22 jail). The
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

	private final SentenceService      sentences;
	private final Supplier<JailSettings> settings;
	private final LongSupplier         clock;

	public QuarryService(SentenceService sentences, Supplier<JailSettings> settings, LongSupplier clock) {
		this.sentences = sentences;
		this.settings  = settings;
		this.clock     = clock;
	}

	/** Credits one mined block to {@code playerId}; {@link Credit#NONE} when paced, capped, disabled or not serving. */
	public Credit credit(UUID playerId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Forgets the allowance of {@code playerId} (release, quit). */
	public void forget(UUID playerId) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
