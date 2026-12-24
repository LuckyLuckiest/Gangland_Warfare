package org.luckyraven.gangland.sign;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.luckyraven.gangland.sign.extension.SignSaleCheck;
import org.luckyraven.keystone.sign.aspect.SignAspect;
import org.luckyraven.keystone.sign.model.ParsedSign;
import org.luckyraven.keystone.sign.SignType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.WantedStars;
import org.luckyraven.gangland.item.configuration.UniqueItemAddon;
import org.luckyraven.gangland.sign.extension.SignTypeContribution;
import org.luckyraven.keystone.sign.handler.SignHandler;
import org.luckyraven.keystone.sign.model.SignFormat;
import org.luckyraven.keystone.sign.parser.SignParser;
import org.luckyraven.keystone.sign.registry.SignFormatRegistry;
import org.luckyraven.keystone.sign.registry.SignTypeDefinition;
import org.luckyraven.keystone.sign.registry.SignTypeRegistry;
import org.luckyraven.keystone.sign.service.SignFormatterService;
import org.luckyraven.keystone.sign.service.SignInformation;
import org.luckyraven.keystone.sign.service.SignInteraction;
import org.luckyraven.keystone.sign.type.Sign;
import org.luckyraven.keystone.sign.validation.SignValidator;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.item.ItemParser;
import org.luckyraven.keystone.item.ItemSerializerRegistry;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Pins the sign-extension seam end-to-end through {@link SignManager#setupSigns()} (gadget T4): a
 * {@link SignTypeContribution} bean present in the container gets appended to the definitions
 * {@code setupSigns()} builds, alongside the flip-stable core signs. **Containment assertions only, never a
 * total count** — flip 4 (weapon) removes six more core definitions and would turn a count assertion red with no
 * owning task in this checklist.
 */
@DisplayName("SignManager.setupSigns() — contributed sign types")
class SignManagerContributionTest {

	@Test
	@DisplayName("a stub SignTypeContribution's signs are appended, and the flip-stable core signs survive")
	void setupSigns_appendsContributedSigns_andKeepsCoreSigns() throws Exception {
		DependencyContainer container = new DependencyContainer();

		SignType stubType = new SignType("glw-stub-contrib", "STUB-CONTRIB");
		Sign     stubSign = new Sign() {
			@Override
			public SignTypeDefinition createDefinition() {
				return SignTypeDefinition.builder()
				                          .signType(stubType)
				                          .signValidator(mock(SignValidator.class))
				                          .signParser(mock(SignParser.class))
				                          .handler(mock(SignHandler.class))
				                          .build();
			}

			@Override
			public SignFormat createFormat() {
				return SignFormat.builder().formatName("stub-contrib").signTypePrefix(stubType.typed()).build();
			}
		};

		SignTypeContribution stubContribution = signPrefix -> List.of(stubSign);
		container.registerInstance(SignTypeContribution.class, stubContribution);

		SignManager manager = manager(container, mock(ItemParser.class));

		List<SignTypeDefinition> definitions = manager.setupSigns();

		Set<String> typedKeys = definitions.stream()
		                                   .map(definition -> definition.getSignType().typed())
		                                   .collect(Collectors.toSet());

		assertTrue(typedKeys.contains("glw-stub-contrib"), "the contributed sign must be present");
		assertTrue(typedKeys.contains("glw-buy"), "flip-stable core sign glw-buy must survive");
		assertTrue(typedKeys.contains("glw-sell"), "flip-stable core sign glw-sell must survive");
		assertTrue(typedKeys.contains("glw-item-buy"), "generic item-buy sign type must be registered (T-G3)");
		assertTrue(typedKeys.contains("glw-item-sell"), "generic item-sell sign type must be registered (T-G3)");
		assertTrue(typedKeys.contains("glw-view"), "flip-stable core sign glw-view must survive");
		assertTrue(typedKeys.contains("glw-wanted"), "flip-stable core sign glw-wanted must survive");
		assertTrue(typedKeys.contains("glw-bounty"), "flip-stable core sign glw-bounty must survive");
	}

	@Test
	@DisplayName("a module's SignSaleCheck bean is asked by the sell and the item-sell sign")
	void setupSigns_sellSignsAskTheSaleCheck() throws Exception {
		DependencyContainer container = new DependencyContainer();
		container.registerInstance(SignSaleCheck.class, held -> "fix it first");
		ItemStack  diamond    = new ItemStack(Material.DIAMOND) {
			@Override
			public boolean isSimilar(ItemStack other) {
				return true; // the real one needs a server's item factory
			}
		};
		ItemParser itemParser = mock(ItemParser.class);
		when(itemParser.parse("diamond")).thenReturn(diamond);
		Player          player    = mock(Player.class);
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.getStorageContents()).thenReturn(new ItemStack[]{diamond});
		ParsedSign parsed = mock(ParsedSign.class);
		when(parsed.getContent()).thenReturn("diamond");
		when(parsed.getAmount()).thenReturn(1);

		List<SignTypeDefinition> selling = manager(container, itemParser).setupSigns().stream()
		                                                                 .filter(definition -> Set.of("glw-sell", "glw-item-sell")
		                                                                                          .contains(definition.getSignType().typed()))
		                                                                 .toList();

		assertEquals(2, selling.size());
		for (SignTypeDefinition definition : selling) {
			SignAspect item = definition.getAspects().get(1);
			assertFalse(item.canExecute(player, parsed), definition.getSignType().typed());
			assertEquals("fix it first", item.failureReason(player, parsed), definition.getSignType().typed());
		}
	}

	private static SignManager manager(DependencyContainer container, ItemParser itemParser) {
		SignFormatRegistry formatRegistry = new SignFormatRegistry();
		SignInteraction    signInteraction = new SignInteraction("glw", "gangland.sign.create", "gangland.sign.break", new SignTypeRegistry("Gangland_Warfare"),
		                                                         new SignFormatterService(formatRegistry),
		                                                         mock(SignInformation.class));

		@SuppressWarnings("unchecked")
		UserManager<org.bukkit.entity.Player> onlineUsers = mock(UserManager.class);
		@SuppressWarnings("unchecked")
		UserManager<org.bukkit.OfflinePlayer> offlineUsers = mock(UserManager.class);

		LegacySignRewriter legacySignRewriter = new LegacySignRewriter("item-buy:weapon", "item-sell:weapon",
		                                                               "item-buy:ammo", "item-sell:ammo",
		                                                               "item-buy:wearable", "item-sell:wearable");

		return new SignManager(mock(Gangland.class), "glw", new SignTypeRegistry("Gangland_Warfare"), signInteraction,
		                                      mock(UniqueItemAddon.class), mock(ItemSerializerRegistry.class),
		                                      itemParser, onlineUsers, offlineUsers, container,
		                                      legacySignRewriter, mock(WantedStars.class),
		                                      new org.luckyraven.gangland.data.wanted.ContactDesk(() -> 0L));
	}
}
