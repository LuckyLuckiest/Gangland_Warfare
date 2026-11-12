package org.luckyraven.gangland.copsncrooks.database;

import org.luckyraven.gangland.copsncrooks.record.RecordEntry;
import org.luckyraven.keystone.persistence.database.component.Attribute;
import org.luckyraven.keystone.persistence.database.component.Table;

import java.util.Map;

/**
 * {@code criminal_record}: one row per crime on a player's record. TDD skeleton: the columns are declared, the row
 * mapping is a stub.
 *
 * @since 0.22.0
 */
public class CriminalRecordTable extends Table<RecordEntry> {

	public CriminalRecordTable() {
		super("criminal_record");
		this.addAttribute(new Attribute<>("id", true, Long.class));
		this.addAttribute(new Attribute<>("uuid", false, String.class));
		this.addAttribute(new Attribute<>("crime_id", false, String.class));
		this.addAttribute(new Attribute<>("heat", false, Integer.class));
		this.addAttribute(new Attribute<>("district", false, String.class));
		this.addAttribute(new Attribute<>("at", false, Long.class));
		this.addAttribute(new Attribute<>("status", false, String.class));
	}

	@Override
	public Object[] getData(RecordEntry data) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public Map<String, Object> searchCriteria(RecordEntry data) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
