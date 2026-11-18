package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.patrol.PatrolFixture;
import org.luckyraven.gangland.copsncrooks.npc.police.roadblock.RoadblockService.Decision;
import org.mockito.ArgumentCaptor;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 lane roadblocks, P-ROAD-2 / D-22-69: what happens to the staff after the barrier is up - the 20-tick sweep
 * ticks them, drops invalid ones and sends them home at the barrier's restore time, at the suspect's chase end and on
 * shutdown / reload; the resolver that makes them real cops; the sweep task; spent strips.
 */
@DisplayName("RoadblockService - staff lifecycle")
class RoadblockServiceLifecycleTest {

	private RoadblockFixture fx;
	private Player           suspect;

	@BeforeEach
	void setUp() {
		fx      = new RoadblockFixture();
		suspect = fx.suspect();
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	/** A barrier with two staff cops; returns the first. */
	private CopNpc barrier() {
		assertEquals(Decision.BARRIER, fx.drive(suspect));
		assertEquals(2, fx.spawned.size());
		return fx.spawned.get(0);
	}

	private void destroyedNever(CopNpc cop) {
		verify(cop, never()).destroy(any());
	}

	@Test
	@DisplayName("sweep ticks every staff cop with the suspect while he is online in the cop's world")
	void sweep_ticksStaffWithTheSuspect() {
		barrier();

		fx.service.sweep();

		for (CopNpc cop : fx.spawned) {
			verify(cop).tick(suspect);
		}
	}

	@Test
	@DisplayName("a suspect who left (no online player) is ticked as null, never as a stale player")
	void sweep_suspectOffline_ticksNull() {
		barrier();
		fx.patrol.quit(suspect);

		fx.service.sweep();

		for (CopNpc cop : fx.spawned) {
			verify(cop).tick((LivingEntity) null);
		}
	}

	@Test
	@DisplayName("a suspect in another world is ticked as null")
	void sweep_suspectOtherWorld_ticksNull() {
		barrier();
		when(suspect.getWorld()).thenReturn(mock(World.class));

		fx.service.sweep();

		for (CopNpc cop : fx.spawned) {
			verify(cop).tick((LivingEntity) null);
			verify(cop, never()).tick(suspect);
		}
	}

	@Test
	@DisplayName("an invalid (killed, despawned) staff cop is destroyed and dropped; the other keeps being ticked")
	void sweep_dropsInvalidCop() {
		CopNpc dead = barrier();
		CopNpc live = fx.spawned.get(1);
		PatrolFixture.kill(dead);

		fx.service.sweep();

		verify(dead).destroy(any());
		verify(dead, never()).tick(any());
		verify(live).tick(suspect);
		assertEquals(1, fx.service.posted().get(0).cops().size());
		assertSame(live, fx.service.posted().get(0).cops().get(0));
	}

	@Test
	@DisplayName("when the last staff cop is gone the Posted entry goes with it")
	void sweep_emptyPostedForgotten() {
		barrier();
		fx.spawned.forEach(PatrolFixture::kill);

		fx.service.sweep();

		assertEquals(0, fx.service.posted().size());
	}

	@Test
	@DisplayName("a minute later (the barrier's restore time) both staff are destroyed through the mark manager; before it they stay")
	@SuppressWarnings("unchecked")
	void staffDespawnedAtRestoreTime() {
		CopNpc first = barrier();
		long   due   = fx.service.posted().get(0).despawnAt();

		fx.patrol.clock[0] = due - 1;
		fx.service.sweep();
		fx.spawned.forEach(this::destroyedNever);
		assertEquals(1, fx.service.posted().size());

		fx.patrol.clock[0] = due;
		fx.service.sweep();

		ArgumentCaptor<Consumer<Entity>> mark = ArgumentCaptor.forClass(Consumer.class);
		for (CopNpc cop : fx.spawned) {
			verify(cop).destroy(mark.capture());
		}
		mark.getValue().accept(first.getEntity());
		verify(fx.marks).removeMark(first.getEntity());
		assertEquals(0, fx.service.posted().size());
		assertNull(fx.service.staffCopOf(first.getEntity()));
	}

	@Test
	@DisplayName("one staff cop that throws on destroy never keeps the other posted")
	void destroyThrows_otherStillDestroyed() {
		CopNpc first  = barrier();
		CopNpc second = fx.spawned.get(1);
		doThrow(new IllegalStateException("boom")).when(first).destroy(any());
		fx.patrol.clock[0] = fx.service.posted().get(0).despawnAt();

		fx.service.sweep();

		verify(second).destroy(any());
		assertEquals(0, fx.service.posted().size());
	}

	@Test
	@DisplayName("the suspect's chase end sends his staff home; another suspect's barrier keeps its cops")
	void staffDespawnedOnChaseEnd() {
		Player other = fx.patrol.player(100.5, 0.5);
		barrier();
		int mine = fx.spawned.size();
		assertEquals(Decision.BARRIER, fx.drive(other));
		assertEquals(mine + 2, fx.spawned.size());

		fx.service.endChase(suspect.getUniqueId());

		for (int i = 0; i < mine; i++) {
			verify(fx.spawned.get(i)).destroy(any());
		}
		for (int i = mine; i < fx.spawned.size(); i++) {
			destroyedNever(fx.spawned.get(i));
		}
		assertEquals(1, fx.service.posted().size());
		assertEquals(other.getUniqueId(), fx.service.posted().get(0).suspect());
	}

	@Test
	@DisplayName("a chase end does not reset the cooldown: P-ROAD-1 is one per suspect per Cooldown_Seconds, chase or not")
	void endChase_keepsCooldown() {
		assertEquals(Decision.BARRIER, fx.drive(suspect));

		fx.service.endChase(suspect.getUniqueId());

		assertEquals(Decision.NONE, fx.drive(suspect));
		fx.advance(46_000L);
		assertEquals(Decision.BARRIER, fx.drive(suspect));
	}

	@Test
	@DisplayName("a chase end for a suspect with no staff does nothing")
	void endChase_unknownSuspect() {
		barrier();

		fx.service.endChase(java.util.UUID.randomUUID());

		fx.spawned.forEach(this::destroyedNever);
		assertEquals(1, fx.service.posted().size());
	}

	@Test
	@DisplayName("shutdown destroys every posted cop, empties the registry and the strips, and cancels the sweep task")
	void onShutdown_despawnsEverything() {
		fx.service.onInitialize(true);
		barrier();
		fx.advance(46_000L);
		fx.stars = 4;
		fx.drive(suspect);

		fx.service.onShutdown();

		fx.spawned.forEach(cop -> verify(cop).destroy(any()));
		assertEquals(0, fx.service.posted().size());
		assertEquals(0, fx.service.stripCount());
		verify(fx.task).cancel();
	}

	@Test
	@DisplayName("a reload (onClear then onInitialize) despawns the staff and restarts the sweep task")
	void reload_despawnsAndRestartsTheTask() {
		fx.service.onInitialize(true);
		barrier();

		fx.service.onClear();

		fx.spawned.forEach(cop -> verify(cop).destroy(any()));
		assertEquals(0, fx.service.posted().size());
		verify(fx.task).cancel();

		fx.service.onInitialize(false);

		verify(fx.patrol.bukkit.scheduler(), times(2)).runTaskTimer(eq(fx.plugin), any(Runnable.class), eq(20L), eq(20L));
	}

	@Test
	@DisplayName("Q-ROAD-9: a reload forgets the strips and the cooldowns (the laid TRIPWIRE stays until TempBlocks restores it, inert): the same move lays a fresh strip at once")
	void reload_clearsStripsAndCooldowns() {
		fx.service.onInitialize(true);
		fx.stars = 4;
		assertEquals(Decision.SPIKE, fx.drive(suspect));
		assertEquals(1, fx.service.stripCount());
		assertEquals(Decision.NONE, fx.drive(suspect), "control: the cooldown holds before the reload");

		fx.service.onClear();

		assertEquals(0, fx.service.stripCount());
		assertEquals(Decision.SPIKE, fx.drive(suspect), "the cooldown went with the reload");
	}

	@Test
	@DisplayName("onInitialize starts one repeating 20-tick task on the plugin that runs the sweep; a second start cancels the first")
	void onInitialize_schedulesTheSweep() {
		fx.service.onInitialize(true);

		ArgumentCaptor<Runnable> sweep = ArgumentCaptor.forClass(Runnable.class);
		verify(fx.patrol.bukkit.scheduler()).runTaskTimer(any(Plugin.class), sweep.capture(), eq(20L), eq(20L));

		barrier();
		sweep.getValue().run();
		for (CopNpc cop : fx.spawned) {
			verify(cop).tick(suspect);
		}

		fx.service.onInitialize(false);
		verify(fx.task).cancel();
	}

	@Test
	@DisplayName("the resolver finds a staff cop by its body (a dying, invalid one too); a stranger and null are not cops")
	void staffCopOf_resolvesOnlyStaff() {
		CopNpc cop = barrier();
		Entity body = cop.getEntity();

		assertSame(cop, fx.service.staffCopOf(body));
		assertNull(fx.service.staffCopOf(mock(Entity.class)));
		assertNull(fx.service.staffCopOf(null));

		PatrolFixture.kill(cop);
		assertSame(cop, fx.service.staffCopOf(body));
	}

	@Test
	@DisplayName("a spent strip is forgotten by the sweep after its restore time, not before")
	void sweep_prunesSpentStrips() {
		fx.stars = 4;
		fx.drive(suspect);
		assertEquals(1, fx.service.stripCount());

		fx.service.sweep();
		assertEquals(1, fx.service.stripCount());

		fx.advance(63_750L);
		fx.service.sweep();

		assertEquals(0, fx.service.stripCount());
	}

	@Test
	@DisplayName("a sweep with nothing posted and no strips is a no-op")
	void sweep_emptyIsNoop() {
		fx.service.sweep();

		assertEquals(0, fx.service.posted().size());
		assertEquals(0, fx.service.stripCount());
	}

	@Test
	@DisplayName("T-1151: the sweep drops \"ROADBLOCK none\" throttle entries older than the window and keeps fresh ones; shutdown clears all")
	void sweep_prunesNoneThrottle() {
		java.util.UUID old   = java.util.UUID.randomUUID();
		java.util.UUID fresh = java.util.UUID.randomUUID();
		long now = fx.patrol.clock[0];
		fx.service.noneThrottle().put(old, now - 6_000L);
		fx.service.noneThrottle().put(fresh, now - 1_000L);

		fx.service.sweep();

		assertEquals(java.util.Set.of(fresh), fx.service.noneThrottle().keySet());

		fx.service.onShutdown();

		assertEquals(0, fx.service.noneThrottle().size());
	}
}
