package org.luckyraven.gangland.copsncrooks.detainment.release;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * P-JBRK-3 (0.22.0 jailbreak): {@code ESCAPED} is appended LAST to {@link ReleaseReason}; the earlier ordinals stay.
 * The constant is looked up by name so this test compiles before it exists.
 */
@DisplayName("ReleaseReason - ESCAPED (jailbreak)")
public class ReleaseReasonJailbreakTest {

	/** {@code ReleaseReason.valueOf("ESCAPED")}, failing on an assertion rather than an exception while it is missing. */
	public static ReleaseReason escaped() {
		try {
			return ReleaseReason.valueOf("ESCAPED");
		} catch (IllegalArgumentException missing) {
			fail("ReleaseReason.ESCAPED does not exist yet");
			return null;
		}
	}

	@Test
	@DisplayName("every earlier reason keeps its ordinal; ESCAPED stays 7 and NO_CELL (0.23.2) is appended after it")
	void escapedAppendedLast() {
		ReleaseReason[] values = ReleaseReason.values();

		// 0.23.2 (arity of the enum only): NO_CELL is appended last, ESCAPED keeps its ordinal
		assertEquals(ReleaseReason.NO_CELL, values[values.length - 1], "NO_CELL is last");
		assertEquals(9, values.length);
		assertEquals(8, ReleaseReason.NO_CELL.ordinal());
		assertEquals(0, ReleaseReason.HANDCUFF_BRIBE.ordinal());
		assertEquals(1, ReleaseReason.BAIL.ordinal());
		assertEquals(2, ReleaseReason.JAIL_BRIBE.ordinal());
		assertEquals(3, ReleaseReason.SENTENCE_COMPLETE.ordinal());
		assertEquals(4, ReleaseReason.BREAK_FREE.ordinal());
		assertEquals(5, ReleaseReason.ADMIN.ordinal());
		assertEquals(6, ReleaseReason.RESCUED.ordinal());
		assertEquals(7, escaped().ordinal());
	}
}
