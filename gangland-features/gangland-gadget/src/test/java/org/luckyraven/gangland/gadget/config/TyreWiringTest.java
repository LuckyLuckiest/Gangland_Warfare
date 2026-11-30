package org.luckyraven.gangland.gadget.config;

import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.message.TyreMessages;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * P-SPIKE wiring guard: without a TyreMessages bean {@code CarSpikeListener} cannot be constructed and the module
 * fails to boot. Checked by reflection like {@link HotwireWiringTest}; the bean must not touch its (mock, null)
 * file handler eagerly.
 */
@DisplayName("Tyre bean wiring")
class TyreWiringTest {

	@Test
	@DisplayName("gadgetFileConfigProvidesTyreMessages")
	void gadgetFileConfigProvidesTyreMessages() throws Exception {
		JavaPlugin plugin = mock(JavaPlugin.class);
		when(plugin.getName()).thenReturn("gangland");
		GadgetFileConfig config = new GadgetFileConfig(plugin);

		Method bean = Arrays.stream(config.getClass().getMethods())
		                    .filter(m -> m.getReturnType() == TyreMessages.class)
		                    .findFirst()
		                    .orElseThrow(() -> new AssertionError(
				                    "GadgetFileConfig has no public @Bean returning TyreMessages"));
		assertNotNull(bean.getAnnotation(org.luckyraven.keystone.bean.Bean.class), "method must be @Bean");
		Object[] args = Arrays.stream(bean.getParameterTypes()).map(type -> mock(type)).toArray();
		try {
			assertNotNull(bean.invoke(config, args));
		} catch (InvocationTargetException e) {
			throw new AssertionError("bean method threw " + e.getCause(), e.getCause());
		}
	}
}
