package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatMessages.Key;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.RaidService.State;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup.TurfPlace;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RaidService} (0.22.0, P-HEAT-3, P-HEAT-5, P-HEAT-6): a raid starts at Raid_At, raises the gang's members on the
 * turf to Raid.Stars (never lowering), waits for one when nobody is there, and ends LOST (a member jailed: the turf's
 * income pauses), SURVIVED or LAPSED, resetting the turf's heat each time. Memory only.
 */
@DisplayName("RaidService - raid start, stars, pending, lost, survived, lapsed")
class RaidServiceTest {

	private static final long MINUTE = 60_000L;

	private static final GangHeatSettings SPEC = new GangHeatSettings(true, 1.0, 1500, 10, 0.75, 2, 180, 10, 60);

	private static final int GANG  = 7;
	private static final int OTHER = 8;

	private static final TurfPlace EAST  = new TurfPlace(1, GANG, "Eastside");
	private static final TurfPlace DOCKS = new TurfPlace(2, GANG, "Docks");

	private record Announcement(int gang, Key key, TurfPlace turf) {
	}

	private record Pause(int turfId, long until) {
	}

	/** The world: who is online, where they stand, their stars, and everything the service does to them. */
	private static final class FakeHooks implements RaidService.Hooks {

		final Map<Integer, List<UUID>> online  = new HashMap<>();
		final Map<UUID, Integer>       gangOf  = new HashMap<>();
		final Map<UUID, Integer>       stands  = new HashMap<>();
		final Map<UUID, Integer>       level   = new HashMap<>();
		final List<String>             raised  = new ArrayList<>();
		final List<Announcement>       told    = new ArrayList<>();
		final List<Pause>              pauses  = new ArrayList<>();

		void member(UUID player, int gang, boolean isOnline) {
			gangOf.put(player, gang);
			if (isOnline) {
				online.computeIfAbsent(gang, id -> new ArrayList<>()).add(player);
			}
		}

		@Override
		public List<UUID> onlineMembers(int gangId) {
			return List.copyOf(online.getOrDefault(gangId, List.of()));
		}

		@Override
		public boolean inside(UUID player, int turfId) {
			return stands.getOrDefault(player, -1) == turfId;
		}

		@Override
		public int wantedLevel(UUID player) {
			return level.getOrDefault(player, 0);
		}

		@Override
		public void raiseWanted(UUID player, int stars) {
			level.put(player, stars);
			raised.add(player + "=" + stars);
		}

		@Override
		public int gangOf(UUID player) {
			return gangOf.getOrDefault(player, -1);
		}

		@Override
		public void announce(int gangId, Key key, TurfPlace turf) {
			told.add(new Announcement(gangId, key, turf));
		}

		@Override
		public void pauseIncome(int turfId, long untilMillis) {
			pauses.add(new Pause(turfId, untilMillis));
		}

		long count(Key key) {
			return told.stream().filter(line -> line.key() == key).count();
		}
	}

	private final AtomicLong                    now      = new AtomicLong(50_000_000L);
	private final AtomicReference<GangHeatSettings> settings = new AtomicReference<>(SPEC);
	private final UUID                          alice    = UUID.randomUUID();
	private final UUID                          bob      = UUID.randomUUID();
	private final UUID                          carol    = UUID.randomUUID();
	private final UUID                          dave     = UUID.randomUUID();

	private FakeHooks   hooks;
	private GangHeatMeter meter;
	private RaidService raids;

	@BeforeEach
	void setUp() {
		hooks = new FakeHooks();
		hooks.member(alice, GANG, true);
		hooks.member(bob, GANG, true);
		hooks.member(carol, GANG, true);
		hooks.member(dave, OTHER, true);
		meter = new GangHeatMeter(settings::get, now::get, turf -> {
		});
		raids = new RaidService(settings::get, now::get, meter, hooks);
	}

	/** Alice and Bob stand on Eastside, Carol is online elsewhere. */
	private void crewOnTurf() {
		hooks.stands.put(alice, EAST.turfId());
		hooks.stands.put(bob, EAST.turfId());
		hooks.stands.put(carol, 99);
	}

	private void heat(TurfPlace turf, double amount) {
		meter.add(turf, amount);
		raids.onHeat(turf);
	}

