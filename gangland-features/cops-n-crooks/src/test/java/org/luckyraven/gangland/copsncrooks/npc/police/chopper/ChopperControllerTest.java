package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.luckyraven.bartizan.api.event.WeaponRayTargetHitEvent;
import org.luckyraven.bartizan.api.raytrace.RayTarget;
import org.luckyraven.bartizan.api.weapon.Weapon;
import org.luckyraven.gangland.copsncrooks.listener.police.ChopperListener;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.ChopperSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.keystone.flight.FlightBody;
import org.luckyraven.keystone.flight.FlightBodyHitEvent;
import org.luckyraven.keystone.logging.Logger;
import org.luckyraven.keystone.npc.NpcSquad;
import org.luckyraven.keystone.npc.NpcSupport;
import org.luckyraven.keystone.util.ActionBarManager;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ChopperController} (0.23.0, P-CH-1..P-CH-10): launch slots by wanted level, the spotlight (glow, silent squad
 * sighting, action bar, radio edges), shoot-down to a crash with heat and a 30 s gap, and the removal of everything on
 * every exit path. The body is a hand-driven {@link FakeBody}; the clock is moved by hand; the radio, crime service,
 * chase arcs and cop manager are mocks; debug lines are captured from the controller's logger.
 */
@DisplayName("ChopperController")
class ChopperControllerTest {

	private static final long SECOND = 1000L;

	/** What the radio gets with every helicopter line while no types are configured. */
	private static final Map<String, String> AIR_ONE = Map.of("callsign", "Air One");

	/** A body whose state the test drives. */
	static final class FakeBody implements ChopperBody {

		final UUID   id = UUID.randomUUID();
		Location     location;
		boolean      alive;
		boolean      grounded;
		int          crashCalls;
		int          removeCalls;
		Runnable     onRemove = () -> {
		};
		OptionalDouble hit = OptionalDouble.empty();
		double       lastRayMax = -1.0;
		double       yaw;
		double       pitch;
		double       roll;
		List<Integer> parts = List.of(0, 0, 0);

		FakeBody(Location location) {
			this.location = location;
			this.alive    = true;
		}

		@Override
		public UUID id() {
			return id;
		}

		@Override
		public Location location() {
			return location.clone();
		}

		@Override
		public boolean alive() {
			return alive;
		}

		@Override
		public boolean grounded() {
			return grounded;
		}

		@Override
		public void crash() {
			crashCalls++;
		}

		@Override
		public void remove() {
			removeCalls++;
			onRemove.run();
		}

		@Override
		public OptionalDouble rayHit(Location origin, Vector dir, double max) {
			lastRayMax = max;
			return hit;
		}

		@Override
		public double yaw() {
			return yaw;
		}

		@Override
		public double pitch() {
			return pitch;
		}

		@Override
		public double roll() {
			return roll;
		}

		@Override
		public List<Integer> partModelData() {
			return parts;
		}
	}

	/** One launcher call: what helicopter, where the body was asked for and its anchor supplier. */
	record Launch(ChopperSettings.Type type, Location centre, Supplier<Location> anchor) {

	}

	private final World  world      = mock(World.class);
	private final World  otherWorld = mock(World.class);
	private final UUID   playerId   = UUID.randomUUID();
	private final Player player     = mock(Player.class);
	private final Player shooter    = mock(Player.class);

	private final Location playerLoc = new Location(world, 100.0, 64.0, 100.0, 0f, 0f);
	private final Location eye       = new Location(world, 100.0, 65.62, 100.0);

	private final CopGroup        group        = mock(CopGroup.class);
	private final NpcSquad        squad        = mock(NpcSquad.class);
	private final CopManager      copManager   = mock(CopManager.class);
	private final CopRadio        radio        = mock(CopRadio.class);
	private final ChaseArcs       chaseArcs    = mock(ChaseArcs.class);
	private final CrimeService    crimeService = mock(CrimeService.class);
	private final WantedMessages  messages     = mock(WantedMessages.class);
	private final JavaPlugin      plugin       = mock(JavaPlugin.class);
	private final Server          server       = mock(Server.class);
	private final BukkitScheduler scheduler    = mock(BukkitScheduler.class);
	private final BukkitTask      sweepTask    = mock(BukkitTask.class);
	private final CopConfigProvider provider   = mock(CopConfigProvider.class);

	private final AtomicInteger                  level      = new AtomicInteger(3);
	private final AtomicLong                     now        = new AtomicLong(0L);
	private final AtomicBoolean                  glowing    = new AtomicBoolean(false);
	private final AtomicReference<ChopperSettings> settings = new AtomicReference<>(ChopperSettings.DEFAULT);
	private final AtomicReference<RayTraceResult> roof      = new AtomicReference<>();
	private final AtomicReference<RayTraceResult> shotBlock = new AtomicReference<>();
	private final AtomicReference<UUID>          onlineId   = new AtomicReference<>();

	private final Deque<ChopperBody> queue    = new ArrayDeque<>();
	private final List<Launch>       launches = new ArrayList<>();
	private final List<String>       lines    = new ArrayList<>();

	private MockedStatic<NpcSupport>       npcSupport;
	private MockedStatic<ActionBarManager> actionBar;
	private AbstractAppender               capture;
	private org.apache.logging.log4j.core.Logger logger;
	private Level                          savedLevel;

	private ChopperController controller;

	@BeforeEach
	void setUp() {
		npcSupport = org.mockito.Mockito.mockStatic(NpcSupport.class);
		npcSupport.when(NpcSupport::available).thenReturn(true);
		actionBar = org.mockito.Mockito.mockStatic(ActionBarManager.class);

		when(player.getUniqueId()).thenReturn(playerId);
		when(player.getName()).thenReturn("Raven");
		when(player.isOnline()).thenReturn(true);
		when(player.getWorld()).thenReturn(world);
		when(player.getLocation()).thenReturn(playerLoc);
		when(player.getEyeLocation()).thenReturn(eye);
		when(player.isGlowing()).thenAnswer(i -> glowing.get());
		doAnswer(i -> {
			glowing.set(i.getArgument(0));
			return null;
		}).when(player).setGlowing(anyBoolean());
		when(shooter.getUniqueId()).thenReturn(UUID.randomUUID());
		when(shooter.getName()).thenReturn("Shooter");

		when(group.getSquad()).thenReturn(squad);
		when(group.getTierName()).thenReturn("Tier");
		when(copManager.groupOf(playerId)).thenReturn(group);
		when(plugin.getServer()).thenReturn(server);
		when(server.getScheduler()).thenReturn(scheduler);
		when(server.getPlayer(playerId)).thenAnswer(i -> playerId.equals(onlineId.get()) ? player : null);
		onlineId.set(playerId);
		when(scheduler.runTaskTimer(eq(plugin), any(Runnable.class), anyLong(), anyLong())).thenReturn(sweepTask);
		when(provider.getChopperSettings()).thenAnswer(i -> settings.get());
		when(messages.format(eq(WantedMessages.Key.HUD_CHOPPER_OVERHEAD), anyMap())).thenReturn("OVERHEAD");
		// the ray straight up is the roof; any other ray is a gun line
		when(world.rayTraceBlocks(any(Location.class), any(Vector.class), anyDouble(), any(FluidCollisionMode.class),
		                          anyBoolean())).thenAnswer(i -> {
			Vector dir = i.getArgument(1);
			return dir.getX() == 0.0 && dir.getY() == 1.0 && dir.getZ() == 0.0 ? roof.get() : shotBlock.get();
		});

		controller = newController();

		logger     = (org.apache.logging.log4j.core.Logger) Logger.getLogger(ChopperController.class);
		savedLevel = logger.getLevel();
		capture    = new AbstractAppender("chopper-capture", null, null, true) {
			@Override
			public void append(LogEvent event) {
				lines.add(event.getMessage().getFormattedMessage());
			}
		};
		capture.start();
		Configurator.setLevel(logger.getName(), Level.DEBUG);
		logger.addAppender(capture);
	}

