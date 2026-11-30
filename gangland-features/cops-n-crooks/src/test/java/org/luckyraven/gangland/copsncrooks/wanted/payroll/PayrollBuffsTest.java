package org.luckyraven.gangland.copsncrooks.wanted.payroll;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.data.region.PlaceRegion;
import org.luckyraven.gangland.data.region.RegionProvider;
import org.luckyraven.gangland.data.region.RegionShape;
import org.luckyraven.gangland.turf.powerups.EffectType;
import org.luckyraven.gangland.turf.powerups.PowerupRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 precinct payroll (P-PAY-1..4): the dispatch delay and the search-zone shrink apply to a member or ally of the
 * turf's owner standing in the turf, are clamped by the {@code Limits}, and are exactly 1.0 otherwise. Pure over its
 * lookups: a real {@link PlaceNames} with one turf region, plain functions for the gang, the alliance and the buff.
 */
@DisplayName("PayrollBuffs - turf buff to dispatch and search scale")
class PayrollBuffsTest {

	private static final int OWNER = 5;
	private static final int TURF  = 7;

	private final PowerupRegistry.PayrollLimits limits  = new PowerupRegistry.PayrollLimits(3.0, 0.25);
	private final Map<EffectType, Double>       active  = new HashMap<>();
	private final Map<UUIDKey, Integer>         gangs   = new HashMap<>();
	private final List<int[]>                   allies  = new ArrayList<>();
	private final List<PlaceRegion>             regions = new ArrayList<>();
	private       World                         world;
	private       Player                        player;
	private       Location                      inside;
	private       PayrollBuffs                  payroll;

	/** One identity per mock player. */
	private record UUIDKey(Player player) { }

	@BeforeEach
	void setUp() {
		world = mock(World.class);
		when(world.getName()).thenReturn("world");
		player = mock(Player.class);
		inside = new Location(world, 5, 64, 5);
		regions.add(turf(OWNER, "turf:" + TURF, 0, 20));
		gangs.put(new UUIDKey(player), OWNER);

		PlaceNames places = new PlaceNames();
		places.register(new RegionProvider() {
			@Override
			public String source() {
				return "turf";
			}

			@Override
			public List<PlaceRegion> regionsAt(Location at) {
				return regions.stream().filter(region -> region.contains(at)).toList();
			}
		});
		payroll = new PayrollBuffs(places, p -> gangs.getOrDefault(new UUIDKey(p), -1),
		                           (a, b) -> allies.stream().anyMatch(pair -> pair[0] == a && pair[1] == b
		                                                                      || pair[0] == b && pair[1] == a),
		                           (turfId, type) -> turfId == TURF ? active.getOrDefault(type, 1.0) : 1.0,
		                           () -> limits);
	}

	private static PlaceRegion turf(int owner, String id, int min, int max) {
		return new PlaceRegion(id, "Turf", "world", RegionShape.Cuboid.column(min, min, max, max), owner,
		                       Set.of(PlaceRegion.TAG_TURF));
	}

	@Test
	@DisplayName("a member standing in a turf with Precinct Delay 1.5 gets a dispatch scale of 1.5")
	void memberInBuffedTurf_getsDispatchScale() {
		active.put(EffectType.DISPATCH_DELAY, 1.5);

		assertEquals(1.5, payroll.dispatchScale(player, inside));
	}

	@Test
	@DisplayName("a member standing in a turf with Blind Eye 0.75 gets a search scale of 0.75")
	void memberInBuffedTurf_getsSearchScale() {
		active.put(EffectType.SEARCH_ZONE_SCALE, 0.75);

		assertEquals(0.75, payroll.searchScale(player, inside));
	}

	@Test
	@DisplayName("each buff scales only its own number: a delay buff leaves the search radius alone and vice versa")
	void eachBuffScalesOnlyItsOwnNumber() {
		active.put(EffectType.DISPATCH_DELAY, 1.5);
		assertEquals(1.0, payroll.searchScale(player, inside));

		active.clear();
		active.put(EffectType.SEARCH_ZONE_SCALE, 0.75);
		assertEquals(1.0, payroll.dispatchScale(player, inside));
	}

	@Test
	@DisplayName("with no buff active both scales are exactly 1.0 (0.21.8 behaviour)")
	void noBuff_isExactlyOne() {
		assertEquals(1.0, payroll.dispatchScale(player, inside));
		assertEquals(1.0, payroll.searchScale(player, inside));
	}

	@Test
	@DisplayName("a player of a gang that is neither the owner nor allied gets 1.0")
	void nonMember_getsOne() {
		active.put(EffectType.DISPATCH_DELAY, 1.5);
		active.put(EffectType.SEARCH_ZONE_SCALE, 0.75);
		gangs.put(new UUIDKey(player), 9);

		assertEquals(1.0, payroll.dispatchScale(player, inside));
		assertEquals(1.0, payroll.searchScale(player, inside));
	}

