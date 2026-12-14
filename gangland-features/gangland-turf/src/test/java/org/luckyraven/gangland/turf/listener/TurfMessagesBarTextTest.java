package org.luckyraven.gangland.turf.listener;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.turf.config.TurfMessages;
import org.luckyraven.gangland.turf.contract.TurfMessageContract;
import org.luckyraven.gangland.turf.support.TurfTextFixture;
import org.luckyraven.gangland.turf.support.YamlFixture;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * T-1217 / T-1216 (D-04): the shipped YAML says the stall clock is total time since the start, and carries the five
 * new alert and digest keys. A missing key makes text() return the sentinel fallback, which these tests reject.
 */
@DisplayName("Turf YAML - stall rule text counts in total; abandoned and over-cap lines ship")
class TurfMessagesBarTextTest {

	private static final String SENTINEL = "@@missing@@";

	@TempDir(cleanup = CleanupMode.NEVER)
	Path tempDir;

	private MockedStatic<Settings> staticSettings;
	private TurfMessages           messages;

	@BeforeEach
	void setUp() throws IOException {
		staticSettings = TurfTextFixture.stubMoneySymbol();
		messages       = TurfTextFixture.messages(tempDir, mock(TurfMessageContract.class));
	}

	@AfterEach
	void tearDown() {
		staticSettings.close();
	}

	@Test
	@DisplayName("barMaxContest_saysInTotal: the shipped rules line says in total and no longer says goes nowhere")
	void barMaxContest_saysInTotal() {
		String line = messages.text("Rules.Bar_Max_Contest", SENTINEL, "max_contest", "10m");

		assertTrue(line.contains("in total"), line);
		assertTrue(line.contains("10m"), line);
		assertFalse(line.contains("goes nowhere"), line);
	}

	@Test
	@DisplayName("the five new keys ship in turf_messages.yml")
	void newKeys_ship() {
		for (String key : new String[]{"Alerts.Over_Cap", "Alerts.Abandoned_Owner", "Alerts.Abandoned_Attacker",
		                               "Digest.Abandoned", "Digest.Over_Cap"}) {
			assertNotEquals(SENTINEL, messages.text(key, SENTINEL), key);
		}
	}

	@Test
	@DisplayName("the abandoned lines name the gang and the turf; over-cap names the cap")
	void newKeys_haveTheirPlaceholders() {
		assertTrue(messages.text("Alerts.Abandoned_Owner", SENTINEL, "gang", "Rats", "turf", "Docks")
		                   .contains("Rats abandoned the attack on Docks"));
		assertTrue(messages.text("Alerts.Over_Cap", SENTINEL, "turf", "Docks", "cap", 3).contains("(3)"));
	}

	@Test
	@DisplayName("turf_rules.yml says above Max_Contest_Minutes that a capture ends in total, and the value stays 10")
	void rulesYaml_commentSaysInTotal() throws IOException {
		String yaml  = YamlFixture.shipped("/turf/turf_rules.yml");
		int    index = yaml.indexOf("Max_Contest_Minutes:");
		String above = yaml.substring(Math.max(0, index - 300), index);

		assertTrue(above.contains("in total"), above);
		assertTrue(yaml.contains("Max_Contest_Minutes: 10"));
	}
}
