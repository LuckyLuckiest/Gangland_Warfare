package org.luckyraven.gangland.gadget.car;

import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.mockito.Mockito;

import java.util.Map;

/**
 * Map-backed {@link PersistentDataContainer} test double: set/get/has/remove/getOrDefault go to {@code store}.
 */
public final class FakePdc {

	private FakePdc() {
	}

	public static PersistentDataContainer create(Map<NamespacedKey, Object> store) {
		return Mockito.mock(PersistentDataContainer.class, invocation -> {
			switch (invocation.getMethod().getName()) {
				case "set":
					store.put(invocation.getArgument(0), invocation.getArgument(2));
					return null;
				case "get":
					return store.get(invocation.getArgument(0));
				case "has":
					return store.containsKey(invocation.getArgument(0));
				case "remove":
					store.remove(invocation.getArgument(0));
					return null;
				case "getOrDefault":
					return store.getOrDefault(invocation.getArgument(0), invocation.getArgument(2));
				case "isEmpty":
					return store.isEmpty();
				default:
					return null;
			}
		});
	}
}