	@Test
	@DisplayName("a player with no gang gets 1.0, and an unowned turf never counts the gangless as its members")
	void gangless_getsOne_evenOnAnUnownedTurf() {
		active.put(EffectType.DISPATCH_DELAY, 1.5);
		gangs.remove(new UUIDKey(player));
		assertEquals(1.0, payroll.dispatchScale(player, inside));

		regions.clear();
		regions.add(turf(PlaceRegion.NO_OWNER, "turf:" + TURF, 0, 20));
		assertEquals(1.0, payroll.dispatchScale(player, inside));
	}

	@Test
	@DisplayName("an ally of the owner gang standing in the turf gets the scale")
	void allyCounts() {
		active.put(EffectType.DISPATCH_DELAY, 1.5);
		active.put(EffectType.SEARCH_ZONE_SCALE, 0.75);
		gangs.put(new UUIDKey(player), 9);
		allies.add(new int[]{OWNER, 9});

		assertEquals(1.5, payroll.dispatchScale(player, inside));
		assertEquals(0.75, payroll.searchScale(player, inside));
	}

	@Test
	@DisplayName("outside the turf, in another world, or with no world the scale is 1.0")
	void outsideTurf_getsOne() {
		active.put(EffectType.DISPATCH_DELAY, 1.5);

		assertEquals(1.0, payroll.dispatchScale(player, new Location(world, 500, 64, 500)));
		World other = mock(World.class);
		when(other.getName()).thenReturn("nether");
		assertEquals(1.0, payroll.dispatchScale(player, new Location(other, 5, 64, 5)));
		assertEquals(1.0, payroll.dispatchScale(player, new Location(null, 5, 64, 5)));
	}

	@Test
	@DisplayName("a region that is not a turf, or a turf id that is not a number, gives 1.0")
	void notATurf_getsOne() {
		active.put(EffectType.DISPATCH_DELAY, 1.5);
		regions.clear();
		regions.add(new PlaceRegion("hideout:7", "Hide", "world", RegionShape.Cuboid.column(0, 0, 20, 20), OWNER,
		                            Set.of(PlaceRegion.TAG_HIDEOUT)));
		assertEquals(1.0, payroll.dispatchScale(player, inside));

		regions.clear();
		regions.add(turf(OWNER, "turf:abc", 0, 20));
		assertEquals(1.0, payroll.dispatchScale(player, inside));
	}

	@Test
	@DisplayName("the smallest turf region at the spot decides when regions overlap")
	void smallestTurfRegionDecides() {
		active.put(EffectType.DISPATCH_DELAY, 1.5);
		regions.clear();
		regions.add(turf(9, "turf:3", 0, 100));
		regions.add(turf(OWNER, "turf:" + TURF, 0, 20));

		assertEquals(1.5, payroll.dispatchScale(player, inside));
	}

	@Test
	@DisplayName("a stack past the limits is clamped: delay 5.0 -> 3.0, search 0.1 -> 0.25")
	void clampedByLimits() {
		active.put(EffectType.DISPATCH_DELAY, 5.0);
		active.put(EffectType.SEARCH_ZONE_SCALE, 0.1);

		assertEquals(3.0, payroll.dispatchScale(player, inside));
		assertEquals(0.25, payroll.searchScale(player, inside));
	}

	@Test
	@DisplayName("the limits are read on every call, so a reload of turf_powerups.yml takes effect")
	void limitsReadPerCall() {
		PowerupRegistry registry = new PowerupRegistry();
		registry.setPayrollLimits(new PowerupRegistry.PayrollLimits(2.0, 0.5));
		PlaceNames places = new PlaceNames();
		places.register(new RegionProvider() {
			@Override
			public String source() {
				return "turf";
			}

			@Override
			public List<PlaceRegion> regionsAt(Location at) {
				return List.of(regions.get(0));
			}
		});
		PayrollBuffs live = new PayrollBuffs(places, p -> OWNER, (a, b) -> false, (t, type) -> 5.0,
		                                     registry::payrollLimits);
		assertEquals(2.0, live.dispatchScale(player, inside));
		registry.setPayrollLimits(new PowerupRegistry.PayrollLimits(4.0, 0.5));
		assertEquals(4.0, live.dispatchScale(player, inside));
	}

	@Test
	@DisplayName("a delay below 1 can never make the police faster, a search scale above 1 never widens the zone")
	void neverHelpsThePolice() {
		active.put(EffectType.DISPATCH_DELAY, 0.5);
		active.put(EffectType.SEARCH_ZONE_SCALE, 2.0);

		assertEquals(1.0, payroll.dispatchScale(player, inside));
		assertEquals(1.0, payroll.searchScale(player, inside));
	}
}
