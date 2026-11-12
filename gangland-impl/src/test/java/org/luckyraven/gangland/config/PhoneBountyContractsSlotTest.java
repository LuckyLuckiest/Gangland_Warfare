package org.luckyraven.gangland.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.22.0 licence lane (P-LIC-2): the phone Bounties page gains ONE Contracts button whose click runs
 * {@code /glw hunter contracts}; the four buttons it already had are untouched.
 */
@DisplayName("phone_bounty.yml - the Contracts slot (0.22.0 licence)")
class PhoneBountyContractsSlotTest {

	@SuppressWarnings("unchecked")
	private static Map<Object, Object> slots() throws IOException {
		try (InputStream in = PhoneBountyContractsSlotTest.class.getResourceAsStream("/inventory/phone_bounty.yml")) {
			assertNotNull(in, "inventory/phone_bounty.yml is not on the classpath");
			Map<String, Object> root = new Yaml().load(new InputStreamReader(in, StandardCharsets.UTF_8));
			return (Map<Object, Object>) root.get("Slots");
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> slot(Map<Object, Object> slots, int number) {
		return (Map<String, Object>) slots.get(number);
	}

	@Test
	@DisplayName("one new slot runs /glw hunter contracts, is named Contracts, and sits inside the 54-slot page")
	void contractsSlotPresent() throws IOException {
		Map<Object, Object> slots = slots();

		Map<String, Object> found   = null;
		int                 foundAt = -1;
		for (Map.Entry<Object, Object> entry : slots.entrySet()) {
			@SuppressWarnings("unchecked")
			Map<String, Object> body    = (Map<String, Object>) entry.getValue();
			@SuppressWarnings("unchecked")
			Map<String, Object> onClick = (Map<String, Object>) body.get("OnClick");
			if (onClick != null && "/glw hunter contracts".equals(onClick.get("Command"))) {
				found   = body;
				foundAt = (Integer) entry.getKey();
			}
		}

		assertNotNull(found, "no slot runs /glw hunter contracts");
		assertTrue(String.valueOf(found.get("Name")).contains("Contracts"), "Name: " + found.get("Name"));
		assertNotNull(found.get("Item"), "the slot needs an Item");
		assertTrue(foundAt >= 0 && foundAt < 54, "slot " + foundAt + " is outside the 54-slot page");
		assertEquals(5, slots.size(), "the four old buttons plus exactly one new one");
	}

	@Test
	@DisplayName("the four existing buttons keep their slots and targets")
	void existingButtonsUntouched() throws IOException {
		Map<Object, Object> slots = slots();

		assertEquals("phone_bounty_list", ((Map<?, ?>) slot(slots, 21).get("OnClick")).get("Inventory"));
		assertEquals("phone_wanted_list", ((Map<?, ?>) slot(slots, 23).get("OnClick")).get("Inventory"));
		assertEquals("EMERALD", slot(slots, 40).get("Item"));
		assertEquals("phone", ((Map<?, ?>) slot(slots, 49).get("OnClick")).get("Inventory"));
	}
}
