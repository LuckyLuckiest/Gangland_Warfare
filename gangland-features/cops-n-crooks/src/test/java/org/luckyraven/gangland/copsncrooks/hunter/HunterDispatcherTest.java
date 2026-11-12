package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.luckyraven.gangland.civilians.npc.CivilianState;
import org.luckyraven.gangland.civilians.npc.npc.CivilianNpc;
import org.luckyraven.gangland.civilians.npc.spawn.CivilianSpawnManager;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.wanted.WantedClearContract;
import org.luckyraven.gangland.copsncrooks.wanted.escape.PostEscapeSearch;
import org.luckyraven.gangland.core.bounty.Bounty;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.npc.NpcSquad;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;
import org.luckyraven.keystone.npc.spi.NpcTargetFilter;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 P-HUNT-1..8: the dispatcher tick. Every "no posse" test first proves the same fixture DOES send a posse when
 * the condition is lifted (a control), so a do-nothing tick cannot pass.
 * <p>Spike (CivilianCombatBehavior:91, NpcSquad.millisSinceSighting): a tip-only squad drops a COMBAT hunter to IDLE on its
 * first tick, so these tests pin "dispatcher drives": the hunter walks to the tip and is switched to COMBAT only once it
 * can see the mark.
 */
@DisplayName("HunterDispatcher")
class HunterDispatcherTest {

	private static final HunterSettings SETTINGS = HunterSettingsTest.SHIPPED;

	/** One world of mocks around a real dispatcher; "ready" means every P-HUNT-1 condition holds for {@link #player}. */
	private static final class Rig {

		final AtomicLong                 now        = new AtomicLong(1_000_000);
		final World                      world      = mock(World.class);
		final UUID                       id         = UUID.randomUUID();
		final Player                     player     = mock(Player.class);
		final Location                   playerAt   = new Location(world, 0, 64, 0);
		final Location                   tip        = new Location(world, 10, 64, 20);
		final Location                   spot       = new Location(world, 80, 64, 0);
		final Bounty                     bounty     = new Bounty(BigDecimal.valueOf(5), 1.0);
		final LastReported               reported   = new LastReported(now::get);
		final WantedClearContract        wanted     = mock(WantedClearContract.class);
		final PostEscapeSearch           search     = mock(PostEscapeSearch.class);
		final DetainmentService          detainment = mock(DetainmentService.class);
		final HunterSpawnLocator         locator    = mock(HunterSpawnLocator.class);
		final CivilianSpawnManager       spawner    = mock(CivilianSpawnManager.class);
		final NpcMarkManager             marks      = mock(NpcMarkManager.class);
		final HunterMessages             messages   = mock(HunterMessages.class);
		final JavaPlugin                 plugin     = mock(JavaPlugin.class);
		final Server                     server     = mock(Server.class);
		final BukkitScheduler            scheduler  = mock(BukkitScheduler.class);
		final BukkitTask                 task       = mock(BukkitTask.class);
		final List<CivilianNpc>          spawned    = new ArrayList<>();
		final List<Player>               players    = new ArrayList<>();
		final List<String>               told       = new ArrayList<>();
		final List<String>               log        = new ArrayList<>();
		final UserManager<Player>        users      = mock(UserManager.class);
		final HunterDispatcher           dispatcher;
		boolean                          citizens   = true;
		HunterSettings                   settings   = SETTINGS;

		Rig() {
			this(2000, true);
		}

		@SuppressWarnings("unchecked")
		Rig(long notoriety, boolean withTip) {
			when(player.getUniqueId()).thenReturn(id);
			when(player.getName()).thenReturn("Bob");
			when(player.isOnline()).thenReturn(true);
			when(player.getWorld()).thenReturn(world);
			when(player.getLocation()).thenAnswer(invocation -> playerAt.clone());
			players.add(player);

			enroll(player, bounty);

			when(plugin.getServer()).thenReturn(server);
			when(server.getScheduler()).thenReturn(scheduler);
			when(scheduler.runTaskTimer(any(JavaPlugin.class), any(Runnable.class), anyLong(), anyLong())).thenReturn(task);
			when(locator.locate(any())).thenAnswer(invocation -> spot.clone());
			when(spawner.spawnCivilian(any(Location.class), eq("bounty_hunter"))).thenAnswer(invocation -> newHunter());
			when(messages.format(any(), any())).thenAnswer(invocation -> invocation.getArgument(0, HunterMessages.Key.class)
			                                                                        .name());

			HunterDispatcher.Hooks hooks = new HunterDispatcher.Hooks(now::get, () -> citizens, () -> players,
			                                                          (to, text) -> told.add(to.getName() + "|" + text),
			                                                          log::add);
			dispatcher = new HunterDispatcher(plugin, () -> settings, reported, wanted, search,
			                                  detainment, users, locator, spawner, marks, messages, hooks);

			if (withTip) reported.report(id, tip);
			bounty.addNotoriety(BigDecimal.valueOf(notoriety));
		}

