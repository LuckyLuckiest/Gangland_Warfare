package org.luckyraven.gangland.copsncrooks.npc.police.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.config.ConfigDocument;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.StringReader;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * 0.23.0 seam judge-fix r1: two chopper config edge cases the first review found.
 */
@DisplayName("YamlCopConfigProvider - seam judge-fix r1")
class YamlCopConfigProviderSeamR1Test {

	private static final String TIERS = """
			   Tiers:
			      1:
			         Display_Name: "&9Officer"
			         Health: 20.0
			         Damage: 2.0
			""";

	@Test
	@DisplayName("a negative Second_Min_Level means never (0), not a second chopper at Min_Level")
	void negativeSecondMinLevel_isNever() {
		assertEquals(0, parse("Cops:\n   Chopper:\n      Second_Min_Level: -1\n" + TIERS).getChopperSettings().secondMinLevel());
		assertEquals(0, new ChopperSettings(true, 3, -4, 25.0, 12.0, 30.0, 48.0, 24.0, 15, 96.0, 30, 8, null).secondMinLevel());
	}

	@Test
	@DisplayName("an empty or all-dropped Parts list keeps the DEFAULT parts (never an invisible chopper)")
	void emptyOrAllDroppedParts_keepDefaultParts() {
		ChopperSettings emptyList = parse("Cops:\n   Chopper:\n      Parts: []\n" + TIERS).getChopperSettings();
		assertFalse(emptyList.parts().isEmpty(), "empty Parts list");
		assertEquals(ChopperSettings.DEFAULT.parts(), emptyList.parts());

		ChopperSettings allDropped = parse("""
				Cops:
				   Chopper:
				      Parts:
				         - Material: GRAY_CONCRETE
				           Right: 5.0
				           Up: 0.0
				           Forward: 0.0
				""" + TIERS).getChopperSettings();
		assertEquals(ChopperSettings.DEFAULT.parts(), allDropped.parts());
	}

	private static CopConfigProvider parse(String yaml) {
		ConfigReport   report   = new ConfigReport();
		ConfigDocument document = new ConfigParser().parse(Path.of("cops.yml"), new StringReader(yaml), report);
		return new YamlCopConfigProvider(NodeReader.of(document.root(), report), report, null, null);
	}
}
