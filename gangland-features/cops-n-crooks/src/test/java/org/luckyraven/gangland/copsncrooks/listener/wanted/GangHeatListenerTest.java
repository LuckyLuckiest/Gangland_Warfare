package org.luckyraven.gangland.copsncrooks.listener.wanted;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfig;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfigLoader;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatMeter;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatSettings;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.RaidService;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup.TurfPlace;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.data.gang.GangMembershipView;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.data.region.PlaceRegion;
import org.luckyraven.gangland.data.region.RegionProvider;
import org.luckyraven.gangland.data.region.RegionShape;
import org.luckyraven.gangland.events.crime.CrimeCommittedEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link GangHeatListener} (0.22.0, P-HEAT-1, P-HEAT-5): a crime by a member of the owner gang inside the gang's own
 * turf heats it up by weight x Per_Heat and asks the raid service to check the threshold; a jailed member is passed on.
 */
@DisplayName("GangHeatListener - own-turf crimes heat the turf, arrests lose raids")
class GangHeatListenerTest {

	private static final int  OWN   = 7;
	private static final int  RIVAL = 8;
	private static final long NOW   = 5_000_000L;

	private static final GangHeatSettings SPEC = new GangHeatSettings(true, 1.0, 1500, 10, 0.75, 2, 180, 10, 60);

	private static final TurfPlace EAST = new TurfPlace(1, OWN, "Eastside");

	private final Map<UUID, Integer> gangOf  = new HashMap<>();
	private final List<PlaceRegion>  regions = new ArrayList<>();

	private PlaceNames       places;
	private GangMembership   gangs;
	private ChaseConfigLoader config;
	private GangHeatMeter    meter;
	private RaidService      raids;
	private GangHeatListener listener;
	private World            world;
	private Location         crimeAt;
	private Player           member;

	@BeforeEach
	void setUp() {
		places = new PlaceNames();
		places.register(new RegionProvider() {
			@Override
			public String source() {
				return "test";
			}

			@Override
			public List<PlaceRegion> regionsAt(Location at) {
				return regions;
			}
		});

		gangs = new GangMembership();
		gangs.install(new GangMembershipView() {
			@Override
			public int gangIdOf(UUID uuid) {
				return gangOf.getOrDefault(uuid, -1);
			}

			@Override
			public boolean gangsAllied(int a, int b) {
				return false;
			}

			@Override
			public Optional<String> nameOf(int gangId) {
				return Optional.empty();
			}
		});

		config = mock(ChaseConfigLoader.class);
		when(config.get()).thenReturn(ChaseConfig.DEFAULT);

		world   = mock(World.class);
		when(world.getName()).thenReturn("world");
		crimeAt = mock(Location.class);
		when(crimeAt.getWorld()).thenReturn(world);
		// CrimeCommittedEvent clones the location; a mock returns null from clone() unless told otherwise
		when(crimeAt.clone()).thenReturn(crimeAt);

		meter    = new GangHeatMeter(() -> SPEC, () -> NOW, turf -> {
		});
		raids    = mock(RaidService.class);
		listener = new GangHeatListener(meter, raids, new TurfOwnerLookup(places), gangs, config,
		                                new GangHeatSettings.Source(SPEC));

		regions.add(turfRegion(1, "Eastside", OWN));
		member = player(OWN);
	}

	private Player player(int gang) {
		Player player = mock(Player.class);
		UUID   id     = UUID.randomUUID();
		when(player.getUniqueId()).thenReturn(id);
		gangOf.put(id, gang);
		return player;
	}

	private static PlaceRegion turfRegion(int id, String name, int owner) {
		return new PlaceRegion("turf:" + id, name, "world", RegionShape.Cuboid.column(0, 0, 100, 100), owner,
		                       Set.of(PlaceRegion.TAG_TURF, PlaceRegion.TAG_HIDEOUT));
	}

	private CrimeCommittedEvent crime(Player offender, String crimeId) {
		return new CrimeCommittedEvent(offender, crimeId, crimeAt, false, 0);
	}

	@Test
	@DisplayName("memberCrimeOnOwnTurfHeats: a member of Eastside's owner robbing a store inside adds the crime's weight and checks the raid")
	void memberCrimeOnOwnTurfHeats() {
		listener.onCrime(crime(member, "Store_Robbery"));

		assertEquals(200.0, meter.heatOf(1), 1e-9);
		verify(raids).onHeat(EAST);
	}

	@Test
	@DisplayName("each crime adds its own weight: Kill_Cop 150 on top of Store_Robbery 200, and every crime asks the raid service")
	void crimesAccumulate() {
		listener.onCrime(crime(member, "Store_Robbery"));
		listener.onCrime(crime(member, "Kill_Cop"));

		assertEquals(350.0, meter.heatOf(1), 1e-9);
		verify(raids, times(2)).onHeat(EAST);
	}

