package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.MountedSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.keystone.npc.NpcSupport;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-MNT-1/2/3/6/7 and P-BODY-3 on {@link MountedUnits}: who is put on a horse, how the horse drives the rider, how a
 * rider is knocked off, and that nothing leaks (D-23-07, D-23-23, D-23-25, D-23-27, D-23-28).
 */
@DisplayName("MountedUnits - ring cops ride Citizens horses, a knocked-off rider frees a vanilla horse")
class MountedUnitsTest {

	private MountedFixture fx;
	private MountedLog     log;

	@BeforeEach
	void setUp() {
		fx  = new MountedFixture();
		log = new MountedLog();
	}

	@AfterEach
	void tearDown() {
		log.close();
	}

	// ── P-MNT-1: qualification and mounting ──────────────────────────────────

	@Test
	@DisplayName("qualifies_ringOpenCountryFresh: a fresh ring cop, sky visible, no turf, unwatched, level 2 -> a horse is created, spawned at his feet and he is seated once")
	void qualifies_ringOpenCountryFresh() {
		CopNpc rider = fx.rider();
		fx.tick();
		assertEquals(1, fx.factoryCalls);
		NPC horseNpc = fx.horseNpcs.get(0);
		verify(horseNpc).spawn(argThat((Location at) -> at.getX() == 0 && at.getY() == 64 && at.getZ() == 0));
		assertEquals(1, fx.mountCalls.size());
		assertSame(rider.getNpc(), fx.mountCalls.get(0)[0], "the cop is the rider");
		assertSame(horseNpc, fx.mountCalls.get(0)[1], "the horse is the carrier");
		verify(rider).setMounted(true);
		assertEquals(1, log.matching("MOUNTED Bandit cop=\\d+ horse=\\d+ state=mounted at=0,64,0").size(), log.lines.toString());
	}

	@Test
	@DisplayName("mountOncePerCop: two ticks convert the cop once")
	void mountOncePerCop() {
		fx.tick();
		fx.tick();
		assertEquals(1, fx.factoryCalls);
		assertEquals(1, fx.mountCalls.size());
	}

	@Test
	@DisplayName("notQualified_stationSpawnerInRadius: a station spawner within Spawner_Preference_Radius of his spawn spot is not a ring dispatch")
	void notQualified_stationSpawnerInRadius() {
		fx.stationSpawnerAt(50);
		fx.tick();
		assertEquals(0, fx.factoryCalls);
		verify(fx.rider(), never()).setMounted(anyBoolean());
	}

	@Test
	@DisplayName("a station spawner beyond the radius, or one assigned to no station, does not stop a ring cop")
	void stationSpawnerBeyondRadiusOrUnassigned_stillQualifies() {
		fx.stationSpawnerAt(200);
		org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawner loose = mock(
				org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawner.class);
		when(loose.getLocation()).thenReturn(new Location(fx.world, 10, 64, 0));
		when(loose.getStationId()).thenReturn(null);
		fx.spawners.add(loose);
		fx.tick();
		assertEquals(1, fx.factoryCalls);
	}

	@Test
	@DisplayName("notQualified_spawnedTwoSecondsAgo: only a cop spawned less than 1 s ago converts; 999 ms does, 1000 ms does not")
	void notQualified_spawnedTwoSecondsAgo() {
		fx.spawnedAgo(fx.rider(), 2_000);
		fx.tick();
		assertEquals(0, fx.factoryCalls);
		fx.spawnedAgo(fx.rider(), 1_000);
		fx.tick();
		assertEquals(0, fx.factoryCalls, "exactly 1000 ms is no longer fresh");
		fx.spawnedAgo(fx.rider(), 999);
		fx.tick();
		assertEquals(1, fx.factoryCalls);
	}

	@Test
	@DisplayName("notQualified_roofAbove: not open country when the highest block is above his feet")
	void notQualified_roofAbove() {
		fx.highestY.set(70);
		fx.tick();
		assertEquals(0, fx.factoryCalls);
	}

	@Test
	@DisplayName("notQualified_turfClaim: a turf claims the spot")
	void notQualified_turfClaim() {
		fx.turfClaimed.set(true);
		fx.tick();
		assertEquals(0, fx.factoryCalls);
	}

	@Test
	@DisplayName("notQualified_watched: a player has the spot in view")
	void notQualified_watched() {
		fx.watchedX.add(0.0);
		fx.tick();
		assertEquals(0, fx.factoryCalls);
	}