		@SuppressWarnings("unchecked")
		void enroll(Player who, Bounty its) {
			User<Player> user = mock(User.class);
			when(user.getBounty()).thenReturn(its);
			when(users.getUser(who)).thenReturn(user);
		}

		CivilianNpc newHunter() {
			CivilianNpc  npc    = mock(CivilianNpc.class);
			LivingEntity entity = mock(LivingEntity.class);
			when(entity.getUniqueId()).thenReturn(UUID.randomUUID());
			when(entity.getWorld()).thenReturn(world);
			when(entity.getLocation()).thenAnswer(invocation -> spot.clone());
			when(npc.getEntity()).thenReturn(entity);
			when(npc.isValid()).thenReturn(true);
			when(npc.getCurrentState()).thenReturn(CivilianState.IDLE);
			spawned.add(npc);
			return npc;
		}

		void tick() {
			dispatcher.tick();
		}

		void seconds(long seconds) {
			now.addAndGet(seconds * 1000);
		}

		boolean logged(String fragment) {
			return log.stream().anyMatch(line -> line.contains(fragment));
		}

		long logCount(String fragment) {
			return log.stream().filter(line -> line.contains(fragment)).count();
		}

		HunterSquads squadsOf(CivilianNpc hunter) {
			ArgumentCaptor<HunterSquads> captor = ArgumentCaptor.forClass(HunterSquads.class);
			verify(hunter).setFactionSquads(captor.capture());
			return captor.getValue();
		}

		NpcSquad squadOf(CivilianNpc hunter) {
			ArgumentCaptor<NpcSquad> captor = ArgumentCaptor.forClass(NpcSquad.class);
			verify(hunter).joinSquad(captor.capture(), eq(id));
			return captor.getValue();
		}
	}

	/** The control: a fresh, ready fixture sends a posse of the lowest tier's size. */
	private static void assertSpawnsWhenReady() {
		Rig control = new Rig();

		control.tick();

		assertEquals(2, control.spawned.size(), "control: a ready player must get a size-2 posse");
	}

	// ---- P-HUNT-1: who gets a posse ----

	@Test
	@DisplayName("noPosseWhileWanted: one star or more sends nobody")
	void noPosseWhileWanted() {
		assertSpawnsWhenReady();
		Rig rig = new Rig();
		when(rig.wanted.getWantedLevel(rig.id)).thenReturn(1);

		rig.tick();

		assertEquals(0, rig.spawned.size());
	}

	@Test
	@DisplayName("noPosseDuringPostEscapeSearch: the police search after an escape comes first")
	void noPosseDuringPostEscapeSearch() {
		assertSpawnsWhenReady();
		Rig rig = new Rig();
		when(rig.search.isSearching(rig.id)).thenReturn(true);

		rig.tick();

		assertEquals(0, rig.spawned.size());
	}

	@Test
	@DisplayName("noPosseWhileRestrained: a cuffed or jailed player is not hunted")
	void noPosseWhileRestrained() {
		assertSpawnsWhenReady();
		Rig rig = new Rig();
		when(rig.detainment.isRestrained(rig.player)).thenReturn(true);

		rig.tick();

		assertEquals(0, rig.spawned.size());
	}

	@Test
	@DisplayName("selfPostedDoesNotCount: 50000 of his own escrow and no notoriety is no heat (WB-24); other players' money is")
	void selfPostedDoesNotCount() {
		assertSpawnsWhenReady();
		Rig own = new Rig(0, true);
		own.bounty.addBounty(own.player, BigDecimal.valueOf(50_000));

		own.tick();

		assertEquals(0, own.spawned.size());

		Rig others = new Rig(0, true);
		Player poster = mock(Player.class);
		when(poster.getUniqueId()).thenReturn(UUID.randomUUID());
		others.bounty.addBounty(poster, BigDecimal.valueOf(1000));

		others.tick();

		assertEquals(2, others.spawned.size(), "someone else's 1000 is heat");
	}

	@Test
	@DisplayName("tierPicksSize: heat 999 -> none; 1000 -> 2; 4000 -> 3; 12000 -> 4")
	void tierPicksSize() {
		int[][] cases = {{999, 0}, {1000, 2}, {3999, 2}, {4000, 3}, {12000, 4}};
		for (int[] heat : cases) {
			Rig rig = new Rig(heat[0], true);

			rig.tick();

			assertEquals(heat[1], rig.spawned.size(), "heat " + heat[0]);
		}
	}

	@Test
	@DisplayName("noTipNoPosse: with no LastReported spot, or a spot in an unloaded world, nobody is sent")
	void noTipNoPosse() {
		assertSpawnsWhenReady();
		Rig none = new Rig(2000, false);

		none.tick();

		assertEquals(0, none.spawned.size());

		Rig unloaded = new Rig(2000, false);
		unloaded.reported.report(unloaded.id, new Location(null, 10, 64, 20));

		unloaded.tick();

		assertEquals(0, unloaded.spawned.size(), "a tip with no world cannot be walked to");
	}

