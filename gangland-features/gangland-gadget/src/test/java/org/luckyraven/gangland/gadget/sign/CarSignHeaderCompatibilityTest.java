package org.luckyraven.gangland.gadget.sign;

import org.bukkit.ChatColor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.gadget.car.CarManager;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.keystone.sign.registry.SignTypeDefinition;
import org.luckyraven.keystone.sign.registry.SignTypeRegistry;
import org.luckyraven.keystone.sign.type.Sign;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

/**
 * GL-T1 / P-SIGN-1 for the two headers gadget contributes: {@code glw-car-buy} / {@code CAR-BUY} and
 * {@code glw-car-sell} / {@code CAR-SELL}, built through the real {@link CarSignContribution} with the prefix
 * {@code SignManager} passes ({@code glw-}). Typed, bare generated and formatted forms all resolve to the same
 * definition. Must stay green across the keystone-sign switch.
 */
@DisplayName("Car sign headers - typed, generated and formatted forms resolve (GL-T1, P-SIGN-1)")
class CarSignHeaderCompatibilityTest {

	private SignTypeRegistry registry;

	@BeforeAll
	static void bootstrap() {
		BukkitRegistryFixture.install();
	}

	@BeforeEach
	void setUp() {
		registry = new SignTypeRegistry("Gangland_Warfare");
		List<Sign> signs = new CarSignContribution(mock(UserManager.class), mock(CarManager.class), mock(GarageMessages.class)).signs("glw-");

		assertEquals(2, signs.size(), "gadget contributes exactly the car-buy and car-sell signs");

		for (Sign sign : signs) {
			registry.register(sign.createDefinition());
		}
	}

	private void assertResolvesTo(String line, String typed, String generated) {
		SignTypeDefinition found = registry.findByLine(line)
		                                   .orElseThrow(() -> new AssertionError("'" + line + "' must resolve"));
		assertEquals(typed, found.getSignType().typed(), "typed key for '" + line + "'");
		assertEquals(generated, found.getSignType().generated(), "generated key for '" + line + "'");
	}

	@ParameterizedTest(name = "{0} / {1}")
	@CsvSource({"glw-car-buy,CAR-BUY", "glw-car-sell,CAR-SELL"})
	@DisplayName("carHeaders_typedGeneratedFormatted_resolve")
	void carHeaders_typedGeneratedFormatted_resolve(String typed, String generated) {
		assertResolvesTo(typed, typed, generated);
		assertResolvesTo(generated, typed, generated);
		assertResolvesTo(ChatColor.translateAlternateColorCodes('&', "&8[&3" + generated + "&8]"), typed, generated);
		assertResolvesTo(ChatColor.translateAlternateColorCodes('&', "&8[&3" + typed + "&8]"), typed, generated);
	}
}