	@Test
	@DisplayName("notQualified_dogHandler: C-77 a cop who handles a live dog is never mounted (K9 ticks first and may pick him this very tick)")
	void notQualified_dogHandler() {
		fx.handlers.add(fx.rider());
		fx.tick();
		assertEquals(0, fx.factoryCalls);
		verify(fx.rider(), never()).setMounted(anyBoolean());
	}

	@Test
	@DisplayName("notQualified_suspectDrives: while the suspect drives a gadget car a fresh ring cop gets no horse, with one debug line for him however often he is asked")
	void notQualified_suspectDrives() {
		fx.drivesCar.set(true);
		fx.tick();
		fx.tick();
		assertEquals(0, fx.factoryCalls);
		verify(fx.rider(), never()).setMounted(anyBoolean());
		assertEquals(List.of("MOUNTED Bandit cop=" + fx.rider().getNpc().getId()
		                     + " horse=- state=not_mounted_suspect_drives at=0,64,0"), log.matching("MOUNTED .*"));
	}

	@Test
	@DisplayName("suspectDrives_notTried: the skipped cop gets his horse once the suspect is on foot while the cop is still fresh, and not when he is no longer fresh")
	void suspectDrives_notTried() {
		CopNpc late = fx.cop(5, CopState.PURSUING);
		fx.drivesCar.set(true);
		fx.tick();
		fx.drivesCar.set(false);
		fx.spawnedAgo(late, 1_000);
		fx.tick();
		assertEquals(1, fx.factoryCalls);
		verify(fx.rider()).setMounted(true);
		verify(late, never()).setMounted(anyBoolean());
	}

	@Test
	@DisplayName("suspectDrives_silentWhenNoHorseAnyway: a cop who would get no horse for another reason is not logged")
	void suspectDrives_silentWhenNoHorseAnyway() {
		fx.drivesCar.set(true);
		fx.turfClaimed.set(true);
		fx.tick();
		assertTrue(log.lines.isEmpty(), log.lines.toString());
	}

	@Test
	@DisplayName("suspectGetsIntoCar_riderKeepsHorse: a cop already on a horse rides on when the suspect starts to drive")
	void suspectGetsIntoCar_riderKeepsHorse() {
		fx.tick();
		fx.drivesCar.set(true);
		fx.tick();
		verify(fx.rider(), never()).setMounted(false);
		assertTrue(fx.dismounted.isEmpty());
		assertTrue(fx.units.holds(fx.rider()));
	}

	@Test
	@DisplayName("notQualified_levelOne: below Cops.Mounted.Min_Level (2)")
	void notQualified_levelOne() {
		fx.level.set(1);
		fx.tick();
		assertEquals(0, fx.factoryCalls);
	}

	@Test
	@DisplayName("notQualified_disabled: Cops.Mounted.Enabled false converts nobody")
	void notQualified_disabled() {
		fx.settings.set(new MountedSettings(false, 2, 1.6, 0.25, 120, 24.0));
		fx.tick();
		assertEquals(0, fx.factoryCalls);
	}

	@Test
	@DisplayName("notQualified_invalidOrWorldless: an invalid cop, or one whose body has no world, is skipped without an exception")
	void notQualified_invalidOrWorldless() {
		CopNpc worldless = fx.cop(5, CopState.PURSUING);
		when(worldless.getEntity().getLocation()).thenReturn(new Location(null, 5, 64, 0));
		fx.invalidate(fx.rider());
		assertDoesNotThrow(() -> fx.tick());
		assertEquals(0, fx.factoryCalls);
	}

	@Test
	@DisplayName("onlyPursuingOrCombat_qualify: a fresh ring cop who is posted, guarding, idle, patrolling or returning never mounts; PURSUING and COMBAT do (D-23-27)")
	void onlyPursuingOrCombat_qualify() {
		for (CopState state : new CopState[]{CopState.IDLE, CopState.GUARDING, CopState.POSTED, CopState.PATROL,
		                                     CopState.RETURNING, CopState.CUFFING}) {
			MountedFixture other = new MountedFixture();
			other.setState(other.rider(), state);
			other.tick();
			assertEquals(0, other.factoryCalls, state + " must not mount");
		}
		for (CopState state : new CopState[]{CopState.PURSUING, CopState.COMBAT}) {
			MountedFixture other = new MountedFixture();
			other.setState(other.rider(), state);
			other.tick();
			assertEquals(1, other.factoryCalls, state + " must mount");
		}
	}