	@AfterEach
	void tearDown() {
		logger.removeAppender(capture);
		Configurator.setLevel(logger.getName(), savedLevel);
		npcSupport.close();
		actionBar.close();
	}

	private ChopperController newController() {
		return new ChopperController(plugin, () -> provider, copManager, radio, chaseArcs, crimeService, messages,
		                             p -> level.get(), now::get, (type, centre, anchor) -> {
			launches.add(new Launch(type, centre, anchor));
			return Optional.ofNullable(queue.poll());
		});
	}

	/** The shipped defaults with the on-switch, the two level floors and the health changed. */
	private static ChopperSettings config(boolean enabled, int min, int second, double health) {
		ChopperSettings d = ChopperSettings.DEFAULT;
		return new ChopperSettings(enabled, min, second, d.above(), d.orbitRadius(), d.orbitSeconds(), d.spawnDistance(),
		                           d.beamRadius(), health, d.gunRange(), d.searchTimeBought(), d.crashSeconds(),
		                           d.parts());
	}

	private static final ChopperSettings.Type PATROL =
			new ChopperSettings.Type("patrol", "police_chopper", 100.0, "Air One", 12.0, 25.0, 12.0, 30.0, 24.0);
	private static final ChopperSettings.Type HEAVY  =
			new ChopperSettings.Type("heavy", "heavy_chopper", 250.0, "Air Two", 9.0, 40.0, 12.0, 30.0, 32.0);

	/** The shipped defaults with a type for each of the two helicopters. */
	private static ChopperSettings typed(@Nullable ChopperSettings.Type first, @Nullable ChopperSettings.Type second) {
		ChopperSettings d = ChopperSettings.DEFAULT;
		return new ChopperSettings(true, 3, 5, d.above(), d.orbitRadius(), d.orbitSeconds(), d.spawnDistance(),
		                           d.beamRadius(), d.health(), d.gunRange(), d.searchTimeBought(), d.crashSeconds(),
		                           d.parts(), null, first, second);
	}

	/** A body 10 blocks east of the player at 89 (inside the beam radius, 24 above his eye). */
	private FakeBody overhead() {
		FakeBody body = new FakeBody(new Location(world, 110.0, 89.0, 100.0));
		queue.add(body);
		return body;
	}

	private FakeBody bodyAt(double x, double y, double z) {
		FakeBody body = new FakeBody(new Location(world, x, y, z));
		queue.add(body);
		return body;
	}

	private void tick() {
		controller.tick(player, group);
	}

	private boolean hasLine(String exact) {
		return lines.contains(exact);
	}

	private long countLines(String contains) {
		return lines.stream().filter(l -> l.contains(contains)).count();
	}

	private static FlightBodyHitEvent flightHit(UUID bodyId, Entity damager, double damage) {
		FlightBody body = mock(FlightBody.class);
		when(body.id()).thenReturn(bodyId);
		FlightBodyHitEvent event = mock(FlightBodyHitEvent.class);
		when(event.getBody()).thenReturn(body);
		when(event.getDamager()).thenReturn(damager);
		when(event.getDamage()).thenReturn(damage);
		return event;
	}

	private static Arrow arrowFrom(Player shooter) {
		Arrow arrow = mock(Arrow.class);
		when(arrow.getShooter()).thenReturn(shooter);
		when(arrow.getUniqueId()).thenReturn(UUID.randomUUID());
		return arrow;
	}

	/** 0.24.0: the arrival line is said {@code slot} steps after the launch, never in its tick. */
	private void verifyArrivals(int count, int slot, Map<String, String> extra) {
		verify(radio, times(count)).dispatchLater(eq(group), isNull(), eq(player), eq("Chopper_Up"), eq(extra), eq(slot),
		                                          any());
	}

	/** D-23-34: no Chopper_Lost when the last live body went (it would follow Air One is down / stand-down). */
	private void verifyNeverLost() {
		verify(radio, never()).dispatch(any(), any(), eq("Chopper_Lost"), anyInt(), anyString(), anyMap());
	}

	@Nested
	@DisplayName("launch (P-CH-1, P-CH-2, P-CH-10)")
	class Launching {

		@Test
		@DisplayName("below Min_Level nothing launches")
		void belowMinLevel_noLaunch() {
			level.set(2);
			overhead();

			tick();

			assertTrue(launches.isEmpty());
			verifyArrivals(0, 1, AIR_ONE);
			verify(radio, never()).dispatch(any(), any(), anyString(), org.mockito.ArgumentMatchers.anyInt(), anyString(), anyMap());
		}

		@Test
		@DisplayName("at Min_Level slot 1 launches once, dispatch says Chopper_Up, state=up is logged")
		void minLevel_launchesSlotOne() {
			FakeBody body = bodyAt(100.0, 90.0, 52.0);

			tick();
			tick();

			assertEquals(1, launches.size());
			verifyArrivals(1, 1, AIR_ONE);
			assertTrue(hasLine("CHOPPER Raven slot=1 state=up at=100,90,52"), lines.toString());
			assertEquals(0, body.removeCalls);
		}

		@Test
		@DisplayName("at the second level two choppers fly; Second_Min_Level 0 keeps it at one (D-23-02)")
		void secondLevel_launchesTwo() {
			level.set(5);
			bodyAt(100.0, 90.0, 52.0);
			bodyAt(100.0, 90.0, 148.0);

			tick();
			tick();

			assertEquals(2, launches.size());
			verifyArrivals(1, 1, AIR_ONE);
			verifyArrivals(1, 2, AIR_ONE);
			assertTrue(hasLine("CHOPPER Raven slot=2 state=up at=100,90,148"), lines.toString());
		}

		@Test
		@DisplayName("Second_Min_Level 0 means never a second chopper")
		void secondMinLevelZero_oneChopper() {
			settings.set(config(true, 3, 0, 15));
			level.set(5);
			overhead();
			overhead();

			tick();
			tick();

			assertEquals(1, launches.size());
		}

