package org.luckyraven.gangland.gadget;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.CitizensBlindScan;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Citizens stays optional: the module has no {@code Plugins:} entry, so no scanned class may name a Citizens type. */
@DisplayName("gangland-gadget - Citizens-blind reflection scan")
class GadgetCitizensSafetyTest {

	@Test
	@DisplayName("no scanned gadget class exposes a Citizens type in its own signature")
	void noScannedClassCrashesWithoutCitizens() {
		List<String> unsafe = CitizensBlindScan.findUnsafeClasses("org.luckyraven.gangland.gadget");
		assertTrue(unsafe.isEmpty(), "Classes unsafe without Citizens: " + unsafe);
	}

}