	@Test
	@DisplayName("disabled: Hunters.Enabled false sends nobody")
	void disabledSendsNobody() {
		assertSpawnsWhenReady();
		Rig rig = new Rig();
		rig.settings = new HunterSettings(false, "bounty_hunter", SETTINGS.tiers(), SETTINGS.spawn(), 600, 180, 4.0);

		rig.tick();

		assertEquals(0, rig.spawned.size());
	}

	@Test
	@DisplayName("noCitizensStaysIdle: without Citizens the tick spawns nothing and throws nothing")
	void noCitizensStaysIdle() {
		assertSpawnsWhenReady();
		Rig rig = new Rig();
		rig.citizens = false;

		rig.tick();
		rig.tick();

		assertEquals(0, rig.spawned.size());
		verifyNoInteractions(rig.spawner);
	}

	@Test
	@DisplayName("no hidden spot found: nobody is sent and no cooldown starts, the next tick tries again")
	void noSpotNoPosseNoCooldown() {
		Rig rig = new Rig();
		when(rig.locator.locate(any())).thenReturn(null);

		rig.tick();
		assertEquals(0, rig.spawned.size());
		assertFalse(rig.dispatcher.hasPosse(rig.id));

		when(rig.locator.locate(any())).thenAnswer(invocation -> rig.spot.clone());
		rig.tick();
		assertEquals(2, rig.spawned.size(), "no cooldown was started by the failed attempt");
	}

	@Test
	@DisplayName("spawnCivilian answering null for every hunter (unknown type): no posse, no cooldown, no exception")
	void spawnFailureIdles() {
		Rig rig = new Rig();
		when(rig.spawner.spawnCivilian(any(Location.class), eq("bounty_hunter"))).thenReturn(null);

		rig.tick();

		assertFalse(rig.dispatcher.hasPosse(rig.id));
		assertFalse(rig.logged("HUNTERS dispatch"));
		assertTrue(rig.told.isEmpty(), "Posse_Out is not sent for a posse that never spawned");

		when(rig.spawner.spawnCivilian(any(Location.class), eq("bounty_hunter"))).thenAnswer(invocation -> rig.newHunter());
		rig.tick();
		assertEquals(2, rig.spawned.size());
	}

	@Test
	@DisplayName("a posse is not stacked: a second tick with the posse out spawns no more")
	void onePosseAtATime() {
		Rig rig = new Rig();

		rig.tick();
		rig.tick();
		rig.tick();

		assertEquals(2, rig.spawned.size());
		assertTrue(rig.dispatcher.hasPosse(rig.id));
	}

	@Test
	@DisplayName("two players that both qualify get their own posse each, sized by their own heat; ending one leaves the other")
	void twoPlayersTwoPosses() {
		Rig    rig     = new Rig();
		Player eve     = mock(Player.class);
		UUID   eveId   = UUID.randomUUID();
		Bounty eveHeat = new Bounty(BigDecimal.valueOf(5), 1.0);
		eveHeat.addNotoriety(BigDecimal.valueOf(4000));
		when(eve.getUniqueId()).thenReturn(eveId);
		when(eve.getName()).thenReturn("Eve");
		when(eve.isOnline()).thenReturn(true);
		when(eve.getWorld()).thenReturn(rig.world);
		when(eve.getLocation()).thenReturn(new Location(rig.world, 500, 64, 500));
		rig.enroll(eve, eveHeat);
		rig.reported.report(eveId, new Location(rig.world, 510, 64, 500));
		rig.players.add(eve);

		rig.tick();

		assertEquals(5, rig.spawned.size(), "Bob 2 + Eve 3");
		assertTrue(rig.dispatcher.hasPosse(rig.id));
		assertTrue(rig.dispatcher.hasPosse(eveId));

		rig.dispatcher.end(rig.id, HunterDispatcher.End.GAVE_UP);

		assertFalse(rig.dispatcher.hasPosse(rig.id));
		assertTrue(rig.dispatcher.hasPosse(eveId));
	}

	// ---- dispatch: the posse, its squad, its log ----

	@Test
	@DisplayName("spawnedHunterJoinsSquadAndTargetsMark: every hunter gets the one HunterSquads, joins its tip-seeded squad against the mark, a mark-only filter, and walks to the tip without being damaged")
	void spawnedHunterJoinsSquadAndTargetsMark() {
		Rig rig = new Rig();

		rig.tick();

		assertEquals(2, rig.spawned.size());
		HunterSquads shared = rig.squadsOf(rig.spawned.get(0));
		NpcSquad     squad  = rig.squadOf(rig.spawned.get(0));
		for (CivilianNpc hunter : rig.spawned) {
			assertSame(shared, rig.squadsOf(hunter), "one squads provider per posse, never CivilianService.squadFor");
			assertSame(squad, rig.squadOf(hunter));
			verify(hunter).setTargetFilter(any(HunterTargetFilter.class));
			verify(hunter, atLeastOnce()).navigateTo(rig.tip);
			verify(hunter, never()).transitionTo(CivilianState.COMBAT);
		}
		assertFalse(squad.hasFreshSighting(), "R4: seeded by the tip, not a sighting");
		assertEquals(rig.tip, squad.lastKnownLocation());
		assertEquals("hunters:" + rig.id, shared.scope());
	}

