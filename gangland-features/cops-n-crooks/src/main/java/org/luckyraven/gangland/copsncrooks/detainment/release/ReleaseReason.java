package org.luckyraven.gangland.copsncrooks.detainment.release;

public enum ReleaseReason {
	HANDCUFF_BRIBE,
	BAIL,
	JAIL_BRIBE,
	SENTENCE_COMPLETE,
	BREAK_FREE,
	ADMIN,
	RESCUED, // 0.21.0
	ESCAPED, // 0.22.0
	NO_CELL // 0.23.2: an arrest that found no free cell (fined and released)
}
