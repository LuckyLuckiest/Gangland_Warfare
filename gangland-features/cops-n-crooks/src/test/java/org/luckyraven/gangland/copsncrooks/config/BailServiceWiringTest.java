package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailResult;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract.ChargeResult;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.integration.detainment.DetainmentSettings;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 bail: the {@code bailService} bean is wired with the module's {@code Detainment.Bail.Friend} settings and a
 * cooldown service, so the friend bail honours detainment.yml and a payer's second bail is held back.
 */
@DisplayName("CopsNCrooksModuleConfig.bailService - friend bail wiring")
class BailServiceWiringTest {

	private YamlConfiguration             module;
	private DetainmentSettings            settings;
	private DetainmentService             detainment;
	private DetainmentEconomyContract     economy;
	private CopsNCrooksModuleConfig       config;
	private Player                        payer;
	private Player                        target;

	@BeforeEach
	void setUp() {
		InputStream in = BailServiceWiringTest.class.getClassLoader().getResourceAsStream("copsncrooks/detainment.yml");
		module = YamlConfiguration.loadConfiguration(
				new InputStreamReader(Objects.requireNonNull(in), StandardCharsets.UTF_8));

		FileManager fileManager = mock(FileManager.class);
		FileHandler settingsHandler   = handler(new YamlConfiguration(), "settings");
		FileHandler detainmentHandler = handler(module, "detainment");
		when(fileManager.getFile("settings")).thenReturn(settingsHandler);
		when(fileManager.getFile("detainment")).thenReturn(detainmentHandler);
		settings = new DetainmentSettings(fileManager);
		settings.initialize();

		detainment = mock(DetainmentService.class);
		economy    = mock(DetainmentEconomyContract.class);
		when(economy.tryCharge(any(Player.class), anyDouble())).thenReturn(ChargeResult.SUCCESS);
		config = new CopsNCrooksModuleConfig(mock(JavaPlugin.class), new DependencyContainer());

		payer  = player();
		target = player();
		when(detainment.isJailed(target)).thenReturn(true);
	}

	private static FileHandler handler(YamlConfiguration config, String name) {
		FileHandler handler = mock(FileHandler.class);
		when(handler.getFileConfiguration()).thenReturn(config);
		when(handler.getName()).thenReturn(name);
		when(handler.getDirectory()).thenReturn("copsncrooks/" + name);
		when(handler.getFileType()).thenReturn(".yml");
		return handler;
	}

	private static Player player() {
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		when(player.isOnline()).thenReturn(true);
		return player;
	}

	private BailService bean() {
		DetainmentCostsContract costs = mock(DetainmentCostsContract.class);
		return config.bailService(detainment, new DetainmentRegistry(new FakeRepository<>(), new JailRegistry()), costs,
		                          economy, mock(ReleasePipeline.class), mock(DetainmentSoundContract.class), settings);
	}

	@Test
	@DisplayName("with the shipped settings a friend bail succeeds, and the same payer's second one is on cooldown")
	void defaults_cooldownIsWired() {
		BailService bail = bean();

		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer, target));
		assertEquals(BailResult.COOLDOWN, bail.tryPayBailFor(payer, target));
	}

	@Test
	@DisplayName("Detainment.Bail.Friend.Enabled: false in detainment.yml disables the friend bail through the bean")
	void settingsAreWired() {
		module.set("Detainment.Bail.Friend.Enabled", false);
		settings.initialize();

		assertEquals(BailResult.DISABLED, bean().tryPayBailFor(payer, target));
	}

	@Test
	@DisplayName("a reload of detainment.yml after the bean exists takes effect without rebuilding it")
	void reloadIsHonoured() {
		BailService bail = bean();
		module.set("Detainment.Bail.Friend.Enabled", false);
		settings.initialize();

		assertEquals(BailResult.DISABLED, bail.tryPayBailFor(payer, target));
	}
}
