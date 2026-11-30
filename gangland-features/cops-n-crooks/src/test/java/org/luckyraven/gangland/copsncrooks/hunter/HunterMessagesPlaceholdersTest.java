package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.luckyraven.gangland.file.configuration.Settings;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 licence judge-fix r1 (B2): the licence message lines rendered through a REAL {@link HunterMessages} with the
 * placeholders the callers pass ({@code player}, {@code seconds}, {@code amount}, {@code money_symbol}, {@code date}),
 * so a line that names a placeholder nobody fills ({@code %target%}, {@code %price%}) is caught. Every other suite
 * stubs {@code format()} and was blind to it.
 */
@DisplayName("HunterMessages licence lines fill every placeholder (B2)")
class HunterMessagesPlaceholdersTest {

	private static final Pattern PLACEHOLDER = Pattern.compile("%(\\w+)%");

	/** What the callers pass per key (ContractsView, HunterCompass, LicenseCaptureListener, LicensePayoutListener, HunterLicenseCommand). */
	private static final Map<HunterMessages.Key, Set<String>> PASSED = new HashMap<>();

	static {
		PASSED.put(HunterMessages.Key.LICENSE_BOUGHT, Set.of("date"));
		PASSED.put(HunterMessages.Key.LICENSE_ACTIVE, Set.of("date"));
		PASSED.put(HunterMessages.Key.LICENSE_NO_FUNDS, Set.of());
		PASSED.put(HunterMessages.Key.CONTRACT_ENTRY_NAME, Set.of("player"));
		PASSED.put(HunterMessages.Key.CONTRACT_ENTRY_LORE, Set.of("money_symbol", "amount"));
		PASSED.put(HunterMessages.Key.CONTRACT_TAKEN, Set.of("player"));
		PASSED.put(HunterMessages.Key.CONTRACT_COOLDOWN, Set.of());
		PASSED.put(HunterMessages.Key.CONTRACT_EXPIRED, Set.of("player"));
		PASSED.put(HunterMessages.Key.CONTRACT_ENDED, Set.of("player"));
		PASSED.put(HunterMessages.Key.CONTRACT_COMPASS_NAME, Set.of());
		PASSED.put(HunterMessages.Key.CAPTURE_PROGRESS, Set.of("player", "seconds"));
		PASSED.put(HunterMessages.Key.CAPTURE_DONE, Set.of("player"));
		PASSED.put(HunterMessages.Key.CAPTURE_FAILED, Set.of("player"));
		PASSED.put(HunterMessages.Key.CAPTURE_PAYOUT, Set.of("money_symbol", "posted", "share", "amount", "player"));
		PASSED.put(HunterMessages.Key.WINDOW_OPENED_HUNTER, Set.of("player", "seconds"));
		PASSED.put(HunterMessages.Key.WINDOW_OPENED_TARGET, Set.of("player", "seconds"));
		PASSED.put(HunterMessages.Key.WINDOW_ENDED_HUNTER, Set.of("player"));
		PASSED.put(HunterMessages.Key.WINDOW_ENDED_TARGET, Set.of());
	}

	@BeforeAll
	static void primeMoneySymbol() throws ReflectiveOperationException {
		java.lang.reflect.Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		if (field.get(null) == null) {
			field.set(null, "$");
		}
	}

	private static String resource(String name) throws IOException {
		try (InputStream in = HunterMessagesPlaceholdersTest.class.getClassLoader().getResourceAsStream(name)) {
			assertNotNull(in, name + " is not in the module jar");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static HunterMessages real(String resource) throws Exception {
		YamlConfiguration yaml = new YamlConfiguration();
		yaml.loadFromString(resource(resource));
		FileHandler handler = mock(FileHandler.class);
		when(handler.getFileConfiguration()).thenReturn(yaml);
		FileManager files = mock(FileManager.class);
		when(files.getFile("hunter_messages")).thenReturn(handler);
		return new HunterMessages(files);
	}

	private static Set<String> placeholdersIn(String line) {
		Set<String> found = new HashSet<>();
		Matcher matcher = PLACEHOLDER.matcher(line);
		while (matcher.find()) {
			found.add(matcher.group(1));
		}
		return found;
	}

	@Test
	@DisplayName("the shipped English file: no licence line names a placeholder its caller does not pass")
	void englishFile() throws Exception {
		assertNoUnfilled(real("copsncrooks/hunter_messages.yml"), "hunter_messages.yml");
	}

	@Test
	@DisplayName("the Spanish file: no licence line names a placeholder its caller does not pass")
	void spanishFile() throws Exception {
		YamlConfiguration yaml = new YamlConfiguration();
		yaml.loadFromString(resource("copsncrooks/hunter_messages_es.yml"));
		for (Map.Entry<HunterMessages.Key, Set<String>> entry : PASSED.entrySet()) {
			Set<String> unfilled = placeholdersIn(yaml.getString(entry.getKey().path, ""));
			unfilled.removeAll(entry.getValue());
			assertTrue(unfilled.isEmpty(), entry.getKey() + " (es) leaves " + unfilled);
		}
	}

	@Test
	@DisplayName("the in-code fallbacks: no licence line names a placeholder its caller does not pass")
	void fallbacks() {
		for (Map.Entry<HunterMessages.Key, Set<String>> entry : PASSED.entrySet()) {
			Set<String> unfilled = placeholdersIn(entry.getKey().fallback);
			unfilled.removeAll(entry.getValue());
			assertTrue(unfilled.isEmpty(), entry.getKey() + " fallback leaves " + unfilled);
		}
	}

	@Test
	@DisplayName("the Contract_Entry_Lore line shows the money symbol its caller passes, English file and fallback")
	void loreShowsTheMoneySymbol() throws Exception {
		assertTrue(HunterMessages.Key.CONTRACT_ENTRY_LORE.fallback.contains("%money_symbol%"));
		String line = real("copsncrooks/hunter_messages.yml").format(HunterMessages.Key.CONTRACT_ENTRY_LORE,
		                                                             Map.of("money_symbol", "$", "amount", "100"));
		assertTrue(line.contains("$100"), line);
	}

	@Test
	@DisplayName("a name passed as player reaches the head, the take, the capture and the end lines")
	void playerNameArrives() throws Exception {
		HunterMessages messages = real("copsncrooks/hunter_messages.yml");
		for (HunterMessages.Key key : new HunterMessages.Key[]{HunterMessages.Key.CONTRACT_ENTRY_NAME,
		                                                       HunterMessages.Key.CONTRACT_TAKEN,
		                                                       HunterMessages.Key.CONTRACT_EXPIRED,
		                                                       HunterMessages.Key.CONTRACT_ENDED,
		                                                       HunterMessages.Key.CAPTURE_DONE,
		                                                       HunterMessages.Key.CAPTURE_FAILED}) {
			assertTrue(messages.format(key, Map.of("player", "Runner")).contains("Runner"), key + " drops the name");
		}
	}

	private static void assertNoUnfilled(HunterMessages messages, String label) {
		for (Map.Entry<HunterMessages.Key, Set<String>> entry : PASSED.entrySet()) {
			Map<String, String> values = new HashMap<>();
			entry.getValue().forEach(name -> values.put(name, "X"));
			String line = messages.format(entry.getKey(), values);
			assertFalse(PLACEHOLDER.matcher(line).find(), label + " " + entry.getKey() + " leaves a placeholder: " + line);
		}
		assertEquals(18, PASSED.size());
	}
}
