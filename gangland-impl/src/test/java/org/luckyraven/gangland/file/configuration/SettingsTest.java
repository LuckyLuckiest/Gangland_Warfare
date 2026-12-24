package org.luckyraven.gangland.file.configuration;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.support.SettingsFixture;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Drives real {@link Settings#initialize()} passes off hand-built {@code settings.yml} fixtures — the same
 * {@code FileHandler}/{@code FileManager} entry point {@code FileConfig} uses at bootstrap.
 *
 * <p>Pins Observation #19 (core-lifecycle.md, Low risk / High confidence — "verified correct code; the risk is
 * operational, not a defect"): the scalar helpers ({@code str}/{@code intVal}/{@code dbl}/{@code bool}/…) silently
 * substitute a hard-coded default whenever a section or key is absent from the YAML, rather than failing the load
 * or logging per-key. A typo'd/removed section therefore produces working-but-wrong values.
 *
 * <p>{@code Settings}' ~200 fields are process-wide statics with no reset hook (documentation/TESTING.md §4); each
 * test method here re-initializes from its own fixture, so assertions never depend on what an earlier test class
 * in this JVM left behind.
 */
@DisplayName("Settings")
class SettingsTest {

	@TempDir
	Path tempDir;

	@Test
	@DisplayName("a full settings.yml populates the scalar getters and the reflection-built settingsMap/settingsPlaceholder")
	void initialize_populatesFromYaml() throws IOException {
		SettingsFixture.write(tempDir, """
				Money_Symbol: '$'
				Database:
				  Type: mysql
				  Auto_Save:
				    Enable: true
				    Time: 15
				    Debug: false
				  Clean_Up:
				    Time: 45
				""");

		SettingsFixture.initialize(tempDir);

		assertEquals("$", Settings.getMoneySymbol());
		assertEquals("mysql", Settings.getDatabaseType());
		assertEquals(15, Settings.getAutoSaveTime());
		assertEquals(45.0, Settings.getCleanUpTime());
		assertFalse(Settings.isAutoSaveDebug());
		assertTrue(Settings.isAutoSave());

		assertFalse(Settings.getSettingsMap().isEmpty());
		assertEquals("$", Settings.getSettingsMap().get("moneySymbol"),
				"settingsMap is built by reflection over every static field, keyed by the Java field name");
		assertEquals("$", Settings.getSettingsPlaceholder().get("money_symbol"),
				"settingsPlaceholder mirrors settingsMap under a snake_case key");
	}

	@Test
	@DisplayName("Observation #19 (core-lifecycle.md): a wholly missing Database section falls back to hard-coded defaults instead of failing")
	void initialize_missingDatabaseSection_fallsBackToDefaults() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\n");

		assertDoesNotThrow(() -> SettingsFixture.initialize(tempDir));

		assertEquals("sqlite", Settings.getDatabaseType(), "default when the whole Database section is absent");
		assertEquals(10, Settings.getAutoSaveTime(), "default when Database.Auto_Save is absent");
		assertEquals(30.0, Settings.getCleanUpTime(), "default when Database.Clean_Up is absent");
		assertTrue(Settings.isAutoSave(), "default Auto_Save.Enable when the section is absent");
	}

	@Test
	@DisplayName("formatAmount honors Balance_Format when enabled instead of always using the compact K/M/B form")
	void formatAmount_balanceFormatEnabled_usesConfiguredFormat() throws IOException {
		SettingsFixture.write(tempDir, """
				Money_Symbol: '$'
				Balance_Format:
				  Enable: true
				  Format: '%,.2f'
				""");

		SettingsFixture.initialize(tempDir);

		assertEquals("12,345", Settings.formatAmount(new BigDecimal("12345")));
	}

	@Test
	@DisplayName("formatAmount keeps the compact K/M/B form when Balance_Format is disabled")
	void formatAmount_balanceFormatDisabled_usesCompactForm() throws IOException {
		SettingsFixture.write(tempDir, """
				Money_Symbol: '$'
				Balance_Format:
				  Enable: false
				""");

		SettingsFixture.initialize(tempDir);

		assertEquals("12.35K", Settings.formatAmount(new BigDecimal("12345")));
	}

	@Test
	@DisplayName("WB-02: Bounty.Minimum is read from the YAML and drives the bounty floor")
	void initialize_bountyMinimum_isReadFromYaml() throws IOException {
		SettingsFixture.write(tempDir, """
				Money_Symbol: '$'
				Bounty:
				  Minimum: 250
				""");

		SettingsFixture.initialize(tempDir);

		assertEquals(0, new BigDecimal("250").compareTo(Settings.getBountyMinimum()));
	}

	@Test
	@DisplayName("WB-02: an absent Bounty.Minimum defaults to 0, which disables the floor but never the "
			+ "zero-or-negative rejection")
	void initialize_bountyMinimumAbsent_defaultsToZero() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\n");

		SettingsFixture.initialize(tempDir);

		BigDecimal minimum = Settings.getBountyMinimum();

		assertEquals(0, BigDecimal.ZERO.compareTo(minimum), "default when the Bounty section is absent");
		assertFalse(minimum.signum() > 0, "signum() > 0 is the guard BountySetCommand uses to skip the floor check");
	}

	@Test
	@DisplayName("Observation #19 (core-lifecycle.md): a present-but-empty Auto_Save section falls back per-key, not per-section")
	void initialize_presentButEmptyAutoSaveSection_fallsBackPerKey() throws IOException {
		SettingsFixture.write(tempDir, """
				Money_Symbol: '$'
				Database:
				  Auto_Save:
				    Time: 99
				""");

		SettingsFixture.initialize(tempDir);

		assertEquals(99, Settings.getAutoSaveTime(), "the one key that was present is honoured");
		assertTrue(Settings.isAutoSave(), "Enable was absent from the (present) Auto_Save section, so it falls " +
				"back to its own default rather than the whole section defaulting");
	}

	@Test
	@DisplayName("WS4 G1a fix F2: a legacy Trader: block logs a targeted warning naming npc/trader_settings.yml")
	void initialize_legacyTraderBlock_logsTargetedMigrationWarning() throws IOException {
		SettingsFixture.write(tempDir, """
				Money_Symbol: '$'
				Trader:
				  Respawn_Cooldown: 60
				""");

		List<String> logs = captureWarnLogs(() -> SettingsFixture.initialize(tempDir));

		assertTrue(logs.stream().anyMatch(m -> m.contains("Trader") && m.contains("npc/trader_settings.yml")),
				"expected a targeted migration warning naming npc/trader_settings.yml; got: " + logs);
	}

	@Test
	@DisplayName("WS4 G1a fix F2: a legacy Banker: block logs a targeted warning naming npc/banker_settings.yml")
	void initialize_legacyBankerBlock_logsTargetedMigrationWarning() throws IOException {
		SettingsFixture.write(tempDir, """
				Money_Symbol: '$'
				Banker:
				  Head_Track_Radius: 8
				""");

		List<String> logs = captureWarnLogs(() -> SettingsFixture.initialize(tempDir));

		assertTrue(logs.stream().anyMatch(m -> m.contains("Banker") && m.contains("npc/banker_settings.yml")),
				"expected a targeted migration warning naming npc/banker_settings.yml; got: " + logs);
	}

	@Test
	@DisplayName("WS4 G1a fix F2: no legacy Trader:/Banker: block means no targeted migration warning")
	void initialize_noLegacyShopBlock_logsNoMigrationWarning() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\n");

		List<String> logs = captureWarnLogs(() -> SettingsFixture.initialize(tempDir));

		assertTrue(logs.stream().noneMatch(m -> m.contains("npc/trader_settings.yml")
						|| m.contains("npc/banker_settings.yml")),
				"expected no targeted migration warning when neither legacy block is present; got: " + logs);
	}

	@Test
	@DisplayName("WS3 G4: a legacy Loot_Chest: block logs a targeted warning naming the gangland-lootchest module's own YAML")
	void initialize_legacyLootChestBlock_logsTargetedMigrationWarning() throws IOException {
		SettingsFixture.write(tempDir, """
				Money_Symbol: '$'
				Loot_Chest:
				  Countdown_Timer: 60
				""");

		List<String> logs = captureWarnLogs(() -> SettingsFixture.initialize(tempDir));

		assertTrue(logs.stream().anyMatch(m -> m.contains("Loot_Chest") && m.contains("loot_chest_settings.yml")
						&& m.contains("gangland-lootchest")),
				"expected a targeted migration warning naming the module's own settings file; got: " + logs);
	}

	@Test
	@DisplayName("WS3 G4: no legacy Loot_Chest: block means no targeted migration warning")
	void initialize_noLegacyLootChestBlock_logsNoMigrationWarning() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\n");

		List<String> logs = captureWarnLogs(() -> SettingsFixture.initialize(tempDir));

		assertTrue(logs.stream().noneMatch(m -> m.contains("loot_chest_settings.yml")),
				"expected no targeted migration warning when the legacy block is absent; got: " + logs);
	}

	/**
	 * Attaches a throwaway Log4j2 appender directly to the exact {@link Logger} instance
	 * {@code Settings}'s own {@code @CustomLog} field resolves to (same factory call,
	 * {@code org.luckyraven.keystone.logging.Logger.getLogger}, same name — Log4j2's {@code LogManager} hands back
	 * the same singleton for a given name), runs {@code action}, and returns every captured message's formatted
	 * text. No {@code log4j2.xml} exists on this reactor's test classpath, so Log4j2 falls back to its
	 * {@code DefaultConfiguration} (root level {@code ERROR}) — a plain {@code addAppender} would silently never
	 * see a {@code WARN}; {@link Configurator#setLevel} bumps this one logger to {@code WARN} for the duration.
	 * Both the level and the appender are restored/detached afterward regardless of outcome, so nothing leaks into
	 * another test.
	 */
	private static List<String> captureWarnLogs(Runnable action) {
		Logger coreLogger    = (Logger) org.luckyraven.keystone.logging.Logger.getLogger(Settings.class);
		Level  originalLevel = coreLogger.getLevel();
		List<String> captured = new ArrayList<>();
		AbstractAppender appender = new AbstractAppender("settings-test-capture", null, null, false,
				Property.EMPTY_ARRAY) {
			@Override
			public void append(LogEvent event) {
				captured.add(event.getMessage().getFormattedMessage());
			}
		};
		appender.start();
		coreLogger.addAppender(appender);
		Configurator.setLevel(coreLogger, Level.WARN);
		try {
			action.run();
		} finally {
			Configurator.setLevel(coreLogger, originalLevel);
			coreLogger.removeAppender(appender);
			appender.stop();
		}
		return captured;
	}

	@Test
	@DisplayName("an upgraded settings.yml without Take_Money.Enable reads false")
	void takeMoneyEnable_absent_isFalse() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\nWanted:\n  Take_Money:\n    Amount: 50\n");

		SettingsFixture.initialize(tempDir);

		assertFalse(Settings.isWantedTakeMoneyEnabled());
	}

	@Test
	@DisplayName("an absent Take_Money.Formula reads the shipped default")
	void takeMoneyFormula_absent_isTheDefault() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\n");

		SettingsFixture.initialize(tempDir);

		assertEquals("amount * multiplier ^ wanted", Settings.getWantedTakeMoneyFormula());
	}

	@Test
	@DisplayName("Take_Money.Enable: true is read")
	void takeMoneyEnable_true_isRead() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\nWanted:\n  Take_Money:\n    Enable: true\n"
		                               + "    Formula: \"amount * wanted\"\n");

		SettingsFixture.initialize(tempDir);

		assertTrue(Settings.isWantedTakeMoneyEnabled());
		assertEquals("amount * wanted", Settings.getWantedTakeMoneyFormula());
	}

	@Test
	@DisplayName("an absent Bounty.Pay_Notoriety reads false")
	void payNotoriety_absent_isFalse() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\n");

		SettingsFixture.initialize(tempDir);

		assertFalse(Settings.isBountyPayNotoriety());
	}

	@Test
	@DisplayName("the bundled settings.yml ships the star-drop charge and notoriety payout off")
	void bundledSettings_takeMoneyOffByDefault() throws IOException {
		try (java.io.InputStream in = SettingsTest.class.getResourceAsStream("/settings.yml")) {
			java.nio.file.Files.write(tempDir.resolve("settings.yml"), in.readAllBytes());
		}

		SettingsFixture.initialize(tempDir);

		assertFalse(Settings.isWantedTakeMoneyEnabled());
		assertFalse(Settings.isBountyPayNotoriety());
		assertEquals("amount * multiplier ^ wanted", Settings.getWantedTakeMoneyFormula());
	}

	@Test
	@DisplayName("0.16 keys absent: self-defence, takedown minimum, contacts and hospital read their shipped values")
	void cnc016Keys_absent_readShippedDefaults() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\n");

		SettingsFixture.initialize(tempDir);

		assertTrue(Settings.isSelfDefenceEnabled());
		assertEquals(8, Settings.getSelfDefenceWindowSeconds());
		assertEquals(2.0, Settings.getSelfDefenceMinDamage());
		assertEquals(600, Settings.getSelfDefencePairCooldownSeconds());
		assertEquals(0, new BigDecimal("100").compareTo(Settings.getBountyTakedownMinimum()));
		assertTrue(Settings.isContactsEnabled());
		assertEquals(0, new BigDecimal("1000").compareTo(Settings.getContactsPricePerStar()));
		assertEquals(600, Settings.getContactsCooldownSeconds());
		assertEquals(2, Settings.getContactsMaxStars());
		assertTrue(Settings.isHospitalEnabled());
		assertEquals(5, Settings.getHospitalShieldSeconds());
	}

	@Test
	@DisplayName("0.16 keys present: every value is read as written")
	void cnc016Keys_present_readAsWritten() throws IOException {
		SettingsFixture.write(tempDir, """
				Money_Symbol: '$'
				User:
				  Death:
				    Hospital:
				      Enable: false
				      Shield_Seconds: 12
				Bounty:
				  Takedown_Minimum: 250
				Wanted:
				  Self_Defence:
				    Enable: false
				    Window_Seconds: 3
				    Min_Damage: 4.5
				    Pair_Cooldown_Seconds: 90
				  Contacts:
				    Enable: false
				    Price_Per_Star: 77
				    Cooldown_Seconds: 30
				    Max_Stars: 4
				""");

		SettingsFixture.initialize(tempDir);

		assertFalse(Settings.isSelfDefenceEnabled());
		assertEquals(3, Settings.getSelfDefenceWindowSeconds());
		assertEquals(4.5, Settings.getSelfDefenceMinDamage());
		assertEquals(90, Settings.getSelfDefencePairCooldownSeconds());
		assertEquals(0, new BigDecimal("250").compareTo(Settings.getBountyTakedownMinimum()));
		assertFalse(Settings.isContactsEnabled());
		assertEquals(0, new BigDecimal("77").compareTo(Settings.getContactsPricePerStar()));
		assertEquals(30, Settings.getContactsCooldownSeconds());
		assertEquals(4, Settings.getContactsMaxStars());
		assertFalse(Settings.isHospitalEnabled());
		assertEquals(12, Settings.getHospitalShieldSeconds());
	}

	@Test
	@DisplayName("Hospital.Shield_Seconds: 0 is read as 0 (off), not replaced by the default")
	void hospitalShield_zeroReadsAsZero() throws IOException {
		SettingsFixture.write(tempDir, """
				Money_Symbol: '$'
				User:
				  Death:
				    Hospital:
				      Shield_Seconds: 0
				""");

		SettingsFixture.initialize(tempDir);

		assertEquals(0, Settings.getHospitalShieldSeconds());
	}

	@Test
	@DisplayName("the bundled settings.yml ships every 0.16 key at the value the code defaults to")
	void bundledSettings_cnc016KeysMatchCodeDefaults() throws IOException {
		try (java.io.InputStream in = SettingsTest.class.getResourceAsStream("/settings.yml")) {
			java.nio.file.Files.write(tempDir.resolve("settings.yml"), in.readAllBytes());
		}

		SettingsFixture.initialize(tempDir);

		assertTrue(Settings.isSelfDefenceEnabled());
		assertEquals(8, Settings.getSelfDefenceWindowSeconds());
		assertEquals(2.0, Settings.getSelfDefenceMinDamage());
		assertEquals(600, Settings.getSelfDefencePairCooldownSeconds());
		assertEquals(0, new BigDecimal("100").compareTo(Settings.getBountyTakedownMinimum()));
		assertTrue(Settings.isContactsEnabled());
		assertEquals(0, new BigDecimal("1000").compareTo(Settings.getContactsPricePerStar()));
		assertEquals(600, Settings.getContactsCooldownSeconds());
		assertEquals(2, Settings.getContactsMaxStars());
		assertTrue(Settings.isHospitalEnabled());
		assertEquals(5, Settings.getHospitalShieldSeconds());
	}

	@Test
	@DisplayName("0.26.0 Text_Prompt.Mode: a missing key reads auto")
	void textPromptModeDefaultsToAuto() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\n");

		SettingsFixture.initialize(tempDir);

		assertEquals("auto", Settings.getTextPromptMode());
	}

	@Test
	@DisplayName("0.26.0 Text_Prompt.Mode: a written value is read, and the bundled settings.yml ships auto")
	void textPromptModeReadsTheKey() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\nText_Prompt:\n  Mode: chat\n");
		SettingsFixture.initialize(tempDir);
		assertEquals("chat", Settings.getTextPromptMode());

		org.bukkit.configuration.file.YamlConfiguration bundled;
		try (java.io.Reader reader = new java.io.InputStreamReader(SettingsTest.class.getResourceAsStream("/settings.yml"),
				java.nio.charset.StandardCharsets.UTF_8)) {
			bundled = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(reader);
		}
		assertEquals("auto", bundled.getString("Text_Prompt.Mode"));
	}

	@Test
	@DisplayName("0.22.0 Bounty.Poster.Minimum: a missing key reads 1000")
	void posterMinimum_missingReadsDefault() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\n");

		SettingsFixture.initialize(tempDir);

		assertEquals(0, new BigDecimal("1000").compareTo(Settings.getBountyPosterMinimum()));
	}

	@Test
	@DisplayName("0.22.0 Bounty.Poster.Minimum: a written value is read, and 0 stays 0 (everyone with a bounty)")
	void posterMinimum_parsesWrittenValueAndZero() throws IOException {
		SettingsFixture.write(tempDir, "Money_Symbol: '$'\nBounty:\n  Poster:\n    Minimum: 250\n");
		SettingsFixture.initialize(tempDir);
		assertEquals(0, new BigDecimal("250").compareTo(Settings.getBountyPosterMinimum()));

		SettingsFixture.write(tempDir, "Money_Symbol: '$'\nBounty:\n  Poster:\n    Minimum: 0\n");
		SettingsFixture.initialize(tempDir);
		assertEquals(0, BigDecimal.ZERO.compareTo(Settings.getBountyPosterMinimum()));
	}

	@Test
	@DisplayName("0.22.0: the bundled settings.yml ships Bounty.Poster.Minimum at 1000, block-style")
	void bundledSettings_shipsPosterMinimum() throws IOException {
		byte[] bytes;
		try (java.io.InputStream in = SettingsTest.class.getResourceAsStream("/settings.yml")) {
			bytes = in.readAllBytes();
		}
		java.nio.file.Files.write(tempDir.resolve("settings.yml"), bytes);

		SettingsFixture.initialize(tempDir);

		assertEquals(0, new BigDecimal("1000").compareTo(Settings.getBountyPosterMinimum()));
		String text = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
		assertTrue(text.matches("(?s).*\\R[ \\t]+Poster:[ \\t]*\\R(?:[ \\t]*#[^\\r\\n]*\\R)*[ \\t]+Minimum: 1000.*"),
		           "block-style Poster / Minimum written out (comment lines allowed between)");

		org.bukkit.configuration.file.YamlConfiguration yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
				new java.io.StringReader(text));
		assertTrue(yaml.isSet("Bounty.Poster.Minimum"), "Bounty.Poster.Minimum is shipped in settings.yml");
		assertEquals(1000, yaml.getInt("Bounty.Poster.Minimum"));
	}
}
