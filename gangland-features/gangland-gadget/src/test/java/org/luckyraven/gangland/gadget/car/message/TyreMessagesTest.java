package org.luckyraven.gangland.gadget.car.message;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.FileHandler;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The flat-tyre string lives in the gadget module own {@code gadget/gadget_messages.yml}, never in api Messages.
 */
@DisplayName("TyreMessages - Car_Tyres_Shredded from gadget_messages.yml")
class TyreMessagesTest {

	private TyreMessages messagesFor(YamlConfiguration yaml) {
		FileHandler handler = mock(FileHandler.class);
		when(handler.getFileConfiguration()).thenReturn(yaml);
		return new TyreMessages(handler);
	}

	private YamlConfiguration shipped() throws Exception {
		YamlConfiguration yaml = new YamlConfiguration();
		try (Reader reader = new InputStreamReader(
				getClass().getResourceAsStream("/gadget/gadget_messages.yml"), StandardCharsets.UTF_8)) {
			yaml.load(reader);
		}
		return yaml;
	}

	@Test
	@DisplayName("shippedFileHasTyreKey: Car_Tyres_Shredded is shipped and sends the player to a garage")
	void shippedFileHasTyreKey() throws Exception {
		YamlConfiguration yaml = shipped();

		assertTrue(yaml.isString("Car_Tyres_Shredded"));
		assertTrue(yaml.getString("Car_Tyres_Shredded").contains("shredded"));
		assertTrue(yaml.getString("Car_Tyres_Shredded").contains("garage"));
		assertEquals(messagesFor(yaml).tyresShredded(), messagesFor(new YamlConfiguration()).tyresShredded());
	}

	@Test
	@DisplayName("tyresShreddedReadsShippedKey: colour codes are resolved, no raw & left")
	void tyresShreddedReadsShippedKey() throws Exception {
		String line = messagesFor(shipped()).tyresShredded();

		assertTrue(line.contains("tyres are shredded"));
		assertFalse(line.contains("&c"));
	}

	@Test
	@DisplayName("missingKeyFallsBackToDefault: an empty config still yields the default line")
	void missingKeyFallsBackToDefault() {
		String line = messagesFor(new YamlConfiguration()).tyresShredded();

		assertTrue(line.contains("tyres are shredded"));
	}

	@Test
	@DisplayName("carWrecked: Car_Wrecked is shipped, equals the default, and an empty value stays empty")
	void carWrecked() throws Exception {
		String shipped = messagesFor(shipped()).carWrecked();

		assertTrue(shipped().isString("Car_Wrecked"));
		assertTrue(shipped.contains("wrecked"));
		assertFalse(shipped.contains("&c"));
		assertEquals(shipped, messagesFor(new YamlConfiguration()).carWrecked());

		YamlConfiguration off = new YamlConfiguration();
		off.set("Car_Wrecked", "");
		assertEquals("", messagesFor(off).carWrecked());
	}

	@Test
	@DisplayName("overrideIsHonoured: a server-edited string wins over the default")
	void overrideIsHonoured() {
		YamlConfiguration yaml = new YamlConfiguration();
		yaml.set("Car_Tyres_Shredded", "Flat!");

		assertEquals("Flat!", messagesFor(yaml).tyresShredded());
	}
}
