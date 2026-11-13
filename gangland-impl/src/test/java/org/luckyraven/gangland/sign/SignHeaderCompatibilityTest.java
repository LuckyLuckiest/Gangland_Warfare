package org.luckyraven.gangland.sign;

import org.luckyraven.keystone.sign.SignType;
import org.bukkit.ChatColor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.gangland.config.GameplayConfig;
import org.luckyraven.gangland.bootstrap.GanglandContext;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.WantedStars;
import org.luckyraven.gangland.data.wanted.ContactDesk;
import org.luckyraven.gangland.item.configuration.UniqueItemAddon;
import org.luckyraven.keystone.sign.registry.SignFormatRegistry;
import org.luckyraven.keystone.sign.registry.SignTypeDefinition;
import org.luckyraven.keystone.sign.registry.SignTypeRegistry;
import org.luckyraven.keystone.sign.service.SignFormatterService;
import org.luckyraven.keystone.sign.service.SignInformation;
import org.luckyraven.keystone.sign.service.SignInteraction;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.item.ItemParser;
import org.luckyraven.keystone.item.ItemSerializerRegistry;
import org.luckyraven.keystone.permission.PermissionManager;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * GL-T1 (DESIGN-sign P1/P2): pins the header vocabulary of the shipped sign system on the 0.21.8 types, so the switch
 * to keystone-sign cannot drift. Every header resolves in its typed, bare generated and formatted form to the same
 * definition; the interaction prefix is {@code glw-}; the typed key beats the generated key.
 *
 * <p>Car headers ({@code glw-car-buy}, {@code glw-car-sell}) come from gadget's {@code SignContributions} bean and are
 * not reachable from gangland-impl tests; gadget's {@code CarSignHeaderCompatibilityTest} pins them through the real
 * {@code CarSignContribution} (the sign-switch lane must keep it green).
 */
@DisplayName("Sign headers - typed, generated and formatted forms resolve (GL-T1, P1/P2)")
class SignHeaderCompatibilityTest {

	/** typed key, generated key - exactly the P1 list that gangland-impl registers itself. */
	private static Stream<Arguments> headers() {
		return Stream.of(Arguments.of("glw-buy", "BUY"), Arguments.of("glw-sell", "SELL"),
		                 Arguments.of("glw-item-buy", "ITEM-BUY"), Arguments.of("glw-item-sell", "ITEM-SELL"),
		                 Arguments.of("glw-view", "VIEW"), Arguments.of("glw-wanted", "WANTED"),
		                 Arguments.of("glw-bounty", "BOUNTY"), Arguments.of("glw-weapon-buy", "WEAPON-BUY"),
		                 Arguments.of("glw-weapon-sell", "WEAPON-SELL"), Arguments.of("glw-ammo-buy", "AMMO-BUY"),
		                 Arguments.of("glw-ammo-sell", "AMMO-SELL"),
		                 Arguments.of("glw-wearable-buy", "WEARABLE-BUY"),
		                 Arguments.of("glw-wearable-sell", "WEARABLE-SELL"));
	}

	private SignTypeRegistry registry;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() throws Exception {
		registry = new SignTypeRegistry("Gangland_Warfare");
		SignInteraction signInteraction = new SignInteraction("glw", "gangland.sign.create", "gangland.sign.break", registry,
		                                                      new SignFormatterService(new SignFormatRegistry()),
		                                                      mock(SignInformation.class));

		LegacySignRewriter rewriter = new LegacySignRewriter("item-buy:weapon", "item-sell:weapon", "item-buy:ammo",
		                                                     "item-sell:ammo", "item-buy:wearable",
		                                                     "item-sell:wearable");

		SignManager manager = new SignManager(mock(Gangland.class), "glw", registry, signInteraction,
		                                      mock(UniqueItemAddon.class), mock(ItemSerializerRegistry.class),
		                                      mock(ItemParser.class), mock(UserManager.class),
		                                      mock(UserManager.class), new DependencyContainer(), rewriter,
		                                      mock(WantedStars.class), new ContactDesk(() -> 0L));

		for (SignTypeDefinition definition : manager.setupSigns()) {
			registry.register(definition);
		}
	}

