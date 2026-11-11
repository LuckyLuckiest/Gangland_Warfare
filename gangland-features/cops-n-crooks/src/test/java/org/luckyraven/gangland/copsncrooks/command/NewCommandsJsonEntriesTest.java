package org.luckyraven.gangland.copsncrooks.command;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.22.0 fnd: the cops commands.json carries the four new help entries and still parses. */
@DisplayName("0.22.0 fnd - commands.json entries")
class NewCommandsJsonEntriesTest {

	@Test
	@DisplayName("record, record_pay, bail and jail_volume each have the agreed usage and a description")
	void newEntriesPresentAndValid() throws IOException {
		Map<String, String> usages = Map.of("record", "/glw record [player]", "record_pay",
		                                    "/glw record pay [district]", "bail", "/glw bail <player>",
		                                    "jail_volume", "/glw jail volume <jailId> <cells|quarry|yard>");
		try (InputStream in = NewCommandsJsonEntriesTest.class.getResourceAsStream("/commands.json")) {
			assertNotNull(in, "commands.json is not on the classpath");
			JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();

			for (Map.Entry<String, String> entry : usages.entrySet()) {
				assertTrue(root.has(entry.getKey()), entry.getKey() + " is missing from commands.json");
				JsonObject row = root.getAsJsonObject(entry.getKey());
				assertEquals(entry.getValue(), row.get("usage").getAsString());
				assertFalse(row.get("description").getAsString().isBlank());
			}
			assertTrue(root.has("cuff") && root.has("jail_throw"), "an older entry vanished");
		}
	}
}