	@Test
	@DisplayName("a group-less tick (null group) converts nobody and does not throw")
	void nullGroup_nothingHappens() {
		assertDoesNotThrow(() -> fx.units.tick(fx.target, null));
		assertEquals(0, fx.factoryCalls);
	}

	// ── P-MNT-7 / D-23-28: degradation ───────────────────────────────────────

	@Test
	@DisplayName("createEmpty_warnsOnceDisables: NpcSupport.create empty -> one warning, no exception, later ticks never call create (P-MNT-7)")
	void createEmpty_warnsOnceDisables() {
		fx.factoryQueue.add(Optional.empty());
		assertDoesNotThrow(() -> fx.tick());
		assertEquals(1, log.warnings.size(), log.warnings.toString());
		fx.cop(5, CopState.PURSUING);
		fx.tick();
		fx.tick();
		assertEquals(1, fx.factoryCalls, "disabled for the run");
		assertEquals(1, log.warnings.size());
		verify(fx.rider(), never()).setMounted(anyBoolean());
	}

	@Test
	@DisplayName("a real MountedUnits on a server without Citizens: one warning, the cop stays on foot, nothing throws")
	void withoutCitizens_warnsAndStaysOnFoot() {
		try (MockedStatic<NpcSupport> npcs = org.mockito.Mockito.mockStatic(NpcSupport.class)) {
			npcs.when(() -> NpcSupport.create(any(EntityType.class), any(String.class))).thenReturn(Optional.empty());
			MountedUnits real = new MountedUnits(fx.plugin, () -> fx.provider, fx.copManager, fx.spawns, fx.crimes,
			                                     p -> 2, l -> false, fx.clock::get);
			assertDoesNotThrow(() -> real.tick(fx.target, fx.group));
			assertDoesNotThrow(() -> real.tick(fx.target, fx.group));
			assertEquals(1, log.warnings.size(), log.warnings.toString());
			verify(fx.rider(), never()).setMounted(anyBoolean());
			npcs.verify(() -> NpcSupport.create(EntityType.HORSE, "Police Horse"), times(1));
		}
	}

	@Test
	@DisplayName("spawnFails_horseDestroyedCopOnFoot: a created horse that does not spawn is destroyed, nobody is seated, no exception (D-23-28)")
	void spawnFails_horseDestroyedCopOnFoot() {
		fx.spawnWorks = false;
		assertDoesNotThrow(() -> fx.tick());
		assertEquals(1, fx.factoryCalls);
		verify(fx.horseNpcs.get(0)).destroy();
		assertEquals(0, fx.mountCalls.size(), "never seated on an unspawned horse");
		verify(fx.rider(), never()).setMounted(anyBoolean());
	}

	@Test
	@DisplayName("mountFalse_horseDestroyedCopOnFoot: NpcSupport.mount false -> the horse is destroyed and the cop never marked mounted")
	void mountFalse_horseDestroyedCopOnFoot() {
		fx.mountWorks.set(false);
		assertDoesNotThrow(() -> fx.tick());
		verify(fx.horseNpcs.get(0)).destroy();
		verify(fx.rider(), never()).setMounted(true);
	}

	@Test
	@DisplayName("failedCop_triedOnce: a cop whose horse failed is never tried again, but a new fresh cop is, and mounted is not disabled")
	void failedCop_triedOnce() {
		fx.spawnWorks = false;
		fx.tick();
		fx.tick();
		fx.tick();
		assertEquals(1, fx.factoryCalls, "one attempt per cop");
		fx.spawnWorks = true;
		CopNpc second = fx.cop(5, CopState.PURSUING);
		fx.tick();
		assertEquals(2, fx.factoryCalls, "the new cop is tried");
		verify(second).setMounted(true);
		verify(fx.rider(), never()).setMounted(anyBoolean());
	}

	// ── P-MNT-2: the horse rides him down ────────────────────────────────────

	@Test
	@DisplayName("horsePursuesRiderPaused: a PURSUING rider -> horse.pursue(target, null, sight) and then rider.pauseNavigation(), in that order (P-MNT-2)")
	void horsePursuesRiderPaused() {
		CopHorse horse = fx.mounted();
		CopNpc   rider = fx.rider();
		when(horse.canSee(any(org.bukkit.entity.LivingEntity.class), org.mockito.ArgumentMatchers.anyDouble())).thenReturn(true);
		clearInvocations(horse, rider);
		fx.tick();
		InOrder order = inOrder(horse, rider);
		order.verify(horse).pursue(eq(fx.target), isNull(), eq(48.0));
		order.verify(rider).pauseNavigation();
		verify(horse, never()).navigateTo(any(Location.class));
	}