		@Test
		@DisplayName("facing +Z, Spawn_Distance 48, Above 25: centre 48 behind at last-known Y + 25")
		void launchCentre_behindSuspectAtAltitude() {
			when(squad.lastKnownLocation()).thenReturn(new Location(world, 90.0, 70.0, 90.0));
			overhead();

			tick();

			Location centre = launches.get(0).centre();
			assertSame(world, centre.getWorld());
			assertEquals(100.0, centre.getX(), 1e-6);
			assertEquals(95.0, centre.getY(), 1e-6);
			assertEquals(52.0, centre.getZ(), 1e-6);
			assertEquals(64.0, playerLoc.getY(), 1e-6, "the target's own location is never moved");
			assertEquals(100.0, playerLoc.getZ(), 1e-6);
		}

		@Test
		@DisplayName("with no last-known the target's own Y is the base")
		void launchCentre_withoutLastKnown_usesTargetY() {
			overhead();

			tick();

			assertEquals(89.0, launches.get(0).centre().getY(), 1e-6);
			assertEquals(52.0, launches.get(0).centre().getZ(), 1e-6);
		}

		@Test
		@DisplayName("the anchor is the squad's last-known in the spawn world, else null (P-CH-2)")
		void anchorFiltersWorld() {
			overhead();
			tick();
			Supplier<Location> anchor = launches.get(0).anchor();

			when(squad.lastKnownLocation()).thenReturn(new Location(otherWorld, 1.0, 2.0, 3.0));
			assertNull(anchor.get());

			Location same = new Location(world, 4.0, 5.0, 6.0);
			when(squad.lastKnownLocation()).thenReturn(same);
			assertSame(same, anchor.get());

			when(squad.lastKnownLocation()).thenReturn(null);
			assertNull(anchor.get());
		}

		@Test
		@DisplayName("the anchor follows the group the target has now, not the one at launch (a chase restart)")
		void anchorFollowsCurrentGroup() {
			overhead();
			tick();
			Supplier<Location> anchor = launches.get(0).anchor();
			when(squad.lastKnownLocation()).thenReturn(new Location(world, 1.0, 2.0, 3.0));

			CopGroup restarted = mock(CopGroup.class);
			NpcSquad newSquad  = mock(NpcSquad.class);
			Location fresh     = new Location(world, 7.0, 8.0, 9.0);
			when(restarted.getSquad()).thenReturn(newSquad);
			when(newSquad.lastKnownLocation()).thenReturn(fresh);
			when(copManager.groupOf(playerId)).thenReturn(restarted);

			assertSame(fresh, anchor.get());

			when(copManager.groupOf(playerId)).thenReturn(null);
			assertNull(anchor.get());
		}

		@Test
		@DisplayName("an empty launch retries on the next tick and never throws")
		void launcherEmpty_retriesNextTick() {
			assertDoesNotThrow(() -> tick());
			assertEquals(1, launches.size());
			verifyArrivals(0, 1, AIR_ONE);
			assertEquals(1, lines.size(), "one debug line per empty launch: " + lines);
			assertTrue(lines.get(0).contains("Raven") && lines.get(0).contains("slot=1"), lines.toString());

			tick();
			assertEquals(2, launches.size());
			assertEquals(2, lines.size(), "and one more for the next empty launch: " + lines);

			overhead();
			tick();

			assertEquals(3, launches.size());
			verifyArrivals(1, 1, AIR_ONE);
		}

		@Test
		@DisplayName("level 4, between the two floors (3 and 5): exactly one chopper")
		void levelFour_oneChopper() {
			level.set(4);
			bodyAt(100.0, 90.0, 52.0);
			bodyAt(100.0, 90.0, 148.0);

			tick();
			tick();
			tick();

			assertEquals(1, launches.size());
			verifyArrivals(1, 1, AIR_ONE);
			assertEquals(0, countLines("slot=2"), lines.toString());
		}

		@Test
		@DisplayName("the centre follows the yaw and ignores the pitch: yaw 90 (facing -X), pitch -60, last-known in another world")
		void launchCentre_ignoresPitch_followsYaw() {
			playerLoc.setYaw(90f);
			playerLoc.setPitch(-60f);
			when(squad.lastKnownLocation()).thenReturn(new Location(otherWorld, 1.0, 2.0, 3.0));
			overhead();

			tick();

			Location centre = launches.get(0).centre();
			assertEquals(148.0, centre.getX(), 1e-6, "48 behind along the horizontal, not 24 (pitch must not shorten it)");
			assertEquals(100.0, centre.getZ(), 1e-6);
			assertEquals(89.0, centre.getY(), 1e-6, "another world's last-known is not the base: the target's Y + 25");
		}

		@Test
		@DisplayName("a target whose location has no world gets no launch and no exception")
		void nullWorld_noLaunch() {
			when(player.getLocation()).thenReturn(new Location(null, 100.0, 64.0, 100.0));
			overhead();

			assertDoesNotThrow(() -> tick());

			assertTrue(launches.isEmpty());
		}

		@Test
		@DisplayName("Enabled false: no chopper; flipping it at runtime stands down at the next tick (P-CH-10)")
		void disabled_noChopper() {
			settings.set(config(false, 3, 5, 15));
			FakeBody first = overhead();
			tick();
			assertTrue(launches.isEmpty());

			settings.set(config(true, 3, 5, 15));
			tick();
			assertEquals(1, launches.size());

			settings.set(config(false, 3, 5, 15));
			tick();
			assertEquals(1, first.removeCalls);
			assertTrue(hasLine("CHOPPER Raven slot=1 state=gone at=110,89,100"), lines.toString());
		}

		@Test
		@DisplayName("without Citizens the chopper still flies and lights")
		void citizensAbsent_stillFlies() {
			npcSupport.when(NpcSupport::available).thenReturn(false);
			overhead();

			tick();

			assertEquals(1, launches.size());
			verify(player).setGlowing(true);
		}

		@Test
		@DisplayName("launch debug line lists the part custom model data once (cnc23-CH-11)")
		void launchLine_listsPartModelData() {
			FakeBody body = overhead();
			body.parts = List.of(1001, 0, 0);

			tick();
			tick();
			tick();

			assertEquals(1, countLines("slot=1 parts=3 cmd=1001,0,0"), lines.toString());
			assertTrue(hasLine("CHOPPER Raven slot=1 parts=3 cmd=1001,0,0"), lines.toString());
		}
	}

	@Nested
	@DisplayName("types (0.24.0)")
	class Types {

		private void says(String key, int atLevel, String callsign) {
			verify(radio, times(1)).dispatch(group, player, key, atLevel, "Tier", Map.of("callsign", callsign));
		}

