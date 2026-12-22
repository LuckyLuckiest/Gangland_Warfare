package org.luckyraven.gangland.gadget.database;

import org.luckyraven.gangland.data.region.RegionShape;
import org.luckyraven.gangland.gadget.car.garage.Garage;
import org.luckyraven.keystone.persistence.database.component.Attribute;
import org.luckyraven.keystone.persistence.database.component.Table;

import java.sql.Types;
import java.util.Map;

/** {@code garage}: one row per garage; the four mechanic columns are NULL until an admin places the mechanic. */
public class GarageTable extends Table<Garage> {

	public GarageTable() {
		super("garage");

		this.addAttribute(new Attribute<>("id", true, Integer.class));
		this.addAttribute(new Attribute<>("name", false, String.class));
		this.addAttribute(new Attribute<>("world", false, String.class));
		this.addAttribute(new Attribute<>("min_x", false, Integer.class));
		this.addAttribute(new Attribute<>("min_y", false, Integer.class));
		this.addAttribute(new Attribute<>("min_z", false, Integer.class));
		this.addAttribute(new Attribute<>("max_x", false, Integer.class));
		this.addAttribute(new Attribute<>("max_y", false, Integer.class));
		this.addAttribute(new Attribute<>("max_z", false, Integer.class));
		this.addAttribute(nullable("mechanic_x"));
		this.addAttribute(nullable("mechanic_y"));
		this.addAttribute(nullable("mechanic_z"));
		this.addAttribute(nullable("mechanic_yaw"));
	}

	private static Attribute<Double> nullable(String name) {
		Attribute<Double> attribute = new Attribute<>(name, false, Double.class);
		attribute.setCanBeNull(true);
		return attribute;
	}

	@Override
	public Object[] getData(Garage data) {
		RegionShape.Cuboid box  = data.box();
		Garage.Spot        spot = data.mechanic();
		return new Object[]{data.id(), data.name(), data.world(), box.minX(), box.minY(), box.minZ(), box.maxX(),
		                    box.maxY(), box.maxZ(), spot == null ? null : spot.x(), spot == null ? null : spot.y(),
		                    spot == null ? null : spot.z(), spot == null ? null : (double) spot.yaw()};
	}

	@Override
	public Map<String, Object> searchCriteria(Garage data) {
		return createSearchCriteria("id = ?", new Object[]{data.id()}, new int[]{Types.INTEGER}, new int[]{0});
	}

}
