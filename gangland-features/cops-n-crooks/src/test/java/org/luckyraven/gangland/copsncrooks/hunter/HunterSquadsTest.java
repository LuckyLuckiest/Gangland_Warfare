package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.civilians.npc.npc.CivilianNpc;
import org.luckyraven.keystone.npc.NpcSquad;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.22.0 P-HUNT-2 and P-HUNT-5: the posse squad is tipped, not sighted, and has its own give-up clock. */
@DisplayName("HunterSquads")
class HunterSquadsTest {

	private final UUID       markId = UUID.randomUUID();
	private final World      world  = mock(World.class);
	private final Location   tip    = new Location(world, 100, 64, 200);
	private final AtomicLong clock  = new AtomicLong(10_000);
	private final HunterSquads squads = new HunterSquads(markId, tip, clock::get);

	@Test
	@DisplayName("seededByTipNotSighting (R4 pin): a new squad has no fresh sighting and its last known location is the tip")
	void seededByTipNotSighting() {
		NpcSquad squad = squads.squad();

		assertNotNull(squad);
		assertFalse(squad.hasFreshSighting());
		assertEquals(tip, squad.lastKnownLocation());
	}

	@Test
	@DisplayName("the squad is one instance, and the scope is hunters:<target uuid>")
	void oneSquadAndScope() {
		assertSame(squads.squad(), squads.squad());
		assertEquals("hunters:" + markId, squads.scope());
	}

	@Test
	@DisplayName("squadFor joins the hunter to the one squad against the mark and never seeds the live position (T-548 stays untouched)")
	void squadForJoinsWithoutLiveSighting() {
		CivilianNpc  npc    = mock(CivilianNpc.class);
		LivingEntity target = mock(LivingEntity.class);
		when(target.getUniqueId()).thenReturn(markId);
		when(target.getLocation()).thenReturn(new Location(world, -500, 70, -500));

		NpcSquad squad = squads.squadFor(npc, target);

		assertSame(squads.squad(), squad);
		verify(npc).joinSquad(squad, markId);
		assertFalse(squad.hasFreshSighting(), "a hit or re-engage must not turn the live position into a sighting");
		assertEquals(tip, squad.lastKnownLocation());
	}

	@Test
	@DisplayName("giveUpAfterSilence: a tip-only posse does not give up at t=0; it does once the silence passes Give_Up_Seconds")
	void giveUpAfterSilence() {
		long giveUp = 180_000;

		assertFalse(squads.gaveUp(giveUp), "NpcSquad.millisSinceSighting() is Long.MAX_VALUE until a sighting: not a give-up");
		clock.addAndGet(179_999);
		assertFalse(squads.gaveUp(giveUp));
		clock.addAndGet(2);
		assertTrue(squads.gaveUp(giveUp));
		assertEquals(180_001, squads.silentMillis());
	}

	@Test
	@DisplayName("a sighting restarts the give-up clock")
	void sightingRestartsClock() {
		clock.addAndGet(170_000);
		squads.noteSighting();
		clock.addAndGet(100_000);

		assertEquals(100_000, squads.silentMillis());
		assertFalse(squads.gaveUp(180_000));
	}
}
