package org.luckyraven.gangland.copsncrooks.detainment.paperwork;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.detainment.sentence.SentenceService;
import org.luckyraven.gangland.copsncrooks.jail.commissary.CommissaryView;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.keystone.inventory.InventoryService;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * P-JAIL-4: the jail paperwork menu gains a Commissary button, but only when a commissary is installed and switched on.
 * (The menu itself is a Keystone ChestMenu, which needs a server: sandbox rows JAIL-3 and JAIL-4 click it.)
 */
@DisplayName("PaperworkView - the Commissary button")
class PaperworkViewCommissaryTest {

	private PaperworkView view;

	@BeforeEach
	void setUp() {
		view = new PaperworkView(mock(JavaPlugin.class), mock(InventoryService.class), mock(DetainmentRegistry.class),
		                         mock(DetainmentCostsContract.class), mock(DetainmentEconomyContract.class),
		                         mock(BailService.class), mock(BribeService.class), mock(SentenceService.class),
		                         mock(MoneyIconProvider.class), mock(DetainmentMessageContract.class),
		                         mock(WantedMessages.class));
	}

	@Test
	@DisplayName("with no commissary installed (the 0.21.8 wiring) there is no button")
	void noCommissaryNoButton() {
		assertFalse(view.hasCommissaryButton());
	}

	@Test
	@DisplayName("an installed, enabled commissary shows the button")
	void enabledCommissaryShowsButton() {
		CommissaryView commissary = mock(CommissaryView.class);
		when(commissary.enabled()).thenReturn(true);

		view.setCommissary(commissary);

		assertTrue(view.hasCommissaryButton());
	}

	@Test
	@DisplayName("Commissary.Enabled false hides the button, read live")
	void disabledCommissaryHidesButton() {
		CommissaryView commissary = mock(CommissaryView.class);
		when(commissary.enabled()).thenReturn(true);
		view.setCommissary(commissary);
		assertTrue(view.hasCommissaryButton());

		when(commissary.enabled()).thenReturn(false);

		assertFalse(view.hasCommissaryButton());
	}
}
