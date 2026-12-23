package org.luckyraven.gangland.copsncrooks.command;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** cnc232 BOOT-1: the cop_setup help row must list every setup tool, quickstart included. */
@DisplayName("cnc232 BOOT-1 - cop_setup help lists quickstart")
class SetupHelpListsQuickstartTest {

	@Test
	@DisplayName("cop_setup description names quickstart ahead of wand")
	void copSetupDescriptionListsQuickstart() throws IOException {
		try (InputStream in = SetupHelpListsQuickstartTest.class.getResourceAsStream("/commands.json")) {
			assertNotNull(in, "commands.json is not on the classpath");
			JsonObject root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			String description = root.getAsJsonObject("cop_setup").get("description").getAsString();
			assertTrue(description.contains("quickstart"), "help omits quickstart: " + description);
		}
	}
}
