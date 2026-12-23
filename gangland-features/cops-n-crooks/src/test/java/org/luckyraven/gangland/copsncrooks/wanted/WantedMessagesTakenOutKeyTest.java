package org.luckyraven.gangland.copsncrooks.wanted;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DisplayName("WantedMessages - Arrest.Taken_Out_Of_Car")
class WantedMessagesTakenOutKeyTest {

	private static String line(String file) throws IOException {
		try (InputStream in = WantedMessages.class.getClassLoader().getResourceAsStream("copsncrooks/" + file)) {
			assertNotNull(in, file);
			return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8))
			                        .getString(WantedMessages.Key.TAKEN_OUT_OF_CAR.path);
		}
	}

	@Test
	@DisplayName("the English file ships the fallback, the Spanish file its own line")
	void bothFilesShipIt() throws IOException {
		assertEquals(WantedMessages.Key.TAKEN_OUT_OF_CAR.fallback, line("wanted_messages.yml"));
		assertNotNull(line("wanted_messages_es.yml"));
		assertNotEquals(WantedMessages.Key.TAKEN_OUT_OF_CAR.fallback, line("wanted_messages_es.yml"));
	}
}
