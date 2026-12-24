package org.luckyraven.gangland.npcshops.banker;

import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.luckyraven.gangland.npcshops.banker.economy.BankerEconomyContract;
import org.luckyraven.gangland.npcshops.banker.economy.BankerEconomyContract.RenameInfo;
import org.luckyraven.gangland.npcshops.banker.message.BankerMessageContract;
import org.luckyraven.gangland.npcshops.banker.view.BankerFlowSession;
import org.luckyraven.gangland.npcshops.banker.view.BankerRenameAccountView;
import org.luckyraven.gangland.npcshops.testsupport.PromptRig;
import org.luckyraven.keystone.inventory.flow.MenuFlow;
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

@DisplayName("Banker rename - the new account name is asked through the text prompt")
class BankerRenameAccountViewPromptTest {

	private final BankerFlowSession     session  = new BankerFlowSession(null);
	private final BankerEconomyContract economy  = mock(BankerEconomyContract.class);
	private final BankerMessageContract messages = mock(BankerMessageContract.class);

	private PromptRig<BankerFlowSession> rig;
	private BankerRenameAccountView      view;
	private MenuFlow<BankerFlowSession>  flow;

	@BeforeEach
	void setUp() {
		rig = new PromptRig<>();
		when(messages.renameSuccess("Old", "Vault")).thenReturn("renamed");
		when(messages.renameNameEmpty()).thenReturn("empty");
		when(messages.renameNameUnchanged()).thenReturn("unchanged");
		when(messages.noAccount()).thenReturn("none");
		when(messages.renameCannotAfford(any())).thenReturn("poor");

		@SuppressWarnings("unchecked")
		Panel<BankerFlowSession> menu = mock(Panel.class);
		when(menu.rows(session)).thenReturn(3);
		when(menu.title(session)).thenReturn("menu");

		view = new BankerRenameAccountView(rig.plugin, economy, messages, rig.oncePerTick());
		flow = rig.open(session, Map.of(BankerFlowSession.PANEL_MENU, menu), BankerFlowSession.PANEL_MENU);
	}

	@AfterEach
	void tearDown() {
		rig.close();
	}

	private void ask(boolean hasAccount, boolean canAfford) {
		when(economy.renameInfo(rig.viewer)).thenReturn(
				new RenameInfo(hasAccount, "Old", BigDecimal.TEN, new BigDecimal("5"), canAfford));
		view.open(flow, rig.viewer);
	}

	@ParameterizedTest
	@EnumSource(value = BankerEconomyContract.Result.class, names = {"SUCCESS", "NO_ACCOUNT",
	                                                                "CANNOT_AFFORD_RENAME"})
	@DisplayName("the trimmed name is tried once, the prompt closes and the menu comes back")
	void answered(BankerEconomyContract.Result result) {
		when(economy.tryRenameAccount(rig.viewer, "Vault")).thenReturn(result);
		ask(true, true);
		TextPrompt prompt = rig.asked();

		assertEquals("Rename (Fee: $5)", prompt.title());
		assertEquals("Old", prompt.initialText());
		assertEquals(Material.NAME_TAG, prompt.icon().getType());

		PromptResponse response = rig.prompts.submit(rig.viewer, " Vault ");

		assertFalse(response.keepsOpen());
		verify(economy).tryRenameAccount(rig.viewer, "Vault");
		verify(rig.viewer).sendMessage(switch (result) {
			case SUCCESS -> "renamed";
			case NO_ACCOUNT -> "none";
			default -> "poor";
		});
		rig.assertPanelIsBack(BankerFlowSession.PANEL_MENU);
	}

	@ParameterizedTest
	@EnumSource(value = BankerEconomyContract.Result.class, names = {"NAME_EMPTY", "NAME_UNCHANGED"})
	@DisplayName("an empty or unchanged name leaves the prompt open")
	void stays(BankerEconomyContract.Result result) {
		when(economy.tryRenameAccount(rig.viewer, "Old")).thenReturn(result);
		ask(true, true);

		PromptResponse response = rig.prompts.submit(rig.viewer, "Old");

		assertTrue(response.keepsOpen());
		assertNull(response.message());
		verify(rig.viewer).sendMessage(result == BankerEconomyContract.Result.NAME_EMPTY ? "empty" : "unchanged");
		assertTrue(flow.suppressClose());
	}

	@Test
	@DisplayName("a cancelled prompt renames nothing and brings the menu back")
	void cancelled() {
		ask(true, true);

		rig.prompts.cancel(rig.viewer);

		verify(economy, never()).tryRenameAccount(any(), any());
		rig.assertPanelIsBack(BankerFlowSession.PANEL_MENU);
	}

	@ParameterizedTest
	@org.junit.jupiter.params.provider.CsvSource({"false, true, none", "true, false, poor"})
	@DisplayName("without an account or the fee the player is not asked")
	void notAsked(boolean hasAccount, boolean canAfford, String message) {
		ask(hasAccount, canAfford);

		assertTrue(rig.prompts.opened().isEmpty());
		assertFalse(flow.suppressClose());
		verify(rig.viewer).sendMessage(message);
	}

	@Test
	@DisplayName("a button clicked twice in one tick asks once, and the menu comes back once")
	void clickedTwice() {
		ask(true, true);
		view.open(flow, rig.viewer);

		rig.assertAskedOnceAndBack(BankerFlowSession.PANEL_MENU);
	}

}
