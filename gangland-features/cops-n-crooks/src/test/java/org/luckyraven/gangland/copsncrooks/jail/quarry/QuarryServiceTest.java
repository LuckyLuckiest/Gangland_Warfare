package org.luckyraven.gangland.copsncrooks.jail.quarry;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.sentence.SentenceService;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.quarry.QuarryService.Credit;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * P-JAIL-3 credit rules over a real {@code SentenceService} and registry: credit = min(Seconds_Per_Block, allowance),
 * allowance = Max_Share of the original sentence minus what was credited so far, one credit per Pace_Millis.
 */
@DisplayName("QuarryService - credit rules")
class QuarryServiceTest {

	private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000d1");

	/** Half a second of slack: the service reads whole seconds, so a few ms of wall clock must not lose one. */
	private static final long SLACK_MILLIS = 500L;

	private final AtomicLong clock = new AtomicLong(1_000_000L);

	private DetainmentRegistry registry;
	private SentenceService    sentences;
	private JailSettings       settings;
	private QuarryService      quarry;

	@BeforeEach
	void setUp() {
		registry  = new DetainmentRegistry(new FakeRepository<>(), new JailRegistry());
		sentences = new SentenceService(mock(JavaPlugin.class), registry, mock(DetainmentService.class),
		                                mock(ReleasePipeline.class), mock(DetainmentMessageContract.class),
		                                mock(DetainmentSoundContract.class));
		settings  = JailTestSupport.shipped();
		quarry    = new QuarryService(sentences, () -> settings, clock::get);
	}

	private DetainedPlayer serving(long remainingSeconds) {
		registry.setState(PLAYER_ID, DetainmentState.JAILED);
		DetainedPlayer detained = registry.getDetainedPlayers().get(PLAYER_ID);
		detained.setSentenceExpiresAt(System.currentTimeMillis() + remainingSeconds * 1000L + SLACK_MILLIS);
		return detained;
	}

	private long creditAndAdvance() {
		long seconds = quarry.credit(PLAYER_ID).seconds();
		clock.addAndGet(1000L);
		return seconds;
	}

	private long mineUntilNothingMore() {
		long total = 0;
		for (int block = 0; block < 100; block++) total += creditAndAdvance();
		return total;
	}

	private static void assertAbout(long expected, long actual) {
		assertTrue(actual == expected || actual == expected - 1, "expected " + expected + " (or one less) but was " + actual);
	}

	@Test
	@DisplayName("sentence 300, Max_Share 0.5: the total credit stops at 150")
	void capAtMaxShare() {
		serving(300);

		assertEquals(150, mineUntilNothingMore());
		assertAbout(150, sentences.getRemainingSeconds(PLAYER_ID));
	}

	@Test
	@DisplayName("the last credit is only what the allowance has left: 7 s blocks reach exactly 150")
	void partialLastCredit() {
		settings = JailTestSupport.settings(false, 7, 0.5, 1000L);
		serving(300);

		assertEquals(150, mineUntilNothingMore());
	}

	@Test
	@DisplayName("two breaks within 1000 ms give one credit; the next one a full pace later gives another")
	void paceLimitsCredit() {
		serving(300);

		assertEquals(5, quarry.credit(PLAYER_ID).seconds());
		clock.addAndGet(500L);
		assertEquals(0, quarry.credit(PLAYER_ID).seconds(), "500 ms later is paced");
		clock.addAndGet(499L);
		assertEquals(0, quarry.credit(PLAYER_ID).seconds(), "999 ms after the credit is still paced");
		clock.addAndGet(1L);
		assertEquals(5, quarry.credit(PLAYER_ID).seconds(), "1000 ms after the credit passes");
	}

	@Test
	@DisplayName("a paced break leaves the sentence untouched")
	void pacedBreakDoesNotTouchTheSentence() {
		DetainedPlayer detained = serving(300);
		quarry.credit(PLAYER_ID);
		long after = detained.getSentenceExpiresAt();

		quarry.credit(PLAYER_ID);

		assertEquals(after, detained.getSentenceExpiresAt());
	}

	@Test
	@DisplayName("the credit reports the seconds taken off and the time left")
	void creditReportsRemaining() {
		serving(300);

		Credit credit = quarry.credit(PLAYER_ID);

		assertEquals(5, credit.seconds());
		assertAbout(295, credit.remainingSeconds());
	}

	@Test
	@DisplayName("a sentence that gets longer (a new arrest, a bribe fail) starts a fresh allowance")
	void newSentenceStartsAFreshAllowance() {
		DetainedPlayer detained = serving(300);
		assertEquals(150, mineUntilNothingMore());

		detained.setSentenceExpiresAt(System.currentTimeMillis() + 300_000L + SLACK_MILLIS);

		assertEquals(5, creditAndAdvance(), "the longer sentence has its own half");
	}

	@Test
	@DisplayName("released and arrested again with a shorter sentence: a fresh allowance (the 100 s left is not 'less than expected')")
	void releasedAndRearrestedStartsFresh() {
		serving(300);
		assertEquals(150, mineUntilNothingMore());

		registry.setState(PLAYER_ID, DetainmentState.NORMAL);
		serving(100);

		assertEquals(50, mineUntilNothingMore(), "half of the new 100 s sentence");
	}

	@Test
	@DisplayName("forget() drops the allowance: the sentence left is the new original")
	void forgetStartsOver() {
		serving(300);
		assertEquals(150, mineUntilNothingMore());

		quarry.forget(PLAYER_ID);

		assertEquals(5, creditAndAdvance(), "150 s left, so 75 s may still be cut");
	}

	@Test
	@DisplayName("a credit is never more than the time left")
	void neverMoreThanRemaining() {
		serving(3);
		settings = JailTestSupport.settings(false, 5, 1.0, 1000L);

		Credit credit = quarry.credit(PLAYER_ID);

		assertEquals(3, credit.seconds());
		assertEquals(0, credit.remainingSeconds());
	}

	@Test
	@DisplayName("a player with no sentence gets nothing and no row is invented")
	void notServing() {
		assertEquals(Credit.NONE, quarry.credit(PLAYER_ID));
		assertTrue(registry.getDetainedPlayers().isEmpty());
	}

	@Test
	@DisplayName("Quarry.Enabled false, or the master switch off: no credit")
	void disabledGivesNothing() {
		DetainedPlayer detained = serving(300);
		long before = detained.getSentenceExpiresAt();

		settings = new JailSettings(true, false, new JailSettings.Quarry(false, 5, 0.5, 1000L, List.of("STONE")),
		                            settings.commissary(), settings.yard());
		assertEquals(Credit.NONE, quarry.credit(PLAYER_ID));

		settings = new JailSettings(false, false, JailTestSupport.shipped().quarry(), settings.commissary(),
		                            settings.yard());
		assertEquals(Credit.NONE, quarry.credit(PLAYER_ID));
		assertEquals(before, detained.getSentenceExpiresAt());
	}

	@Test
	@DisplayName("settings are read live: a new Seconds_Per_Block applies to the next credit")
	void settingsAreReadLive() {
		serving(300);
		assertEquals(5, creditAndAdvance());

		settings = JailTestSupport.settings(false, 10, 0.5, 1000L);

		assertEquals(10, creditAndAdvance());
	}
}
