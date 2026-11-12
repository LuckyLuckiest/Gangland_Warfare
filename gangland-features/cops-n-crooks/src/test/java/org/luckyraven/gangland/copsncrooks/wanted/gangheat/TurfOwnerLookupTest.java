package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup.TurfPlace;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.data.region.PlaceRegion;
import org.luckyraven.gangland.data.region.RegionProvider;
import org.luckyraven.gangland.data.region.RegionShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** {@link TurfOwnerLookup} (0.22.0, P-HEAT-1): the owned turf at a location, from the PlaceNames regions only. */
@DisplayName("TurfOwnerLookup - owned turf at a location via PlaceNames")
class TurfOwnerLookupTest {

	private final List<PlaceRegion> regions = new ArrayList<>();

	private PlaceNames      places;
	private TurfOwnerLookup lookup;
	private Location        at;

	@BeforeEach
	void setUp() {
		places = new PlaceNames();
		places.register(new RegionProvider() {
			@Override
			public String source() {
				return "test";
			}

			@Override
			public List<PlaceRegion> regionsAt(Location location) {
				return regions;
			}
		});
		lookup = new TurfOwnerLookup(places);

		World world = mock(World.class);
		when(world.getName()).thenReturn("world");
		at = mock(Location.class);
		when(at.getWorld()).thenReturn(world);
	}

	private static PlaceRegion region(String id, String name, int owner, int size, String... tags) {
		return new PlaceRegion(id, name, "world", RegionShape.Cuboid.column(0, 0, size, size), owner, Set.of(tags));
	}

	@Test
	@DisplayName("an owned turf region resolves to its number, owner gang and name")
	void ownedTurfResolves() {
		regions.add(region("turf:3", "Eastside", 7, 100, PlaceRegion.TAG_TURF, PlaceRegion.TAG_HIDEOUT));

		assertEquals(Optional.of(new TurfPlace(3, 7, "Eastside")), lookup.at(at));
	}

	@Test
	@DisplayName("an unowned turf is not a hot turf (owner NO_OWNER) while an owned one next to it still resolves")
	void unownedTurfIsEmpty() {
		regions.add(region("turf:4", "Wasteland", PlaceRegion.NO_OWNER, 100, PlaceRegion.TAG_TURF));
		assertTrue(lookup.at(at).isEmpty());

		regions.add(region("turf:5", "Docks", 2, 200, PlaceRegion.TAG_TURF, PlaceRegion.TAG_HIDEOUT));
		assertEquals(Optional.of(new TurfPlace(5, 2, "Docks")), lookup.at(at));
	}

	@Test
	@DisplayName("a smaller admin or hideout region over the turf does not hide it: the first TURF-tagged owned region wins")
	void smallerNonTurfRegionIsSkipped() {
		regions.add(region("copsncrooks:9", "Station", 7, 10, PlaceRegion.TAG_HIDEOUT));
		regions.add(region("waypoint:2", "Spawn", 7, 20));
		regions.add(region("turf:3", "Eastside", 7, 100, PlaceRegion.TAG_TURF));

		assertEquals(Optional.of(new TurfPlace(3, 7, "Eastside")), lookup.at(at));
	}

	@Test
	@DisplayName("an owned region that is not a turf (no turf tag, or an id outside turf:<n>) is ignored")
	void ownedNonTurfRegionIsIgnored() {
		regions.add(region("waypoint:2", "Camp", 7, 20, PlaceRegion.TAG_HIDEOUT));
		regions.add(region("turf:abc", "Broken", 7, 30, PlaceRegion.TAG_TURF));
		regions.add(region("other:6", "Tagged", 7, 40, PlaceRegion.TAG_TURF));
		assertTrue(lookup.at(at).isEmpty());

		regions.add(region("turf:8", "Real", 7, 50, PlaceRegion.TAG_TURF));
		assertEquals(Optional.of(new TurfPlace(8, 7, "Real")), lookup.at(at));
	}

	@Test
	@DisplayName("with two overlapping owned turfs the smallest footprint wins, as PlaceNames sorts them")
	void smallestOwnedTurfWins() {
		regions.add(region("turf:1", "Big", 1, 500, PlaceRegion.TAG_TURF));
		regions.add(region("turf:2", "Small", 2, 50, PlaceRegion.TAG_TURF));

		assertEquals(Optional.of(new TurfPlace(2, 2, "Small")), lookup.at(at));
	}

	@Test
	@DisplayName("a null location, or a location with a null world, is empty even when a region exists")
	void nullLocationAndNullWorld() {
		regions.add(region("turf:3", "Eastside", 7, 100, PlaceRegion.TAG_TURF));
		assertEquals(Optional.of(new TurfPlace(3, 7, "Eastside")), lookup.at(at));

		Location noWorld = mock(Location.class);
		when(noWorld.getWorld()).thenReturn(null);

		assertTrue(lookup.at(null).isEmpty());
		assertTrue(lookup.at(noWorld).isEmpty());
	}
}
