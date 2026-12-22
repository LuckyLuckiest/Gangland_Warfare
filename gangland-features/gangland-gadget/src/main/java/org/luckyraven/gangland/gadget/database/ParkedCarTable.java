package org.luckyraven.gangland.gadget.database;

import org.luckyraven.gangland.gadget.car.CarPaint;
import org.luckyraven.gangland.gadget.car.ParkedCar;
import org.luckyraven.keystone.persistence.database.component.Attribute;
import org.luckyraven.keystone.persistence.database.component.Table;

import java.sql.Types;
import java.util.List;
import java.util.Map;

public class ParkedCarTable extends Table<ParkedCar> {

	public ParkedCarTable() {
		super("parked_car");

		Attribute<String>  id          = new Attribute<>("id", true, String.class);
		Attribute<String>  carId       = new Attribute<>("car_id", false, String.class);
		Attribute<String>  world       = new Attribute<>("world", false, String.class);
		Attribute<Double>  x           = new Attribute<>("x", false, Double.class);
		Attribute<Double>  y           = new Attribute<>("y", false, Double.class);
		Attribute<Double>  z           = new Attribute<>("z", false, Double.class);
		Attribute<Float>   yaw         = new Attribute<>("yaw", false, Float.class);
		Attribute<Integer> fuel        = new Attribute<>("fuel", false, Integer.class);
		Attribute<Integer> maxFuel     = new Attribute<>("max_fuel", false, Integer.class);
		Attribute<Integer> durability  = new Attribute<>("durability", false, Integer.class);
		Attribute<String>  placerUuid  = new Attribute<>("placer_uuid", false, String.class);
		Attribute<String>  exhaustSide = new Attribute<>("exhaust_side", false, String.class);
		Attribute<Double>  tyreMultiplier = new Attribute<>("tyre_multiplier", false, Double.class);
		Attribute<String>  hiddenParts    = new Attribute<>("hidden_parts", false, 1024, String.class);
		Attribute<String>  paint          = new Attribute<>("paint", false, 1024, String.class);
		Attribute<String>  colorName      = new Attribute<>("color_name", false, String.class);

		x.setDefaultValue(0D);
		y.setDefaultValue(0D);
		z.setDefaultValue(0D);
		yaw.setDefaultValue(0F);
		fuel.setDefaultValue(0);
		maxFuel.setDefaultValue(0);
		durability.setDefaultValue(0);
		placerUuid.setCanBeNull(true);
		exhaustSide.setCanBeNull(true);
		// nullable AND defaulted so ALTER ... ADD COLUMN works on deployed databases; NULL/absent loads as fresh tyres
		tyreMultiplier.setDefaultValue(1.0);
		tyreMultiplier.setCanBeNull(true);
		// nullable for the same reason: NULL is no hidden part
		hiddenParts.setCanBeNull(true);
		// NULL is the factory paint
		paint.setCanBeNull(true);
		colorName.setCanBeNull(true);

		this.addAttribute(id);
		this.addAttribute(carId);
		this.addAttribute(world);
		this.addAttribute(x);
		this.addAttribute(y);
		this.addAttribute(z);
		this.addAttribute(yaw);
		this.addAttribute(fuel);
		this.addAttribute(maxFuel);
		this.addAttribute(durability);
		this.addAttribute(placerUuid);
		this.addAttribute(exhaustSide);
		this.addAttribute(tyreMultiplier);
		this.addAttribute(hiddenParts);
		this.addAttribute(paint);
		this.addAttribute(colorName);
	}

	@Override
	public Object[] getData(ParkedCar data) {
		// runs on the async write: the snapshot, never the live set the main thread changes
		List<String> hidden = data.getHiddenPartsSnapshot();
		CarPaint     paint  = data.getPaint();
		return new Object[]{data.getDbId(), data.getCarId(), data.getWorld(), data.getX(), data.getY(), data.getZ(),
		                    (double) data.getYaw(), data.getFuel(), data.getMaxFuel(), data.getDurability(),
		                    data.getPlacerUUID() != null ? data.getPlacerUUID().toString() : null,
		                    data.getExhaustSide() != null ? data.getExhaustSide().name() : null,
		                    data.getTyreMultiplier(),
		                    hidden.isEmpty() ? null : String.join(",", hidden),
		                    paint.isNone() ? null : paint.slots(), paint.colorName()};
	}

	@Override
	public Map<String, Object> searchCriteria(ParkedCar data) {
		return createSearchCriteria("id = ?", new Object[]{data.getDbId()}, new int[]{Types.VARCHAR}, new int[]{0});
	}
}
