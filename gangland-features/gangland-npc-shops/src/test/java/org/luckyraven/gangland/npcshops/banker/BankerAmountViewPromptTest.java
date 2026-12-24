package org.luckyraven.gangland.npcshops.banker;

import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.luckyraven.gangland.npcshops.banker.economy.BankerEconomyContract;
import org.luckyraven.gangland.npcshops.banker.economy.BankerEconomyContract.BankerSnapshot;
import org.luckyraven.gangland.npcshops.banker.message.BankerMessageContract;
import org.luckyraven.gangland.npcshops.banker.view.BankerAmountView;
import org.luckyraven.gangland.npcshops.banker.view.BankerFlowSession;
import org.luckyraven.gangland.npcshops.testsupport.PromptRig;
import org.luckyraven.keystone.economy.Currency;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.TextPrompt;
import org.luckyraven.keystone.util.ChatUtil;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Banker amount panel - the exact amount is asked through the text prompt")
class BankerAmountViewPromptTest {

	private static final int SLOT_CUSTOM = 31;

	private final BankerFlowSession session = new BankerFlowSession(null);

	private PromptRig<BankerFlowSession> rig;

	@BeforeEach
	void setUp() {
		rig = new PromptRig<>();

		BankerEconomyContract economy = mock(BankerEconomyContract.class);
		when(economy.snapshot(rig.viewer)).thenReturn(
				new BankerSnapshot(true, new BigDecimal("500"), BigDecimal.ZERO, new BigDecimal("1000"),
				                   new BigDecimal("1000"), 0D, null, null, null));
		session.amountMode   = BankerAmountView.Mode.DEPOSIT;
		session.amountStaged = Currency.of(new BigDecimal("25"));

		BankerAmountView view = new BankerAmountView(rig.plugin, economy, mock(BankerMessageContract.class),
		                                             rig.oncePerTick());
		rig.open(session, Map.of(BankerFlowSession.PANEL_AMOUNT, view), BankerFlowSession.PANEL_AMOUNT);
		rig.click(SLOT_CUSTOM);
	}

	@AfterEach
	void tearDown() {
		rig.close();
	}

	@Test
	@DisplayName("the prompt shows the staged amount, and the trimmed answer becomes it")
	void accepted() {
		TextPrompt prompt = rig.asked();

		assertEquals("Set Amount", prompt.title());
		assertEquals(session.amountStaged.toPlainString(), prompt.initialText());
		assertEquals(Material.PAPER, prompt.icon().getType());

		PromptResponse response = rig.prompts.submit(rig.viewer, " 99 ");

		assertFalse(response.keepsOpen());
		assertEquals(Currency.of(new BigDecimal("99")), session.amountStaged);
		rig.assertPanelIsBack(BankerFlowSession.PANEL_AMOUNT);
	}

	@Test
	@DisplayName("an answer over the maximum is capped, and the player is told")
	void capped() {
		PromptResponse response = rig.prompts.submit(rig.viewer, "9999");

		assertFalse(response.keepsOpen());
		assertEquals(Currency.of(new BigDecimal("500")), session.amountStaged);
		verify(rig.viewer).sendMessage(ChatUtil.color("&eAmount capped at &f$500&e."));
		rig.assertPanelIsBack(BankerFlowSession.PANEL_AMOUNT);
	}

	@ParameterizedTest
	@CsvSource({"abc, &cInvalid number: abc", "-1, &cAmount must be non-negative."})
	@DisplayName("a wrong answer is refused in chat, and the prompt stays open")
	void refused(String typed, String message) {
		rig.assertRefused(typed, message);
		assertEquals(Currency.of(new BigDecimal("25")), session.amountStaged);
	}

	@Test
	@DisplayName("a cancelled prompt changes nothing and brings the panel back")
	void cancelled() {
		rig.prompts.cancel(rig.viewer);

		assertEquals(Currency.of(new BigDecimal("25")), session.amountStaged);
		rig.assertPanelIsBack(BankerFlowSession.PANEL_AMOUNT);
	}

	@Test
	@DisplayName("a button clicked twice in one tick asks once, and the panel comes back once")
	void clickedTwice() {
		rig.click(SLOT_CUSTOM);

		rig.assertAskedOnceAndBack(BankerFlowSession.PANEL_AMOUNT);
	}

}
