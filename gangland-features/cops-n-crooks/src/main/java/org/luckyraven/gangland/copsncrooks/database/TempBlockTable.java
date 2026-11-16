package org.luckyraven.gangland.copsncrooks.database;

import org.luckyraven.gangland.copsncrooks.world.TempBlockRow;
import org.luckyraven.keystone.persistence.database.component.Attribute;
import org.luckyraven.keystone.persistence.database.component.Table;

import java.sql.Types;
import java.util.Map;

/** {@code cop_temp_block}: one row per temporary block (original block data, owner, due time). */
public class TempBlockTable extends Table<TempBlockRow> {

	public TempBlockTable() {
		super("cop_temp_block");

		this.addAttribute(new Attribute<>("id", true, Long.class));
		this.addAttribute(new Attribute<>("set_id", false, Long.class));
		this.addAttribute(new Attribute<>("world", false, String.class));
		this.addAttribute(new Attribute<>("x", false, Integer.class));
		this.addAttribute(new Attribute<>("y", false, Integer.class));
		this.addAttribute(new Attribute<>("z", false, Integer.class));
		this.addAttribute(new Attribute<>("original_data", false, String.class));
		this.addAttribute(new Attribute<>("owner", false, String.class));
		this.addAttribute(new Attribute<>("restore_at", false, Long.class));
	}

	@Override
	public Object[] getData(TempBlockRow data) {
		return new Object[]{data.id(), data.setId(), data.key().world(), data.key().x(), data.key().y(),
		                    data.key().z(), data.originalData(), data.owner(), data.restoreAtMillis()};
	}

	@Override
	public Map<String, Object> searchCriteria(TempBlockRow data) {
		return createSearchCriteria("id = ?", new Object[]{data.id()}, new int[]{Types.BIGINT}, new int[]{0});
	}
}
