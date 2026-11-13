package org.luckyraven.gangland.copsncrooks.hunter.license;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 P-LIC-2 (lane licence): {@link ContractsView}. Clicking a head takes the contract and answers the hunter; the
 * menu itself (a Keystone chest menu) is covered by sandbox row LIC-1, not by a unit test.
 */
@DisplayName("ContractsView (P-LIC-2)")
class ContractsViewTest {

	private final InventoryService inventoryService = mock(InventoryService.class);
	private final Contracts        contracts        = mock(Contracts.class);
	private final HunterCompass    compass          = mock(HunterCompass.class);
	private final HunterMessages   messages         = mock(HunterMessages.class);
	private final Player           hunter           = mock(Player.class);
	private final Player           target           = mock(Player.class);
	private final UUID             targetId         = UUID.randomUUID();
	private BukkitStatics          bukkit;
	private ContractsView          view;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		when(target.getName()).thenReturn("Steve");
		when(target.getUniqueId()).thenReturn(targetId);
		bukkit.statics().when(() -> Bukkit.getPlayer(targetId)).thenReturn(target);
		when(messages.format(any(HunterMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, HunterMessages.Key.class).name());
		view = new ContractsView(inventoryService, contracts, compass, messages);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	@Test
	@DisplayName("a click that takes the contract: the hunter is told with the target's name, gets the compass, the menu closes")
	void pickTaken() {
		when(contracts.take(hunter, targetId)).thenReturn(Contracts.Take.TAKEN);

		view.pick(hunter, targetId);

		ArgumentCaptor<Map<String, String>> values = ArgumentCaptor.forClass(Map.class);
		verify(messages).format(eq(HunterMessages.Key.CONTRACT_TAKEN), values.capture());
		assertEquals("Steve", values.getValue().get("player"));
		verify(hunter).sendMessage("CONTRACT_TAKEN");
		verify(compass).give(hunter);
		verify(hunter).closeInventory();
	}

	@Test
	@DisplayName("every refusal has its own line and gives no compass")
	void pickRefusals() {
		Map<Contracts.Take, String> expected = Map.of(Contracts.Take.ALREADY_HAVE_ONE, "CONTRACT_HAVE_ONE",
		                                              Contracts.Take.NOT_ELIGIBLE, "CONTRACT_NOT_ELIGIBLE",
		                                              Contracts.Take.ON_COOLDOWN, "CONTRACT_COOLDOWN",
		                                              Contracts.Take.NOT_LICENSED, "LICENSE_REQUIRED",
		                                              Contracts.Take.DISABLED, "LICENSE_DISABLED");

		expected.forEach((result, line) -> {
			Player each = mock(Player.class);
			when(contracts.take(each, targetId)).thenReturn(result);

			view.pick(each, targetId);

			verify(each).sendMessage(line);
		});
		verify(compass, never()).give(any(Player.class));
	}

	@Test
	@DisplayName("a hunter with no eligible target is told so and no menu is built")
	void openWithNobody() {
		when(contracts.eligibleTargets(hunter)).thenReturn(List.of());

		view.open(hunter);

		verify(hunter).sendMessage("CONTRACT_NONE");
		verifyNoInteractions(inventoryService);
	}
}