	@Test
	@DisplayName("a COMBAT rider is driven the same way")
	void combatRider_horsePursues() {
		CopHorse horse = fx.mounted();
		fx.setState(fx.rider(), CopState.COMBAT);
		when(horse.canSee(any(org.bukkit.entity.LivingEntity.class), org.mockito.ArgumentMatchers.anyDouble())).thenReturn(true);
		clearInvocations(horse);
		fx.tick();
		verify(horse).pursue(eq(fx.target), isNull(), eq(48.0));
	}

	@Test
	@DisplayName("T-1069 horseOutOfSight_ridesToLastKnown: a PURSUING rider whose horse cannot see the target walks to the squad's last-known spot, never pursue(target,null,48)")
	void horseOutOfSight_ridesToLastKnown() {
		CopHorse horse = fx.mounted();
		org.luckyraven.keystone.npc.NpcSquad squad = mock(org.luckyraven.keystone.npc.NpcSquad.class);
		Location seen = new Location(null, 77, 64, 5);
		when(squad.lastKnownLocation()).thenReturn(seen);
		when(fx.group.getSquad()).thenReturn(squad);
		when(horse.canSee(any(org.bukkit.entity.LivingEntity.class), org.mockito.ArgumentMatchers.anyDouble())).thenReturn(false);
		clearInvocations(horse);
		fx.tick();
		verify(horse).navigateTo(seen);
		verify(horse, never()).pursue(any(), any(), org.mockito.ArgumentMatchers.anyDouble());
	}

	@Test
	@DisplayName("riderIdle_horseWalksHome: a RETURNING rider -> horse.navigateTo(home), then the rider's own navigation paused")
	void riderIdle_horseWalksHome() {
		CopHorse horse = fx.mounted();
		CopNpc   rider = fx.rider();
		fx.setState(rider, CopState.RETURNING);
		clearInvocations(horse, rider);
		fx.tick();
		InOrder order = inOrder(horse, rider);
		order.verify(horse).navigateTo(argThat((Location at) -> at.getX() == 0 && at.getY() == 64));
		order.verify(rider).pauseNavigation();
		verify(horse, never()).pursue(any(), any(), org.mockito.ArgumentMatchers.anyDouble());
	}

	@Test
	@DisplayName("a rider who leaves the chase for CUFFING, GUARDING or POSTED is put on foot: dismounted, his horse NOT destroyed but left waiting (owner ruling C-81, replaces 'horse destroyed'), no free horse, one state=dismounted line (judge r1)")
	void nonChaseState_riderDismountsOnFoot() {
		for (CopState state : new CopState[]{CopState.CUFFING, CopState.GUARDING, CopState.POSTED}) {
			tearDown();
			setUp();
			CopHorse horse = fx.mounted();
			CopNpc   rider = fx.rider();
			fx.setState(rider, state);
			clearInvocations(horse);
			fx.tick();
			assertTrue(fx.dismounted.contains(rider.getNpc()), state + ": dismounted");
			verify(rider).setMounted(false);
			// C-81: was verify(horse).destroy(); the horse now stays where the cop got off and stands still
			verify(horse, never()).destroy();
			verify(horse).stopNavigation();
			verify(horse, never()).navigateTo(any(Location.class));
			verify(horse, never()).pursue(any(), any(), org.mockito.ArgumentMatchers.anyDouble());
			assertTrue(fx.freed.isEmpty(), state + ": no free horse");
			assertEquals(1, log.matching("MOUNTED Bandit cop=\\d+ horse=\\d+ state=dismounted at=-?\\d+,-?\\d+,-?\\d+").size(),
			             state + " " + log.lines);
			tearDown();
		}
	}

	// ── P-MNT-3: knock-off ───────────────────────────────────────────────────

