package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 0.22.0 lane transport: every {@link TransportMessages.Key} exists with its path and an in-code fallback equal to the
 * text shipped in {@code copsncrooks/transport_messages.yml}.
 */
@DisplayName("TransportMessages - the four keys")
class TransportMessagesKeysTest {

	/** name, path, shipped text (= fallback) */
	private static final String[][] KEYS = {
			{"PRISONER_TITLE", "Prisoner_Title", "&7You are being taken to &f%station%&7. Stay with the officer."},
			{"ALERT", "Alert", "&c%player% &7is being taken to &f%station% &7- near &f%x%, %z%"},
			{"RESCUED", "Rescued", "&aThe escort is down. You are free!"},
			{"ARRIVED", "Arrived", "&cYou have arrived at &f%station%&c."},
	};

	private static YamlConfiguration shipped() {
		InputStream in = TransportMessagesKeysTest.class.getClassLoader()
		                                                .getResourceAsStream("copsncrooks/transport_messages.yml");
		assertNotNull(in, "copsncrooks/transport_messages.yml must ship in the module jar");
		return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
	}

	@Test
	@DisplayName("the enum has exactly the four keys, each with the right path and fallback")
	void keysAndFallbacks() {
		assertEquals(KEYS.length, TransportMessages.Key.values().length);
		for (String[] row : KEYS) {
			TransportMessages.Key key = TransportFixture.key(row[0]);

			assertEquals(row[1], key.path, row[0] + " path");
			assertEquals(row[2], key.fallback, row[0] + " fallback");
		}
	}

	@Test
	@DisplayName("transport_messages.yml ships every line, equal to its fallback")
	void shippedLinesEqualFallbacks() {
		YamlConfiguration yaml = shipped();

		for (String[] row : KEYS) {
			assertEquals(row[2], yaml.getString(row[1]), row[1] + " in transport_messages.yml");
		}
	}

	@Test
	@DisplayName("every line names the placeholders its caller fills: the alert has player, station, x and z")
	void alertPlaceholders() {
		String alert = TransportFixture.key("ALERT").fallback;

		for (String placeholder : new String[] {"%player%", "%station%", "%x%", "%z%"}) {
			assertEquals(true, alert.contains(placeholder), placeholder);
		}
	}
}
