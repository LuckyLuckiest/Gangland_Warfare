package org.luckyraven.gangland.copsncrooks.npc.police.radio;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.testkit.PluginMocks;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("CopRadioMessages — Lines.<key> pool, root special keys, empty means silent, English fallback, es resolves")
class CopRadioMessagesTest {

	@TempDir
	Path tempDir;

	@Test
	@DisplayName("lines(key) reads Lines.<key>; Format/Compass/Sides read at the document root")
	void linesAndRootKeys_parsed() throws IOException {
		CopRadioMessages messages = build("""
				Format: "&9&l[RADIO] &b%unit%&8: &7%line%"
				Compass:
				   - "north"
				Sides:
				   - "front"
				Lines:
				   Contact:
				      - "Contact! %direction%!"
				""");

		assertEquals(List.of("Contact! %direction%!"), messages.lines("Contact"));
		assertEquals(List.of("&9&l[RADIO] &b%unit%&8: &7%line%"), messages.lines("Format"));
		assertEquals(List.of("north"), messages.lines("Compass"));
		assertEquals(List.of("front"), messages.lines("Sides"));
	}

	@Test
	@DisplayName("an explicit empty list is honoured as silent, not replaced by the English fallback")
	void explicitEmptyList_isSilent() throws IOException {
		CopRadioMessages messages = build("""
				Lines:
				   Ack: []
				""");

		assertTrue(messages.lines("Ack").isEmpty());
	}

	@Test
	@DisplayName("a key missing from the file falls back to the hardcoded English default")
	void missingKey_fallsBackToEnglishDefault() throws IOException {
		CopRadioMessages messages = build("Lines: {}\n");

		assertFalse(messages.lines("Responding").isEmpty());
		assertTrue(messages.lines("Responding").get(0).contains("%unit%"));
	}

	@Test
	@DisplayName("an unrecognised key is silent, not an error")
	void unknownKey_isSilent() throws IOException {
		CopRadioMessages messages = build("Lines: {}\n");

		assertTrue(messages.lines("Not_A_Real_Signal").isEmpty());
	}

	@Test
	@DisplayName("Settings.Language 'es' resolves cop_radio_messages_es.yml")
	void languageEs_resolvesSpanishFile() throws IOException {
		initializeSettingsLanguage("es");

		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		writeFile(fileManager, plugin, "cop_radio_messages.yml", "Lines:\n   Contact:\n      - \"en\"\n");
		writeFile(fileManager, plugin, "cop_radio_messages_es.yml", "Lines:\n   Contact:\n      - \"es\"\n");

		CopRadioMessages messages = new CopRadioMessages(fileManager);

		assertEquals(List.of("es"), messages.lines("Contact"));
	}

	@Test
	@DisplayName("Fall_Back, In_Cover (retreat to cover), Commander_Down and the field-care lines have English defaults and lines in both shipped files")
	void retreatLines_presentInDefaultsAndShippedFiles() throws IOException {
		String[]         keys     = {"Fall_Back", "In_Cover", "Commander_Down", "Hit", "Medic_Moving",
		                             "Covering_Fire", "Medic_Pinned", "Patched_Up"};
		CopRadioMessages fallback = build("Lines: {}\n");
		CopRadioMessages english  = build(shipped("copsncrooks/cop_radio_messages.yml"));

		initializeSettingsLanguage("es");
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		writeFile(fileManager, plugin, "cop_radio_messages.yml", shipped("copsncrooks/cop_radio_messages.yml"));
		writeFile(fileManager, plugin, "cop_radio_messages_es.yml", shipped("copsncrooks/cop_radio_messages_es.yml"));
		CopRadioMessages spanish = new CopRadioMessages(fileManager);

		for (String key : keys) {
			assertFalse(fallback.lines(key).isEmpty(), key);
			assertFalse(english.lines(key).isEmpty(), key);
			assertFalse(spanish.lines(key).isEmpty(), key);
			assertNotEquals(english.lines(key), spanish.lines(key), key);
		}
	}

