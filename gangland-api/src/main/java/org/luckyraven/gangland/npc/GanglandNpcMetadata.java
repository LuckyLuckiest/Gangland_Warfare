package org.luckyraven.gangland.npc;

/**
 * Citizens NPC metadata keys one module writes and another reads; the trader and banker keys are Keystone's
 * {@link org.luckyraven.keystone.npc.NpcMetadata}.
 *
 * @since api 3.2
 */
public final class GanglandNpcMetadata {

	/**
	 * On a garage mechanic: the id of his garage. Such an NPC stays protected, as a trader and a banker do.
	 */
	public static final String MECHANIC_ID = "gangland.mechanic.id";

	private GanglandNpcMetadata() {
	}

}
