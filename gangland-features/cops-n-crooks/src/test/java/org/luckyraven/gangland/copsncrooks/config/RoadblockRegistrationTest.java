package org.luckyraven.gangland.copsncrooks.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.CopsNCrooksModule;
import org.luckyraven.keystone.module.ModuleRegistrations;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.22.0 mergeRule (D-22-65): the roadblocks lane appends its own registrations at the end, never reordering.
 * "Contains / after" checks on purpose: the other self-registering lanes append behind these.
 */
@DisplayName("0.22.0 roadblocks registrations")
class RoadblockRegistrationTest {

	@Test
	@DisplayName("FILES gains roadblocks, after the shipped files and the 0.22.0 fnd stubs")
	void filesAppended() {
		List<String> files = List.of(CopsNCrooksYamlConfig.FILES);

		assertTrue(files.contains("roadblocks"), files.toString());
		assertTrue(files.indexOf("roadblocks") > files.indexOf("commands_es"), files.toString());
		assertTrue(files.indexOf("roadblocks") > files.indexOf("breakers"), files.toString());
	}

	@Test
	@DisplayName("configure registers RoadblockModuleConfig after LookoutModuleConfig and TempBlocksModuleConfig; nothing moves")
	void configurationAppended() {
		ModuleRegistrations registrations = new ModuleRegistrations();

		new CopsNCrooksModule().configure(registrations);

		List<Class<?>> configs = new ArrayList<>(registrations.configurations());
		assertTrue(configs.contains(RoadblockModuleConfig.class), "RoadblockModuleConfig is not registered");
		assertTrue(configs.indexOf(RoadblockModuleConfig.class) > configs.indexOf(LookoutModuleConfig.class));
		assertTrue(configs.indexOf(RoadblockModuleConfig.class) > configs.indexOf(TempBlocksModuleConfig.class));
		assertEquals(CopsNCrooksYamlConfig.class, configs.get(0));
	}
}