	@Test
	@DisplayName("Regroup, Regroup_Push and Shots_Fired have lines in the code, English and Spanish, none needing a member")
	void newLines_exist_andNeedNoMember() throws IOException {
		CopRadioMessages fallback = build("Lines: {}\n");
		CopRadioMessages english  = build(shipped("copsncrooks/cop_radio_messages.yml"));
		String           spanish  = shipped("copsncrooks/cop_radio_messages_es.yml");

		for (String key : new String[]{"Regroup", "Regroup_Push", "Shots_Fired"}) {
			assertFalse(fallback.lines(key).isEmpty(), "default " + key);
			assertFalse(english.lines(key).isEmpty(), "English " + key);
			assertTrue(spanish.contains("\n   " + key + ":"), "Spanish " + key);
			assertTrue(fallback.lines(key).stream().noneMatch(line -> line.contains("%member%")), key);
			assertTrue(english.lines(key).stream().noneMatch(line -> line.contains("%member%")), key);
		}
	}

	@Test
	@DisplayName("Fall_Back no longer says \"I'm hit\": that is the field-care Hit line, and one hit crossing both thresholds must not say it twice")
	void fallBack_doesNotDuplicateHit() throws IOException {
		CopRadioMessages fallback = build("Lines: {}\n");
		CopRadioMessages english  = build(shipped("copsncrooks/cop_radio_messages.yml"));

		assertTrue(fallback.lines("Fall_Back").stream().noneMatch(line -> line.contains("I'm hit")));
		assertTrue(english.lines("Fall_Back").stream().noneMatch(line -> line.contains("I'm hit")));
	}

	@Test
	@DisplayName("the code defaults, the English file and the Spanish file carry the same line kinds, each with the same placeholders")
	void defaultsEnglishAndSpanish_haveParity() throws IOException {
		String english = shipped("copsncrooks/cop_radio_messages.yml");
		java.util.Set<String> keys = new java.util.TreeSet<>();
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^ {3}([A-Z][A-Za-z0-9_]+):\\s*$").matcher(
				english.substring(english.indexOf("\nLines:")));
		while (m.find()) keys.add(m.group(1));
		assertFalse(keys.isEmpty());

		CopRadioMessages fallback = build("Lines: {}\n");
		CopRadioMessages en       = build(english);
		initializeSettingsLanguage("es");
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		writeFile(fileManager, plugin, "cop_radio_messages.yml", english);
		writeFile(fileManager, plugin, "cop_radio_messages_es.yml", shipped("copsncrooks/cop_radio_messages_es.yml"));
		CopRadioMessages es = new CopRadioMessages(fileManager);

