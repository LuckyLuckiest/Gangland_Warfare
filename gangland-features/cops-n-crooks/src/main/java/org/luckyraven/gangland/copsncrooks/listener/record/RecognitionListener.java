package org.luckyraven.gangland.copsncrooks.listener.record;

import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.record.recognize.DeadOrAlive;
import org.luckyraven.gangland.copsncrooks.record.recognize.RecognitionTick;
import org.luckyraven.gangland.core.events.wanted.WantedEndEvent;

/**
 * Feeds the two recognized-lane ticks the events they cannot see by polling (0.22.0, P-RECOG-1, P-RECOG-2): an arrest
 * starts the recognition cooldown, a wanted end or an arrest ends the Dead-or-Alive chase, a quit drops both.
 *
 * @since 0.22.0
 */
public class RecognitionListener implements Listener {

	private final RecognitionTick recognition;
	private final DeadOrAlive     deadOrAlive;

	public RecognitionListener(RecognitionTick recognition, DeadOrAlive deadOrAlive) {
		this.recognition = recognition;
		this.deadOrAlive = deadOrAlive;
	}

	public void onArrested(ArrestedEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public void onWantedEnd(WantedEndEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

	public void onQuit(PlayerQuitEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