	@Test
	@DisplayName("deathEvent_freesHorse: a rider's death is signalled (CopDeathEvent -> onRiderDeath) -> dismount, horse NPC destroyed, a vanilla horse spawned tamed, saddled and non-persistent (P-MNT-3, D-L6)")
	void deathEvent_freesHorse() {
		CopHorse horse = fx.mounted();
		CopNpc   rider = fx.rider();
		Horse    free  = fx.knockOffByDeath();
		assertTrue(fx.dismounted.contains(rider.getNpc()), "dismount goes through NpcSupport.dismount");
		verify(rider).setMounted(false);
		verify(horse).destroy();
		assertEquals(1, fx.freed.size());
		verify(fx.world).spawnEntity(argThat((Location at) -> at.getX() == 0 && at.getY() == 64), eq(EntityType.HORSE));
		verify(free).setTamed(true);
		verify(fx.freedInv.get(free)).setSaddle(argThat(item -> item != null && item.getType() == Material.SADDLE));
		verify(free).setPersistent(false);
		assertEquals(1, log.matching("MOUNTED Bandit cop=\\d+ horse=\\d+ state=knocked at=\\d+,\\d+,\\d+").size(), log.lines.toString());
		assertEquals(1, log.matching("MOUNTED Bandit cop=\\d+ horse=\\d+ state=freed at=\\d+,\\d+,\\d+").size(), log.lines.toString());
	}

	@Test
	@DisplayName("despawnedRider_sweep_noFreeHorse: a rider whose body is gone without a death signal (sent home, recycled) is caught by the 1 Hz sweep: dismounted, horse destroyed, NO free horse (B2)")
	void despawnedRider_sweep_noFreeHorse() {
		CopHorse horse = fx.mounted();
		fx.invalidate(fx.rider());
		fx.sweep();
		assertTrue(fx.dismounted.contains(fx.rider().getNpc()));
		verify(fx.rider()).setMounted(false);
		verify(horse).destroy();
		assertTrue(fx.freed.isEmpty());
		verify(fx.world, never()).spawnEntity(any(Location.class), any(EntityType.class));
	}

	@Test
	@DisplayName("despawnedRider_tick_noFreeHorse: the same on the AI tick - an invalid rider is not a death (CopGroup.release despawns living cops), no free horse (B2)")
	void despawnedRider_tick_noFreeHorse() {
		CopHorse horse = fx.mounted();
		fx.invalidate(fx.rider());
		fx.tick();
		verify(horse).destroy();
		assertTrue(fx.dismounted.contains(fx.rider().getNpc()));
		verify(fx.rider()).setMounted(false);
		assertTrue(fx.freed.isEmpty());
		verify(fx.world, never()).spawnEntity(any(Location.class), any(EntityType.class));
	}

	@Test
	@DisplayName("deadRiderAtChaseEnd_noFreeHorse: an invalid rider when the chase ends (hook told null / group replaced / target offline) -> horse destroyed, no free horse (B2)")
	void deadRiderAtChaseEnd_noFreeHorse() {
		for (int variant = 0; variant < 3; variant++) {
			MountedFixture f     = new MountedFixture();
			CopHorse       horse = f.mounted();
			f.invalidate(f.rider());
			switch (variant) {
				case 0 -> f.units.tick(f.target, null);
				case 1 -> f.units.tick(f.target, mock(CopGroup.class));
				default -> {
					f.targetOnline.set(false);
					f.tick();
				}
			}
			verify(horse).destroy();
			assertTrue(f.freed.isEmpty(), "variant " + variant);
			verify(f.world, never()).spawnEntity(any(Location.class), any(EntityType.class));
		}
	}

	@Test
	@DisplayName("riderDeath_onceOnly: a death is fired silent and again announced -> one free horse; a death of a cop on foot does nothing and does not throw (B2)")
	void riderDeath_onceOnly() {
		fx.mounted();
		fx.units.onRiderDeath(fx.rider());
		fx.units.onRiderDeath(fx.rider());
		assertEquals(1, fx.freed.size());
		verify(fx.world, times(1)).spawnEntity(any(Location.class), eq(EntityType.HORSE));
		CopNpc onFoot = fx.cop(5, CopState.PURSUING);
		assertDoesNotThrow(() -> fx.units.onRiderDeath(onFoot));
		assertEquals(1, fx.freed.size());
		assertEquals(1, fx.dismounted.size());
	}

	@Test
	@DisplayName("knockOff_worldless_noFreeHorse: a rider's death with a worldless horse body -> the horse NPC is destroyed, no vanilla horse is spawned, nothing throws (N1)")
	void knockOff_worldless_noFreeHorse() {
		CopHorse horse = fx.mounted();
		doAnswer(inv -> new Location(null, 0, 64, 0)).when(fx.horseBody.get(horse)).getLocation();
		doAnswer(inv -> null).when(fx.horseBody.get(horse)).getWorld();
		doAnswer(inv -> null).when(fx.copBody.get(fx.rider())).getWorld();
		assertDoesNotThrow(() -> fx.units.onRiderDeath(fx.rider()));
		verify(horse).destroy();
		assertTrue(fx.freed.isEmpty());
		verify(fx.world, never()).spawnEntity(any(Location.class), any(EntityType.class));
	}

