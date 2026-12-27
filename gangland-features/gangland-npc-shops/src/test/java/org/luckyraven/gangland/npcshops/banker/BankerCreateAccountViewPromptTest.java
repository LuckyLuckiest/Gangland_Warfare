package org.luckyraven.gangland.npcshops.banker;

import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.luckyraven.gangland.npcshops.banker.config.BankerSettings;
import org.luckyraven.gangland.npcshops.banker.economy.BankerEconomyContract;
import org.luckyraven.gangland.npcshops.banker.economy.BankerEconomyContract.CreationInfo;
import org.luckyraven.gangland.npcshops.banker.message.BankerMessageContract;
import org.luckyraven.gangland.npcshops.banker.view.BankerCreateAccountView;
import org.luckyraven.gangland.npcshops.banker.view.BankerFlowSession;
import org.luckyraven.gangland.npcshops.testsupport.PromptRig;
import org.luckyraven.keystone.inventory.flow.Panel;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.TextPrompt;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Banker open-account panel - the account name is asked through the text prompt")
class BankerCreateAccountViewPromptTest {

	private static final int SLOT_CONFIRM = 11;

	private final BankerFlowSession     session  = new BankerFlowSession(null);
	private final BankerEconomyContract economy  = mock(BankerEconomyContract.class);
	private final BankerMessageContract messages = mock(BankerMessageContract.class);

	private PromptRig<BankerFlowSession> rig;

	@BeforeEach
	void setUp() {
		rig = new PromptRig<>();
		when(messages.createNameEmpty()).thenReturn("empty");
		when(messages.createSuccess("Vault")).thenReturn("created");
		when(messages.createAlreadyHasAccount()).thenReturn("already");
		when(messages.createCannotAfford(any())).thenReturn("poor");
	}

	@AfterEach
	void tearDown() {
		rig.close();
	}

	private void clickConfirm(boolean canAfford) {
		when(economy.creationInfo(rig.viewer)).thenReturn(
				new CreationInfo(false, BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ZERO, canAfford));

		BankerSettings settings = mock(BankerSettings.class);
		when(settings.getInventoryFillItem()).thenReturn("BLACK_STAINED_GLASS_PANE");
		when(settings.getInventoryFillName()).thenReturn(" ");

		@SuppressWarnings("unchecked")
		Panel<BankerFlowSession> menu = mock(Panel.class);
		when(menu.rows(session)).thenReturn(3);
		when(menu.title(session)).thenReturn("menu");

		rig.open(session, Map.of(BankerFlowSession.PANEL_CREATE,
		                         new BankerCreateAccountView(rig.plugin, settings, economy, messages,
		                                                     rig.oncePerTick()),
		                         BankerFlowSession.PANEL_MENU, menu), BankerFlowSession.PANEL_CREATE);
		rig.click(SLOT_CONFIRM);
	}

	@ParameterizedTest
	@EnumSource(value = BankerEconomyContract.Result.class, names = {"SUCCESS", "ALREADY_HAS_ACCOUNT",
	                                                                "CANNOT_AFFORD_CREATION"})
	@DisplayName("the trimmed name is tried once, the prompt closes and the menu comes back")
	void answered(BankerEconomyContract.Result result) {
		when(economy.tryCreateAccount(rig.viewer, "Vault")).thenReturn(result);
		clickConfirm(true);
		TextPrompt prompt = rig.asked();

		assertEquals("Account Name", prompt.title());
		assertEquals("", prompt.initialText());
		assertEquals(Material.NAME_TAG, prompt.icon().getType());

		PromptResponse response = rig.prompts.submit(rig.viewer, " Vault ");

		assertFalse(response.keepsOpen());
		verify(economy).tryCreateAccount(rig.viewer, "Vault");
		verify(rig.viewer).sendMessage(switch (result) {
			case SUCCESS -> "created";
			case ALREADY_HAS_ACCOUNT -> "already";
			default -> "poor";
		});
		rig.assertPanelIsBack(BankerFlowSession.PANEL_MENU);
	}

	@Test
	@DisplayName("a blank name is refused without touching money, and the prompt stays open")
	void blankName() {
		clickConfirm(true);

		PromptResponse response = rig.prompts.submit(rig.viewer, "   ");

		assertTrue(response.keepsOpen());
		assertNull(response.message());
		verify(rig.viewer).sendMessage("empty");
		verify(economy, never()).tryCreateAccount(any(), any());
	}

	@Test
	@DisplayName("a cancelled prompt opens no account and brings the menu back")
	void cancelled() {
		clickConfirm(true);

		rig.prompts.cancel(rig.viewer);

		verify(economy, never()).tryCreateAccount(any(), any());
		rig.assertPanelIsBack(BankerFlowSession.PANEL_MENU);
	}

	@Test
	@DisplayName("a player who cannot afford the fee is not asked")
	void cannotAfford() {
		clickConfirm(false);

		assertTrue(rig.prompts.opened().isEmpty());
		verify(rig.viewer).sendMessage("poor");
	}

	@Test
	@DisplayName("a button clicked twice in one tick asks once, and the menu comes back once")
	void clickedTwice() {
		clickConfirm(true);
		rig.click(SLOT_CONFIRM);

		rig.assertAskedOnceAndBack(BankerFlowSession.PANEL_MENU);
	}

}
