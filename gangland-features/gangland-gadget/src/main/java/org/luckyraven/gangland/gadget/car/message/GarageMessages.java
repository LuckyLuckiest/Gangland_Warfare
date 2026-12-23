package org.luckyraven.gangland.gadget.car.message;

import org.luckyraven.gangland.data.region.RegionShape;
import org.luckyraven.gangland.gadget.car.garage.Garage;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.util.ChatUtil;

/**
 * Car color, car item and garage strings read from the module's {@code gadget/gadget_messages.yml} ({@code Car_Color_*},
 * {@code Car_Flat_Tyre_Line}, {@code Car_Sell_Worn}, {@code Garage_*}).
 *
 * @since 0.24.0
 */
public class GarageMessages {

	private final FileHandler fileHandler;

	public GarageMessages(FileHandler fileHandler) {
		this.fileHandler = fileHandler;
	}

	/**
	 * The last lore line of a car item, {@code %color%} still in it; empty in the file = no line.
	 */
	public String colorLine() {
		return read("Car_Color_Line", "&7Color: &f%color%");
	}

	/**
	 * The lore line of a car item whose car has a flat tyre; empty in the file = no line.
	 */
	public String flatTyreLine() {
		return read("Car_Flat_Tyre_Line", "&cFlat tyre");
	}

	/**
	 * What a car-sell sign says to a player whose only cars of its type are flat or damaged.
	 */
	public String sellWorn() {
		return read("Car_Sell_Worn", "&cThat car is damaged. A garage has to fix it before you can sell it.");
	}

	public String unknownColor(String color) {
		return read("Car_Color_Unknown", "&cThere is no car color '%color%'.").replace("%color%", color);
	}

	public String notPaintable(String car) {
		return read("Car_Color_Not_Paintable", "&cThe car '%name%' cannot be painted.").replace("%name%", car);
	}

	/**
	 * What a mechanic says to a player who has no car of his in the garage.
	 */
	public String parkInside() {
		return read("Garage_Park_Inside", "&cPark your car inside the garage first.");
	}

	public String notInside() {
		return read("Garage_Not_Inside", "&cStand inside a garage first.");
	}

	public String carGone() {
		return read("Garage_Car_Gone", "&cThat car is no longer parked in this garage.");
	}

	public String workFailed() {
		return read("Garage_Work_Failed", "&cThe mechanic could not do that. You do not pay for it.");
	}

	public String menuPickCar() {
		return read("Garage_Menu_Pick_Car", "&8Pick a car");
	}

	public String menuServices(String car) {
		return read("Garage_Menu_Services", "&8Garage: %car%").replace("%car%", car);
	}

	public String menuPickPart() {
		return read("Garage_Menu_Pick_Part", "&8Pick a part to paint");
	}

	public String menuPickColor() {
		return read("Garage_Menu_Pick_Color", "&8Pick a color");
	}

	public String menuRepaint() {
		return read("Garage_Menu_Repaint", "&eRepaint");
	}

	public String menuRepair() {
		return read("Garage_Menu_Repair", "&eRepair");
	}

	public String menuTyres() {
		return read("Garage_Menu_Tyres", "&eNew tyres");
	}

	public String menuPrice(String price) {
		return read("Garage_Menu_Price", "&7Price: &f%price%").replace("%price%", price);
	}

	/**
	 * The price of the cheapest color, on the entry that opens the palette.
	 */
	public String menuPriceFrom(String price) {
		return read("Garage_Menu_Price_From", "&7Price: from &f%price%").replace("%price%", price);
	}

	public String menuDurability(int durability, int max) {
		return read("Garage_Menu_Durability", "&7Durability: &f%durability% of %max%")
				.replace("%durability%", String.valueOf(durability)).replace("%max%", String.valueOf(max));
	}

	/** Missing and damaged tyres together. */
	public String menuMissingTyres(int amount) {
		return read("Garage_Menu_Missing_Tyres", "&7Tyres to replace: &f%amount%").replace("%amount%", String.valueOf(amount));
	}

	public String menuNothingToDo() {
		return read("Garage_Menu_Nothing_To_Do", "&8Nothing to do");
	}

	public String cornerSet(int corner, int x, int y, int z) {
		return read("Garage_Corner_Set", "&aGarage corner %corner% set at &f%x%, %y%, %z%&a.").replace("%corner%", String.valueOf(corner))
				.replace("%x%", String.valueOf(x)).replace("%y%", String.valueOf(y)).replace("%z%", String.valueOf(z));
	}

	public String cornersMissing() {
		return read("Garage_Corners_Missing", "&cSet both corners first: /glw garage pos1 and /glw garage pos2.");
	}

	public String cornersInTwoWorlds() {
		return read("Garage_Corners_Two_Worlds", "&cThe two corners are in different worlds.");
	}

	public String garageNameTaken(String name) {
		return read("Garage_Name_Taken", "&cThere is already a garage named '%name%'.").replace("%name%", name);
	}

	public String garageCreated(String name) {
		return read("Garage_Created", "&aGarage '%name%' created. &7Stand inside and use /glw garage mechanic %name%.").replace("%name%", name);
	}

	public String unknownGarage(String name) {
		return read("Garage_Unknown", "&cThere is no garage named '%name%'.").replace("%name%", name);
	}

	public String garageRemoved(String name) {
		return read("Garage_Removed", "&aGarage '%name%' removed.").replace("%name%", name);
	}

	public String mechanicOutside(String name) {
		return read("Garage_Mechanic_Outside", "&cStand inside the garage '%name%' to place its mechanic.").replace("%name%", name);
	}

	public String mechanicPlaced(String name) {
		return read("Garage_Mechanic_Placed", "&aThe mechanic of '%name%' stands here now.").replace("%name%", name);
	}

	public String mechanicWithoutCitizens(String name) {
		return read("Garage_Mechanic_No_Citizens", "&eThe spot in '%name%' is saved, but Citizens is not installed, so no mechanic appears.").replace("%name%", name);
	}

	public String noGarages() {
		return read("Garage_List_Empty", "&7There are no garages.");
	}

	public String garageEntry(Garage garage) {
		RegionShape.Cuboid box  = garage.box();
		String             line = read("Garage_List_Entry", "&b%name% &7in %world% at %x%, %y%, %z%")
				.replace("%name%", garage.name()).replace("%world%", garage.world())
				.replace("%x%", String.valueOf((box.minX() + box.maxX()) / 2))
				.replace("%y%", String.valueOf(box.minY() + 1))
				.replace("%z%", String.valueOf((box.minZ() + box.maxZ()) / 2));
		return garage.mechanic() != null ? line : line + read("Garage_List_No_Mechanic", " &c(no mechanic)");
	}

	public String garageTeleported(String name) {
		return read("Garage_Teleported", "&aTeleported to the garage '%name%'.").replace("%name%", name);
	}

	public String garageWorldMissing(Garage garage) {
		return read("Garage_World_Missing", "&cThe world '%world%' of the garage '%name%' is not loaded.")
				.replace("%name%", garage.name()).replace("%world%", garage.world());
	}

	private String read(String key, String fallback) {
		return ChatUtil.color(fileHandler.getFileConfiguration().getString(key, fallback));
	}

}
