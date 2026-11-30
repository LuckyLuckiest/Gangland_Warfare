package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.StringReader;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.22.0 roadblocks.yml: the in-code default (equal to the shipped file) and the parse of every key. */
@DisplayName("RoadblockSettings")
class RoadblockSettingsTest {

	static NodeReader read(String yaml, ConfigReport report) {
		return NodeReader.of(new ConfigParser().parse(Path.of("roadblocks.yml"), new StringReader(yaml), report).root(),
		                     report);
	}

	@Test
	@DisplayName("DEFAULT equals the shipped file: enabled, 3 stars, 6.0 b/s, 40 ahead, 5 wide, SPRUCE_FENCE, 60 s, 2 cops, 45 s, the road list, spike 4/30/5/TRIPWIRE/0.5/50/60")
	void defaultEqualsShipped() {
		assertEquals(RoadblockFixture.SHIPPED, RoadblockSettings.DEFAULT);
	}

	@Test
	@DisplayName("a null root, or a file with no Roadblock block, is the default")
	void missingBlockIsDefault() {
		assertEquals(RoadblockSettings.DEFAULT, RoadblockSettings.parse(null));
		assertEquals(RoadblockSettings.DEFAULT, RoadblockSettings.parse(read("Other:\n   Key: 1\n", new ConfigReport())));
	}

	@Test
	@DisplayName("a partial file keeps the default for every missing key, the Spike block included")
	void partialFileKeepsDefaults() {
		ConfigReport report = new ConfigReport();

		RoadblockSettings parsed = RoadblockSettings.parse(
				read("Roadblock:\n   Staff_Cops: 4\n   Spike:\n      Min_Stars: 5\n", report));

		assertTrue(report.isEmpty(), () -> "issues: " + report.issues());
		RoadblockSettings s = RoadblockFixture.SHIPPED;
		assertEquals(new RoadblockSettings(true, 3, 6.0, 40, 160, 8, 5, "SPRUCE_FENCE", 60, 4, 45, s.roadMaterials(),
		                                   new RoadblockSettings.Spike(5, 30, 160, 8, 5, "TRIPWIRE", 0.5, 50, 60)), parsed);
	}

	@Test
	@DisplayName("every key is read: switches, stars, speeds, distances, widths, materials, times, staff, the road list and the spike block")
	void everyKeyIsRead() {
		String yaml = """
		              Roadblock:
		                 Enabled: false
		                 Min_Stars: 2
		                 Min_Speed: 9.5
		                 Distance_Ahead: 25
		                 Max_Distance_Ahead: 90
		                 Search_Step: 6
		                 Width: 3
		                 Barrier_Material: OAK_FENCE
		                 Restore_Seconds: 30
		                 Staff_Cops: 4
		                 Cooldown_Seconds: 20
		                 Road_Materials:
		                    - STONE
		                    - DIRT
		                 Spike:
		                    Min_Stars: 5
		                    Distance_Ahead: 20
		                    Max_Distance_Ahead: 70
		                    Search_Step: 4
		                    Width: 3
		                    Material: COBWEB
		                    Speed_Multiplier: 0.25
		                    Durability_Cost: 80
		                    Restore_Seconds: 15
		              """;
		ConfigReport report = new ConfigReport();

		RoadblockSettings parsed = RoadblockSettings.parse(read(yaml, report));

		assertTrue(report.isEmpty(), () -> "issues: " + report.issues());
		assertEquals(new RoadblockSettings(false, 2, 9.5, 25, 90, 6, 3, "OAK_FENCE", 30, 4, 20, List.of("STONE", "DIRT"),
		                                   new RoadblockSettings.Spike(5, 20, 70, 4, 3, "COBWEB", 0.25, 80, 15)), parsed);
	}

	@Test
	@DisplayName("C-69: a Max_Distance_Ahead below Distance_Ahead is lifted to it (only the nearest distance is tried), for the barrier and the spike")
	void maxBelowNearest_liftedToNearest() {
		RoadblockSettings parsed = RoadblockSettings.parse(read("""
		                                                       Roadblock:
		                                                          Distance_Ahead: 50
		                                                          Max_Distance_Ahead: 20
		                                                          Spike:
		                                                             Distance_Ahead: 30
		                                                             Max_Distance_Ahead: 10
		                                                       """, new ConfigReport()));

		assertEquals(50, parsed.maxDistanceAhead());
		assertEquals(30, parsed.spike().maxDistanceAhead());
		assertEquals(8, parsed.searchStep());
	}

	@Test
	@DisplayName("an empty Road_Materials list means any solid block (kept empty, not the default list)")
	void emptyRoadList_staysEmpty() {
		RoadblockSettings parsed = RoadblockSettings.parse(read("Roadblock:\n   Road_Materials: []\n", new ConfigReport()));

		assertEquals(List.of(), parsed.roadMaterials());
	}

	@Test
	@DisplayName("an omitted Road_Materials keeps the default road list")
	void omittedRoadList_isDefault() {
		RoadblockSettings parsed = RoadblockSettings.parse(read("Roadblock:\n   Width: 7\n", new ConfigReport()));

		assertEquals(RoadblockFixture.SHIPPED.roadMaterials(), parsed.roadMaterials());
		assertEquals(7, parsed.width());
	}
}
