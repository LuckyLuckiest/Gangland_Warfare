package org.luckyraven.gangland.copsncrooks.detainment.release;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.23.2 post-merge gate item 1: every release of a detainee goes through {@link ReleasePipeline}. The pipeline is the
 * one caller of {@code DetainmentService.release}; any other production call (a new admin path, a regression of the
 * arrest or admin-cuff lanes) would skip the inventory restore, the Paperwork strip and the exit teleport.
 */
@DisplayName("Release path guard - only ReleasePipeline calls DetainmentService.release")
class ReleasePathGuardTest {

	private static final Path SOURCES = Path.of("src", "main", "java");

	/** A call of {@code release(} on a receiver whose name mentions detainment (the field is always a DetainmentService). */
	private static final Pattern DETAINMENT_RELEASE = Pattern.compile("\\b\\w*[Dd]etainment\\w*\\s*\\.\\s*release\\s*\\(");

	/** The allow-list: the pipeline itself is the only production caller. */
	private static final String ALLOWED = "detainment/release/ReleasePipeline.java";

	@Test
	@DisplayName("only ReleasePipeline calls detainmentService.release in cops-n-crooks main sources")
	void onlyReleasePipelineCallsDetainmentRelease() throws IOException {
		List<String> offenders = new ArrayList<>();
		int          scanned   = 0;
		try (Stream<Path> files = Files.walk(SOURCES)) {
			for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
				scanned++;
				String relative = SOURCES.relativize(file).toString().replace('\\', '/');
				String text     = Files.readString(file, StandardCharsets.UTF_8);
				if (DETAINMENT_RELEASE.matcher(text).find() && !relative.endsWith(ALLOWED)) offenders.add(relative);
			}
		}

		assertTrue(scanned > 100, "the scan must see the cops-n-crooks sources, saw " + scanned);
		assertEquals(List.of(), offenders, "a DetainmentService.release call outside ReleasePipeline skips the pipeline");
	}

	@Test
	@DisplayName("the pipeline still makes the one call (the guard is not vacuous)")
	void pipelineMakesTheCall() throws IOException {
		String text = Files.readString(SOURCES.resolve("org/luckyraven/gangland/copsncrooks/" + ALLOWED), StandardCharsets.UTF_8);

		assertTrue(DETAINMENT_RELEASE.matcher(text).find());
	}
}
