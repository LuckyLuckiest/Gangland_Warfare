package org.luckyraven.gangland.copsncrooks.npc.police;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.keystone.npc.NpcSupport;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

/**
 * 0.23.0 lane seam: police units that are no {@link CopNpc} (the K9 dog; D-23-05, T-1050) and air units (the chopper;
 * P-CH-8). {@code isCopNpc} keeps its meaning for every existing caller; only {@code isManagedCop} widens.
 */
@DisplayName("CopManager - police units and air units")
class CopManagerUnitsTest {

	private CopManagerFixture        fx;
	private MockedStatic<NpcSupport> npcs;

	@BeforeEach
	void setUp() {
		fx   = new CopManagerFixture();
		npcs = mockStatic(NpcSupport.class);
		npcs.when(NpcSupport::registry).thenReturn(Optional.empty());
	}

	@AfterEach
	void tearDown() {
		npcs.close();
		fx.close();
	}

	// -------------------------------------------------------------------------------------------- police units

	@Test
	@DisplayName("a registered police unit is managed but is not a cop NPC; an unknown entity is neither")
	void policeUnit_isManagedNotCop() {
		Entity dog   = mock(Entity.class);
		Entity other = mock(Entity.class);
		fx.manager.addPoliceUnit(entity -> entity == dog);

		assertTrue(fx.manager.isPoliceUnit(dog));
		assertTrue(fx.manager.isManagedCop(dog));
		assertFalse(fx.manager.isCopNpc(dog));
		assertFalse(fx.manager.isPoliceUnit(other));
		assertFalse(fx.manager.isManagedCop(other));
	}

	@Test
	@DisplayName("a cop NPC (here a resolver's beat cop) is managed too, and isCopNpc still says true for it")
	void copNpc_isManaged() {
		CopNpc beat     = fx.cop(CopState.IDLE, 5, 5);
		Entity beatBody = beat.getEntity();
		fx.manager.addCopResolver(entity -> entity == beatBody ? beat : null);
		// registering any police unit must not change how a cop NPC is classified
		fx.manager.addPoliceUnit(entity -> false);

		assertTrue(fx.manager.isCopNpc(beatBody));
		assertTrue(fx.manager.isManagedCop(beatBody));
		assertFalse(fx.manager.isPoliceUnit(beatBody));
	}

	@Test
	@DisplayName("a throwing police-unit predicate is skipped and a later one still answers")
	void throwingPredicate_skipped() {
		Entity dog = mock(Entity.class);
		fx.manager.addPoliceUnit(entity -> {
			throw new IllegalStateException("boom");
		});
		fx.manager.addPoliceUnit(entity -> entity == dog);

		assertTrue(fx.manager.isPoliceUnit(dog));
		assertFalse(fx.manager.isPoliceUnit(mock(Entity.class)));
	}

	// ----------------------------------------------------------------------------------------------- air units

	@Test
	@DisplayName("airUnitsOf concatenates every source in registration order; none gives an empty list, never null")
	void airUnits_concatenated() {
		UUID     id  = UUID.randomUUID();
		Location one = new Location(fx.world, 1, 90, 1);
		Location two = new Location(fx.world, 2, 90, 2);
		Location tre = new Location(fx.world, 3, 90, 3);

		assertNotNull(fx.manager.airUnitsOf(id));
		assertTrue(fx.manager.airUnitsOf(id).isEmpty());

		fx.manager.addAirUnitSource(player -> player.equals(id) ? List.of(one, two) : List.of());
		fx.manager.addAirUnitSource(player -> player.equals(id) ? List.of(tre) : List.of());

		assertEquals(List.of(one, two, tre), fx.manager.airUnitsOf(id));
		assertTrue(fx.manager.airUnitsOf(UUID.randomUUID()).isEmpty());
	}

	@Test
	@DisplayName("a throwing air-unit source is skipped; the others still answer")
	void throwingAirSource_skipped() {
		UUID     id = UUID.randomUUID();
		Location at = new Location(fx.world, 1, 90, 1);
		fx.manager.addAirUnitSource(player -> {
			throw new IllegalStateException("boom");
		});
		fx.manager.addAirUnitSource(player -> List.of(at));

		assertEquals(List.of(at), fx.manager.airUnitsOf(id));
	}

	@Test
	@DisplayName("a source that returns null counts as no air units")
	void nullFromSource_isEmpty() {
		UUID id = UUID.randomUUID();
		fx.manager.addAirUnitSource(player -> null);

		assertTrue(fx.manager.airUnitsOf(id).isEmpty());
	}

	// ------------------------------------------------------------------------------------------------ reload

	@Test
	@DisplayName("registrations survive a managed reload (onPreClear + onClear): the module installs them once at boot")
	void registrationsSurviveReload() {
		Entity   dog = mock(Entity.class);
		UUID     id  = UUID.randomUUID();
		Location at  = new Location(fx.world, 1, 90, 1);
		fx.manager.addPoliceUnit(entity -> entity == dog);
		fx.manager.addAirUnitSource(player -> List.of(at));

		fx.manager.onPreClear();
		fx.manager.onClear();

		assertTrue(fx.manager.isPoliceUnit(dog));
		assertEquals(List.of(at), fx.manager.airUnitsOf(id));
	}
}
