package org.luckyraven.gangland.copsncrooks.listener.police;

import lombok.RequiredArgsConstructor;
import net.citizensnpcs.api.event.NPCRightClickEvent;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.HandcuffBribeView;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CuffLockRegistry;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * When a HANDCUFFED player right-clicks the specific cop NPC that is guarding them, opens the handcuff bribe GUI so
 * they can pay to walk free. Ignores right-clicks on other cops so a crook can't bribe random passers-by — the GUI is
 * scoped to the cop holding the cuff lock.
 *
 * <p>{@code condition = "isCitizensAvailable"} (D2/D-fix-1): this class's own {@code @EventHandler} parameter type is
 * Citizens' {@link NPCRightClickEvent}, so scanning/registering it on a Citizens-less server throws
 * {@code NoClassDefFoundError} out of the listener phase.
 */
@ListenerHandler(condition = "isCitizensAvailable")
@RequiredArgsConstructor
public class HandcuffBribeListener implements Listener {

	private final DetainmentService detainmentService;
	private final CopManager        copManager;
	private final CuffLockRegistry  cuffLockRegistry;
	private final HandcuffBribeView handcuffBribeView;
	private final BribeService      bribeService;

	@EventHandler
	public void onNpcRightClick(NPCRightClickEvent event) {
		Player player = event.getClicker();
		if (!detainmentService.isHandcuffed(player)) return;

		Entity entity = event.getNPC().getEntity();
		if (entity == null) return;

		CopNpc cop = copManager.findCopByEntity(entity);
		if (cop == null) return;

		if (!cuffLockRegistry.isOwner(player.getUniqueId(), cop.getNpc().getUniqueId())) return;

		handcuffBribeView.open(player, cop);
	}
}
