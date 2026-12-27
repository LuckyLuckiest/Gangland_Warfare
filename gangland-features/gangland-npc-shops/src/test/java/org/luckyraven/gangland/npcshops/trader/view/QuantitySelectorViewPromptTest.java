package org.luckyraven.gangland.npcshops.trader.view;

import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.luckyraven.gangland.npcshops.testsupport.PromptRig;
import org.luckyraven.gangland.npcshops.trader.TraderNpc;
import org.luckyraven.gangland.npcshops.trader.trait.TraderTraitDefinition;
import org.luckyraven.keystone.inventory.chest.ChestMenu;
import org.luckyraven.keystone.inventory.flow.MenuFlow;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.TextPrompt;
import org.luckyraven.keystone.shop.ShopDefinition;
import org.luckyraven.keystone.shop.ShopItemEntry;
import org.luckyraven.keystone.util.ChatUtil;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Trader quantity panel - copies and multiplier are asked through the text prompts")
class QuantitySelectorViewPromptTest {

	private static final int SLOT_QTY  = 31;
	private static final int SLOT_MODE = 40;

	private final TraderNpc trader = mock(TraderNpc.class);

	private PromptRig<TraderFlowSession> rig;
	private TraderFlowSession            session;
	private MenuFlow<TraderFlowSession>  flow;

	@BeforeEach
	void setUp() {
		rig     = new PromptRig<>();
		when(trader.isInReachOf(rig.viewer)).thenReturn(true);
		session = new TraderFlowSession(trader, mock(ShopDefinition.class),
		                                mock(TraderTraitDefinition.class));

		ItemStack item = mock(ItemStack.class);
		when(item.clone()).thenReturn(item);
		when(item.getType()).thenReturn(Material.STONE);
		when(item.getAmount()).thenReturn(1);
		ShopItemEntry entry = mock(ShopItemEntry.class);
		when(entry.getItem()).thenReturn(item);

		session.selectedEntry  = entry;
		session.basePrice      = BigDecimal.ONE;
		session.moodMultiplier = 1D;
		session.quantityStaged = 4;
		session.quantityMode   = 3;

		flow = rig.open(session, Map.of(TraderFlowSession.PANEL_QUANTITY,
		                                new QuantitySelectorView(rig.plugin, rig.oncePerTick())),
		                TraderFlowSession.PANEL_QUANTITY);
	}

	@AfterEach
	void tearDown() {
		rig.close();
	}

	private TextPrompt ask(int slot) {
		rig.click(slot);
		return rig.asked();
	}

	@ParameterizedTest
	@CsvSource({"31, Set Quantity, 4", "40, Set Multiplier, 3"})
	@DisplayName("the prompt shows the current value")
	void prompt(int slot, String title, String text) {
		TextPrompt prompt = ask(slot);

		assertEquals(title, prompt.title());
		assertEquals(text, prompt.initialText());
		assertEquals(Material.PAPER, prompt.icon().getType());
	}

	@ParameterizedTest
	@CsvSource({"31, ' 25 ', 25, 3", "31, 5000, 999, 3", "40, ' 5 ', 4, 5", "40, 100, 4, 8"})
	@DisplayName("the trimmed answer becomes the value, capped at its maximum")
	void accepted(int slot, String typed, int copies, int multiplier) {
		ask(slot);

		PromptResponse response = rig.prompts.submit(rig.viewer, typed);

		assertFalse(response.keepsOpen());
		assertEquals(copies, session.quantityStaged);
		assertEquals(multiplier, session.quantityMode);
		rig.assertPanelIsBack(TraderFlowSession.PANEL_QUANTITY);
	}

	@ParameterizedTest
	@CsvSource({"31, abc, &cInvalid integer: abc", "31, 0, &cCopies must be at least 1.",
	            "40, abc, &cInvalid integer: abc", "40, 0, &cMultiplier must be at least 1."})
	@DisplayName("a wrong answer is refused in chat, and the prompt stays open")
	void refused(int slot, String typed, String message) {
		ask(slot);

		rig.assertRefused(typed, message);
		assertEquals(4, session.quantityStaged);
		assertEquals(3, session.quantityMode);
	}

	@Test
	@DisplayName("a cap is announced in chat")
	void capAnnounced() {
		ask(SLOT_QTY);

		rig.prompts.submit(rig.viewer, "5000");

		verify(rig.viewer).sendMessage(ChatUtil.color("&eCopies capped at &f999&e."));
	}

	@ParameterizedTest
	@ValueSource(ints = {SLOT_QTY, SLOT_MODE})
	@DisplayName("a cancelled prompt changes nothing and brings the panel back")
	void cancelled(int slot) {
		ask(slot);

		rig.prompts.cancel(rig.viewer);

		assertEquals(4, session.quantityStaged);
		assertEquals(3, session.quantityMode);
		rig.assertPanelIsBack(TraderFlowSession.PANEL_QUANTITY);
	}

	@ParameterizedTest
	@ValueSource(ints = {SLOT_QTY, SLOT_MODE})
	@DisplayName("GL-R-02: a player who left the trader while the question was open gets no panel; the flow is over")
	void walkedAway(int slot) {
		ask(slot);
		ChestMenu before = flow.currentMenu();
		when(trader.isInReachOf(rig.viewer)).thenReturn(false);

		rig.prompts.submit(rig.viewer, "3");

		verify(rig.viewer).openInventory(any(Inventory.class));
		assertSame(before, flow.currentMenu(), "no new panel");
		assertFalse(flow.suppressClose(), "nothing waits any more");
		flow.openAt(TraderFlowSession.PANEL_QUANTITY);
		assertSame(before, flow.currentMenu(), "the flow has ended");
		verify(rig.viewer).sendMessage(ChatUtil.color("&cYou are too far away from the trader."));
	}

	@ParameterizedTest
	@ValueSource(ints = {SLOT_QTY, SLOT_MODE})
	@DisplayName("a button clicked twice in one tick asks once, and the panel comes back once")
	void clickedTwice(int slot) {
		ask(slot);
		rig.click(slot);

		rig.assertAskedOnceAndBack(TraderFlowSession.PANEL_QUANTITY);
	}

}
