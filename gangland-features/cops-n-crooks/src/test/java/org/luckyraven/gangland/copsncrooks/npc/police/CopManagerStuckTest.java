package org.luckyraven.gangland.copsncrooks.npc.police;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopRole;
import org.luckyraven.gangland.copsncrooks.npc.police.config.StuckSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.core.wanted.Wanted;
import org.luckyraven.keystone.npc.NpcFanPlacement;
import org.luckyraven.keystone.npc.NpcSquadSignal;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Phase H13 (B2): a cop that has been stranded ({@code millisUnreachable()}) for {@code Cops.Stuck.Recycle_Seconds}
 * while the suspect cannot see it is despawned and replaced in the same spawn run, away from the spawner it came from.
 * "Can see" is a view cone plus line of sight within {@code Visibility_Check_Distance} (the bystanders' radius), not a
 * bare ray: a cop on a ledge above the suspect's head is out of view even though the ray is open. Past twice
 * {@code Recycle_Seconds} only a cop in view within 24 blocks is kept, of the suspect or of any other player.
 */
@DisplayName("CopManager - recycling stranded cops out of view")
class CopManagerStuckTest {

	private CopManagerFixture fx;
	private CopManager        manager;
	private Player            player;
	private UUID              playerId;
	private Wanted            wanted;
	private CopGroup          group;
	private Location          spawner;

	@BeforeEach
	void setUp() {
		fx       = new CopManagerFixture();
		manager  = fx.manager;
		player   = fx.player(10, 10);
		playerId = player.getUniqueId();
		wanted   = CopManagerFixture.wanted(2);
		spawner  = new Location(fx.world, -138.5, 115, 123.5);
		// the suspect looks along +Z (yaw 0), level
		when(player.getEyeLocation()).thenReturn(new Location(fx.world, 10, 65.62, 10, 0f, 0f));
		when(player.hasLineOfSight(any())).thenReturn(true);

		manager.onWantedStart(player, wanted);
		group = manager.groupFor(playerId);
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	/** A cop of the group hunting the suspect, standing at (x, y, z), from {@link #spawner}, stranded for {@code ms}. */
	private CopNpc stranded(CopState state, double x, double y, double z, long ms) {
		CopNpc cop = fx.cop(state, x, z);
		LivingEntity body = cop.getEntity();
		when(body.getLocation()).thenReturn(new Location(fx.world, x, y, z));
		when(cop.getSpawnLocation()).thenReturn(spawner);
		when(cop.millisUnreachable()).thenReturn(ms);
		cop.setTargetPlayerId(playerId);
		group.add(cop);
		return cop;
	}

	@Test
	@DisplayName("a stranded cop behind the suspect is released and replaced in the same run, avoiding its spawner")
	void strandedOutOfView_recycledAndReplaced() {
		CopNpc stuck = stranded(CopState.PURSUING, 10, 64, 0, 13_000); // behind him
		CopNpc fine  = stranded(CopState.PURSUING, 10, 64, 20, 0);

		manager.spawnTick(playerId, wanted);

		assertFalse(group.getCops().contains(stuck));
		assertTrue(group.getCops().contains(fine));
		assertEquals(2, group.getCops().size(), "refilled to the wanted-level count, never above it");
		assertFalse(group.getSquad().members().contains(stuck));
		verify(stuck).destroy(any());

		@SuppressWarnings("unchecked") ArgumentCaptor<Predicate<Location>> allowed = ArgumentCaptor.forClass(Predicate.class);
		verify(fx.spawner, atLeastOnce()).spawnNearPlayer(eq(player), anyInt(), allowed.capture(), any());
		assertFalse(allowed.getValue().test(spawner.clone()), "the recycled cop's spawner is avoided");
		assertTrue(allowed.getValue().test(new Location(fx.world, -149.8, 80, 155.7)));
	}

	@Test
	@DisplayName("mountedRider_notRecycled: a rider seated on a police horse is never recycled although his own navigator reads 60 s unreachable (D-23-25)")
	void mountedRider_notRecycled() {
		CopNpc rider = stranded(CopState.PURSUING, 10, 64, 0, 60_000);
		// the real CopNpc flag and override run on this mock: seated, millisUnreachable() answers 0
		org.mockito.Mockito.doCallRealMethod().when(rider).setMounted(org.mockito.ArgumentMatchers.anyBoolean());
		org.mockito.Mockito.doCallRealMethod().when(rider).millisUnreachable();
		rider.setMounted(true);
		manager.spawnTick(playerId, wanted);
		assertTrue(group.getCops().contains(rider));
		verify(rider, never()).destroy(any());
	}

	@Test
	@DisplayName("a recycle keeps the squad's lead: his unseen live spot never leaks in (R4)")
	void recycle_keepsTheSquadsLead() {
		// he left an unreachable pillar top unseen: nobody saw where he went, so the replacements search around it
		Location deadLead = new Location(fx.world, -137.5, 115, 108.5);
		group.getSquad().reportTip(deadLead); // the squad's clock is real time: a tip keeps hasFreshSighting false
		CopNpc stuck = stranded(CopState.PURSUING, 10, 64, 0, 11_000);

		manager.spawnTick(playerId, wanted);
		assertEquals(deadLead, group.getSquad().lastKnownLocation(), "no recycle, no tip");

		when(stuck.millisUnreachable()).thenReturn(13_000L);
		manager.spawnTick(playerId, wanted);

		assertFalse(group.getCops().contains(stuck));
		assertEquals(deadLead, group.getSquad().lastKnownLocation(), "0.21.1 r2 (R4): last-known only, never his live spot");
		assertFalse(group.getSquad().hasFreshSighting());
	}

	@Test
	@DisplayName("r2 pin: a recycle re-tips nothing, so the search circle keeps widening from the squad's own stamp")
	void recycle_searchCircleKeepsWidening() {
		CopNpc stuck = stranded(CopState.PURSUING, 10, 64, 0, 13_000);
		// 40 s of searching the crime scene: the circle is already wide
		long stamp = CopManagerFixture.ageSearch(group.getSquad(), 40_000L);

		manager.spawnTick(playerId, wanted);

		assertFalse(group.getCops().contains(stuck));
		assertEquals(stamp, CopManagerFixture.searchStamp(group.getSquad()),
		             "no reportTip, not even of the last-known spot: re-tipping would shrink the circle back to 6 blocks");
	}

	@Test
	@DisplayName("a recycle is no tip-off: it does not hold the evasion clock (R4)")
	void recycle_noTipOff() {
		CopNpc stuck = stranded(CopState.PURSUING, 10, 64, 0, 13_000);
		// the wanted start's crime-scene tip stamps the clock at 1 s; this run is 10 s later
		fx.clock[0] += 10_000L;

		manager.spawnTick(playerId, wanted);

		assertFalse(group.getCops().contains(stuck));
		assertFalse(group.tippedOffWithin(fx.clock[0], 5_000L), "a stuck cop is no news of him");
	}

	@Test
	@DisplayName("no recycle, no tip-off stamp")
	void noRecycle_noTipOff() {
		stranded(CopState.PURSUING, 10, 64, 0, 11_000);
		// 0.21.1: the wanted start's crime-scene tip stamps the clock at 1 s; this run is 10 s later
		fx.clock[0] += 10_000L;

		manager.spawnTick(playerId, wanted);

		assertFalse(group.tippedOffWithin(fx.clock[0], 5_000L));
	}

	@Test
	@DisplayName("the replacement takes the recycled cop's squad role")
	void strandedRecycled_replacementTakesFreedRole() {
		CopRole pointman = role("Pointman");
		CopRole assault  = role("Assault");
		when(fx.provider.getSquadComposition(anyInt())).thenReturn(List.of(pointman, assault));
		CopNpc stuck = stranded(CopState.PURSUING, 10, 64, 0, 13_000);
		CopNpc fine  = stranded(CopState.PURSUING, 10, 64, 20, 0);
		when(stuck.getRole()).thenReturn(assault);
		when(fine.getRole()).thenReturn(pointman);

		manager.spawnTick(playerId, wanted);

		assertFalse(group.getCops().contains(stuck));
		verify(fx.spawner).spawnNearPlayer(eq(player), anyInt(), any(), eq(assault));
	}

	private static CopRole role(String name) {
		return new CopRole(name, name, NpcFanPlacement.ANY, null, null, 1.0, null, 0, null, 1.0, 0, null, 0, 60, false,
		                   false);
	}

	@Test
	@DisplayName("a stranded cop on a ledge above the suspect's head is recycled although the ray to it is open")
	void strandedAboveHead_outOfCone_recycled() {
		CopNpc stuck = stranded(CopState.PURSUING, 10, 80, 12, 13_000);

		manager.spawnTick(playerId, wanted);

		assertFalse(group.getCops().contains(stuck));
	}

	@Test
	@DisplayName("in view beyond 24 blocks is protected as far out as bystanders are, until twice Recycle_Seconds")
	void strandedInView_beyond24_keptUntilTwiceThreshold() {
		CopNpc young = stranded(CopState.PURSUING, 10, 66, 40, 13_000); // 30 blocks in front of him
		CopNpc old   = stranded(CopState.PURSUING, 11, 66, 40, 25_000);

		manager.spawnTick(playerId, wanted);

		assertTrue(group.getCops().contains(young));
		assertFalse(group.getCops().contains(old), "past 2x Recycle_Seconds only the 24-block view protects");
	}

	@Test
	@DisplayName("in view within 24 blocks is kept at any age")
	void strandedInView_within24_keptAtAnyAge() {
		CopNpc stuck = stranded(CopState.PURSUING, 10, 66, 30, 600_000); // 20 blocks in front of him

		manager.spawnTick(playerId, wanted);

		assertTrue(group.getCops().contains(stuck));
		verify(stuck, never()).destroy(any());
	}

	@Test
	@DisplayName("in the cone but behind a wall, or beyond Visibility_Check_Distance, counts as out of view")
	void inConeButBlockedOrFar_recycled() {
		CopNpc blocked = stranded(CopState.PURSUING, 10, 66, 30, 13_000);
		CopNpc far     = stranded(CopState.PURSUING, 11, 66, 70, 13_000);
		when(player.hasLineOfSight(blocked.getEntity())).thenReturn(false);

		manager.spawnTick(playerId, wanted);

		assertFalse(group.getCops().contains(blocked));
		assertFalse(group.getCops().contains(far));
	}

	@Test
	@DisplayName("a stranded cop within melee reach of the suspect is kept, even behind him")
	void strandedWithinMeleeReach_kept() {
		CopNpc stuck = stranded(CopState.COMBAT, 10, 64, 8, 600_000); // 2 blocks behind him, reach 3

		manager.spawnTick(playerId, wanted);

		assertTrue(group.getCops().contains(stuck));
		verify(stuck, never()).destroy(any());
	}

	@Test
	@DisplayName("a stranded cop within melee distance but a floor above the suspect is recycled")
	void strandedOverheadWithinReach_recycled() {
		CopNpc stuck = stranded(CopState.PURSUING, 10, 67, 10, 600_000); // 3 blocks straight up, slab between
		when(player.hasLineOfSight(stuck.getEntity())).thenReturn(false);

		manager.spawnTick(playerId, wanted);

		assertFalse(group.getCops().contains(stuck));
	}

	@Test
	@DisplayName("a stranded cop within melee distance on his level but behind a wall is recycled")
	void strandedBehindWallWithinReach_recycled() {
		CopNpc stuck = stranded(CopState.PURSUING, 10, 64, 8, 600_000); // 2 blocks behind him, wall between
		when(player.hasLineOfSight(stuck.getEntity())).thenReturn(false);

		manager.spawnTick(playerId, wanted);

		assertFalse(group.getCops().contains(stuck));
	}

	@Test
	@DisplayName("the refill after a recycle never goes above Max_Per_Player")
	void recycleRefill_clampedToMaxPerPlayer() {
		when(fx.spawner.getTargetCopCount(anyInt())).thenReturn(5);
		when(fx.provider.getMaxCopsPerPlayer()).thenReturn(3);
		CopNpc stuck = stranded(CopState.PURSUING, 10, 64, 0, 13_000);
		stranded(CopState.PURSUING, 11, 64, 20, 0);
		stranded(CopState.PURSUING, 12, 64, 20, 0);

		manager.spawnTick(playerId, wanted);

		assertFalse(group.getCops().contains(stuck));
		assertEquals(3, group.getCops().size());
	}

	@Test
	@DisplayName("a stranded cop another player is looking at is kept")
	void strandedSeenByBystander_kept() {
		CopNpc stuck = stranded(CopState.PURSUING, 10, 64, 0, 13_000);
		when(fx.spawner.isVisibleToOtherPlayers(any(), eq(player))).thenReturn(true);

		manager.spawnTick(playerId, wanted);

		assertTrue(group.getCops().contains(stuck));
	}

	@Test
	@DisplayName("past twice Recycle_Seconds a bystander's far glance no longer keeps a stranded cop")
	void strandedSeenByFarBystander_recycledOnceOverdue() {
		CopNpc young = stranded(CopState.PURSUING, 10, 64, -25, 13_000); // 35 blocks behind him
		CopNpc old   = stranded(CopState.PURSUING, 11, 64, -25, 25_000);
		when(fx.spawner.isVisibleToOtherPlayers(any(), eq(player))).thenReturn(true);

		manager.spawnTick(playerId, wanted);

		assertTrue(group.getCops().contains(young));
		assertFalse(group.getCops().contains(old));
	}

	@Test
	@DisplayName("past twice Recycle_Seconds a player watching within 24 blocks still keeps it; a watching NPC does not")
	void overdue_nearBystanderKeeps_npcDoesNot() {
		CopNpc watched = stranded(CopState.PURSUING, 10, 64, 0, 25_000);   // behind the suspect
		CopNpc byNpc   = stranded(CopState.PURSUING, -20, 64, -5, 25_000);
		Player other   = bystander(10, -5);   // looks along +Z at `watched`, 5 blocks off
		Player npc     = bystander(-20, -10); // looks along +Z at `byNpc`
		when(npc.hasMetadata("NPC")).thenReturn(true);
		when(fx.world.getPlayers()).thenReturn(List.of(player, other, npc));

		manager.spawnTick(playerId, wanted);

		assertTrue(group.getCops().contains(watched));
		assertFalse(group.getCops().contains(byNpc));
	}

	/** Another online player at (x, 64, z), looking along +Z with a clear line to everything. */
	private Player bystander(double x, double z) {
		Player other = fx.player(x, z);
		when(other.getEyeLocation()).thenReturn(new Location(fx.world, x, 65.62, z, 0f, 0f));
		when(other.hasLineOfSight(any())).thenReturn(true);
		return other;
	}

	@Test
	@DisplayName("COMBAT is recycled like PURSUING; below the threshold, cuffing, or hunting someone else is not")
	void onlyHuntingCopsPastThreshold_recycled() {
		CopNpc combat   = stranded(CopState.COMBAT, 10, 64, 0, 13_000);
		CopNpc young    = stranded(CopState.PURSUING, 11, 64, 0, 11_000);
		CopNpc cuffing  = stranded(CopState.CUFFING, 12, 64, 0, 13_000);
		CopNpc attacker = stranded(CopState.COMBAT, 13, 64, 0, 13_000);
		attacker.setTargetPlayerId(UUID.randomUUID());

		manager.spawnTick(playerId, wanted);

		assertFalse(group.getCops().contains(combat));
		assertTrue(group.getCops().contains(young));
		assertTrue(group.getCops().contains(cuffing));
		assertTrue(group.getCops().contains(attacker));
	}

	@Test
	@DisplayName("Cops.Stuck.Enabled false recycles nothing")
	void disabled_recyclesNothing() {
		when(fx.provider.getStuckSettings()).thenReturn(new StuckSettings(false, 12, 60));
		CopNpc stuck = stranded(CopState.PURSUING, 10, 64, 0, 600_000);

		manager.spawnTick(playerId, wanted);

		assertTrue(group.getCops().contains(stuck));
	}

	@Test
	@DisplayName("the avoided spawner is allowed again once Avoid_Spawner_Seconds pass")
	void avoidedSpawner_expires() {
		stranded(CopState.PURSUING, 10, 64, 0, 13_000);
		manager.spawnTick(playerId, wanted);

		assertTrue(group.isAvoided(spawner, fx.clock[0] + 59_000));
		assertFalse(group.isAvoided(spawner, fx.clock[0] + 61_000));
		verify(fx.listeners.get(group), never()).onSignal(any(), eq(NpcSquadSignal.MAN_DOWN), any(), any());
	}

	@Test
	@DisplayName("0.21.0: a standoff suppresses recycling of a stranded cop; the same cop is recycled once it ends")
	void standoff_suppressesRecycle() {
		CopNpc stuck = stranded(CopState.PURSUING, 10, 64, 0, 13_000); // behind him, past Recycle_Seconds
		group.setStandoffUntil(fx.clock[0] + 60_000);

		manager.spawnTick(playerId, wanted);

		assertTrue(group.getCops().contains(stuck), "standoff: a cop that cannot reach him is kept");
		verify(stuck, never()).destroy(any());

		group.setStandoffUntil(fx.clock[0]); // window closed (half open)
		manager.spawnTick(playerId, wanted);

		assertFalse(group.getCops().contains(stuck), "standoff over: recycled as before");
		verify(stuck).destroy(any());
	}

	@Test
	@DisplayName("0.21.0: a standoff keeps an overdue (twice Recycle_Seconds) stranded cop too")
	void standoff_suppressesOverdueRecycle() {
		CopNpc stuck = stranded(CopState.COMBAT, 10, 64, 0, 600_000);
		group.setStandoffUntil(fx.clock[0] + 1);

		manager.spawnTick(playerId, wanted);

		assertTrue(group.getCops().contains(stuck));
	}

	@Test
	@DisplayName("a POSTED cop is never recycled, however long it has been stranded (characterization pin)")
	void postedCop_isNeverRecycled() {
		CopNpc posted = stranded(CopState.POSTED, 10, 64, 0, 600_000);

		manager.spawnTick(playerId, wanted);

		assertTrue(group.getCops().contains(posted));
		verify(posted, never()).destroy(any());
	}

	@Test
	@DisplayName("0.20 seam: an OVERWATCH cop is never recycled however long it was unreachable (recycles only PURSUING/COMBAT; pins today's rule)")
	void overwatchCopNotRecycled() {
		CopNpc watching = stranded(CopState.OVERWATCH, 10, 64, 0, 13_000); // behind him, out of view, over the limit

		manager.spawnTick(playerId, wanted);

		assertTrue(group.getCops().contains(watching));
		verify(watching, never()).destroy(any());
	}
}