	@Test
	@DisplayName("dispatch log and message: 'HUNTERS dispatch Bob size=2 tip=10,64,20' and Posse_Out to the mark")
	void dispatchLogsAndTells() {
		Rig rig = new Rig();

		rig.tick();

		assertTrue(rig.logged("HUNTERS dispatch Bob size=2 tip=10,64,20"), rig.log.toString());
		assertEquals(List.of("Bob|POSSE_OUT"), rig.told);
		assertEquals(1, rig.logCount("HUNTERS dispatch"));
	}

	@Test
	@DisplayName("each hunter is spawned through the type of hunters.yml at a hidden ring spot of its own")
	void hunterTypeAndSpot() {
		Rig rig = new Rig();
		rig.settings = new HunterSettings(true, "gang_member", SETTINGS.tiers(), SETTINGS.spawn(), 600, 180, 4.0);
		when(rig.spawner.spawnCivilian(any(Location.class), eq("gang_member"))).thenAnswer(invocation -> rig.newHunter());

		rig.tick();

		verify(rig.locator, times(2)).locate(rig.player);
		verify(rig.spawner, times(2)).spawnCivilian(any(Location.class), eq("gang_member"));
	}

	// ---- steering: walk to the tip, fight only on sight ----

	@Test
	@DisplayName("huntersWalkToTipUntilTheySeeTheMark: no sighting, an idle hunter is sent to the tip again, never into COMBAT")
	void huntersWalkToTipUntilTheySeeTheMark() {
		Rig rig = new Rig();
		rig.tick();
		CivilianNpc hunter = rig.spawned.get(0);

		rig.seconds(5);
		rig.tick();

		verify(hunter, times(2)).navigateTo(rig.tip);
		verify(hunter, never()).transitionTo(CivilianState.COMBAT);
		verify(hunter, never()).setTargetPlayerId(any());
		assertFalse(rig.logged("HUNTERS sighting"));
	}

	@Test
	@DisplayName("sightingSwitchesToCombat: a hunter that can see the mark reports the sighting, targets him and enters COMBAT; logged once")
	void sightingSwitchesToCombat() {
		Rig rig = new Rig();
		rig.tick();
		CivilianNpc hunter = rig.spawned.get(0);
		when(hunter.canSee(eq(rig.player), anyDouble())).thenReturn(true);

		rig.seconds(30);
		rig.tick();

		verify(hunter).setTargetPlayerId(rig.id);
		verify(hunter).transitionTo(CivilianState.COMBAT);
		assertTrue(rig.squadOf(hunter).hasFreshSighting());
		assertEquals(1, rig.logCount("HUNTERS sighting Bob"));

		when(hunter.getCurrentState()).thenReturn(CivilianState.COMBAT);
		rig.seconds(1);
		rig.tick();

		verify(hunter, times(1)).transitionTo(CivilianState.COMBAT);
		assertEquals(1, rig.logCount("HUNTERS sighting Bob"), "the sighting line is logged when it starts, not every second");
	}

	// ---- endings (P-HUNT-5, P-HUNT-6) ----

	@Test
	@DisplayName("giveUp: no sighting for Give_Up_Seconds ends the posse GAVE_UP: Posse_Gave_Up, log, the hunters walk off and despawn once out of view")
	void giveUpWalksOffAndDespawnsOutOfView() {
		Rig rig = new Rig();
		rig.tick();
		when(rig.locator.unseenByAll(any())).thenReturn(false);

		rig.seconds(179);
		rig.tick();
		assertTrue(rig.dispatcher.hasPosse(rig.id), "179 s of silence is not yet a give-up (a tip-only squad is not 'silent' at t=0)");

		rig.seconds(2);
		rig.tick();

		assertFalse(rig.dispatcher.hasPosse(rig.id));
		assertTrue(rig.told.contains("Bob|POSSE_GAVE_UP"), rig.told.toString());
		assertTrue(rig.logged("HUNTERS end Bob reason=GAVE_UP"), rig.log.toString());
		for (CivilianNpc hunter : rig.spawned) {
			verify(hunter, never()).destroy(any());
		}

		when(rig.locator.unseenByAll(any())).thenReturn(true);
		rig.seconds(1);
		rig.tick();

		for (CivilianNpc hunter : rig.spawned) {
			verify(hunter).destroy(any());
		}
	}

	@Test
	@DisplayName("a sighting restarts the give-up clock")
	void sightingDelaysGiveUp() {
		Rig rig = new Rig();
		rig.tick();
		CivilianNpc hunter = rig.spawned.get(0);

		rig.seconds(170);
		when(hunter.canSee(eq(rig.player), anyDouble())).thenReturn(true);
		rig.tick();
		when(hunter.canSee(eq(rig.player), anyDouble())).thenReturn(false);

		rig.seconds(100);
		rig.tick();
		assertTrue(rig.dispatcher.hasPosse(rig.id), "100 s since the last sighting");

		rig.seconds(81);
		rig.tick();
		assertFalse(rig.dispatcher.hasPosse(rig.id));
		assertTrue(rig.logged("reason=GAVE_UP"));
	}

