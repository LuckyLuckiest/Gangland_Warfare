package org.luckyraven.gangland.copsncrooks.detainment.sentence;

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
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * P-JAIL-3: {@code SentenceService.reduceSentence} moves the expiry earlier, never below a floor, never later, and
 * saves the row through the registry. The sentence is read in whole seconds, so a test tolerates the one second the
 * wall clock may move between arranging and asserting.
 */
@DisplayName("SentenceService.reduceSentence / getRemainingSeconds(UUID)")
class SentenceServiceReduceTest {

	private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000c1");

	private FakeRepository<DetainedPlayer> repository;
	private DetainmentRegistry             registry;
	private SentenceService                service;

	@BeforeEach
	void setUp() {
		repository = new FakeRepository<>();
		registry   = new DetainmentRegistry(repository, new JailRegistry());
		service    = new SentenceService(mock(JavaPlugin.class), registry, mock(DetainmentService.class),
		                                 mock(ReleasePipeline.class), mock(DetainmentMessageContract.class),
		                                 mock(DetainmentSoundContract.class));
	}

	private DetainedPlayer serving(long remainingSeconds) {
		registry.setState(PLAYER_ID, DetainmentState.JAILED);
		DetainedPlayer detained = registry.getDetainedPlayers().get(PLAYER_ID);
		detained.setSentenceExpiresAt(System.currentTimeMillis() + remainingSeconds * 1000L);
		repository.saved.clear();
		return detained;
	}

	private static void assertAbout(long expected, long actual) {
		assertTrue(actual == expected || actual == expected - 1, "expected " + expected + " (or one less) but was " + actual);
	}

	@Test
	@DisplayName("remaining 300, reduce 5: 295 left and the row is saved")
	void reducesAndPersists() {
		DetainedPlayer detained = serving(300);

		long left = service.reduceSentence(PLAYER_ID, 5, 0);

		assertAbout(295, left);
		assertAbout(295, service.getRemainingSeconds(PLAYER_ID));
		assertTrue(repository.saved.contains(detained), "the row went through the registry save");
	}

	@Test
	@DisplayName("the floor holds: 300 left, reduce 5 with a floor of 298 leaves 298")
	void floorHolds() {
		serving(300);

		assertAbout(298, service.reduceSentence(PLAYER_ID, 5, 298));
	}

	@Test
	@DisplayName("a sentence already below the floor is left alone: a reduce never makes it longer")
	void neverLonger() {
		DetainedPlayer detained = serving(100);
		long before = detained.getSentenceExpiresAt();

		long left = service.reduceSentence(PLAYER_ID, 5, 150);

		assertAbout(100, left);
		assertEquals(before, detained.getSentenceExpiresAt());
	}

	@Test
	@DisplayName("reducing more than is left ends at the floor 0, never at a negative time")
	void neverBelowZero() {
		DetainedPlayer detained = serving(3);

		long left = service.reduceSentence(PLAYER_ID, 1000, 0);

		assertEquals(0, left);
		assertTrue(detained.getSentenceExpiresAt() <= System.currentTimeMillis() + 1000L);
	}

	@Test
	@DisplayName("a player with no row gets 0 and nothing is saved")
	void noRow() {
		assertEquals(0, service.reduceSentence(PLAYER_ID, 5, 0));
		assertEquals(0, service.getRemainingSeconds(PLAYER_ID));
		assertTrue(repository.saved.isEmpty());
	}

	@Test
	@DisplayName("a row with no sentence expiry (not serving yet) gets 0 and is not touched")
	void noExpiry() {
		registry.setState(PLAYER_ID, DetainmentState.JAILED);
		repository.saved.clear();

		assertEquals(0, service.reduceSentence(PLAYER_ID, 5, 0));
		assertNull(registry.getDetainedPlayers().get(PLAYER_ID).getSentenceExpiresAt());
		assertTrue(repository.saved.isEmpty());
	}

	@Test
	@DisplayName("a zero or negative reduce changes nothing")
	void zeroReduce() {
		DetainedPlayer detained = serving(300);
		long before = detained.getSentenceExpiresAt();

		service.reduceSentence(PLAYER_ID, 0, 0);
		service.reduceSentence(PLAYER_ID, -5, 0);

		assertEquals(before, detained.getSentenceExpiresAt());
	}

	@Test
	@DisplayName("getRemainingSeconds(UUID) is 0 for an expired sentence")
	void remainingOfExpiredIsZero() {
		serving(-10);

		assertEquals(0, service.getRemainingSeconds(PLAYER_ID));
	}

	@Test
	@DisplayName("sentenceKey is the same for the whole sentence and changes after a release and a new arrest")
	void sentenceKeyTellsSentencesApart() {
		assertNull(service.sentenceKey(PLAYER_ID), "no row, no key");

		serving(300);
		Object first = service.sentenceKey(PLAYER_ID);
		assertNotNull(first);
		service.reduceSentence(PLAYER_ID, 5, 0);
		assertSame(first, service.sentenceKey(PLAYER_ID), "a reduce keeps the sentence");

		registry.setState(PLAYER_ID, DetainmentState.NORMAL);
		assertNull(service.sentenceKey(PLAYER_ID));

		serving(100);
		assertNotSame(first, service.sentenceKey(PLAYER_ID), "a new arrest is a new sentence");
	}
}