	@Test
	@DisplayName("thresholdStartsRaid_membersGetStars: heat 1500 with 2 members inside raises both to 2 stars; Raid_Start to the gang")
	void thresholdStartsRaid_membersGetStars() {
		crewOnTurf();

		heat(EAST, 1500);

		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1));
		assertEquals(2, hooks.wantedLevel(alice));
		assertEquals(2, hooks.wantedLevel(bob));
		assertEquals(0, hooks.wantedLevel(carol), "a member outside the turf is not raided");
		assertEquals(0, hooks.wantedLevel(dave), "a member of another gang is not raided");
		assertEquals(List.of(new Announcement(GANG, Key.RAID_START, EAST)), hooks.told);
		assertEquals(1500.0, meter.heatOf(1), 1e-9, "heat stays until the raid ends");
	}

	@Test
	@DisplayName("one point under Raid_At starts nothing; the next point does")
	void belowThresholdStartsNothing() {
		crewOnTurf();

		heat(EAST, 1499);
		assertTrue(raids.stateOf(1).isEmpty());
		assertTrue(hooks.raised.isEmpty());

		heat(EAST, 1);
		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1));
	}

	@Test
	@DisplayName("neverLowersStars: a member already at 4 stays at 4, the one at 0 goes to 2")
	void neverLowersStars() {
		crewOnTurf();
		hooks.level.put(alice, 4);

		heat(EAST, 1500);
		raids.tick();

		assertEquals(4, hooks.wantedLevel(alice));
		assertEquals(2, hooks.wantedLevel(bob));
		assertTrue(hooks.raised.stream().noneMatch(line -> line.startsWith(alice.toString())), hooks.raised.toString());
	}

	@Test
	@DisplayName("Raid.Stars is read from the settings: 3 stars raises to 3")
	void raidStarsFromSettings() {
		settings.set(new GangHeatSettings(true, 1.0, 1500, 10, 0.75, 3, 180, 10, 60));
		crewOnTurf();

		heat(EAST, 1500);

		assertEquals(3, hooks.wantedLevel(alice));
	}

	@Test
	@DisplayName("a member who walks in during the raid is raised on the next tick, and a member whose stars fell is raised again")
	void memberEnteringDuringRaid() {
		hooks.stands.put(alice, EAST.turfId());
		heat(EAST, 1500);
		assertEquals(0, hooks.wantedLevel(bob));

		hooks.stands.put(bob, EAST.turfId());
		raids.tick();
		assertEquals(2, hooks.wantedLevel(bob));

		hooks.level.put(alice, 1);
		raids.tick();
		assertEquals(2, hooks.wantedLevel(alice));
	}

	@Test
	@DisplayName("only online members are raised: an offline member is skipped, and so is one who left the turf")
	void offlineAndLeftMembersAreSkipped() {
		UUID erin = UUID.randomUUID();
		hooks.member(erin, GANG, false);
		hooks.stands.put(erin, EAST.turfId());
		hooks.stands.put(alice, EAST.turfId());
		hooks.stands.put(bob, 5);

		heat(EAST, 1500);

		assertEquals(2, hooks.wantedLevel(alice));
		assertEquals(0, hooks.wantedLevel(erin));
		assertEquals(0, hooks.wantedLevel(bob));
	}

	@Test
	@DisplayName("pendingThenLapse: with nobody on the turf the raid waits Pending_Minutes, then lapses: heat 0, no stars, Raid_Lapsed")
	void pendingThenLapse() {
		heat(EAST, 1500);
		assertEquals(Optional.of(State.PENDING), raids.stateOf(1));
		assertEquals(0, hooks.count(Key.RAID_START), "nothing is announced as started while nobody is there");

		now.addAndGet(10 * MINUTE - 1_000L);
		raids.tick();
		assertEquals(Optional.of(State.PENDING), raids.stateOf(1));

		now.addAndGet(1_000L);
		raids.tick();

		assertTrue(raids.stateOf(1).isEmpty());
		assertEquals(0.0, meter.heatOf(1), 1e-9);
		assertTrue(hooks.raised.isEmpty());
		assertTrue(hooks.pauses.isEmpty());
		assertEquals(List.of(new Announcement(GANG, Key.RAID_LAPSED, EAST)), hooks.told);
	}

	@Test
	@DisplayName("a pending raid turns ACTIVE when a member arrives: Raid_Start is told once, the arrival is raised, the lapse clock is off")
	void pendingBecomesActiveWhenAMemberArrives() {
		heat(EAST, 1500);
		now.addAndGet(5 * MINUTE);

		hooks.stands.put(alice, EAST.turfId());
		raids.tick();

		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1));
		assertEquals(2, hooks.wantedLevel(alice));
		assertEquals(1, hooks.count(Key.RAID_START));

		// the duration clock restarts on activation: 5 pending minutes do not count against the 180 s
		now.addAndGet(179_000L);
		raids.tick();
		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1), "the duration runs from the activation, not from the heat");
		assertEquals(0, hooks.count(Key.RAID_SURVIVED));

		now.addAndGet(1_000L);
		raids.tick();
		assertEquals(Optional.empty(), raids.stateOf(1), "the 180 s duration ended it, not the lapse");
		assertEquals(1, hooks.count(Key.RAID_SURVIVED));
		assertEquals(0, hooks.count(Key.RAID_LAPSED));
	}

	@Test
	@DisplayName("turning Enabled off mid-raid lets the running raid finish: it is still raised, then SURVIVED at 180 s")
	void disabledMidRaidLetsTheRaidFinish() {
		crewOnTurf();
		heat(EAST, 1500);
		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1));

		settings.set(new GangHeatSettings(false, 1.0, 1500, 10, 0.75, 2, 180, 10, 60));
		hooks.stands.put(carol, EAST.turfId());
		now.addAndGet(60_000L);
		raids.tick();
		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1), "a running raid is not cancelled by the switch");
		assertEquals(2, hooks.wantedLevel(carol), "a member arriving during the running raid is still raised");

		now.addAndGet(120_000L);
		raids.tick();

		assertTrue(raids.stateOf(1).isEmpty());
		assertEquals(1, hooks.count(Key.RAID_SURVIVED));
		assertEquals(0.0, meter.heatOf(1), 1e-9);
	}

	@Test
	@DisplayName("memberJailedDuringRaid_loses: ArrestedEvent of a member while ACTIVE -> LOST, the turf's income pauses for 60 min")
	void memberJailedDuringRaid_loses() {
		crewOnTurf();
		heat(EAST, 1500);
		now.addAndGet(30_000L);

		raids.onArrested(alice);

		assertTrue(raids.stateOf(1).isEmpty());
		assertEquals(List.of(new Pause(1, now.get() + 60 * MINUTE)), hooks.pauses);
		assertEquals(1, hooks.count(Key.RAID_LOST));
		assertEquals(0, hooks.count(Key.RAID_SURVIVED));
		assertEquals(0.0, meter.heatOf(1), 1e-9);
	}

	@Test
	@DisplayName("the income loss uses Income_Loss_Minutes from the settings")
	void incomeLossFromSettings() {
		settings.set(new GangHeatSettings(true, 1.0, 1500, 10, 0.75, 2, 180, 10, 30));
		crewOnTurf();
		heat(EAST, 1500);

		raids.onArrested(bob);

		assertEquals(List.of(new Pause(1, now.get() + 30 * MINUTE)), hooks.pauses);
	}

	@Test
	@DisplayName("a member jailed far from the turf still loses the raid; a jailed member of another gang does not")
	void arrestOfNonMemberIsIgnored() {
		crewOnTurf();
		heat(EAST, 1500);

		raids.onArrested(dave);
		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1));
		assertTrue(hooks.pauses.isEmpty());

		raids.onArrested(carol);
		assertTrue(raids.stateOf(1).isEmpty());
		assertEquals(1, hooks.pauses.size());
	}

	@Test
	@DisplayName("an arrest while the raid is only PENDING does not lose it: nobody has been raided yet")
	void arrestWhilePendingIsIgnored() {
		heat(EAST, 1500);
		assertEquals(Optional.of(State.PENDING), raids.stateOf(1));

		raids.onArrested(alice);

		assertEquals(Optional.of(State.PENDING), raids.stateOf(1));
		assertTrue(hooks.pauses.isEmpty());
		assertEquals(0, hooks.count(Key.RAID_LOST));
	}

	@Test
	@DisplayName("an arrest with no raid running does nothing")
	void arrestWithNoRaidIsIgnored() {
		crewOnTurf();
		heat(EAST, 100);

		raids.onArrested(alice);

		assertTrue(hooks.pauses.isEmpty());
		assertTrue(hooks.told.isEmpty());
		assertEquals(100.0, meter.heatOf(1), 1e-9);
	}

	@Test
	@DisplayName("survivedAfterDuration: no arrest for 180 s -> SURVIVED, heat 0, no pause, Raid_Survived")
	void survivedAfterDuration() {
		crewOnTurf();
		heat(EAST, 1500);

		now.addAndGet(179_000L);
		raids.tick();
		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1));

		now.addAndGet(1_000L);
		raids.tick();

		assertTrue(raids.stateOf(1).isEmpty());
		assertEquals(0.0, meter.heatOf(1), 1e-9);
		assertTrue(hooks.pauses.isEmpty());
		assertEquals(1, hooks.count(Key.RAID_SURVIVED));
		assertEquals(0, hooks.count(Key.RAID_LOST));
	}

	@Test
	@DisplayName("while a raid runs, more heat starts no second raid; after it ends the turf starts from zero heat and can be raided again")
	void noSecondRaidWhileRunningThenAgain() {
		crewOnTurf();
		heat(EAST, 1500);
		heat(EAST, 500);
		assertEquals(1, hooks.count(Key.RAID_START));

		now.addAndGet(180_000L);
		raids.tick();
		assertTrue(raids.stateOf(1).isEmpty());

		heat(EAST, 400);
		assertTrue(raids.stateOf(1).isEmpty());
		assertEquals(400.0, meter.heatOf(1), 1e-9);

		heat(EAST, 1100);
		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1));
		assertEquals(2, hooks.count(Key.RAID_START));
	}

	@Test
	@DisplayName("Gang_Heat.Enabled false starts no raid even at 1500 heat; turning it on starts it")
	void disabledStartsNothing() {
		settings.set(new GangHeatSettings(false, 1.0, 1500, 10, 0.75, 2, 180, 10, 60));
		crewOnTurf();

		heat(EAST, 1500);
		assertTrue(raids.stateOf(1).isEmpty());
		assertTrue(hooks.raised.isEmpty());

		settings.set(SPEC);
		raids.onHeat(EAST);
		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1));
	}

	@Test
	@DisplayName("two turfs of one gang are raided independently, and one arrest loses every ACTIVE raid of the gang")
	void arrestLosesEveryActiveRaidOfTheGang() {
		crewOnTurf();
		heat(EAST, 1500);
		heat(DOCKS, 1500);
		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1));
		assertEquals(Optional.of(State.PENDING), raids.stateOf(2));

		hooks.stands.put(bob, DOCKS.turfId());
		raids.tick();
		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(2));

		raids.onArrested(carol);

		assertTrue(raids.stateOf(1).isEmpty());
		assertTrue(raids.stateOf(2).isEmpty());
		assertEquals(List.of(new Pause(1, now.get() + 60 * MINUTE), new Pause(2, now.get() + 60 * MINUTE)),
		             hooks.pauses.stream().sorted(java.util.Comparator.comparingInt(Pause::turfId)).toList());
	}

	@Test
	@DisplayName("a fresh service holds no raid and onShutdown forgets the running ones (memory only, P-HEAT-6)")
	void memoryOnly() {
		assertTrue(raids.stateOf(1).isEmpty());

		crewOnTurf();
		heat(EAST, 1500);
		assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1));

		raids.onShutdown();
		assertTrue(raids.stateOf(1).isEmpty());
		assertTrue(new RaidService(settings::get, now::get, meter, hooks).stateOf(1).isEmpty());
	}

	@Test
	@DisplayName("start schedules the 1 s raid tick and the 60 s cooling tick; the raid tick activates a waiting raid; onShutdown cancels both")
	void startSchedulesTwoTicksAndShutdownCancels() {
		JavaPlugin plugin = mock(JavaPlugin.class);
		BukkitTask raidTask = mock(BukkitTask.class);
		BukkitTask coolTask = mock(BukkitTask.class);
		try (BukkitStatics bukkit = BukkitStatics.install()) {
			when(bukkit.scheduler().runTaskTimer(any(Plugin.class), any(Runnable.class), eq(20L), eq(20L))).thenReturn(raidTask);
			when(bukkit.scheduler().runTaskTimer(any(Plugin.class), any(Runnable.class), eq(1200L), eq(1200L))).thenReturn(coolTask);

			raids.start(plugin);

			ArgumentCaptor<Runnable> everySecond = ArgumentCaptor.forClass(Runnable.class);
			verify(bukkit.scheduler()).runTaskTimer(eq(plugin), everySecond.capture(), eq(20L), eq(20L));
			verify(bukkit.scheduler()).runTaskTimer(eq(plugin), any(Runnable.class), eq(1200L), eq(1200L));

			heat(EAST, 1500);
			assertEquals(Optional.of(State.PENDING), raids.stateOf(1));
			hooks.stands.put(alice, EAST.turfId());
			everySecond.getValue().run();
			assertEquals(Optional.of(State.ACTIVE), raids.stateOf(1));

			raids.onShutdown();
			verify(raidTask).cancel();
			verify(coolTask).cancel();
		}
	}
}