	@ParameterizedTest
	@EnumSource(HunterDispatcher.End.class)
	@DisplayName("cooldownAfterEveryEnding: CAPTURE, DEATH, GAVE_UP, STOOD_DOWN, QUIT and WIPED each start Cooldown_Seconds")
	void cooldownAfterEveryEnding(HunterDispatcher.End reason) {
		Rig rig = new Rig();
		rig.tick();
		assertEquals(2, rig.spawned.size());

		rig.dispatcher.end(rig.id, reason);
		assertFalse(rig.dispatcher.hasPosse(rig.id));
		assertTrue(rig.logged("HUNTERS end Bob reason=" + reason.name()), rig.log.toString());

		rig.seconds(1);
		rig.tick();
		assertEquals(2, rig.spawned.size(), "cooling down");
		rig.seconds(598);
		rig.tick();
		assertEquals(2, rig.spawned.size(), "599 s after the ending is still inside Cooldown_Seconds (600)");
		rig.seconds(2);
		rig.tick();
		assertEquals(4, rig.spawned.size(), "600 s later the next posse rides out");
	}

	@Test
	@DisplayName("ending a player who has no posse is a no-op: no log, no cooldown")
	void endWithoutPosseIsNoOp() {
		assertSpawnsWhenReady();
		Rig rig = new Rig();

		rig.dispatcher.end(rig.id, HunterDispatcher.End.QUIT);
		rig.tick();

		assertFalse(rig.logged("HUNTERS end"));
		assertEquals(2, rig.spawned.size(), "no cooldown was started");
	}

	@Test
	@DisplayName("STOOD_DOWN tells the mark (Posse_Stood_Down); the hunters leave like a give-up")
	void standDownTellsMark() {
		Rig rig = new Rig();
		rig.tick();
		rig.told.clear();

		rig.dispatcher.end(rig.id, HunterDispatcher.End.STOOD_DOWN);

		assertEquals(List.of("Bob|POSSE_STOOD_DOWN"), rig.told);
		assertFalse(rig.dispatcher.hasPosse(rig.id));
	}

	@Test
	@DisplayName("CAPTURE, DEATH, QUIT and WIPED send no chat line of their own (the captured title belongs to HunterCapture)")
	void silentEndings() {
		for (HunterDispatcher.End reason : List.of(HunterDispatcher.End.CAPTURE, HunterDispatcher.End.DEATH,
		                                           HunterDispatcher.End.QUIT, HunterDispatcher.End.WIPED)) {
			Rig rig = new Rig();
			rig.tick();
			rig.told.clear();

			rig.dispatcher.end(rig.id, reason);

			assertTrue(rig.told.isEmpty(), reason + " told " + rig.told);
		}
	}

	@Test
	@DisplayName("quitDespawnsAtOnce: the mark quitting removes the hunters right away, in view or not, with no penalty")
	void quitDespawnsAtOnce() {
		Rig rig = new Rig();
		rig.tick();
		when(rig.locator.unseenByAll(any())).thenReturn(false);

		rig.dispatcher.end(rig.id, HunterDispatcher.End.QUIT);

		for (CivilianNpc hunter : rig.spawned) {
			verify(hunter).destroy(any());
		}
	}

	@Test
	@DisplayName("wiped: when the last hunter of a posse dies the posse ends WIPED and the cooldown starts")
	void wipedWhenAllHuntersDie() {
		Rig rig = new Rig();
		rig.tick();

		rig.dispatcher.onHunterDeath(rig.spawned.get(0));
		assertTrue(rig.dispatcher.hasPosse(rig.id), "one hunter left");
		assertFalse(rig.logged("reason=WIPED"));

		rig.dispatcher.onHunterDeath(rig.spawned.get(1));

		assertFalse(rig.dispatcher.hasPosse(rig.id));
		assertTrue(rig.logged("HUNTERS end Bob reason=WIPED"), rig.log.toString());
		rig.seconds(30);
		rig.tick();
		assertEquals(2, rig.spawned.size(), "cooldown");
	}

	@Test
	@DisplayName("a hunter that is no longer valid (despawned by something else) counts as dead at the next tick")
	void invalidHuntersAreWiped() {
		Rig rig = new Rig();
		rig.tick();
		for (CivilianNpc hunter : rig.spawned) {
			when(hunter.isValid()).thenReturn(false);
		}

		rig.tick();

		assertFalse(rig.dispatcher.hasPosse(rig.id));
		assertTrue(rig.logged("reason=WIPED"));
	}