		@Test
		@DisplayName("slot 1 flies Type and slot 2 Second_Type: own height, own callsign, own health")
		void eachSlotFliesItsType() {
			settings.set(typed(PATROL, HEAVY));
			level.set(5);
			FakeBody patrol = bodyAt(100.0, 90.0, 52.0);
			FakeBody heavy  = bodyAt(100.0, 90.0, 148.0);

			tick();

			assertEquals(List.of(PATROL, HEAVY), launches.stream().map(Launch::type).toList());
			assertEquals(89.0, launches.get(0).centre().getY(), 1e-6);
			assertEquals(104.0, launches.get(1).centre().getY(), 1e-6, "the heavy type's Above is 40");
			verifyArrivals(1, 1, Map.of("callsign", "Air One"));
			verifyArrivals(1, 2, Map.of("callsign", "Air Two"));
			assertTrue(hasLine("CHOPPER Raven slot=2 type=heavy callsign=Air Two health=250.0"), lines.toString());

			controller.onHit(shooter, patrol.id, 100.0);
			controller.onHit(shooter, heavy.id, 249.0);
			assertEquals(1, patrol.crashCalls);
			assertEquals(0, heavy.crashCalls);
			says("Chopper_Down", 5, "Air One");

			controller.onHit(shooter, heavy.id, 1.0);
			assertEquals(1, heavy.crashCalls);
			says("Chopper_Down", 5, "Air Two");
		}

		@Test
		@DisplayName("without a type both helicopters fly the plain values as Air One, and log no type line")
		void noTypes_plainValues() {
			level.set(5);
			bodyAt(100.0, 90.0, 52.0);
			bodyAt(100.0, 90.0, 148.0);

			tick();

			ChopperSettings.Type plain = new ChopperSettings.Type("", null, 100.0, "Air One", 12.0, 25.0, 12.0, 30.0, 24.0);
			assertEquals(List.of(plain, plain), launches.stream().map(Launch::type).toList());
			assertEquals(0, countLines(" type="), lines.toString());
		}

		@Test
		@DisplayName("a level change never swaps a live helicopter's type; a new helicopter in the slot takes the slot's type again")
		void levelChange_keepsTheTypes() {
			settings.set(typed(PATROL, HEAVY));
			FakeBody patrol = bodyAt(100.0, 90.0, 52.0);
			tick();
			level.set(5);
			FakeBody heavy = bodyAt(100.0, 90.0, 148.0);
			tick();
			level.set(3);
			tick();
			level.set(5);
			bodyAt(100.0, 90.0, 148.0);
			tick();

			assertEquals(List.of(PATROL, HEAVY, HEAVY), launches.stream().map(Launch::type).toList());
			assertEquals(0, patrol.removeCalls);
			assertEquals(1, heavy.removeCalls);
		}

		@Test
		@DisplayName("a live helicopter keeps its own type when the settings change under it")
		void settingsChange_keepsTheLiveType() {
			settings.set(typed(HEAVY, null));
			FakeBody heavy = bodyAt(130.0, 89.0, 100.0);
			tick();
			settings.set(typed(PATROL, null));

			tick();
			controller.onHit(shooter, heavy.id, 249.0);

			assertEquals(1, launches.size());
			verify(squad, times(2)).reportSighting(eye);
			assertEquals(0, heavy.crashCalls);
		}

		@Test
		@DisplayName("without a type a live helicopter reads Beam_Radius from the settings on every tick, as before the types")
		void noType_beamRadiusIsLive() {
			bodyAt(130.0, 89.0, 100.0);
			tick();
			verify(squad, never()).reportSighting(eye);

			ChopperSettings d = ChopperSettings.DEFAULT;
			settings.set(new ChopperSettings(true, 3, 5, d.above(), d.orbitRadius(), d.orbitSeconds(), d.spawnDistance(),
			                                 32.0, d.health(), d.gunRange(), d.searchTimeBought(), d.crashSeconds(), d.parts()));
			tick();

			verify(squad, times(1)).reportSighting(eye);
		}

		@Test
		@DisplayName("a shot-down helicopter's slot waits its Search_Time_Bought and then sends the same type; the other slot flies on")
		void cooldown_sameTypeAgain() {
			settings.set(typed(PATROL, HEAVY));
			level.set(5);
			bodyAt(100.0, 90.0, 52.0);
			FakeBody heavy = bodyAt(100.0, 90.0, 148.0);
			tick();
			controller.onHit(shooter, heavy.id, 250.0);
			heavy.grounded = true;
			tick();
			bodyAt(100.0, 90.0, 148.0);

			now.set(30 * SECOND - 1);
			tick();
			assertEquals(2, launches.size());

			now.set(30 * SECOND);
			tick();
			assertEquals(List.of(PATROL, HEAVY, HEAVY), launches.stream().map(Launch::type).toList());
		}

		@Test
		@DisplayName("the spotlight is the type's Beam_Radius, and the helicopter that lights him says so")
		void beamRadiusAndCallsign_perType() {
			settings.set(typed(PATROL, HEAVY));
			level.set(5);
			bodyAt(130.0, 89.0, 100.0);
			bodyAt(100.0, 89.0, 130.0);

			tick();
			says("Chopper_Spotted", 5, "Air Two");

			roof.set(mock(RayTraceResult.class));
			tick();
			says("Chopper_Lost", 5, "Air Two");
		}

		@Test
		@DisplayName("when the helicopter that lit him is gone, the one still flying says it lost him")
		void spotterGone_theOtherSaysLost() {
			settings.set(typed(PATROL, HEAVY));
			level.set(5);
			bodyAt(130.0, 89.0, 100.0);
			FakeBody heavy = bodyAt(100.0, 89.0, 130.0);
			tick();

			controller.onHit(shooter, heavy.id, 250.0);
			tick();

			says("Chopper_Lost", 5, "Air One");
		}
	}

	@Nested
	@DisplayName("spotlight (P-CH-3, P-CH-4)")
	class Spotlight {

		@Test
		@DisplayName("open sky within the radius: glow, silent sighting, action bar, Chopper_Spotted once")
		void openSky_lit() {
			overhead();

			tick();

			verify(player).setGlowing(true);
			verify(squad).reportSighting(eye);
			actionBar.verify(() -> ActionBarManager.send(plugin, player, "OVERHEAD", 25L));
			verify(radio, times(1)).dispatch(group, player, "Chopper_Spotted", 3, "Tier", AIR_ONE);
			assertTrue(hasLine("CHOPPER Raven lit=true"), lines.toString());
		}

		@Test
		@DisplayName("three lit ticks: three sightings, one Chopper_Spotted, one glow")
		void litEveryTick_sightingRepeats() {
			overhead();

			tick();
			tick();
			tick();

			verify(squad, times(3)).reportSighting(eye);
			verify(radio, times(1)).dispatch(group, player, "Chopper_Spotted", 3, "Tier", AIR_ONE);
			verify(player, times(1)).setGlowing(true);
			assertEquals(1, countLines("lit=true"));
		}