	@Test
	@DisplayName("knockOff_worldlessRiderToo: horse body and rider body both report a worldless location -> horse NPC destroyed, no vanilla horse, nothing throws")
	void knockOff_worldlessRiderToo() {
		CopHorse horse = fx.mounted();
		doAnswer(inv -> new Location(null, 0, 64, 0)).when(fx.horseBody.get(horse)).getLocation();
		doAnswer(inv -> null).when(fx.horseBody.get(horse)).getWorld();
		doAnswer(inv -> new Location(null, 0, 64, 0)).when(fx.copBody.get(fx.rider())).getLocation();
		doAnswer(inv -> null).when(fx.copBody.get(fx.rider())).getWorld();
		assertDoesNotThrow(() -> fx.units.onRiderDeath(fx.rider()));
		verify(horse).destroy();
		assertTrue(fx.freed.isEmpty());
		verify(fx.world, never()).spawnEntity(any(Location.class), any(EntityType.class));
	}

	@Test
	@DisplayName("otherTarget_leavesMountsAlone: another wanted player's AI tick (with his group, and with none) never touches this chase's mounts (B3)")
	void otherTarget_leavesMountsAlone() {
		CopHorse horse      = fx.mounted();
		CopNpc   rider      = fx.rider();
		Player   other      = fx.player("Other");
		CopGroup otherGroup = mock(CopGroup.class);
		UUID     otherId    = other.getUniqueId();
		when(otherGroup.getTargetPlayerId()).thenReturn(otherId);
		fx.units.tick(other, otherGroup);
		fx.units.tick(other, null);
		verify(horse, never()).destroy();
		assertTrue(fx.dismounted.isEmpty());
		assertTrue(rider.isMounted(), "still seated");
		verify(rider, never()).setMounted(false);
		clearInvocations(horse);
		fx.tick();
		verify(horse).pursue(eq(fx.target), isNull(), eq(48.0));
	}

	@Test
	@DisplayName("knockOff_hitChance: a hit with the roll below Knock_Off_Chance (0.2 < 0.25) knocks him off, he lives and goes on on foot")
	void knockOff_hitChance_knocked() {
		CopHorse horse = fx.mounted();
		CopNpc   rider = fx.rider();
		fx.roll.set(0.2);
		fx.units.onRiderHit(rider, fx.target);
		assertTrue(fx.dismounted.contains(rider.getNpc()));
		verify(rider).setMounted(false);
		verify(horse).destroy();
		assertEquals(1, fx.freed.size());
	}

	@Test
	@DisplayName("knockOff_hitChance: a roll at or above the chance (0.3, and exactly 0.25) knocks nobody off")
	void knockOff_hitChance_notKnocked() {
		CopHorse horse = fx.mounted();
		CopNpc   rider = fx.rider();
		fx.roll.set(0.3);
		fx.units.onRiderHit(rider, fx.target);
		fx.roll.set(0.25);
		fx.units.onRiderHit(rider, fx.target);
		assertTrue(fx.dismounted.isEmpty());
		verify(horse, never()).destroy();
		assertTrue(fx.freed.isEmpty());
		verify(rider, never()).setMounted(false);
	}

	@Test
	@DisplayName("the chance is read from Cops.Mounted: 0 never knocks (not even a 0.0 roll), 1 always does")
	void knockOff_chanceFromSettings() {
		MountedFixture never = new MountedFixture();
		never.settings.set(new MountedSettings(true, 2, 1.6, 0.0, 120, 24.0));
		never.mounted();
		never.roll.set(0.0);
		never.units.onRiderHit(never.rider(), never.target);
		assertTrue(never.dismounted.isEmpty());
		MountedFixture always = new MountedFixture();
		always.settings.set(new MountedSettings(true, 2, 1.6, 1.0, 120, 24.0));
		always.mounted();
		always.roll.set(0.999);
		always.units.onRiderHit(always.rider(), always.target);
		assertEquals(1, always.dismounted.size());
	}

	@Test
	@DisplayName("a hit on a cop who is not mounted does nothing and does not throw")
	void hitOnFootCop_nothing() {
		CopNpc onFoot = fx.cop(5, CopState.PURSUING);
		fx.roll.set(0.0);
		assertDoesNotThrow(() -> fx.units.onRiderHit(onFoot, fx.target));
		assertTrue(fx.dismounted.isEmpty());
		assertTrue(fx.freed.isEmpty());
	}

