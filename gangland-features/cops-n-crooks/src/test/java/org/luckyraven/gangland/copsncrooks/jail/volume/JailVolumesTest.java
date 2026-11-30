package org.luckyraven.gangland.copsncrooks.jail.volume;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes.Part;
import org.luckyraven.gangland.copsncrooks.place.AdminRegion;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * P-JAIL-1: a jail's cell block, quarry and yard are admin regions named {@code jail-<id>-<part>} tagged
 * {@code jail_<part>}; the cell block is also {@code restricted} so storming it is trespass.
 */
@DisplayName("JailVolumes - admin regions named jail-<id>-<part>")
class JailVolumesTest {

	private JailTestSupport support;
	private JailVolumes     volumes;

	@BeforeEach
	void setUp() {
		support = new JailTestSupport();
		volumes = support.volumes;
	}

	@Test
	@DisplayName("a region jail-1-quarry tagged jail_quarry contains a point inside it; another jail id does not")
	void containsByPart() {
		support.regions.create("jail-1-quarry", support.at(0, 60, 0), support.at(10, 70, 10), "jail_quarry");

		assertTrue(volumes.contains(1, Part.QUARRY, support.at(5, 65, 5)));
		assertFalse(volumes.contains(2, Part.QUARRY, support.at(5, 65, 5)), "jail 2 has no quarry");
		assertFalse(volumes.contains(1, Part.YARD, support.at(5, 65, 5)), "jail 1 has no yard");
		assertFalse(volumes.contains(1, Part.QUARRY, support.at(50, 65, 5)), "outside the cuboid");
	}

	@Test
	@DisplayName("a region with the right tag but another name is not that jail's volume")
	void nameMustMatchTheJailId() {
		support.regions.create("somewhere-else", support.at(0, 60, 0), support.at(10, 70, 10), "jail_quarry");

		assertFalse(volumes.contains(1, Part.QUARRY, support.at(5, 65, 5)));
	}

	@Test
	@DisplayName("a point in another world, and a location with no world, are outside")
	void otherWorldAndNullWorldAreOutside() {
		support.regions.create("jail-1-yard", support.at(0, 60, 0), support.at(10, 70, 10), "jail_yard");
		World nether = mock(World.class);
		when(nether.getName()).thenReturn("nether");

		assertFalse(volumes.contains(1, Part.YARD, new Location(nether, 5, 65, 5)));
		assertFalse(volumes.contains(1, Part.YARD, new Location(null, 5, 65, 5)));
	}

	@Test
	@DisplayName("list names the parts a jail has, in CELLS, QUARRY, YARD order")
	void listsExistingParts() {
		support.regions.create("jail-3-yard", support.at(0, 60, 0), support.at(4, 64, 4), "jail_yard");
		support.regions.create("jail-3-cells", support.at(10, 60, 0), support.at(14, 64, 4), "jail_cells");
		support.regions.create("jail-4-quarry", support.at(20, 60, 0), support.at(24, 64, 4), "jail_quarry");

		assertEquals(List.of(Part.CELLS, Part.YARD), volumes.list(3));
		assertEquals(List.of(Part.QUARRY), volumes.list(4));
		assertTrue(volumes.list(5).isEmpty());
	}

	@Test
	@DisplayName("save stores a tagged region named jail-<id>-<part>")
	void saveCreatesTheNamedTaggedRegion() {
		AdminRegion region = volumes.save(1, Part.QUARRY, support.at(0, 60, 0), support.at(10, 70, 10));

		assertEquals("jail-1-quarry", region.getName());
		assertTrue(region.getTags().contains("jail_quarry"), region.getTags().toString());
		assertEquals(1, support.regions.withTag("jail_quarry").size());
		assertTrue(volumes.contains(1, Part.QUARRY, support.at(5, 65, 5)));
	}

	@Test
	@DisplayName("saving a part again replaces the old region, it does not add a second")
	void saveReplacesTheOldVolume() {
		volumes.save(1, Part.YARD, support.at(0, 60, 0), support.at(10, 70, 10));
		volumes.save(1, Part.YARD, support.at(100, 60, 100), support.at(110, 70, 110));

		assertEquals(1, support.regions.withTag("jail_yard").size());
		assertFalse(volumes.contains(1, Part.YARD, support.at(5, 65, 5)), "the old yard is gone");
		assertTrue(volumes.contains(1, Part.YARD, support.at(105, 65, 105)));
	}

	@Test
	@DisplayName("the cell block is also tagged restricted, and saving it again leaves one restricted region")
	void cellsAreAlsoRestricted() {
		volumes.save(1, Part.CELLS, support.at(0, 60, 0), support.at(10, 70, 10));
		volumes.save(1, Part.CELLS, support.at(20, 60, 0), support.at(30, 70, 10));

		List<AdminRegion> restricted = support.regions.withTag("restricted");
		assertEquals(1, restricted.size(), "one restricted companion after a replace");
		assertEquals(20, restricted.get(0).getMinX());
		assertEquals(30, restricted.get(0).getMaxX());
		assertEquals(1, support.regions.withTag("jail_cells").size());
		assertEquals(List.of(Part.CELLS), volumes.list(1), "the companion is not a part of its own");
	}

	@Test
	@DisplayName("quarry and yard are not restricted")
	void quarryAndYardAreNotRestricted() {
		volumes.save(1, Part.QUARRY, support.at(0, 60, 0), support.at(10, 70, 10));
		volumes.save(1, Part.YARD, support.at(20, 60, 0), support.at(30, 70, 10));

		assertTrue(support.regions.withTag("restricted").isEmpty());
	}

	@Test
	@DisplayName("corners in different worlds, or with no world, are refused and nothing is saved")
	void badCornersAreRefused() {
		World nether = mock(World.class);
		when(nether.getName()).thenReturn("nether");

		assertThrows(IllegalArgumentException.class,
		             () -> volumes.save(1, Part.CELLS, support.at(0, 60, 0), new Location(nether, 5, 65, 5)));
		assertThrows(IllegalArgumentException.class,
		             () -> volumes.save(1, Part.CELLS, new Location(null, 0, 60, 0), support.at(5, 65, 5)));
		assertTrue(support.regions.all().isEmpty());
	}

	@Test
	@DisplayName("Part names: lower, tag and region name")
	void partNames() {
		assertEquals("quarry", Part.QUARRY.lower());
		assertEquals("jail_yard", Part.YARD.tag());
		assertEquals("jail-7-cells", Part.CELLS.regionName(7));
	}
}