		@Test
		@DisplayName("a roof over him: the glow the chopper set is cleared and Chopper_Lost is said once")
		void roof_unlit_clearsOwnGlow() {
			overhead();
			tick();
			roof.set(mock(RayTraceResult.class));

			tick();
			tick();

			verify(player).setGlowing(false);
			verify(radio, times(1)).dispatch(group, player, "Chopper_Lost", 3, "Tier", AIR_ONE);
			verify(squad, times(1)).reportSighting(eye);
			assertTrue(hasLine("CHOPPER Raven lit=false"), lines.toString());
			assertEquals(1, countLines("lit=false"));
		}

		@Test
		@DisplayName("a glow he already had is never cleared by us (D-23-14)")
		void foreignGlow_neverCleared() {
			glowing.set(true);
			overhead();
			tick();
			roof.set(mock(RayTraceResult.class));
			tick();
			controller.standDown(player);

			verify(player, never()).setGlowing(anyBoolean());
		}

		@Test
		@DisplayName("30 blocks flat from the only chopper: not lit")
		void outsideBeamRadius_unlit() {
			bodyAt(130.0, 89.0, 100.0);

			tick();

			verify(player, never()).setGlowing(anyBoolean());
			verify(squad, never()).reportSighting(any(Location.class));
			verify(radio, never()).dispatch(any(), any(), eq("Chopper_Spotted"), org.mockito.ArgumentMatchers.anyInt(),
			                                anyString(), anyMap());
		}

		@Test
		@DisplayName("a crashing chopper overhead does not light and the glow it set is dropped")
		void crashingBody_doesNotLight() {
			settings.set(config(true, 3, 5, 2));
			FakeBody body = overhead();
			tick();
			verify(squad, times(1)).reportSighting(eye);
			controller.onHit(shooter, body.id, 1.0);
			controller.onHit(shooter, body.id, 1.0);

			tick();

			verify(squad, times(1)).reportSighting(eye);
			verify(player).setGlowing(false);
			verifyNeverLost();
		}

		@Test
		@DisplayName("slot 1 outside the radius and slot 2 inside it: still lit, one sighting per tick, one Chopper_Spotted")
		void anySlotInside_lights() {
			level.set(5);
			bodyAt(130.0, 89.0, 100.0);
			bodyAt(100.0, 89.0, 110.0);

			tick();

			verify(player).setGlowing(true);
			verify(squad, times(1)).reportSighting(eye);
			verify(radio, times(1)).dispatch(group, player, "Chopper_Spotted", 5, "Tier", AIR_ONE);
		}

		@Test
		@DisplayName("5 -> 3: slot 2 is removed, state=gone; 3 -> 2: slot 1 goes too and the owned glow is cleared (P-CH-7)")
		void levelDrops_removesSlot() {
			level.set(5);
			FakeBody one = overhead();
			FakeBody two = bodyAt(100.0, 89.0, 110.0);
			tick();
			assertEquals(2, launches.size());

			level.set(3);
			tick();
			assertEquals(1, two.removeCalls);
			assertEquals(0, one.removeCalls);
			assertTrue(hasLine("CHOPPER Raven slot=2 state=gone at=100,89,110"), lines.toString());
			verify(player, never()).setGlowing(false);

			level.set(2);
			tick();
			assertEquals(1, one.removeCalls);
			assertTrue(hasLine("CHOPPER Raven slot=1 state=gone at=110,89,100"), lines.toString());
			verify(player).setGlowing(false);
			verifyNeverLost();
		}
	}

	@Nested
	@DisplayName("shoot-down (P-CH-5, P-CH-6, D-23-12)")
	class ShootDown {

		@Test
		@DisplayName("damage from a player takes the default 100 health to a crash once: heat crime, chase counter, Chopper_Down on the radio")
		void damage_countsDownToCrash() {
			FakeBody body = overhead();
			tick();

			for (int i = 0; i < 3; i++) {
				controller.onHit(shooter, body.id, 30.0);
			}
			assertEquals(0, body.crashCalls);
			assertTrue(hasLine("CHOPPER Raven hit by=Shooter hp=10.0 damage=30.0"), lines.toString());

			controller.onHit(shooter, body.id, 30.0);

			assertEquals(1, body.crashCalls);
			verify(crimeService).commit(shooter, "Chopper_Down", body.location(), true, 0);
			verify(chaseArcs).chopperDown(playerId);
			verify(radio, times(1)).dispatch(group, player, "Chopper_Down", 3, "Tier", AIR_ONE);
			assertTrue(hasLine("CHOPPER Raven hit by=Shooter hp=-20.0 damage=30.0"), lines.toString());
			assertTrue(hasLine("CHOPPER Raven slot=1 state=down at=110,89,100"), lines.toString());

			controller.onHit(shooter, body.id, 30.0);
			assertEquals(1, body.crashCalls);
			verify(crimeService, times(1)).commit(any(), anyString(), any(Location.class), anyBoolean(),
			                                      org.mockito.ArgumentMatchers.anyInt());
		}

		@Test
		@DisplayName("a Citizens cop shooter never counts, by hit or by shot")
		void npcShooter_ignored() {
			FakeBody body = overhead();
			tick();
			npcSupport.when(() -> NpcSupport.isNpc(shooter)).thenReturn(true);
			body.hit = OptionalDouble.of(10.0);

			for (int i = 0; i < 20; i++) {
				controller.onHit(shooter, body.id, 1.0);
			}
			controller.onShot(shooter, eye, new Vector(1, 0, 0), 1.0);

			assertEquals(0, body.crashCalls);
			assertEquals(0, countLines("hit by="));
			verify(crimeService, never()).commit(any(), anyString(), any(Location.class), anyBoolean(),
			                                     org.mockito.ArgumentMatchers.anyInt());
		}

		@Test
		@DisplayName("0.22.0 x 0.23.0 item 3: a bounty hunter NPC shooter never counts, by hit or by shot; a player hunter does")
		void bountyHunterNpc_ignored_playerHunterCounted() {
			FakeBody body = overhead();
			tick();
			Player hunterNpc = mock(Player.class);
			when(hunterNpc.getUniqueId()).thenReturn(UUID.randomUUID());
			when(hunterNpc.getName()).thenReturn("Hunter");
			npcSupport.when(() -> NpcSupport.isNpc(hunterNpc)).thenReturn(true);
			body.hit = OptionalDouble.of(10.0);

			for (int i = 0; i < 20; i++) {
				controller.onHit(hunterNpc, body.id, 1.0);
			}
			controller.onShot(hunterNpc, eye, new Vector(1, 0, 0), 1.0);

			assertEquals(0, body.crashCalls);
			assertEquals(0, countLines("hit by=Hunter"));

			controller.onHit(shooter, body.id, 1.0);

			assertEquals(1, countLines("hit by=Shooter hp=99.0 damage=1.0"), lines.toString());
			verify(crimeService, never()).commit(any(), anyString(), any(Location.class), anyBoolean(),
			                                     org.mockito.ArgumentMatchers.anyInt());
		}

		@Test
		@DisplayName("a hit on an unknown body is ignored")
		void unknownBody_ignored() {
			overhead();
			tick();

			controller.onHit(shooter, UUID.randomUUID(), 1.0);

			assertEquals(0, countLines("hit by="));
		}