	@Test
	@DisplayName("a knocked-off rider who lives is never put on a horse again (one attempt per cop)")
	void knockedRider_notRemounted() {
		fx.mounted();
		fx.roll.set(0.0);
		fx.units.onRiderHit(fx.rider(), fx.target);
		fx.tick();
		fx.tick();
		assertEquals(1, fx.factoryCalls);
		assertEquals(1, fx.mountCalls.size());
	}

	@Test
	@DisplayName("a horse NPC that died or vanished leaves the rider on foot: dismounted, mounted flag cleared, no free horse")
	void horseGone_riderBackOnFoot() {
		CopHorse horse = fx.mounted();
		fx.horseValid.get(horse).set(false);
		fx.sweep();
		verify(fx.rider()).setMounted(false);
		assertTrue(fx.dismounted.contains(fx.rider().getNpc()));
		assertTrue(fx.freed.isEmpty());
		fx.tick();
		assertEquals(1, fx.dismounted.size(), "ended once, not every tick");
	}

	// ── P-MNT-6: clean-up ────────────────────────────────────────────────────

	@Test
	@DisplayName("cleanup_groupGone: the target's group is replaced -> horse NPC destroyed, rider dismounted, no free horse (P-MNT-6)")
	void cleanup_groupReplaced() {
		CopHorse horse = fx.mounted();
		fx.currentGroup.set(mock(CopGroup.class));
		fx.units.tick(fx.target, fx.currentGroup.get());
		verify(horse).destroy();
		assertTrue(fx.dismounted.contains(fx.rider().getNpc()));
		verify(fx.rider()).setMounted(false);
		assertTrue(fx.freed.isEmpty());
	}

	@Test
	@DisplayName("cleanup_groupGone: the hook told the group is gone (null) -> horse NPC destroyed")
	void cleanup_groupNull() {
		CopHorse horse = fx.mounted();
		fx.units.tick(fx.target, null);
		verify(horse).destroy();
		assertTrue(fx.dismounted.contains(fx.rider().getNpc()));
	}

	@Test
	@DisplayName("cleanup_offline: the target went offline -> horse NPC destroyed")
	void cleanup_targetOffline() {
		CopHorse horse = fx.mounted();
		fx.targetOnline.set(false);
		fx.tick();
		verify(horse).destroy();
		assertTrue(fx.dismounted.contains(fx.rider().getNpc()));
	}

	@Test
	@DisplayName("cleanup_released: a rider released from the group (sent home and gone) -> horse destroyed, no free horse")
	void cleanup_riderReleasedFromGroup() {
		CopHorse horse = fx.mounted();
		fx.copGroup.get(fx.rider()).set(null);
		fx.tick();
		verify(horse).destroy();
		assertTrue(fx.freed.isEmpty());
	}

	@Test
	@DisplayName("cleanup_viaSweep: the hook stopped (the chase ended) -> the 1 Hz sweep still destroys the horse")
	void cleanup_viaSweepWhenHookStops() {
		CopHorse horse = fx.mounted();
		fx.currentGroup.set(null);
		fx.sweep();
		verify(horse).destroy();
		assertTrue(fx.dismounted.contains(fx.rider().getNpc()));
	}

	@Test
	@DisplayName("endAll_destroysHorsesAndFreed: every horse NPC destroyed, every untaken freed horse removed; the sweep task survives and start() twice schedules one task")
	void endAll_destroysHorsesAndFreed() {
		CopHorse first = fx.mounted();
		CopNpc   other = fx.cop(5, CopState.PURSUING);
		fx.tick();
		CopHorse second = fx.horses.get(fx.horses.size() - 1);
		fx.units.onRiderDeath(fx.rider());
		fx.invalidate(fx.rider());
		Horse free = fx.freed.get(0);
		fx.units.start();
		fx.units.start();
		fx.units.endAll();
		verify(second).destroy();
		assertTrue(fx.dismounted.contains(other.getNpc()));
		verify(other).setMounted(false);
		verify(free).remove();
		verify(fx.scheduler, times(1)).runTaskTimer(eq(fx.plugin), any(Runnable.class), eq(20L), eq(20L));
		verify(fx.task, never()).cancel();
		verify(first, times(1)).destroy();
	}

	@Test
	@DisplayName("endAll with nothing tracked is a no-op")
	void endAll_empty() {
		assertDoesNotThrow(fx.units::endAll);
	}

