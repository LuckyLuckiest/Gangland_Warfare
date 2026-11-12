package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.22.0 lane transport: {@code Transport} of {@code transport.yml} as a record. */
@DisplayName("TransportSettings - reading transport.yml")
class TransportSettingsTest {

	private static final TransportSettings SHIPPED = new TransportSettings(true, 2, 4.0, 300.0, 180, true, 10);

	private static YamlConfiguration yaml(String text) throws Exception {
		YamlConfiguration yaml = new YamlConfiguration();
		yaml.loadFromString(text);
		return yaml;
	}

	@Test
	@DisplayName("DEFAULT is the shipped transport.yml: on, 2 escorts, leash 4, 300 blocks, 180 s, alert every 10 s")
	void defaultsMatchTheBrief() {
		assertEquals(SHIPPED, TransportSettings.DEFAULT);
	}

	@Test
	@DisplayName("every key is read")
	void readsEveryKey() throws Exception {
		TransportSettings read = TransportSettings.from(yaml("""
				Transport:
				   Enabled: false
				   Escort_Size: 3
				   Leash_Distance: 6.5
				   Max_Distance: 120.0
				   Max_Seconds: 90
				   Alert:
				      Enabled: false
				      Interval_Seconds: 25
				"""));

		assertEquals(new TransportSettings(false, 3, 6.5, 120.0, 90, false, 25), read);
	}

	@Test
	@DisplayName("a missing section or a missing key reads as the default")
	void missingKeys_default() throws Exception {
		assertEquals(TransportSettings.DEFAULT, TransportSettings.from(yaml("")));
		assertEquals(new TransportSettings(true, 5, 4.0, 300.0, 180, true, 10),
		             TransportSettings.from(yaml("Transport:\n   Escort_Size: 5\n")));
	}

	@Test
	@DisplayName("Escort_Size 0 is allowed (a lone driver); negatives and non-positive distances and times fall back")
	void invalidValues_fallBackToDefault() throws Exception {
		assertEquals(0, TransportSettings.from(yaml("Transport:\n   Escort_Size: 0\n")).escortSize());

		TransportSettings read = TransportSettings.from(yaml("""
				Transport:
				   Escort_Size: -1
				   Leash_Distance: 0
				   Max_Distance: -5.0
				   Max_Seconds: 0
				   Alert:
				      Interval_Seconds: -3
				"""));

		assertEquals(TransportSettings.DEFAULT, read);
	}

	@Test
	@DisplayName("a value of the wrong type reads as the default, not as an error")
	void wrongType_default() throws Exception {
		assertEquals(TransportSettings.DEFAULT,
		             TransportSettings.from(yaml("Transport:\n   Escort_Size: lots\n   Max_Seconds: soon\n")));
	}

	@Test
	@DisplayName("load reads the registered transport file through the file manager")
	void load_readsRegisteredFile() throws Exception {
		FileManager manager = mock(FileManager.class);
		FileHandler handler = mock(FileHandler.class);
		when(manager.getFile("transport")).thenReturn(handler);
		when(handler.getFileConfiguration()).thenReturn(yaml("Transport:\n   Escort_Size: 4\n"));

		assertEquals(4, TransportSettings.load(manager).escortSize());
	}

	@Test
	@DisplayName("load with no such file (or one that cannot be read) is the default, not an exception")
	void load_missingFile_default() throws Exception {
		FileManager manager = mock(FileManager.class);
		doThrow(new IOException("not loaded")).when(manager).checkFileLoaded("transport");

		assertEquals(TransportSettings.DEFAULT, TransportSettings.load(manager));
	}

	@Test
	@DisplayName("load with a file manager that knows no such handler is the default too")
	void load_nullHandler_default() {
		assertEquals(TransportSettings.DEFAULT, TransportSettings.load(mock(FileManager.class)));
	}

	@Test
	@DisplayName("M7: Escort_Size has an upper bound of 8: 8 is read as is, 500 reads as 8 (judge-fix r1)")
	void escortSize_isCapped() throws Exception {
		assertEquals(8, TransportSettings.from(yaml("Transport:\n   Escort_Size: 8\n")).escortSize());
		assertEquals(8, TransportSettings.from(yaml("Transport:\n   Escort_Size: 500\n")).escortSize());
	}
}
