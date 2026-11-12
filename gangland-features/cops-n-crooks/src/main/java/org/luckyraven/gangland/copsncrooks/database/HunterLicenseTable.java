package org.luckyraven.gangland.copsncrooks.database;

import org.luckyraven.gangland.copsncrooks.hunter.license.HunterLicense;
import org.luckyraven.keystone.persistence.database.component.Attribute;
import org.luckyraven.keystone.persistence.database.component.Table;

import java.sql.Types;
import java.util.Map;

/**
 * {@code hunter_license}: one row per licensed bounty hunter (0.22.0, P-LIC-1).
 *
 * @since 0.22.0
 */
public class HunterLicenseTable extends Table<HunterLicense> {

	public HunterLicenseTable() {
		super("hunter_license");
		this.addAttribute(new Attribute<>("player_uuid", true, String.class));
		this.addAttribute(new Attribute<>("expires_at", false, Long.class));
	}

	@Override
	public Object[] getData(HunterLicense data) {
		return new Object[]{data.playerId().toString(), data.expiresAt()};
	}

	@Override
	public Map<String, Object> searchCriteria(HunterLicense data) {
		return createSearchCriteria("player_uuid = ?", new Object[]{data.playerId().toString()},
		                            new int[]{Types.VARCHAR}, new int[]{0});
	}
}
