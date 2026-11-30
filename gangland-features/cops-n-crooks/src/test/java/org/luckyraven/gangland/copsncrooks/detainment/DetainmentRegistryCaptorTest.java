package org.luckyraven.gangland.copsncrooks.detainment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.22.0 licence lane: {@code DetainmentRegistry.setCaptor} records the licensed hunter who captured a player, in one
 * save, on the row that already exists; it never creates a row.
 */
@DisplayName("DetainmentRegistry - the captor")
class DetainmentRegistryCaptorTest {

	private static final UUID ID     = UUID.fromString("00000000-0000-0000-0000-0000000000bb");
	private static final UUID HUNTER = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

	private FakeRepository<DetainedPlayer> repository;
	private DetainmentRegistry             registry;

	@BeforeEach
	void setUp() {
		repository = new FakeRepository<>();
		registry   = new DetainmentRegistry(repository, new JailRegistry());
	}

	@Test
	@DisplayName("setCaptor sets the captor on the player's row and saves that row once more")
	void setsAndSaves() {
		registry.setState(ID, DetainmentState.HANDCUFFED, ArrestOrigin.DEAD_OR_ALIVE);
		int saves = repository.saved.size();

		registry.setCaptor(ID, HUNTER);

		DetainedPlayer row = registry.getDetainedPlayers().get(ID);
		assertEquals(HUNTER, row.getCaptor());
		assertEquals(ArrestOrigin.DEAD_OR_ALIVE, row.getOrigin(), "the origin is untouched");
		assertEquals(saves + 1, repository.saved.size());
		assertSame(row, repository.saved.get(repository.saved.size() - 1));
	}

	@Test
	@DisplayName("a null captor clears it")
	void nullClears() {
		registry.setState(ID, DetainmentState.HANDCUFFED, ArrestOrigin.DEAD_OR_ALIVE);
		registry.setCaptor(ID, HUNTER);

		registry.setCaptor(ID, null);

		assertNull(registry.getDetainedPlayers().get(ID).getCaptor());
	}

	@Test
	@DisplayName("a player with no detainment row is left alone: no row is made and nothing is saved")
	void unknownPlayerNoRow() {
		registry.setCaptor(ID, HUNTER);

		assertTrue(registry.getDetainedPlayers().isEmpty());
		assertTrue(repository.saved.isEmpty());
	}

	@Test
	@DisplayName("the captor stays on the row through the HANDCUFFED to JAILED move (intake reads it there)")
	void survivesTheMoveToJailed() {
		registry.setState(ID, DetainmentState.HANDCUFFED, ArrestOrigin.DEAD_OR_ALIVE);
		registry.setCaptor(ID, HUNTER);

		registry.setState(ID, DetainmentState.JAILED);

		assertEquals(HUNTER, registry.getDetainedPlayers().get(ID).getCaptor());
	}

	@Test
	@DisplayName("releasing the player removes the row and the captor with it")
	void releaseDropsTheCaptor() {
		registry.setState(ID, DetainmentState.HANDCUFFED, ArrestOrigin.DEAD_OR_ALIVE);
		registry.setCaptor(ID, HUNTER);

		registry.setState(ID, DetainmentState.NORMAL);

		assertTrue(registry.getDetainedPlayers().isEmpty());
	}
}
