package org.luckyraven.gangland.file.configuration;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.diagnostics.Fault;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("The shipped models.yml loads with no fault at all")
class BundledModelsYmlTest {

	@Test
	@DisplayName("a real ModelService reads police_chopper, sports_car and sofa without an error or a warning")
	void shippedFile_loadsClean() throws Exception {
		FileHandler file = mock(FileHandler.class);
		try (Reader reader = new InputStreamReader(BundledModelsYmlTest.class.getResourceAsStream("/models.yml"),
		                                           StandardCharsets.UTF_8)) {
			ConfigReport report = new ConfigReport();
			when(file.getParsedDocument()).thenReturn(new ConfigParser().parse(null, reader, report));
			assertTrue(report.issues().isEmpty(), () -> "parse: " + report.issues());
		}

		ModelService service = new ModelService(mock(JavaPlugin.class));

		// The test classpath is Spigot 1.16.5, where the display API is absent: the service reports that once, on its
		// first load, and that is about the server, not the file.
		List<Fault> first = service.load(file, true);
		assertTrue(first.stream().allMatch(f -> "model.display.unavailable".equals(f.code())), () -> first.toString());

		List<Fault> second = service.load(file, true);
		assertEquals(List.of(), second);
		assertTrue(service.has("police_chopper"));
		assertTrue(service.has("sports_car"));
		assertTrue(service.has("sofa"));
	}
}
