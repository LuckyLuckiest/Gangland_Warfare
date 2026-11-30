package org.luckyraven.gangland.copsncrooks.detainment;

import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

@Getter
@Setter
public class DetainedPlayer {

	private final UUID            playerId;
	private       Integer         jailId;
	private       DetainmentState state;
	/**
	 * Epoch ms at which the transit timer fires, teleporting the player to jail. Null when not HANDCUFFED.
	 */
	private       Long            transitExpiresAt;
	/**
	 * Epoch ms at which the "Serve Sentence" countdown completes, auto-releasing the player. Null when not JAILED or
	 * when the player has not opted into serving yet.
	 */
	private       Long            sentenceExpiresAt;
	/**
	 * Snapshot of the player's wanted level at arrest time. Used to compute bail / bribe / sentence costs so they stay
	 * stable after the wanted clear on jail entry. Null when not arrested.
	 */
	private       Integer         wantedAtArrest;
	/**
	 * Money the charge sheet took from the wallet at intake. Null on rows written before 0.15 or when no sheet was
	 * charged.
	 */
	private       Double          finePaid;
	/** Jail seconds added for the unpaid part of the fine. Null like {@link #finePaid}. */
	private       Integer         fineExtraSeconds;
	/** How the arrest happened; null on rows written before 0.21.0 (read as CUFFED). */
	private       ArrestOrigin    origin;
	/** 0.22.0: the licensed bounty hunter who captured the player (paid at intake); null for every other arrest. */
	@Nullable
	private       UUID            captor;

	public DetainedPlayer(UUID playerId, Integer jailId, DetainmentState state) {
		this(playerId, jailId, state, null, null, null);
	}

	public DetainedPlayer(UUID playerId, Integer jailId, DetainmentState state, Long transitExpiresAt,
	                      Long sentenceExpiresAt, Integer wantedAtArrest) {
		this.playerId          = playerId;
		this.jailId            = jailId;
		this.state             = state;
		this.transitExpiresAt  = transitExpiresAt;
		this.sentenceExpiresAt = sentenceExpiresAt;
		this.wantedAtArrest    = wantedAtArrest;
	}

	/** The wanted level recorded at arrest; 0 for no row ({@code null}) or a row that recorded none. */
	public static int wantedAtArrestOf(@Nullable DetainedPlayer detained) {
		return detained == null || detained.getWantedAtArrest() == null ?
		       0 :
		       detained.getWantedAtArrest();
	}

	/** The origin, {@link ArrestOrigin#CUFFED} when none was recorded. */
	public ArrestOrigin originOrDefault() {
		return origin == null ? ArrestOrigin.CUFFED : origin; // 0.21.0
	}
}