	@Test
	@DisplayName("nonMemberOrForeignTurfIgnored: an outsider on Eastside, a member on a rival turf, a member on no turf and a gangless player add nothing")
	void nonMemberOrForeignTurfIgnored() {
		Player outsider = player(RIVAL);
		Player gangless = player(-1);

		listener.onCrime(crime(outsider, "Store_Robbery"));
		listener.onCrime(crime(gangless, "Store_Robbery"));
		assertEquals(0.0, meter.heatOf(1), 1e-9);

		regions.clear();
		regions.add(turfRegion(2, "Docks", RIVAL));
		listener.onCrime(crime(member, "Store_Robbery"));
		assertEquals(0.0, meter.heatOf(2), 1e-9);

		regions.clear();
		listener.onCrime(crime(member, "Store_Robbery"));
		verify(raids, never()).onHeat(any());

		regions.add(turfRegion(1, "Eastside", OWN));
		listener.onCrime(crime(member, "Store_Robbery"));
		assertEquals(200.0, meter.heatOf(1), 1e-9);
	}

	@Test
	@DisplayName("a crime with no heat weight (an unknown id) adds nothing and starts no raid check")
	void zeroWeightCrimeIgnored() {
		listener.onCrime(crime(member, "Jaywalking"));
		assertEquals(0.0, meter.heatOf(1), 1e-9);
		verify(raids, never()).onHeat(any());

		listener.onCrime(crime(member, "Store_Robbery"));
		assertEquals(200.0, meter.heatOf(1), 1e-9);
	}

	@Test
	@DisplayName("a crime at a location whose world is null adds nothing")
	void nullWorldIgnored() {
		when(crimeAt.getWorld()).thenReturn(null);
		listener.onCrime(crime(member, "Store_Robbery"));
		assertEquals(0.0, meter.heatOf(1), 1e-9);
		verify(raids, never()).onHeat(any());

		when(crimeAt.getWorld()).thenReturn(world);
		listener.onCrime(crime(member, "Store_Robbery"));
		assertEquals(200.0, meter.heatOf(1), 1e-9);
	}

	@Test
	@DisplayName("Gang_Heat.Enabled false adds nothing and asks no raid")
	void disabledIgnoresCrimes() {
		GangHeatSettings off = new GangHeatSettings(false, 1.0, 1500, 10, 0.75, 2, 180, 10, 60);
		GangHeatSettings.Source source = new GangHeatSettings.Source(off);
		// same places, gangs and config as the enabled listener: only the Enabled switch differs
		GangHeatListener disabled = new GangHeatListener(meter, raids, new TurfOwnerLookup(places), gangs, config,
		                                                 source);

		disabled.onCrime(crime(member, "Store_Robbery"));

		assertEquals(0.0, meter.heatOf(1), 1e-9);
		verify(raids, never()).onHeat(any());
		listener.onCrime(crime(member, "Store_Robbery"));
		assertEquals(200.0, meter.heatOf(1), 1e-9);
	}

	@Test
	@DisplayName("cancelledCrimeIgnored: onCrime is MONITOR with ignoreCancelled, so a cancelled crime never reaches it; onArrested is MONITOR")
	void cancelledCrimeIgnored() throws NoSuchMethodException {
		Method onCrime = GangHeatListener.class.getMethod("onCrime", CrimeCommittedEvent.class);
		EventHandler crimeHandler = onCrime.getAnnotation(EventHandler.class);
		assertNotNull(crimeHandler, "onCrime is not an @EventHandler");
		assertEquals(EventPriority.MONITOR, crimeHandler.priority());
		assertTrue(crimeHandler.ignoreCancelled(), "onCrime must ignore cancelled crimes");

		Method onArrested = GangHeatListener.class.getMethod("onArrested", ArrestedEvent.class);
		EventHandler arrestHandler = onArrested.getAnnotation(EventHandler.class);
		assertNotNull(arrestHandler, "onArrested is not an @EventHandler");
		assertEquals(EventPriority.MONITOR, arrestHandler.priority());

		assertNotNull(GangHeatListener.class.getAnnotation(ListenerHandler.class), "GangHeatListener is not a @ListenerHandler");
		assertNotNull(listener);
	}

	@Test
	@DisplayName("an ArrestedEvent is handed to the raid service with the jailed player's id")
	void arrestIsForwarded() {
		listener.onArrested(new ArrestedEvent(member));

		verify(raids).onArrested(member.getUniqueId());
	}
}