	@Test
	@DisplayName("a death of a civilian that is not a hunter is ignored")
	void unrelatedDeathIgnored() {
		Rig rig = new Rig();
		rig.tick();

		rig.dispatcher.onHunterDeath(mock(CivilianNpc.class));

		assertTrue(rig.dispatcher.hasPosse(rig.id));
	}

	@Test
	@DisplayName("shutdown or reload despawns every posse")
	void shutdownDespawnsPosses() {
		Rig rig = new Rig();
		rig.tick();

		rig.dispatcher.onShutdown();

		for (CivilianNpc hunter : rig.spawned) {
			verify(hunter).destroy(any());
		}
		assertFalse(rig.dispatcher.hasPosse(rig.id));
	}

	// ---- P-HUNT-8: /glw hunter send ----

	@Test
	@DisplayName("dispatchNow ignores heat and stars: a tier-1 sized posse with the reported tip; a second call while it is out is refused")
	void dispatchNowIgnoresHeatAndStars() {
		Rig rig = new Rig(0, true);
		when(rig.wanted.getWantedLevel(rig.id)).thenReturn(3);

		assertTrue(rig.dispatcher.dispatchNow(rig.player));

		assertEquals(2, rig.spawned.size());
		assertTrue(rig.logged("HUNTERS dispatch Bob size=2 tip=10,64,20"), rig.log.toString());
		assertFalse(rig.dispatcher.dispatchNow(rig.player), "a posse is already out");
		assertEquals(2, rig.spawned.size());
	}

	@Test
	@DisplayName("dispatchNow with no reported spot uses the player's location as the tip")
	void dispatchNowWithoutTipUsesPlayerLocation() {
		Rig rig = new Rig();
		Player stranger = mock(Player.class);
		UUID   strangerId = UUID.randomUUID();
		when(stranger.getUniqueId()).thenReturn(strangerId);
		when(stranger.getName()).thenReturn("Eve");
		when(stranger.isOnline()).thenReturn(true);
		when(stranger.getWorld()).thenReturn(rig.world);
		when(stranger.getLocation()).thenReturn(new Location(rig.world, 7, 70, 9));

		assertTrue(rig.dispatcher.dispatchNow(stranger));

		assertTrue(rig.logged("HUNTERS dispatch Eve size=2 tip=7,70,9"), rig.log.toString());
	}

	@Test
	@DisplayName("dispatchNow ignores the cooldown of an ending, but still needs Citizens")
	void dispatchNowIgnoresCooldownNeedsCitizens() {
		Rig rig = new Rig();
		rig.tick();
		rig.dispatcher.end(rig.id, HunterDispatcher.End.GAVE_UP);

		assertTrue(rig.dispatcher.dispatchNow(rig.player), "cooldown is ignored");

		Rig noNpc = new Rig();
		noNpc.citizens = false;
		assertFalse(noNpc.dispatcher.dispatchNow(noNpc.player));
		assertEquals(0, noNpc.spawned.size());
	}

	@Test
	@DisplayName("dispatchNow honours the Hunters.Enabled master switch: disabled sends nobody")
	void dispatchNowRefusedWhenDisabled() {
		Rig rig = new Rig();
		rig.settings = new HunterSettings(false, "bounty_hunter", SETTINGS.tiers(), SETTINGS.spawn(), 600, 180, 4.0);

		assertFalse(rig.dispatcher.dispatchNow(rig.player));
		assertEquals(0, rig.spawned.size());
	}

	// ---- capture and damage plumbing ----

	@Test
	@DisplayName("captor: the nearest living member of the mark's own posse within Capture_Radius (4.0, inclusive); none outside, none after the posse ended")
	void captorIsNearestMemberWithinRadius() {
		Rig rig = new Rig();
		rig.tick();
		CivilianNpc far  = rig.spawned.get(0);
		CivilianNpc near = rig.spawned.get(1);

		assertNull(rig.dispatcher.captor(rig.player), "both hunters are 80 blocks away");

		when(far.getEntity().getLocation()).thenReturn(new Location(rig.world, 4.0, 64, 0));
		assertSame(far, rig.dispatcher.captor(rig.player), "exactly Capture_Radius still captures");

		when(near.getEntity().getLocation()).thenReturn(new Location(rig.world, 2.0, 64, 0));
		assertSame(near, rig.dispatcher.captor(rig.player));

		when(near.isValid()).thenReturn(false);
		assertSame(far, rig.dispatcher.captor(rig.player), "a dead hunter cannot capture");

		when(far.getEntity().getLocation()).thenReturn(new Location(rig.world, 4.01, 64, 0));
		assertNull(rig.dispatcher.captor(rig.player), "just past the radius");

		when(far.getEntity().getLocation()).thenReturn(new Location(rig.world, 1.0, 64, 0));
		rig.dispatcher.end(rig.id, HunterDispatcher.End.STOOD_DOWN);
		assertNull(rig.dispatcher.captor(rig.player), "a posse that stood down does not capture");
	}

	@Test
	@DisplayName("a player with no posse has no captor")
	void noPosseNoCaptor() {
		Rig rig = new Rig();

		assertNull(rig.dispatcher.captor(rig.player));
	}

