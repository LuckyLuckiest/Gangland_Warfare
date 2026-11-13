package org.luckyraven.gangland.copsncrooks.command.hunter;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.22.0 mergeRule: the cops {@code commands.json} gains {@code hunter} and {@code hunter_send} at the END, still valid JSON. */
@DisplayName("cops commands.json - hunter entries")
class HunterCommandsJsonTest {

	private static JsonObject commands() throws IOException {
		try (InputStream in = HunterCommandsJsonTest.class.getClassLoader().getResourceAsStream("commands.json")) {
			assertNotNull(in, "commands.json is not in the module jar");
			return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	@Test
	@DisplayName("hunter and hunter_send exist with the spec usage and description")
	void entriesPresent() throws IOException {
		JsonObject commands = commands();

		assertTrue(commands.has("hunter") && commands.has("hunter_send"), "commands.json lacks the hunter keys");
		assertEquals("/glw hunter <send>", commands.getAsJsonObject("hunter").get("usage").getAsString());
		assertEquals("Bounty hunter commands.", commands.getAsJsonObject("hunter").get("description").getAsString());
		assertEquals("/glw hunter send <player>", commands.getAsJsonObject("hunter_send").get("usage").getAsString());
		assertEquals("Sends a bounty hunter posse after a player now (admin test).",
		             commands.getAsJsonObject("hunter_send").get("description").getAsString());
	}

	@Test
	@DisplayName("the two keys are appended after the shipped ones, hunter then hunter_send (merge rule; later lanes append after them)")
	void appendedAtTheEnd() throws IOException {
		List<String> keys = new ArrayList<>();
		commands().entrySet().forEach(entry -> keys.add(entry.getKey()));

		int hunter = keys.indexOf("hunter");
		assertTrue(hunter > keys.indexOf("cop_setup_link"), "hunter is appended after the 0.21 keys");
		assertEquals(hunter + 1, keys.indexOf("hunter_send"));
	}

	@Test
	@DisplayName("0.22.0 licence: hunter_license and hunter_contracts follow hunter_send at the end, with the spec usage and description")
	void licenseEntriesAppended() throws IOException {
		JsonObject   commands = commands();
		List<String> keys     = new ArrayList<>();
		commands.entrySet().forEach(entry -> keys.add(entry.getKey()));

		assertTrue(commands.has("hunter_license") && commands.has("hunter_contracts"), "commands.json lacks the licence keys");
		assertEquals("/glw hunter license", commands.getAsJsonObject("hunter_license").get("usage").getAsString());
		assertEquals("Buys a bounty hunter licence or shows when yours expires.",
		             commands.getAsJsonObject("hunter_license").get("description").getAsString());
		assertEquals("/glw hunter contracts", commands.getAsJsonObject("hunter_contracts").get("usage").getAsString());
		assertEquals("Lists the bounty contracts you can take.",
		             commands.getAsJsonObject("hunter_contracts").get("description").getAsString());
		assertTrue(keys.indexOf("hunter_license") > keys.indexOf("hunter_send"), "appended after hunter_send");
		assertEquals(keys.indexOf("hunter_license") + 1, keys.indexOf("hunter_contracts"));
	}
}
