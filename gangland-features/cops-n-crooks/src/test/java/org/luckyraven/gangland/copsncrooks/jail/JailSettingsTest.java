package org.luckyraven.gangland.copsncrooks.jail;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings.Commissary.Item;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.MappingNode;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.StringReader;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code Jail} of {@code copsncrooks/jail.yml}: the shipped defaults and how {@link JailSettings#parse} reads it. */
@DisplayName("JailSettings - defaults and parse")
class JailSettingsTest {

	private static NodeReader jail(String yaml) {
		ConfigReport report  = new ConfigReport();
		NodeReader   file    = NodeReader.of(new ConfigParser().parse(Path.of("jail.yml"), new StringReader(yaml), report)
		                                                     .root(), report);
		MappingNode  section = file.get("Jail").asMapping().orNull();
		return section == null ? null : NodeReader.of(section, report);
	}

	@Test
	@DisplayName("DEFAULT is the shipped Jail: quarry 5 s, half the sentence, 1 s pace; snacks 50/30/120; yard on")
	void defaultIsTheShippedBlock() {
		JailSettings d = JailSettings.DEFAULT;

		assertTrue(d.enabled());
		assertFalse(d.blindInJail());
		assertTrue(d.quarry().enabled());
		assertEquals(5, d.quarry().secondsPerBlock());
		assertEquals(0.5, d.quarry().maxShare());
		assertEquals(1000L, d.quarry().paceMillis());
		assertEquals(List.of("STONE", "COBBLESTONE", "ANDESITE", "DIORITE", "GRANITE"), d.quarry().materials());
		assertTrue(d.commissary().enabled());
		assertEquals(List.of(new Item("Bread", "BREAD", 1, 50.0), new Item("Apple", "APPLE", 1, 30.0),
		                     new Item("Cooked_Beef", "COOKED_BEEF", 1, 120.0)), d.commissary().items());
		assertTrue(d.yard().enabled());
	}

	@Test
	@DisplayName("a null section, and a section with no keys, read as DEFAULT")
	void nullAndEmptySectionAreDefault() {
		assertEquals(JailSettings.DEFAULT, JailSettings.parse(null));
		assertEquals(JailSettings.DEFAULT, JailSettings.parse(jail("Jail:\n   Enabled: true\n")));
	}

	@Test
	@DisplayName("every scalar knob is read")
	void readsEveryScalar() {
		JailSettings s = JailSettings.parse(jail("""
				Jail:
				   Enabled: false
				   Visuals:
				      Blind_In_Jail: true
				   Quarry:
				      Enabled: false
				      Seconds_Per_Block: 8
				      Max_Share: 0.25
				      Pace_Millis: 250
				   Commissary:
				      Enabled: false
				   Yard:
				      Enabled: false
				"""));

		assertFalse(s.enabled());
		assertTrue(s.blindInJail());
		assertFalse(s.quarry().enabled());
		assertEquals(8, s.quarry().secondsPerBlock());
		assertEquals(0.25, s.quarry().maxShare());
		assertEquals(250L, s.quarry().paceMillis());
		assertFalse(s.commissary().enabled());
		assertFalse(s.yard().enabled());
		assertEquals(JailSettings.DEFAULT.quarry().materials(), s.quarry().materials(), "unset keys keep the default");
	}

	@Test
	@DisplayName("Materials are upper-cased and an explicit empty list is respected")
	void materialsAreUpperCased() {
		JailSettings s = JailSettings.parse(jail("""
				Jail:
				   Quarry:
				      Materials:
				         - stone
				         - Deepslate
				"""));
		assertEquals(List.of("STONE", "DEEPSLATE"), s.quarry().materials());

		JailSettings none = JailSettings.parse(jail("""
				Jail:
				   Quarry:
				      Materials: []
				"""));
		assertTrue(none.quarry().materials().isEmpty());
	}

	@Test
	@DisplayName("Commissary.Items: one block-style entry per item, in file order, Amount defaulting to 1")
	void readsCommissaryItems() {
		JailSettings s = JailSettings.parse(jail("""
				Jail:
				   Commissary:
				      Items:
				         Soup:
				            Material: MUSHROOM_STEW
				            Price: 80
				         Pie:
				            Material: PUMPKIN_PIE
				            Amount: 2
				            Price: 45.5
				"""));

		assertEquals(List.of(new Item("Soup", "MUSHROOM_STEW", 1, 80.0), new Item("Pie", "PUMPKIN_PIE", 2, 45.5)),
		             s.commissary().items());
	}

	@Test
	@DisplayName("an item with no Material or no Price is skipped, not defaulted")
	void incompleteItemsAreSkipped() {
		JailSettings s = JailSettings.parse(jail("""
				Jail:
				   Commissary:
				      Items:
				         No_Material:
				            Price: 10
				         No_Price:
				            Material: BREAD
				         Good:
				            Material: APPLE
				            Price: 5
				"""));

		assertEquals(List.of(new Item("Good", "APPLE", 1, 5.0)), s.commissary().items());
	}

	@Test
	@DisplayName("an item with a negative Price or an Amount below 1 is skipped; a free item (Price 0) stays")
	void outOfRangeItemNumbersAreSkipped() {
		JailSettings s = JailSettings.parse(jail("""
				Jail:
				   Commissary:
				      Items:
				         Negative_Price:
				            Material: BREAD
				            Price: -5
				         Zero_Amount:
				            Material: BREAD
				            Amount: 0
				            Price: 5
				         Negative_Amount:
				            Material: BREAD
				            Amount: -3
				            Price: 5
				         Free:
				            Material: APPLE
				            Price: 0
				"""));

		assertEquals(List.of(new Item("Free", "APPLE", 1, 0.0)), s.commissary().items());
	}

	@Test
	@DisplayName("out-of-range numbers fall back to the shipped value (house idiom: min/max, one config.range report)")
	void outOfRangeFallsBackToDefault() {
		JailSettings bad = JailSettings.parse(jail("""
				Jail:
				   Quarry:
				      Seconds_Per_Block: 0
				      Max_Share: 5
				      Pace_Millis: -20
				"""));
		assertEquals(5, bad.quarry().secondsPerBlock());
		assertEquals(0.5, bad.quarry().maxShare());
		assertEquals(1000L, bad.quarry().paceMillis());

		JailSettings negative = JailSettings.parse(jail("""
				Jail:
				   Quarry:
				      Max_Share: -1
				"""));
		assertEquals(0.5, negative.quarry().maxShare());
	}

	@Test
	@DisplayName("the range edges are allowed: Max_Share 0 and 1, Pace_Millis 0, Seconds_Per_Block 1")
	void rangeEdgesAreAllowed() {
		JailSettings edges = JailSettings.parse(jail("""
				Jail:
				   Quarry:
				      Seconds_Per_Block: 1
				      Max_Share: 1
				      Pace_Millis: 0
				"""));
		assertEquals(1, edges.quarry().secondsPerBlock());
		assertEquals(1.0, edges.quarry().maxShare());
		assertEquals(0L, edges.quarry().paceMillis());

		JailSettings none = JailSettings.parse(jail("""
				Jail:
				   Quarry:
				      Max_Share: 0
				"""));
		assertEquals(0.0, none.quarry().maxShare());
	}

	@Test
	@DisplayName("the master switch turns the three volume features off, each switch turns only its own")
	void activeHelpers() {
		JailSettings on = JailTestSupport.shipped();
		assertTrue(on.quarryActive());
		assertTrue(on.commissaryActive());
		assertTrue(on.yardActive());

		JailSettings master = new JailSettings(false, false, on.quarry(), on.commissary(), on.yard());
		assertFalse(master.quarryActive());
		assertFalse(master.commissaryActive());
		assertFalse(master.yardActive());

		JailSettings quarryOff = new JailSettings(true, false, new JailSettings.Quarry(false, 5, 0.5, 1000L, List.of()),
		                                          on.commissary(), on.yard());
		assertFalse(quarryOff.quarryActive());
		assertTrue(quarryOff.commissaryActive());
		assertTrue(quarryOff.yardActive());
	}

	@Test
	@DisplayName("a Jail section that is not a mapping is no section: DEFAULT")
	void scalarSectionIsDefault() {
		assertNull(jail("Jail: 3\n"));
		assertEquals(JailSettings.DEFAULT, JailSettings.parse(jail("Jail: 3\n")));
	}
}