	@Test
	@DisplayName("onHunterDamaged: whoever damaged a hunter becomes attackable by it; a hit on a non-hunter is ignored")
	void damagerBecomesAttackable() {
		Rig rig = new Rig();
		rig.tick();
		CivilianNpc hunter = rig.spawned.get(0);
		ArgumentCaptor<HunterTargetFilter> filter = ArgumentCaptor.forClass(HunterTargetFilter.class);
		verify(hunter).setTargetFilter(filter.capture());
		Player bystander = mock(Player.class);
		when(bystander.getUniqueId()).thenReturn(UUID.randomUUID());
		assertFalse(filter.getValue().isAttackable(bystander));

		rig.dispatcher.onHunterDamaged(hunter.getEntity(), bystander);
		rig.dispatcher.onHunterDamaged(mock(LivingEntity.class), mock(Player.class));

		assertTrue(filter.getValue().isAttackable(bystander));
		assertTrue(filter.getValue().isAttackable(rig.player), "the mark stays attackable");
		assertNotNull(rig.squadsOf(hunter));
	}

	// ---- 0.22.0 r2: disarm on end, last-known steering, timer, other posses never capture, walk-off direction ----

	/** Eve with a 4000 notoriety (a size-3 posse) 500 blocks from the rig's world origin, enrolled and with a tip. */
	private static Player eve(Rig rig, UUID eveId) {
		Player eve = mock(Player.class);
		Bounty eveHeat = new Bounty(BigDecimal.valueOf(5), 1.0);
		eveHeat.addNotoriety(BigDecimal.valueOf(4000));
		when(eve.getUniqueId()).thenReturn(eveId);
		when(eve.getName()).thenReturn("Eve");
		when(eve.isOnline()).thenReturn(true);
		when(eve.getWorld()).thenReturn(rig.world);
		when(eve.getLocation()).thenReturn(new Location(rig.world, 500, 64, 500));
		rig.enroll(eve, eveHeat);
		rig.reported.report(eveId, new Location(rig.world, 510, 64, 500));
		rig.players.add(eve);
		return eve;
	}

	@Test
	@DisplayName("endDisarmsPosse: after any ending that leaves the hunters standing, a hunter in COMBAT is back in IDLE with no target and its last filter rejects the mark")
	void endDisarmsPosse() {
		for (HunterDispatcher.End reason : List.of(HunterDispatcher.End.CAPTURE, HunterDispatcher.End.DEATH,
																							HunterDispatcher.End.GAVE_UP, HunterDispatcher.End.STOOD_DOWN)) {
			Rig rig = new Rig();
			rig.tick();
			CivilianNpc fighter = rig.spawned.get(0);
			when(fighter.canSee(eq(rig.player), anyDouble())).thenReturn(true);
			rig.seconds(30);
			rig.tick();
			verify(fighter).transitionTo(CivilianState.COMBAT);
			when(fighter.getCurrentState()).thenReturn(CivilianState.COMBAT);

			rig.dispatcher.end(rig.id, reason);

			verify(fighter).setTargetPlayerId((UUID) null);
			verify(fighter).transitionTo(CivilianState.IDLE);
			for (CivilianNpc hunter : rig.spawned) {
				ArgumentCaptor<NpcTargetFilter> filters = ArgumentCaptor.forClass(NpcTargetFilter.class);
				verify(hunter, atLeast(2)).setTargetFilter(filters.capture());
				NpcTargetFilter last = filters.getAllValues().get(filters.getAllValues().size() - 1);
				assertFalse(last.isAttackable(rig.player), reason + ": an ended posse must not keep shooting the mark");
			}
		}
	}

	@Test
	@DisplayName("lostSightWalksToLastKnown: once the sight is lost an idle hunter walks to where the mark was last SEEN, not back to the original tip and not to where he is now")
	void lostSightWalksToLastKnown() {
		Rig rig = new Rig();
		rig.tick();
		CivilianNpc hunter = rig.spawned.get(0);
		rig.playerAt.setX(33);
		when(hunter.canSee(eq(rig.player), anyDouble())).thenReturn(true);
		rig.seconds(30);
		rig.tick();
		Location lastKnown = new Location(rig.world, 33, 64, 0);
		assertEquals(lastKnown, rig.squadOf(hunter).lastKnownLocation());

		when(hunter.canSee(eq(rig.player), anyDouble())).thenReturn(false);
		rig.playerAt.setX(-50);
		clearInvocations(hunter);
		rig.seconds(5);
		rig.tick();

		verify(hunter, atLeastOnce()).navigateTo(lastKnown);
		verify(hunter, never()).navigateTo(rig.tip);
		verify(hunter, never()).navigateTo(new Location(rig.world, -50, 64, 0));
	}

