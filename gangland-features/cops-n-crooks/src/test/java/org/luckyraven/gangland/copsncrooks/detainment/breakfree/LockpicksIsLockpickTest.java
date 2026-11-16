package org.luckyraven.gangland.copsncrooks.detainment.breakfree;

import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.item.unique.UniqueItemUtil;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

/** P-JBRK-1 helper: {@link Lockpicks#isLockpick(ItemStack)} judges one stack by its unique item key. */
@DisplayName("Lockpicks.isLockpick")
class LockpicksIsLockpickTest {

	private MockedStatic<UniqueItemUtil> util;

	@BeforeEach
	void setUp() {
		util = mockStatic(UniqueItemUtil.class);
	}

	@AfterEach
	void tearDown() {
		util.close();
	}

	private ItemStack stack(String key) {
		ItemStack item = mock(ItemStack.class);
		util.when(() -> UniqueItemUtil.getUniqueItemKey(item)).thenReturn(key);
		return item;
	}

	@Test
	@DisplayName("a lockpick-tagged stack is a lockpick, whatever the case of the key")
	void taggedStack() {
		assertTrue(Lockpicks.isLockpick(stack("lockpick")));
		assertTrue(Lockpicks.isLockpick(stack("LockPick")));
	}

	@Test
	@DisplayName("an untagged stack, another unique item and null are not lockpicks")
	void otherStacks() {
		assertFalse(Lockpicks.isLockpick(stack(null)));
		assertFalse(Lockpicks.isLockpick(stack("handcuffs")));
		assertFalse(Lockpicks.isLockpick(null));
	}
}
