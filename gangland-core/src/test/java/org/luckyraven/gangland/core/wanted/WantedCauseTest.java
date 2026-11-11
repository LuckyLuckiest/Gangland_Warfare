package org.luckyraven.gangland.core.wanted;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WantedCauseTest {

	@Test
	@DisplayName("0.22.0: RECOGNIZED and RAID are appended last, earlier ordinals unchanged")
	void recognizedAndRaidAppendedLast() {
		WantedCause[] values = WantedCause.values();

		assertEquals(10, WantedCause.CONTACT.ordinal());
		assertEquals(13, values.length);
		assertEquals("RECOGNIZED", values[11].name());
		assertEquals("RAID", values[12].name());
	}
}