	@Test
	@DisplayName("onInitialize starts one 1 s (20 tick) SYNC timer whose body is the tick; onShutdown cancels it")
	void oneSecondSyncTimer() {
		Rig rig = new Rig();

		rig.dispatcher.onInitialize(true);

		ArgumentCaptor<Runnable> body = ArgumentCaptor.forClass(Runnable.class);
		verify(rig.scheduler).runTaskTimer(eq(rig.plugin), body.capture(), eq(20L), eq(20L));
		verify(rig.scheduler, never()).runTaskTimerAsynchronously(any(JavaPlugin.class), any(Runnable.class), anyLong(), anyLong());
		body.getValue().run();
		assertEquals(2, rig.spawned.size(), "the timer body must be the dispatcher tick");

		rig.dispatcher.onShutdown();

		verify(rig.task).cancel();
	}

	@Test
	@DisplayName("reload: onPreClear cancels the timer and despawns the posses, the next onInitialize starts a fresh timer")
	void reloadCancelsDespawnsAndRestartsTheTimer() {
		Rig rig = new Rig();
		rig.dispatcher.onInitialize(true);
		rig.tick();

		rig.dispatcher.onPreClear();

		verify(rig.task).cancel();
		assertFalse(rig.dispatcher.hasPosse(rig.id));
		for (CivilianNpc hunter : rig.spawned) {
			verify(hunter).destroy(any());
		}

		rig.dispatcher.onInitialize(false);

		verify(rig.scheduler, times(2)).runTaskTimer(eq(rig.plugin), any(Runnable.class), eq(20L), eq(20L));
	}

	@Test
	@DisplayName("otherPosseNeverCaptures: a hunter of ANOTHER player's posse standing beside the mark is no captor; only his own posse is")
	void otherPosseNeverCaptures() {
		Rig  rig   = new Rig();
		UUID eveId = UUID.randomUUID();
		eve(rig, eveId);
		rig.tick();
		assertEquals(5, rig.spawned.size(), "Bob 2 + Eve 3");
		CivilianNpc bobsHunter = rig.spawned.get(0);
		CivilianNpc evesHunter = rig.spawned.get(2);

		when(evesHunter.getEntity().getLocation()).thenReturn(new Location(rig.world, 1.0, 64, 0));
		assertNull(rig.dispatcher.captor(rig.player), "Eve's posse is not hunting Bob");

		when(bobsHunter.getEntity().getLocation()).thenReturn(new Location(rig.world, 3.0, 64, 0));
		assertSame(bobsHunter, rig.dispatcher.captor(rig.player), "control: his own posse member in radius captures");
	}

	@Test
	@DisplayName("retiringHuntersWalkAwayFromTheMark: after an ending a hunter still in view walks AWAY from the mark (farther than where it stands), never back to the tip")
	void retiringHuntersWalkAwayFromTheMark() {
		Rig rig = new Rig();
		rig.tick();
		CivilianNpc hunter = rig.spawned.get(0);
		when(rig.locator.unseenByAll(any())).thenReturn(false);
		rig.dispatcher.end(rig.id, HunterDispatcher.End.GAVE_UP);
		clearInvocations(hunter);

		rig.seconds(1);
		rig.tick();

		ArgumentCaptor<Location> to = ArgumentCaptor.forClass(Location.class);
		verify(hunter, atLeastOnce()).navigateTo(to.capture());
		Location away = to.getValue();
		assertEquals(rig.world, away.getWorld());
		assertTrue(away.distance(rig.playerAt) > rig.spot.distance(rig.playerAt),
							"the walk-off target " + away + " must be farther from the mark than the hunter's " + rig.spot);
		verify(hunter, never()).navigateTo(rig.tip);
	}

	@Test
	@DisplayName("endSurvivesADespawnedHunter: ending a posse whose first hunter has no entity any more retires the others and removes the dead one")
	void endSurvivesADespawnedHunter() {
		Rig rig = new Rig();
		rig.tick();
		CivilianNpc gone = rig.spawned.get(0);
		CivilianNpc left = rig.spawned.get(1);
		when(gone.isValid()).thenReturn(false);
		when(gone.getEntity()).thenReturn(null);

		rig.dispatcher.end(rig.id, HunterDispatcher.End.GAVE_UP);

		assertFalse(rig.dispatcher.hasPosse(rig.id));
		verify(left).setTargetPlayerId(null);
		verify(gone).destroy(any());
	}

	@Test
	@DisplayName("tipInUnloadedWorldIsNoTip: a tip whose getWorld() throws (1.16.5 unloaded world) is no tip and never aborts the tick for later players")
	void tipInUnloadedWorldIsNoTip() {
		Rig rig = new Rig();
		Location unloaded = new Location(null, 10, 64, 20) {
			@Override
			public World getWorld() {
				throw new IllegalArgumentException("World unloaded");
			}
		};
		rig.reported.report(rig.id, unloaded);
		UUID eveId = UUID.randomUUID();
		eve(rig, eveId);

		rig.tick();

		assertFalse(rig.dispatcher.hasPosse(rig.id));
		assertTrue(rig.dispatcher.hasPosse(eveId), "the bad tip must not stop the players after it");
	}
}