		/** Puts every hit in game tick {@code gameTime} and lets {@code other} shoot too. */
		private Player sameTick(AtomicLong gameTime) {
			when(world.getGameTime()).thenAnswer(i -> gameTime.get());
			when(shooter.getWorld()).thenReturn(world);
			Player other = mock(Player.class);
			when(other.getUniqueId()).thenReturn(UUID.randomUUID());
			when(other.getName()).thenReturn("Other");
			when(other.getWorld()).thenReturn(world);
			return other;
		}

		private WeaponRayTargetHitEvent bullet(UUID bodyId, double damage) {
			return new WeaponRayTargetHitEvent(mock(Weapon.class), shooter,
			                                   new RayTarget(new ChopperRayTargets.ChopperTarget(bodyId), 5.0), eye, damage);
		}

		@Test
		@DisplayName("eight shotgun pellets of 3 in one tick take 24: every pellet deals its own damage")
		void eightPelletsInOneTick_takeTheirSum() {
			sameTick(new AtomicLong(100L));
			FakeBody body = overhead();
			tick();
			ChopperRayTargets rayTargets = new ChopperRayTargets(controller);

			for (int i = 0; i < 8; i++) {
				rayTargets.onTargetHit(bullet(body.id, 3.0));
			}

			assertEquals(8, countLines("damage=3.0"), lines.toString());
			assertTrue(hasLine("CHOPPER Raven hit by=Shooter hp=76.0 damage=3.0"), lines.toString());
		}

		@Test
		@DisplayName("two bullets in one tick take both damages; a far bullet takes the smaller damage Bartizan gives it")
		void bulletsInOneTick_eachTakesItsOwnDamage() {
			sameTick(new AtomicLong(100L));
			FakeBody body = overhead();
			tick();
			ChopperRayTargets rayTargets = new ChopperRayTargets(controller);

			rayTargets.onTargetHit(bullet(body.id, 7.0));
			rayTargets.onTargetHit(bullet(body.id, 5.0));
			assertTrue(hasLine("CHOPPER Raven hit by=Shooter hp=88.0 damage=5.0"), lines.toString());

			// the same gun from far away: Bartizan's distance drop is already in the event's damage
			rayTargets.onTargetHit(bullet(body.id, 2.5));
			assertTrue(hasLine("CHOPPER Raven hit by=Shooter hp=85.5 damage=2.5"), lines.toString());
		}

		@Test
		@DisplayName("one explosion on three parts in one tick takes the largest damage once; a later larger part adds only the increase")
		void oneExplosionOnThreeParts_takesTheLargestOnce() {
			AtomicLong gameTime = new AtomicLong(100L);
			Player     other    = sameTick(gameTime);
			FakeBody   body     = overhead();
			FakeBody   second   = bodyAt(100.0, 89.0, 110.0);
			level.set(5);
			tick();
			ChopperListener listener = new ChopperListener(controller);

			listener.onHit(flightHit(body.id, shooter, 10.0));
			listener.onHit(flightHit(body.id, shooter, 25.0));
			listener.onHit(flightHit(body.id, shooter, 18.0));

			assertEquals(2, countLines("hit by=Shooter"), lines.toString());
			assertTrue(hasLine("CHOPPER Raven hit by=Shooter hp=75.0 damage=15.0"), lines.toString());

			// another shooter, and the same blast on another helicopter, count on their own
			listener.onHit(flightHit(body.id, other, 20.0));
			listener.onHit(flightHit(second.id, shooter, 20.0));
			assertTrue(hasLine("CHOPPER Raven hit by=Other hp=55.0 damage=20.0"), lines.toString());
			assertTrue(hasLine("CHOPPER Raven hit by=Shooter hp=80.0 damage=20.0"), lines.toString());

			// the next tick is a new blast
			gameTime.set(101L);
			listener.onHit(flightHit(body.id, shooter, 10.0));
			assertTrue(hasLine("CHOPPER Raven hit by=Shooter hp=45.0 damage=10.0"), lines.toString());
		}

		@Test
		@DisplayName("a rocket's direct hit and its blast both count, as a player hit directly takes both in Bartizan")
		void rocketDirectHitAndBlast_bothCount() {
			sameTick(new AtomicLong(100L));
			FakeBody body = overhead();
			tick();
			ChopperRayTargets rayTargets = new ChopperRayTargets(controller);
			ChopperListener   listener   = new ChopperListener(controller);

			// the rocket's step ends on the ray target, then its blast damages two hitbox stands in the same tick
			rayTargets.onTargetHit(bullet(body.id, 30.0));
			listener.onHit(flightHit(body.id, shooter, 20.0));
			listener.onHit(flightHit(body.id, shooter, 12.0));

			assertTrue(hasLine("CHOPPER Raven hit by=Shooter hp=50.0 damage=20.0"), lines.toString());
			assertEquals(2, countLines("hit by=Shooter"), lines.toString());
		}

		@Test
		@DisplayName("two arrows in one tick take both damages, each arrow once however many parts it touches")
		void twoArrowsInOneTick_takeBoth() {
			sameTick(new AtomicLong(100L));
			FakeBody body = overhead();
			tick();
			ChopperListener listener = new ChopperListener(controller);
			Arrow           first    = arrowFrom(shooter);

			listener.onHit(flightHit(body.id, first, 6.0));
			listener.onHit(flightHit(body.id, first, 6.0));
			listener.onHit(flightHit(body.id, arrowFrom(shooter), 6.0));

			assertTrue(hasLine("CHOPPER Raven hit by=Shooter hp=88.0 damage=6.0"), lines.toString());
			assertEquals(2, countLines("hit by=Shooter"), lines.toString());
		}

		@Test
		@DisplayName("zero, negative and NaN damage do nothing on either path")
		void nonPositiveDamage_doesNothing() {
			sameTick(new AtomicLong(100L));
			FakeBody body = overhead();
			tick();

			controller.onHit(shooter, body.id, 0.0);
			controller.onHit(shooter, body.id, -5.0);
			controller.onHit(shooter, body.id, Double.NaN);
			controller.onHit(shooter, body.id, UUID.randomUUID(), 0.0);
			controller.onHit(shooter, body.id, UUID.randomUUID(), -5.0);
			body.hit = OptionalDouble.of(10.0);
			controller.onShot(shooter, eye, new Vector(1, 0, 0), 0.0);

			assertEquals(0, countLines("hit by="), lines.toString());
		}

		@Test
		@DisplayName("after a crash no relaunch for 30 s: none at +10 s and +29 s, one at +31 s (D-23-12)")
		void downed_noRelaunchFor30s() {
			settings.set(config(true, 3, 5, 1));
			FakeBody body = overhead();
			tick();
			controller.onHit(shooter, body.id, 1.0);
			body.grounded = true;
			overhead();

			now.set(10 * SECOND);
			tick();
			assertEquals(1, launches.size());
			assertEquals(1, body.removeCalls);

			now.set(29 * SECOND);
			tick();
			assertEquals(1, launches.size());

			now.set(31 * SECOND);
			tick();
			assertEquals(2, launches.size());
		}

