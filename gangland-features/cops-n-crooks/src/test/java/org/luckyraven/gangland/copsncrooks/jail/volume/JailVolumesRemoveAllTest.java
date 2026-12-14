package org.luckyraven.gangland.copsncrooks.jail.volume;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes.Part;
import org.luckyraven.gangland.copsncrooks.place.AdminRegion;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.23.2 (P-N05-4): {@code JailVolumes.removeAll(jailId)} drops the three parts and the cells-restricted companion. */
@DisplayName("JailVolumes.removeAll")
class JailVolumesRemoveAllTest {

	private JailTestSupport support;
	private JailVolumes     volumes;

	@BeforeEach
	void setUp() {
		support = new JailTestSupport();
		volumes = support.volumes;
	}

	private List<String> names() {
		return support.regions.all().stream().map(AdminRegion::getName).toList();
	}

	@Test
	@DisplayName("jail-2-cells, -cells-restricted, -quarry and -yard all go; jail-3-cells stays; the count is 4")
	void removeAll_removesThreePartsAndTheRestrictedCompanion() {
		volumes.save(2, Part.CELLS, support.at(0, 60, 0), support.at(5, 70, 5));
		volumes.save(2, Part.QUARRY, support.at(0, 60, 10), support.at(5, 70, 15));
		volumes.save(2, Part.YARD, support.at(0, 60, 20), support.at(5, 70, 25));
		volumes.save(3, Part.CELLS, support.at(50, 60, 0), support.at(55, 70, 5));

		int removed = volumes.removeAll(2);

		assertEquals(4, removed);
		assertTrue(names().stream().noneMatch(name -> name.startsWith("jail-2-")), names().toString());
		assertEquals(List.of(Part.CELLS), volumes.list(3));
		assertTrue(names().contains("jail-3-cells"));
		assertTrue(names().contains("jail-3-cells-restricted"));
		assertTrue(volumes.list(2).isEmpty());
	}

	@Test
	@DisplayName("only the parts that exist are counted: a lone quarry is 1")
	void removeAll_countsOnlyWhatExists() {
		volumes.save(2, Part.QUARRY, support.at(0, 60, 10), support.at(5, 70, 15));

		assertEquals(1, volumes.removeAll(2));
		assertTrue(names().isEmpty());
	}

	@Test
	@DisplayName("a jail without volumes is 0, and an id that is a prefix of another is not confused (jail 1 vs 12)")
	void removeAll_noVolumes_isZero_andIdsDoNotCollide() {
		volumes.save(12, Part.CELLS, support.at(0, 60, 0), support.at(5, 70, 5));

		assertEquals(0, volumes.removeAll(1));
		assertFalse(names().isEmpty());
		assertEquals(2, names().stream().filter(name -> name.startsWith("jail-12-")).count());
	}

	@Test
	@DisplayName("removing twice is safe: the second call removes nothing")
	void removeAll_twice_secondIsZero() {
		volumes.save(2, Part.CELLS, support.at(0, 60, 0), support.at(5, 70, 5));

		assertEquals(2, volumes.removeAll(2));
		assertEquals(0, volumes.removeAll(2));
	}
}
