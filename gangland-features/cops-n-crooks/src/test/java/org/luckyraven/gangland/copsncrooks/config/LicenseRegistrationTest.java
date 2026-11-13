package org.luckyraven.gangland.copsncrooks.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.CopsNCrooksModule;
import org.luckyraven.gangland.copsncrooks.command.hunter.HunterCommand;
import org.luckyraven.gangland.copsncrooks.hunter.license.Contracts;
import org.luckyraven.gangland.copsncrooks.hunter.license.ContractsView;
import org.luckyraven.gangland.copsncrooks.hunter.license.HunterCompass;
import org.luckyraven.gangland.copsncrooks.hunter.license.LicenseService;
import org.luckyraven.gangland.copsncrooks.listener.hunter.LicenseCaptureListener;
import org.luckyraven.gangland.copsncrooks.listener.hunter.LicensePayoutListener;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.22.0 licence lane: the registrations the lane appends (beans at the end of HunterModuleConfig, two listeners, two subs). */
@DisplayName("0.22.0 licence registrations")
class LicenseRegistrationTest {

	@Test
	@DisplayName("HunterModuleConfig declares the licence beans: LicenseService, Contracts, HunterCompass, ContractsView")
	void moduleConfigDeclaresLicenceBeans() {
		Set<Class<?>> produced = new HashSet<>();
		for (Method method : HunterModuleConfig.class.getDeclaredMethods()) {
			if (method.isAnnotationPresent(Bean.class)) produced.add(method.getReturnType());
		}

		assertTrue(produced.containsAll(Set.of(LicenseService.class, Contracts.class, HunterCompass.class,
		                                       ContractsView.class)), "beans: " + produced);
	}

	@Test
	@DisplayName("the two licence listeners are @ListenerHandler classes under the scanned listener package")
	void listenersAreScanned() {
		for (Class<?> listener : List.of(LicenseCaptureListener.class, LicensePayoutListener.class)) {
			assertNotNull(listener.getAnnotation(ListenerHandler.class), listener.getSimpleName() + " needs @ListenerHandler");
			assertTrue(listener.getPackageName().startsWith(CopsNCrooksModule.LISTENER_PACKAGE));
		}
	}

	@Test
	@DisplayName("HunterCommand is built with the licence service and the contracts view, so it can attach license and contracts")
	void hunterCommandTakesTheLicenceBeans() {
		boolean found = false;
		for (Constructor<?> constructor : HunterCommand.class.getConstructors()) {
			List<Class<?>> params = Arrays.asList(constructor.getParameterTypes());
			found |= params.contains(LicenseService.class) && params.contains(ContractsView.class);
		}

		assertTrue(found, "no public HunterCommand constructor takes LicenseService and ContractsView");
	}
}