		@Test
		@DisplayName("a crashing body is removed when it touches the ground")
		void crash_removedOnGround() {
			settings.set(config(true, 3, 5, 1));
			FakeBody body = overhead();
			tick();
			controller.onHit(shooter, body.id, 1.0);

			now.set(2 * SECOND);
			tick();
			assertEquals(0, body.removeCalls);

			body.grounded = true;
			tick();
			assertEquals(1, body.removeCalls);
		}

		@Test
		@DisplayName("a body that never lands is removed after Crash_Seconds")
		void crash_removedOnTimeout() {
			settings.set(config(true, 3, 5, 1));
			FakeBody body = overhead();
			tick();
			controller.onHit(shooter, body.id, 1.0);

			now.set(7_900L);
			tick();
			assertEquals(0, body.removeCalls);

			now.set(8_000L);
			tick();
			assertEquals(1, body.removeCalls);
		}

		@Test
		@DisplayName("a body lost without a shoot-down frees the slot at once and relaunches next tick (P-CH-6)")
		void lostBody_relaunchesWithoutCooldown() {
			FakeBody first = overhead();
			tick();
			first.alive = false;

			tick();
			assertTrue(hasLine("CHOPPER Raven slot=1 state=lost at=110,89,100"), lines.toString());
			assertEquals(1, launches.size());

			overhead();
			tick();
			assertEquals(2, launches.size());
		}

		@Test
		@DisplayName("before Bartizan 0.6.3: a gun shot whose eye ray hits the body with a clear line takes the weapon's base damage once per shot")
		void onShot_rayHitWithClearLine_takesBaseDamagePerShot() {
			FakeBody body = overhead();
			tick();
			body.hit = OptionalDouble.of(30.0);
			Vector dir = new Vector(1, 0, 0);

			controller.onShot(shooter, eye, dir, 7.0);

			assertEquals(96.0, body.lastRayMax, 1e-6, "Gun_Range");
			verify(world).rayTraceBlocks(eq(eye), eq(dir), eq(30.0), eq(FluidCollisionMode.NEVER), eq(true));
			assertTrue(hasLine("CHOPPER Raven hit by=Shooter hp=93.0 damage=7.0"), lines.toString());

			// a second shot in the same tick is a second trigger pull and counts again
			controller.onShot(shooter, eye, dir, 7.0);
			assertTrue(hasLine("CHOPPER Raven hit by=Shooter hp=86.0 damage=7.0"), lines.toString());
		}

		@Test
		@DisplayName("a block between the eye and the hit point stops the shot")
		void onShot_blockedLine_ignored() {
			FakeBody body = overhead();
			tick();
			body.hit = OptionalDouble.of(30.0);
			shotBlock.set(mock(RayTraceResult.class));

			controller.onShot(shooter, eye, new Vector(1, 0, 0), 1.0);

			assertEquals(0, countLines("hit by="));
		}

		@Test
		@DisplayName("a shot that misses every body counts nothing")
		void onShot_miss_ignored() {
			overhead();
			tick();

			controller.onShot(shooter, eye, new Vector(1, 0, 0), 1.0);

			assertEquals(0, countLines("hit by="));
		}

		@Test
		@DisplayName("a shot whose eye has no world is ignored and never asks a body")
		void onShot_nullEyeWorld_ignored() {
			FakeBody body = overhead();
			tick();
			body.hit = OptionalDouble.of(30.0);

			assertDoesNotThrow(() -> controller.onShot(shooter, new Location(null, 100.0, 65.0, 100.0), new Vector(1, 0, 0), 1.0));

			assertEquals(0, countLines("hit by="));
			assertEquals(0, body.crashCalls);
			assertEquals(-1.0, body.lastRayMax, 1e-6, "no body is asked about a shot with no world");
		}

		@Test
		@DisplayName("two bodies on the line: only the nearer one loses hit points")
		void onShot_picksNearestBody() {
			settings.set(config(true, 3, 5, 1));
			level.set(5);
			FakeBody far = overhead();
			FakeBody near = bodyAt(100.0, 89.0, 110.0);
			tick();
			far.hit  = OptionalDouble.of(40.0);
			near.hit = OptionalDouble.of(20.0);

			controller.onShot(shooter, eye, new Vector(1, 0, 0), 1.0);

			assertEquals(1, near.crashCalls);
			assertEquals(0, far.crashCalls);
		}

		@Test
		@DisplayName("a crashing body can no longer be shot")
		void onShot_crashingBody_ignored() {
			settings.set(config(true, 3, 5, 1));
			FakeBody body = overhead();
			tick();
			controller.onHit(shooter, body.id, 1.0);
			body.hit = OptionalDouble.of(10.0);

			controller.onShot(shooter, eye, new Vector(1, 0, 0), 1.0);

			assertEquals(1, countLines("hit by="));
		}

		@Test
		@DisplayName("locations of the live bodies only: both, then one after the other is shot down (P-CH-8 source)")
		void locationsOf_liveBodiesOnly() {
			settings.set(config(true, 3, 5, 1));
			level.set(5);
			FakeBody one = overhead();
			FakeBody two = bodyAt(100.0, 89.0, 110.0);
			tick();

			List<Location> both = controller.locationsOf(playerId);
			assertEquals(2, both.size());
			assertEquals(110.0, both.get(0).getX(), 1e-6);

			controller.onHit(shooter, two.id, 1.0);
			List<Location> live = controller.locationsOf(playerId);
			assertEquals(1, live.size());
			assertEquals(one.location().getX(), live.get(0).getX(), 1e-6);

			assertTrue(controller.locationsOf(UUID.randomUUID()).isEmpty());
		}
	}

	@Nested
	@DisplayName("stand down and lifecycle (P-CH-7)")
	class StandDown {

		@Test
		@DisplayName("a tick with no group removes the bodies and clears the owned glow")
		void nullGroup_standsDown() {
			FakeBody body = overhead();
			tick();
			verify(player).setGlowing(true);

			controller.tick(player, null);

			assertEquals(1, body.removeCalls);
			verify(player).setGlowing(false);
		}

		@Test
		@DisplayName("sweep: a target gone offline removes the bodies")
		void sweep_offline() {
			FakeBody body = overhead();
			tick();
			controller.start();
			ArgumentCaptor<Runnable> run = ArgumentCaptor.forClass(Runnable.class);
			verify(scheduler).runTaskTimer(eq(plugin), run.capture(), eq(20L), eq(20L));
			onlineId.set(null);

			run.getValue().run();

			assertEquals(1, body.removeCalls, "the scheduled task is the sweep");
		}