	// ── C-75 / D-23-28: a horse that makes no progress ───────────────────────

	@Test
	@DisplayName("stalled_riderDismountsOnFoot: a PURSUING rider whose horse stands still for 5 s -> dismounted, horse destroyed, NO free horse, he goes on on foot, one state=stalled line (C-75)")
	void stalled_riderDismountsOnFoot() {
		CopHorse horse = fx.mounted();
		CopNpc   rider = fx.rider();
		fx.sweep();
		fx.runSeconds(4);
		assertTrue(fx.dismounted.isEmpty(), "4 s without progress is a pause, not a stall");
		verify(horse, never()).destroy();
		fx.runSeconds(2);
		assertTrue(fx.dismounted.contains(rider.getNpc()), "dismount goes through NpcSupport.dismount");
		verify(rider).setMounted(false);
		verify(horse).destroy();
		assertTrue(fx.freed.isEmpty());
		verify(fx.world, never()).spawnEntity(any(Location.class), any(EntityType.class));
		assertEquals(1, log.matching("MOUNTED Bandit cop=\\d+ horse=\\d+ state=stalled at=-?\\d+,-?\\d+,-?\\d+").size(),
		             log.lines.toString());
		fx.runSeconds(3);
		assertEquals(1, fx.factoryCalls, "never put on a horse again");
		assertEquals(1, fx.dismounted.size(), "ended once, not every tick");
	}

	@Test
	@DisplayName("stalled_combatRider: a COMBAT rider whose horse stands still for 5 s is dismounted on foot just like a PURSUING one, no free horse")
	void stalled_combatRider() {
		CopHorse horse = fx.mounted();
		CopNpc   rider = fx.rider();
		fx.setState(rider, CopState.COMBAT);
		fx.sweep();
		fx.runSeconds(4);
		assertTrue(fx.dismounted.isEmpty(), "4 s without progress is a pause, not a stall");
		fx.runSeconds(2);
		assertTrue(fx.dismounted.contains(rider.getNpc()));
		verify(rider).setMounted(false);
		verify(horse).destroy();
		assertTrue(fx.freed.isEmpty());
		verify(fx.world, never()).spawnEntity(any(Location.class), any(EntityType.class));
	}

	@Test
	@DisplayName("briefPause_staysMounted: a horse that stops for 4 s and then moves 2 blocks, again and again, is never declared stalled (the probe pauses ~2 s)")
	void briefPause_staysMounted() {
		CopHorse horse = fx.mounted();
		fx.sweep();
		fx.runSeconds(4);
		fx.moveHorse(horse, 2);
		fx.runSeconds(4);
		fx.moveHorse(horse, 4);
		fx.runSeconds(4);
		assertTrue(fx.dismounted.isEmpty());
		verify(horse, never()).destroy();
		assertTrue(fx.rider().isMounted());
	}

	@Test
	@DisplayName("closeToTarget_neverStalls: a horse standing within 4 blocks of the target (it has arrived) is not stalled, however long")
	void closeToTarget_neverStalls() {
		CopHorse horse = fx.mounted();
		fx.targetPos[0] = 3;
		fx.sweep();
		fx.runSeconds(10);
		assertTrue(fx.dismounted.isEmpty());
		verify(horse, never()).destroy();
	}

	@Test
	@DisplayName("returningParked_neverStalls: a RETURNING rider whose horse stands parked at home is not stalled (only PURSUING and COMBAT riders are watched)")
	void returningParked_neverStalls() {
		CopHorse horse = fx.mounted();
		fx.setState(fx.rider(), CopState.RETURNING);
		fx.sweep();
		fx.runSeconds(10);
		assertTrue(fx.dismounted.isEmpty());
		verify(horse, never()).destroy();
	}

	// ── P-BODY-3: nothing is persisted ───────────────────────────────────────

	@Test
	@DisplayName("neverPersisted_freedHorseTransient: the horse NPC is never saved (no SHOULD_SAVE true) and the freed vanilla horse is non-persistent until stolen")
	void neverPersisted_freedHorseTransient() {
		Horse free = fx.knockOffByDeath();
		NPC horseNpc = fx.horseNpcs.get(0);
		// any(Class) matcher: naming NPC.Metadata.SHOULD_SAVE would run Metadata.<clinit>, which needs a shaded lib the test classpath lacks
		verify(fx.stores.get(horseNpc), never()).setPersistent(any(NPC.Metadata.class), eq(true));
		verify(free).setPersistent(false);
		verify(free, never()).setPersistent(true);
	}
}
