package org.luckyraven.gangland.copsncrooks.jail;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.MappingNode;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.StringReader;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code Jail.Jailbreak} of {@code jail.yml}: the defaults, how {@link JailSettings#parse} reads it and the helpers. */
@DisplayName("JailSettings.Jailbreak - defaults, parse, helpers")
class JailbreakSettingsTest {

	private static NodeReader jail(String yaml) {
		ConfigReport report  = new ConfigReport();
		NodeReader   file    = NodeReader.of(new ConfigParser().parse(Path.of("jail.yml"), new StringReader(yaml), report)
		                                                     .root(), report);
		MappingNode  section = file.get("Jail").asMapping().orNull();
		return section == null ? null : NodeReader.of(section, report);
	}

	@Test
	@DisplayName("DEFAULT.jailbreak is the shipped block: on, CRACKED_STONE_BRICKS, 8 s, smuggling on")
	void defaultIsTheShippedBlock() {
		JailSettings.Jailbreak d = JailSettings.DEFAULT.jailbreak();

		assertTrue(d.enabled());
		assertEquals("CRACKED_STONE_BRICKS", d.wallMaterial());
		assertEquals(8, d.holdSeconds());
		assertTrue(d.smuggleLockpicks());
		assertEquals(JailSettings.Jailbreak.DEFAULT, d);
	}

	@Test
	@DisplayName("the five-argument constructor (no Jailbreak block) takes the jailbreak defaults")
	void shortConstructorTakesDefaults() {
		JailSettings shipped = JailTestSupport.shipped();

		assertEquals(JailSettings.Jailbreak.DEFAULT, shipped.jailbreak());
		assertTrue(shipped.jailbreak().enabled());
	}

	@Test
	@DisplayName("a null section, and a section without a Jailbreak block, read the jailbreak default")
	void missingBlockIsDefault() {
		assertTrue(JailSettings.parse(null).jailbreak().enabled(), "the default is on");
		assertEquals(JailSettings.Jailbreak.DEFAULT, JailSettings.parse(null).jailbreak());
		assertEquals(JailSettings.Jailbreak.DEFAULT,
		             JailSettings.parse(jail("Jail:\n   Enabled: true\n")).jailbreak());
	}

	@Test
	@DisplayName("every Jailbreak knob is read; Wall_Material is upper-cased")
	void readsEveryKnob() {
		JailSettings.Jailbreak j = JailSettings.parse(jail("""
				Jail:
				   Jailbreak:
				      Enabled: false
				      Wall_Material: cracked_deepslate_bricks
				      Hold_Seconds: 3
				      Smuggle_Lockpicks: false
				""")).jailbreak();

		assertFalse(j.enabled());
		assertEquals("CRACKED_DEEPSLATE_BRICKS", j.wallMaterial());
		assertEquals(3, j.holdSeconds());
		assertFalse(j.smuggleLockpicks());
	}

	@Test
	@DisplayName("an unset key keeps its default; Hold_Seconds below 1 falls back to the default")
	void partialAndOutOfRange() {
		JailSettings.Jailbreak partial = JailSettings.parse(jail("""
				Jail:
				   Jailbreak:
				      Hold_Seconds: 0
				      Smuggle_Lockpicks: false
				""")).jailbreak();

		assertEquals(8, partial.holdSeconds(), "0 s would break out instantly: default");
		assertTrue(partial.enabled(), "unset Enabled keeps the default");
		assertEquals("CRACKED_STONE_BRICKS", partial.wallMaterial());
		assertFalse(partial.smuggleLockpicks());
	}

	@Test
	@DisplayName("jailbreakActive needs the master switch and Jailbreak.Enabled")
	void jailbreakActiveHelper() {
		JailSettings on = JailTestSupport.shipped();
		assertTrue(on.jailbreakActive());

		assertFalse(new JailSettings(false, false, on.quarry(), on.commissary(), on.yard(), on.jailbreak())
				            .jailbreakActive(), "master switch off");
		assertFalse(new JailSettings(true, false, on.quarry(), on.commissary(), on.yard(),
		                             new JailSettings.Jailbreak(false, "CRACKED_STONE_BRICKS", 8, true))
				            .jailbreakActive(), "Jailbreak.Enabled false");
	}

	@Test
	@DisplayName("smuggleActive needs jailbreakActive and Smuggle_Lockpicks")
	void smuggleActiveHelper() {
		JailSettings on = JailTestSupport.shipped();
		assertTrue(on.smuggleActive());

		assertFalse(new JailSettings(true, false, on.quarry(), on.commissary(), on.yard(),
		                             new JailSettings.Jailbreak(true, "CRACKED_STONE_BRICKS", 8, false))
				            .smuggleActive(), "Smuggle_Lockpicks false");
		assertFalse(new JailSettings(true, false, on.quarry(), on.commissary(), on.yard(),
		                             new JailSettings.Jailbreak(false, "CRACKED_STONE_BRICKS", 8, true))
				            .smuggleActive(), "Jailbreak.Enabled false");
		assertFalse(new JailSettings(false, false, on.quarry(), on.commissary(), on.yard(), on.jailbreak())
				            .smuggleActive(), "master switch off");
	}
}