		for (String key : keys) {
			assertFalse(fallback.lines(key).isEmpty(), "no code default for " + key);
			assertFalse(es.lines(key).isEmpty(), "no Spanish lines for " + key);
			assertEquals(placeholders(fallback.lines(key)), placeholders(en.lines(key)), "default vs English: " + key);
			assertEquals(placeholders(en.lines(key)), placeholders(es.lines(key)), "English vs Spanish: " + key);
		}
	}

	/** What each caller fills beyond the radio's own %unit%, %target%, %distance%, %direction%, %side%, %tier%, %level%. */
	private static final Map<String, java.util.Set<String>> CALLER_EXTRAS = Map.ofEntries(
			Map.entry("Caller_911", java.util.Set.of("crime", "suspect")),
			Map.entry("Officer_Report", java.util.Set.of("reporter", "crime", "suspect")), Map.entry("Push", java.util.Set.of("member")), Map.entry("Flank_Left", java.util.Set.of("member")),
			Map.entry("Flank_Right", java.util.Set.of("member")), Map.entry("Man_Down", java.util.Set.of("member")),
			Map.entry("Leader_Down", java.util.Set.of("member")),
			Map.entry("Commander_Down", java.util.Set.of("member")),
			Map.entry("Pull_Back", java.util.Set.of("member", "role")),
			Map.entry("Hit", java.util.Set.of("health", "role")),
			Map.entry("Medic_Moving", java.util.Set.of("member", "eta", "role")),
			Map.entry("Covering_Fire", java.util.Set.of("role")),
			Map.entry("Medic_Pinned", java.util.Set.of("member", "role")),
			Map.entry("Medic_Treating", java.util.Set.of("member", "health", "role")),
			Map.entry("Patched_Up", java.util.Set.of("member", "health", "role")),
			Map.entry("Overwatch_Set", java.util.Set.of("role")), Map.entry("Marksman_Spotted", java.util.Set.of("role")),
			Map.entry("Marksman_Lost", java.util.Set.of("role")),
			Map.entry("Marksman_Reloading", java.util.Set.of("role")), Map.entry("Shield_Up", java.util.Set.of("role")),
			Map.entry("Flanking", java.util.Set.of("role")), Map.entry("Flanking_Undirected", java.util.Set.of("role")),
			Map.entry("Commander_Orders", java.util.Set.of("role")),
			Map.entry("Commander_Orders_Undirected", java.util.Set.of("role")),
			Map.entry("Commander_Orders_Basic", java.util.Set.of("role")),
			Map.entry("Status_Check", java.util.Set.of("role")),
			Map.entry("Dispatch_En_Route", java.util.Set.of("count", "station", "eta")),
			Map.entry("Wipe_Refill", java.util.Set.of("eta")),
			Map.entry("Negotiate", java.util.Set.of("seconds")),
			Map.entry("Chopper_Up", java.util.Set.of("callsign")), Map.entry("Chopper_Spotted", java.util.Set.of("callsign")),
			Map.entry("Chopper_Lost", java.util.Set.of("callsign")), Map.entry("Chopper_Down", java.util.Set.of("callsign")),
			Map.entry("Vehicle_Pursuit", java.util.Set.of("vehicle")), Map.entry("Pull_Over_Fled", java.util.Set.of("vehicle")),

			Map.entry("Suspect_Description", java.util.Set.of("suspect")));

	// %place% is supplied by every radio voice (Unknown_Place when no caller names one)
	private static final java.util.Set<String> ALWAYS = java.util.Set.of("%unit%", "%target%", "%distance%",
	                                                                      "%direction%", "%side%", "%tier%", "%level%",
	                                                                      "%place%");

	@Test
	@DisplayName("no variant of any line, in the code defaults, the English file or the Spanish file, names a placeholder its caller does not fill")
	void everyVariant_usesOnlyPlaceholdersItsCallerFills() throws IOException {
		String english = shipped("copsncrooks/cop_radio_messages.yml");
		java.util.Set<String> keys = new java.util.TreeSet<>();
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^ {3}([A-Z][A-Za-z0-9_]+):\\s*$").matcher(
				english.substring(english.indexOf("\nLines:")));
		while (m.find()) keys.add(m.group(1));

		CopRadioMessages fallback = build("Lines: {}\n");
		CopRadioMessages en       = build(english);
		initializeSettingsLanguage("es");
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		writeFile(fileManager, plugin, "cop_radio_messages.yml", english);
		writeFile(fileManager, plugin, "cop_radio_messages_es.yml", shipped("copsncrooks/cop_radio_messages_es.yml"));
		CopRadioMessages es = new CopRadioMessages(fileManager);

		for (String key : keys) {
			java.util.Set<String> filled = new java.util.HashSet<>(ALWAYS);
			CALLER_EXTRAS.getOrDefault(key, java.util.Set.of()).forEach(name -> filled.add("%" + name + "%"));
			for (CopRadioMessages source : List.of(fallback, en, es))
				for (String line : source.lines(key))
					for (String used : placeholders(List.of(line)))
						assertTrue(filled.contains(used), key + " uses " + used + " that no caller fills: " + line);
		}
	}

	private static final Map<String, String> NEW_LINES = Map.of(
			"Dispatch_Wanted", "All units, be advised: %target% is wanted in %place%, level %level%.",
			"Dispatch_En_Route", "%count% units en route from %station%, ETA %eta% s.",
			"Wipe_Refill", "Squad down. Backup inbound in %eta% s.",
			"Handoff", "Lost him heading %direction%. Units ahead, pick him up.",
			"Post_Up", "Holding the corner.",
			"Eyes_On", "Eyes on suspect near %place%, moving %direction%.",
			"Returning_To_Patrol", "Units returning to patrol.",
			"Contact_Lost", "Lost visual near %place%. Searching the last known position.");

	@Test
	@DisplayName("an upgraded file without the new keys still yields the 0.16 lines from the code defaults")
	void upgradedFile_withoutTheNewKeys_stillSpeaksThem() throws IOException {
		CopRadioMessages upgraded = build("""
				Lines:
				   Contact:
				      - "Contact!"
				""");

		NEW_LINES.forEach((key, text) -> assertEquals(List.of(text), upgraded.lines(key), key));
	}

	@Test
	@DisplayName("Speaker_Name is a root key: the default without it, and the bundled English file carries it")
	void speakerName_isARootKey_defaultAndShipped() throws IOException {
		List<String> def = List.of("{rank} {role} &f{name} &7#{number}");

		assertEquals(def, build("Lines: {}\n").lines("Speaker_Name"));
		assertEquals(def, build(shipped("copsncrooks/cop_radio_messages.yml")).lines("Speaker_Name"));
	}

	@Test
	@DisplayName("the Spanish file carries its own Speaker_Name root key: a Spanish server never reads the English key")
	void spanishFile_carriesItsOwnSpeakerName() throws IOException {
		String spanish = shipped("copsncrooks/cop_radio_messages_es.yml");

		assertTrue(spanish.contains("\nSpeaker_Name: "), "Spanish file has no Speaker_Name root key");
		assertEquals(List.of("{rank} {role} &f{name} &7#{number}"), build(spanish).lines("Speaker_Name"));
	}

	@Test
	@DisplayName("the bundled English file carries the 0.16 lines word for word")
	void bundledEnglish_carriesTheNewLines() throws IOException {
		CopRadioMessages english = build(shipped("copsncrooks/cop_radio_messages.yml"));

		NEW_LINES.forEach((key, text) -> assertEquals(List.of(text), english.lines(key), key));
		assertEquals(List.of("the area"), english.lines("Unknown_Place"));
	}

	@Test
	@DisplayName("Unknown_Place falls back to 'the area' without the key, and reads the file's word with it")
	void unknownPlace_fallsBackToTheArea() throws IOException {
		assertEquals(List.of("the area"), build("Lines: {}\n").lines("Unknown_Place"));
		assertEquals(List.of("la zona"), build("Unknown_Place: \"la zona\"\n").lines("Unknown_Place"));
	}

	// ---- 0.21.0 fnd-squad: the seven stand-off / breach lines ----

	private static final List<String> LINES_0_21 = List.of("Surrender_Accepted", "Standoff", "Negotiate", "Standoff_Over",
	                                                        "Stack_Up", "Breach", "Flashbang");

	@Test
	@DisplayName("0.21.0: each new key resolves to a non-empty list from the shipped English and Spanish files")
	void newLinesPresent() throws IOException {
		CopRadioMessages english = build(shipped("copsncrooks/cop_radio_messages.yml"));
		initializeSettingsLanguage("es");
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		writeFile(fileManager, plugin, "cop_radio_messages.yml", shipped("copsncrooks/cop_radio_messages.yml"));
		writeFile(fileManager, plugin, "cop_radio_messages_es.yml", shipped("copsncrooks/cop_radio_messages_es.yml"));
		CopRadioMessages spanish = new CopRadioMessages(fileManager);

		for (String key : LINES_0_21) {
			assertFalse(english.lines(key).isEmpty(), "English " + key);
			assertFalse(spanish.lines(key).isEmpty(), "Spanish " + key);
			assertNotEquals(english.lines(key), spanish.lines(key), "Spanish must be translated: " + key);
		}
	}

	@Test
	@DisplayName("T-362 P-STOFF-5: Standoff_Over fires at timeout while the squad moves in, so no line says patrol or stand down")
	void standoffOver_doesNotPromiseStandDown() throws IOException {
		CopRadioMessages fallback = build("Lines: {}\n");
		CopRadioMessages english = build(shipped("copsncrooks/cop_radio_messages.yml"));
		for (String line : concat(fallback.lines("Standoff_Over"), english.lines("Standoff_Over"))) {
			String lower = line.toLowerCase();
			assertFalse(lower.contains("patrol") || lower.contains("stand down"), line);
		}
		assertFalse(shipped("copsncrooks/cop_radio_messages_es.yml").contains("de vuelta a patrullar"));
		assertFalse(shipped("copsncrooks/cop_radio_messages_es.yml").contains("bajen la guardia"));
	}

	@Test
	@DisplayName("R2: Suspect_Bailed never says that he runs: he may have got out to give himself up")
	void suspectBailed_doesNotSayHeRuns() throws IOException {
		for (String line : concat(build("Lines: {}\n").lines("Suspect_Bailed"),
		                          build(shipped("copsncrooks/cop_radio_messages.yml")).lines("Suspect_Bailed"))) {
			assertFalse(line.toLowerCase().contains("run"), line);
		}
		String spanish = shipped("copsncrooks/cop_radio_messages_es.yml");
		assertFalse(spanish.contains("corriendo"), "the Spanish file");
	}

	private static List<String> concat(List<String> a, List<String> b) {
		List<String> all = new java.util.ArrayList<>(a);
		all.addAll(b);
		return all;
	}

	@Test
	@DisplayName("0.21.0 T-138: with no yaml keys at all (and with a pre-0.21 file), each new key is spoken from DEFAULT_LINES")
	void newLinesDefaultWithoutYaml() throws IOException {
		CopRadioMessages noKeys = build("Lines: {}\n");
		CopRadioMessages old    = build("""
				Lines:
				   Contact:
				      - "Contact!"
				   Resisting:
				      - "Suspect is resisting!"
				""");

		for (String key : LINES_0_21) {
			assertFalse(noKeys.lines(key).isEmpty(), "no code default for " + key);
			assertFalse(old.lines(key).isEmpty(), "pre-0.21 file: no code default for " + key);
			assertEquals(noKeys.lines(key), old.lines(key), key);
		}
	}

	@Test
	@DisplayName("0.21.0: Negotiate carries %seconds% in the default, English and Spanish; the other six name no %member% or %seconds%")
	void negotiate_usesSeconds_othersUseNothingExtra() throws IOException {
		CopRadioMessages fallback = build("Lines: {}\n");
		CopRadioMessages english  = build(shipped("copsncrooks/cop_radio_messages.yml"));
		CopRadioMessages spanish  = build(shipped("copsncrooks/cop_radio_messages_es.yml"));

		for (CopRadioMessages source : List.of(fallback, english, spanish)) {
			assertTrue(source.lines("Negotiate").stream().allMatch(line -> line.contains("%seconds%")),
			           "every Negotiate variant shows the countdown");
			for (String key : LINES_0_21) {
				if (key.equals("Negotiate")) continue;
				assertTrue(source.lines(key).stream().noneMatch(line -> line.contains("%member%") || line.contains("%seconds%")),
				           key);
				assertFalse(source.lines(key).isEmpty(), key);
			}
		}
	}

	@Test
	@DisplayName("0.21.0: the seven keys are appended at the end of Lines in both shipped files under a '# 0.21.0' comment")
	void newLines_appendedAtEndOfBothFiles() throws IOException {
		for (String resource : List.of("copsncrooks/cop_radio_messages.yml", "copsncrooks/cop_radio_messages_es.yml")) {
			String yaml = shipped(resource);
			int    mark = yaml.indexOf("# 0.21.0");
			assertTrue(mark > 0, resource + " has no '# 0.21.0' comment");
			int previous = mark;
			for (String key : LINES_0_21) {
				int at = yaml.indexOf("\n   " + key + ":");
				assertTrue(at > previous, resource + ": " + key + " must follow the previous 0.21.0 key, after the comment");
				previous = at;
			}
		}
	}

	/** 0.24.0: the eight lines of a chase with a car and of an arrest, by the first wording of the design. */
	private static final Map<String, String> LINES_0_24 = Map.of(
			"Vehicle_Pursuit", "In pursuit of a %vehicle%, heading %direction%.",
			"Suspect_Bailed", "He's out of the car, on foot!",
			"Roadblock_Set", "Roadblock is up near %place%.",
			"Spikes_Hit", "Spikes got him, his tyres are gone!",
			"Pull_Over_Fled", "He ran the stop, %vehicle%, heading %direction%.",
			"Out_Of_Car", "Out of the car, hands where I can see them!",
			"Cuffing", "Cuffing him, cover me.",
			"In_Custody", "Suspect in custody.");

	@Test
	@DisplayName("0.24.0: the eight car and arrest lines have two or three wordings each in the code, the English and the Spanish file; a kept file hears the code default")
	void carAndArrestLines_inCodeAndBothFiles() throws IOException {
		CopRadioMessages kept    = build("Lines:\n   Contact:\n      - \"Contact!\"\n");
		CopRadioMessages english = build(shipped("copsncrooks/cop_radio_messages.yml"));
		CopRadioMessages spanish = build(shipped("copsncrooks/cop_radio_messages_es.yml"));

		for (Map.Entry<String, String> entry : LINES_0_24.entrySet()) {
			String       key  = entry.getKey();
			List<String> code = kept.lines(key);
			assertTrue(code.size() == 2 || code.size() == 3, key + ": " + code);
			assertEquals(entry.getValue(), code.get(0));
			assertEquals(code, english.lines(key), "bundled English " + key);
			assertEquals(code.size(), spanish.lines(key).size(), "bundled Spanish " + key);
			assertNotEquals(code, spanish.lines(key), "Spanish is translated, not copied: " + key);
		}
	}

	private static java.util.Set<String> placeholders(List<String> pool) {
		java.util.Set<String> found = new java.util.TreeSet<>();
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("%[a-z_]+%").matcher(String.join("\n", pool));
		while (m.find()) found.add(m.group());
		return found;
	}

	/** 0.23.0: the eleven K9 and chopper kinds with the spec's English text (SPEC-0.23.0 sections 1-2). */
	private static final Map<String, List<String>> LINES_0_23 = Map.ofEntries(
			Map.entry("K9_Attack", List.of("Release the dog! Get him, boy!", "K9 going in!")),
			Map.entry("K9_Track", List.of("Dog's got the scent. Find him, boy!")),
			Map.entry("K9_Found", List.of("Dog's barking, %distance% blocks %direction%! He's there!")),
			Map.entry("K9_Recall", List.of("Here, boy! Come back!")),
			Map.entry("K9_Back", List.of("Dog's back with me.")),
			Map.entry("K9_Overdue", List.of("My dog's not answering! Fan out, find him!")),
			Map.entry("K9_Down", List.of("They got the dog! K9 down!")),
			Map.entry("Chopper_Up", List.of("%callsign% on station over %place%.")),
			Map.entry("Chopper_Spotted", List.of("%callsign%: spotlight on the suspect near %place%!")),
			Map.entry("Chopper_Lost", List.of("%callsign%: lost him under cover.")),
			Map.entry("Chopper_Down", List.of("%callsign% is going down! %callsign% is down!")));

	@Test
	@DisplayName("0.23.0 lane seam: with no yaml keys at all (and with an older file) each K9 and chopper kind is spoken from DEFAULT_LINES")
	void heavyUnitKeys_haveDefaultLines() throws IOException {
		CopRadioMessages noKeys = build("Lines: {}\n");
		CopRadioMessages old    = build("""
				Lines:
				   Contact:
				      - "Contact!"
				""");

		for (Map.Entry<String, List<String>> entry : LINES_0_23.entrySet()) {
			assertEquals(entry.getValue(), noKeys.lines(entry.getKey()), "no code default for " + entry.getKey());
			assertEquals(entry.getValue(), old.lines(entry.getKey()), "older file: " + entry.getKey());
		}
	}

	@Test
	@DisplayName("0.23.0 lane seam: both shipped files carry the eleven keys; English equals the code default, Spanish differs from it")
	void heavyUnitKeys_shippedInBothFiles() throws IOException {
		CopRadioMessages english = build(shipped("copsncrooks/cop_radio_messages.yml"));
		CopRadioMessages spanish = build(shipped("copsncrooks/cop_radio_messages_es.yml"));

		for (Map.Entry<String, List<String>> entry : LINES_0_23.entrySet()) {
			String key = entry.getKey();
			assertEquals(entry.getValue(), english.lines(key), "bundled English " + key);
			assertFalse(spanish.lines(key).isEmpty(), "bundled Spanish " + key);
			assertNotEquals(entry.getValue(), spanish.lines(key), "Spanish is translated, not copied: " + key);
		}
		// the placeholders the K9 and chopper lanes fill survive translation
		assertTrue(spanish.lines("K9_Found").stream().allMatch(l -> l.contains("%distance%") && l.contains("%direction%")));
		assertTrue(spanish.lines("Chopper_Up").stream().allMatch(l -> l.contains("%place%")));
		assertTrue(spanish.lines("Chopper_Spotted").stream().allMatch(l -> l.contains("%place%")));
	}

	@Test
	@DisplayName("0.24.0: no helicopter line names a fixed helicopter: %callsign% in the code, English and Spanish")
	void chopperLines_useTheCallsign() throws IOException {
		for (CopRadioMessages source : List.of(build("Lines: {}\n"), build(shipped("copsncrooks/cop_radio_messages.yml")),
		                                       build(shipped("copsncrooks/cop_radio_messages_es.yml")))) {
			for (String key : List.of("Chopper_Up", "Chopper_Spotted", "Chopper_Lost", "Chopper_Down")) {
				assertFalse(source.lines(key).isEmpty(), key);
				assertTrue(source.lines(key).stream().allMatch(l -> l.contains("%callsign%") && !l.contains("Air One")),
				           key + ": " + source.lines(key));
			}
		}
	}

	@Test
	@DisplayName("0.23.0 lane seam: the keys sit at the end of Lines in both shipped files under a '# 0.23.0' comment")
	void heavyUnitKeys_appendedUnderComment() throws IOException {
		for (String resource : List.of("copsncrooks/cop_radio_messages.yml", "copsncrooks/cop_radio_messages_es.yml")) {
			String yaml = shipped(resource);
			int    mark = yaml.indexOf("# 0.23.0");
			assertTrue(mark > 0, resource + " has no '# 0.23.0' comment");
			for (String key : LINES_0_23.keySet()) {
				assertTrue(yaml.indexOf("\n   " + key + ":", mark) > mark, resource + ": " + key + " is not under the comment");
			}
		}
	}

	private String shipped(String resource) throws IOException {
		try (InputStream in = Objects.requireNonNull(getClass().getClassLoader().getResourceAsStream(resource))) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private CopRadioMessages build(String yaml) throws IOException {
		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileManager fileManager = new FileManager(plugin);
		writeFile(fileManager, plugin, "cop_radio_messages.yml", yaml);
		return new CopRadioMessages(fileManager);
	}

	private void writeFile(FileManager fileManager, JavaPlugin plugin, String name, String yaml) throws IOException {
		Files.writeString(tempDir.resolve(name), yaml, StandardCharsets.UTF_8);
		fileManager.addFile(new FileHandler(plugin, tempDir.resolve(name).toFile()), false);
	}

	private void initializeSettingsLanguage(String language) throws IOException {
		Files.writeString(tempDir.resolve("settings.yml"), "Language: " + language + "\nMoney_Symbol: '$'\n",
		                  StandardCharsets.UTF_8);

		JavaPlugin  plugin      = PluginMocks.plugin(tempDir);
		FileHandler handler     = new FileHandler(plugin, tempDir.resolve("settings.yml").toFile());
		FileManager fileManager = new FileManager(plugin);
		fileManager.addFile(handler, false);

		new Settings(fileManager).initialize();
	}

	@Test
	@DisplayName("0.21.0 wave 2: Most_Wanted has a code default and a line in both shipped files, with the %target% and %place% placeholders")
	void mostWantedLine_inDefaultsAndBothShippedFiles() throws IOException {
		CopRadioMessages fallback = build("Lines: {}\n");
		CopRadioMessages english  = build(shipped("copsncrooks/cop_radio_messages.yml"));
		String           spanish  = shipped("copsncrooks/cop_radio_messages_es.yml");

		assertFalse(fallback.lines("Most_Wanted").isEmpty(), "code default");
		assertFalse(english.lines("Most_Wanted").isEmpty(), "English file");
		assertTrue(spanish.contains("\n   Most_Wanted:"), "Spanish file");
		assertTrue(fallback.lines("Most_Wanted").get(0).contains("%target%"));
		assertTrue(fallback.lines("Most_Wanted").get(0).contains("%place%"));
		assertEquals(fallback.lines("Most_Wanted"), english.lines("Most_Wanted"));
	}

	@Test
	@DisplayName("0.21.0 wave 2 judge-fix r1: Most_Wanted is the single owner-approved spec line in code, English and Spanish")
	void mostWantedLine_isTheSpecText() throws IOException {
		List<String> spec = List.of("All units, be advised: %target% is the city's Most Wanted, last seen near %place%.");

		assertEquals(spec, build("Lines: {}\n").lines("Most_Wanted"), "code default");
		assertEquals(spec, build(shipped("copsncrooks/cop_radio_messages.yml")).lines("Most_Wanted"), "English file");
		assertTrue(shipped("copsncrooks/cop_radio_messages_es.yml").contains(
				"\"Atención a todas las unidades: %target% es el más buscado de la ciudad, visto cerca de %place%.\""),
		           "Spanish file");
	}
}
