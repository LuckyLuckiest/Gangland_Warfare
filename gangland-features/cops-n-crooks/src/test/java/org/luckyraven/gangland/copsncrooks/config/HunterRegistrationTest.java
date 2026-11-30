package org.luckyraven.gangland.copsncrooks.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.CopsNCrooksModule;
import org.luckyraven.gangland.copsncrooks.command.hunter.HunterCommand;
import org.luckyraven.gangland.copsncrooks.hunter.HunterCapture;
import org.luckyraven.gangland.copsncrooks.hunter.HunterDispatcher;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSpawnLocator;
import org.luckyraven.gangland.copsncrooks.hunter.LastReported;
import org.luckyraven.gangland.copsncrooks.listener.hunter.HunterLifecycleListener;
import org.luckyraven.gangland.copsncrooks.listener.hunter.LastReportedListener;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.module.ModuleRegistrations;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.22.0 mergeRule (D-22-65): the hunters lane appends its own registrations, after the 0.21.x ones, never reordering.
 * "Contains / after" checks on purpose: the other self-registering lanes append behind these.
 */
@DisplayName("0.22.0 hunters registrations")
class HunterRegistrationTest {

	@Test
	@DisplayName("FILES gains hunters, hunter_messages, hunter_messages_es, in that order, after the shipped files")
	void filesAppended() {
		List<String> files = List.of(CopsNCrooksYamlConfig.FILES);

		int hunters = files.indexOf("hunters");
		assertTrue(hunters > files.indexOf("commands_es"), files.toString());
		assertEquals(hunters + 1, files.indexOf("hunter_messages"));
		assertEquals(hunters + 2, files.indexOf("hunter_messages_es"));
	}

	@Test
	@DisplayName("configure registers HunterModuleConfig after LookoutModuleConfig, and nothing the module already had moves")
	void configurationAppended() {
		ModuleRegistrations registrations = new ModuleRegistrations();

		new CopsNCrooksModule().configure(registrations);

		List<Class<?>> configs = new ArrayList<>(registrations.configurations());
		assertTrue(configs.contains(HunterModuleConfig.class), "HunterModuleConfig is not registered");
		assertTrue(configs.indexOf(HunterModuleConfig.class) > configs.indexOf(LookoutModuleConfig.class));
		assertEquals(CopsNCrooksYamlConfig.class, configs.get(0));
	}

	@Test
	@DisplayName("the hunter listeners and command live under the scanned listener and command packages")
	void scannedPackages() {
		assertTrue(LastReportedListener.class.getPackageName().startsWith(CopsNCrooksModule.LISTENER_PACKAGE));
		assertTrue(HunterLifecycleListener.class.getPackageName().startsWith(CopsNCrooksModule.LISTENER_PACKAGE));
		assertTrue(HunterCommand.class.getPackageName().startsWith(CopsNCrooksModule.COMMAND_PACKAGE));
	}

	@Test
	@DisplayName("HunterModuleConfig declares the beans of the feature: settings loader, messages, last-reported, locator, dispatcher, capture")
	void moduleConfigDeclaresBeans() {
		Set<Class<?>> produced = new HashSet<>();
		for (Method method : HunterModuleConfig.class.getDeclaredMethods()) {
			if (method.isAnnotationPresent(Bean.class)) produced.add(method.getReturnType());
		}

		assertTrue(produced.containsAll(Set.of(HunterSettings.Loader.class, HunterMessages.class, LastReported.class,
		                                       HunterSpawnLocator.class, HunterDispatcher.class, HunterCapture.class)),
		           "beans: " + produced);
	}
}
