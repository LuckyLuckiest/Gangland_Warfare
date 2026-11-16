package org.luckyraven.gangland.menu;

import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.item.ItemBuilder;
import org.mockito.MockedConstruction;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;

/** BOARD-1/BOARD-2: a failed head profile lookup must not abort the menu; the plain head item is used instead. */
class HeadItemFallbackTest {

	@Test
	@DisplayName("headItem: customHead throwing yields the plain head item, not an exception")
	void headItemSurvivesFailedProfileLookup() {
		ItemStack stack = mock(ItemStack.class);

		try (MockedConstruction<ItemBuilder> builders = mockConstruction(ItemBuilder.class, (builder, context) -> {
			when(builder.setDisplayName(anyString())).thenReturn(builder);
			when(builder.customHead(anyString())).thenThrow(new IllegalStateException("profile lookup failed"));
			when(builder.build()).thenReturn(stack);
		})) {
			ItemStack result = assertDoesNotThrow(() -> InventoryBuilder.headItem("Next", "texture"));

			assertSame(stack, result);
		}
	}

}