	private void assertResolvesTo(String line, String typed, String generated) {
		SignTypeDefinition found = registry.findByLine(line)
		                                   .orElseThrow(() -> new AssertionError("'" + line + "' must resolve"));
		assertEquals(typed, found.getSignType().typed(), "typed key for '" + line + "'");
		assertEquals(generated, found.getSignType().generated(), "generated key for '" + line + "'");
	}

	@ParameterizedTest(name = "{0} / {1}")
	@MethodSource("headers")
	@DisplayName("everyHeader_typedGeneratedFormatted_resolve")
	void everyHeader_typedGeneratedFormatted_resolve(String typed, String generated) {

		assertResolvesTo(typed, typed, generated);
		assertResolvesTo(generated, typed, generated);
		assertResolvesTo(ChatColor.translateAlternateColorCodes('&', "&8[&3" + generated + "&8]"), typed, generated);
		assertResolvesTo(ChatColor.translateAlternateColorCodes('&', "&8[&3" + typed + "&8]"), typed, generated);
	}

	@Test
	@DisplayName("normalisation strips colour, lowercases with Locale.ROOT, drops [ ] and trims")
	void normalisation_stripsColourLowercasesDropsBracketsTrims() {
		assertResolvesTo("  [GLW-Buy]  ", "glw-buy", "BUY");
		assertResolvesTo(ChatColor.RED + "[" + ChatColor.BOLD + "Item-Sell" + ChatColor.RESET + "]", "glw-item-sell",
		                 "ITEM-SELL");

		Locale previous = Locale.getDefault();
		try {
			Locale.setDefault(new Locale("tr", "TR"));
			// a locale-sensitive toLowerCase would turn the I of ITEM-BUY into a dotless i and miss
			assertResolvesTo("ITEM-BUY", "glw-item-buy", "ITEM-BUY");
		} finally {
			Locale.setDefault(previous);
		}
	}

	@Test
	@DisplayName("an unknown header and an empty line resolve to nothing")
	void unknownHeader_resolvesToNothing() {
		assertTrue(registry.findByLine("glw-nonexistent").isEmpty());
		assertTrue(registry.findByLine("").isEmpty());
	}

	@Test
	@DisplayName("prefixIsGlw: the signInteraction bean prefix is glw- and every registered typed key carries it")
	void prefixIsGlw() {
		GameplayConfig config = new GameplayConfig(mock(Gangland.class), mock(GanglandContext.class));
		SignInteraction bean = config.signInteraction(registry, new SignFormatterService(new SignFormatRegistry()),
		                                              mock(SignInformation.class), mock(PermissionManager.class));

		assertEquals("glw-", bean.getPrefix());
		assertEquals("glw", Gangland.SHORT_PREFIX);

		Set<String> typedKeys = registry.getDefinitions().keySet();
		assertEquals(13, typedKeys.size(), "13 headers registered by gangland-impl itself (no module in this test)");
		typedKeys.forEach(key -> assertTrue(key.startsWith("glw-"), key));
	}

	@Test
	@DisplayName("typedBeatsGenerated: a line matching one typed key and another generated key resolves the typed owner")
	void typedBeatsGenerated() {
		SignTypeRegistry   plain          = new SignTypeRegistry("Gangland_Warfare");
		SignTypeDefinition generatedOwner = definition("x-typed", "CLASH");
		SignTypeDefinition typedOwner     = definition("clash", "Y-GEN");

		plain.register(generatedOwner);
		plain.register(typedOwner);

		assertEquals("clash", plain.findByLine("CLASH").orElseThrow().getSignType().typed());
		assertEquals("x-typed", plain.findByLine("x-typed").orElseThrow().getSignType().typed());
	}

	private static SignTypeDefinition definition(String typed, String generated) {
		SignTypeDefinition definition = mock(SignTypeDefinition.class);
		when(definition.getSignType()).thenReturn(new SignType(typed, generated));
		return definition;
	}
}