		@Test
		@DisplayName("two chases stay apart: a hit credits only its own chase, and a sweep dismantles only the chase that ended")
		void twoChases_isolated() {
			settings.set(config(true, 3, 5, 1));
			UUID   id2     = UUID.randomUUID();
			Player player2 = mock(Player.class);
			Location loc2  = new Location(world, 200.0, 64.0, 200.0, 0f, 0f);
			Location eye2  = new Location(world, 200.0, 65.62, 200.0);
			CopGroup group2 = mock(CopGroup.class);
			NpcSquad squad2 = mock(NpcSquad.class);
			when(player2.getUniqueId()).thenReturn(id2);
			when(player2.getName()).thenReturn("Rival");
			when(player2.isOnline()).thenReturn(true);
			when(player2.getWorld()).thenReturn(world);
			when(player2.getLocation()).thenReturn(loc2);
			when(player2.getEyeLocation()).thenReturn(eye2);
			when(group2.getSquad()).thenReturn(squad2);
			when(group2.getTierName()).thenReturn("Tier2");
			when(copManager.groupOf(id2)).thenReturn(group2);
			when(server.getPlayer(id2)).thenReturn(player2);
			FakeBody bodyA = overhead();
			FakeBody bodyB = bodyAt(210.0, 89.0, 200.0);

			tick();
			controller.tick(player2, group2);
			assertEquals(2, launches.size());

			controller.onHit(shooter, bodyB.id, 1.0);

			assertEquals(1, bodyB.crashCalls);
			assertEquals(0, bodyA.crashCalls);
			verify(chaseArcs).chopperDown(id2);
			verify(chaseArcs, never()).chopperDown(playerId);
			verify(crimeService, times(1)).commit(any(), anyString(), any(Location.class), anyBoolean(), anyInt());
			verify(crimeService).commit(shooter, "Chopper_Down", bodyB.location(), true, 0);
			verify(radio).dispatch(group2, player2, "Chopper_Down", 3, "Tier2", AIR_ONE);
			verify(radio, never()).dispatch(eq(group), any(), eq("Chopper_Down"), anyInt(), anyString(), anyMap());
			assertEquals(1, controller.locationsOf(playerId).size());
			assertTrue(controller.locationsOf(id2).isEmpty());

			when(copManager.groupOf(id2)).thenReturn(null);
			controller.sweep();

			assertEquals(1, bodyB.removeCalls);
			assertEquals(0, bodyA.removeCalls);
			verify(player2).setGlowing(false);
			verify(player, never()).setGlowing(false);
			assertEquals(1, controller.locationsOf(playerId).size());
			assertEquals(1, countLines("hit by=Shooter"), lines.toString());
		}

		@Test
		@DisplayName("sweep: a group that is gone removes the bodies and clears the owned glow")
		void sweep_groupGone() {
			FakeBody body = overhead();
			tick();
			when(copManager.groupOf(playerId)).thenReturn(null);

			controller.sweep();

			assertEquals(1, body.removeCalls);
			verify(player).setGlowing(false);
		}

		@org.junit.jupiter.params.ParameterizedTest
		@org.junit.jupiter.params.provider.ValueSource(strings = {"jail intake", "prisoner transport start", "bail",
		                                                         "licence or hunter capture"})
		@DisplayName("0.22.0 x 0.23.0 item 2: whichever 0.22.0 path ends the chase, the sweep (and a group-less AI tick) removes the bodies and the owned glow within one second")
		void sweep_everyChaseEndPath(String path) {
			FakeBody body = overhead();
			tick();
			when(copManager.groupOf(playerId)).thenReturn(null);

			controller.sweep();

			assertEquals(1, body.removeCalls, path);
			verify(player).setGlowing(false);

			FakeBody second = overhead();
			when(copManager.groupOf(playerId)).thenReturn(group);
			tick();
			controller.tick(player, null);

			assertEquals(1, second.removeCalls, path + ": a group-less tick stands the chopper down");
		}

		@Test
		@DisplayName("sweep with the chase intact changes nothing")
		void sweep_healthy_keepsBodies() {
			FakeBody body = overhead();
			tick();

			controller.sweep();

			assertEquals(0, body.removeCalls);
			verify(player, never()).setGlowing(false);
		}

		@Test
		@DisplayName("sweep removes a crashing body that never landed after Crash_Seconds")
		void sweep_crashTimeout() {
			settings.set(config(true, 3, 5, 1));
			FakeBody body = overhead();
			tick();
			controller.onHit(shooter, body.id, 1.0);

			now.set(8_000L);
			controller.sweep();

			assertEquals(1, body.removeCalls);
		}

		@Test
		@DisplayName("a lit player who quits: glow cleared first, then the body removed")
		void onQuit_clearsGlow() {
			FakeBody body = overhead();
			AtomicBoolean glowAtRemoval = new AtomicBoolean(true);
			body.onRemove = () -> glowAtRemoval.set(glowing.get());
			tick();
			assertTrue(glowing.get());

			controller.onQuit(player);

			verify(player).setGlowing(false);
			assertEquals(1, body.removeCalls);
			assertEquals(false, glowAtRemoval.get(), "the glow is cleared before the body goes");
		}

		@Test
		@DisplayName("a quitting player with a foreign glow keeps it")
		void onQuit_foreignGlow_kept() {
			glowing.set(true);
			overhead();
			tick();

			controller.onQuit(player);

			verify(player, never()).setGlowing(anyBoolean());
		}

		@Test
		@DisplayName("endAll removes every body and glow, start is idempotent, the sweep task survives it")
		void endAll_keepsSweepTask() {
			level.set(5);
			FakeBody one = overhead();
			FakeBody two = bodyAt(100.0, 89.0, 110.0);
			tick();
			controller.start();
			controller.start();
			ArgumentCaptor<Runnable> run = ArgumentCaptor.forClass(Runnable.class);
			verify(scheduler, times(1)).runTaskTimer(eq(plugin), run.capture(), eq(20L), eq(20L));

			controller.endAll();

			assertEquals(1, one.removeCalls);
			assertEquals(1, two.removeCalls);
			verify(player).setGlowing(false);
			verify(sweepTask, never()).cancel();
			assertDoesNotThrow(() -> run.getValue().run());

			overhead();
			bodyAt(100.0, 89.0, 110.0);
			tick();
			assertEquals(4, launches.size(), "the slots are free again after endAll");
		}

		@Test
		@DisplayName("the position line carries the attitude once per 100 ticks")
		void posLine_carriesAttitude() {
			FakeBody body = overhead();
			body.yaw   = 30.0;
			body.pitch = 4.5;
			body.roll  = -7.25;
			tick();
			controller.start();

			now.set(1 * SECOND);
			controller.sweep();
			assertEquals(0, countLines("pos="));

			now.set(5 * SECOND);
			controller.sweep();
			assertTrue(hasLine("CHOPPER Raven slot=1 pos=110,89,100 yaw=30.0 pitch=4.5 roll=-7.3"), lines.toString());

			now.set(6 * SECOND);
			controller.sweep();
			assertEquals(1, countLines("pos="));

			now.set(10 * SECOND);
			controller.sweep();
			assertEquals(2, countLines("pos="));
		}
	}
}
