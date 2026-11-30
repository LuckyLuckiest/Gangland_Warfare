package org.luckyraven.gangland.copsncrooks.jail;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The gate of lane jail: no skeleton left in the production files the lane owns. A body that still throws the
 * "TDD stub" exception, or a comment that still says "skeleton", fails this test, so a green run means every stub
 * was really replaced (a stub no other test happens to call would otherwise ship). Owned by the last chunk of the lane.
 */
@DisplayName("lane jail - no TDD stub or skeleton text is left in its production files")
class JailNoStubsLeftTest {

	private static final String BASE = "src/main/java/org/luckyraven/gangland/copsncrooks/";

	/** Files the lane edits, and the folders it created. */
	private static final List<String> FILES   = List.of("command/jail/JailCommand.java",
	                                                     "command/jail/JailInfoCommand.java",
	                                                     "command/jail/JailVolumeCommand.java",
	                                                     "config/JailModuleConfig.java",
	                                                     "detainment/DetainmentService.java",
	                                                     "detainment/paperwork/PaperworkView.java",
	                                                     "detainment/sentence/SentenceService.java");
	private static final List<String> FOLDERS = List.of("jail/volume", "jail/quarry", "jail/commissary",
	                                                    "listener/jail");
	private static final List<String> OWN_JAIL_FILES = List.of("jail/JailSettings.java", "jail/JailConfigLoader.java",
	                                                           "jail/JailMessages.java");

	private static List<Path> files() throws IOException {
		List<Path> all = new ArrayList<>();
		for (String file : FILES) all.add(Path.of(BASE + file));
		for (String file : OWN_JAIL_FILES) all.add(Path.of(BASE + file));
		for (String folder : FOLDERS) {
			try (Stream<Path> walk = Files.walk(Path.of(BASE + folder))) {
				walk.filter(path -> path.toString().endsWith(".java")).forEach(all::add);
			}
		}
		return all;
	}

	@Test
	@DisplayName("no \"TDD stub\" exception and no \"skeleton\" comment in the lane's production files")
	void noStubLeft() throws IOException {
		List<String> offenders = new ArrayList<>();
		List<Path>   files     = files();

		assertTrue(files.size() >= 14, "the file list is wrong: only " + files.size() + " files found");
		for (Path file : files) {
			String text = Files.readString(file);
			String lower = text.toLowerCase();
			if (lower.contains("tdd stub") || lower.contains("skeleton")) offenders.add(file.toString());
		}

		assertTrue(offenders.isEmpty(), "still a skeleton: " + offenders);
	}
}
