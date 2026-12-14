package org.luckyraven.gangland.copsncrooks.detainment.transit;

import org.luckyraven.gangland.copsncrooks.jail.JailMessages;

import java.util.OptionalLong;

/** The action-bar line of a cuffed player: the seconds to jail (or the escort wording) and the ways out. */
public final class CuffedLine {

	private CuffedLine() {
	}

	public static String text(JailMessages messages, OptionalLong secondsLeft) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
