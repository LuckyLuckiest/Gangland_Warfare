package org.luckyraven.gangland.copsncrooks.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.CopsNCrooksModule;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.module.ModuleRegistrar;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.22.0 fnd: six empty CONFIG-phase skeletons, one per feature lane, registered after every older configuration. */
@DisplayName("0.22.0 fnd - lane configuration skeletons")
class NewLaneConfigsRegisteredTest {

	private static final List<Class<?>> NEW_CONFIGS = List.of(RecordModuleConfig.class, JailModuleConfig.class,
	                                                          TransportModuleConfig.class, GangHeatModuleConfig.class,
	                                                          PayrollModuleConfig.class, BreakerModuleConfig.class);

	@Test
	@DisplayName("configure() registers the six skeletons in order, after LookoutModuleConfig (the last 0.21.0 one)")
	void configureRegistersSixSkeletons() {
		List<Class<?>> seen = new ArrayList<>();
		ModuleRegistrar registrar = mock(ModuleRegistrar.class);
		when(registrar.configuration(any())).thenAnswer(invocation -> {
			seen.add(invocation.getArgument(0));
			return registrar;
		});
		when(registrar.listenerPackage(anyString())).thenReturn(registrar);
		when(registrar.commandPackage(anyString())).thenReturn(registrar);
		when(registrar.repositoryPackage(anyString())).thenReturn(registrar);

		new CopsNCrooksModule().configure(registrar);

		int previous = seen.indexOf(LookoutModuleConfig.class);
		assertTrue(previous >= 0, "LookoutModuleConfig is no longer registered");
		for (Class<?> config : NEW_CONFIGS) {
			int index = seen.indexOf(config);
			assertTrue(index > previous, config.getSimpleName() + " is missing or out of order in " + seen);
			previous = index;
		}
		assertEquals(1, seen.stream().filter(RecordModuleConfig.class::equals).count());
	}

	@Test
	@DisplayName("each skeleton is an empty @Configuration(phase = CONFIG): no @Bean yet, so boot is unaffected")
	void skeletonsAreEmptyConfigPhaseConfigurations() {
		for (Class<?> config : NEW_CONFIGS) {
			Configuration annotation = config.getAnnotation(Configuration.class);

			assertNotNull(annotation, config.getSimpleName() + " lacks @Configuration");
			assertEquals(Phase.CONFIG, annotation.phase(), config.getSimpleName());
			assertEquals(0, config.getDeclaredMethods().length, config.getSimpleName() + " must have no methods yet");
		}
	}
}
