# 0.24.0 Changelog - Models
[← Back to Documentation Index](../README.md)

Read [migration-0.24.0.md](../migration-0.24.0.md) before you start the server. It lists the new file, the new keys, the
database change and the jars to replace. Upgrade from 0.23.2. The feature guide is [models.md](../features/models.md).

## Requires
- **Keystone 1.18.0.** Older Keystone stops Gangland at start. It adds the `keystone-model` module this release draws with.
- **gangland-api 3.2 and `Host_Api: 3.2`** in the cops-n-crooks and gadget modules. An older Gangland refuses those two module jars. Update all the jars together.
- **Bartizan 0.6.3** (soft) for bullets that stop on car zones and helicopter hitboxes. With an older Bartizan Gangland still loads, a shot on the helicopter takes the gun's base damage once per trigger pull, and tyres cannot be shot.
- **Minecraft 1.19.4 or newer** for drawn models (they use item displays). An older server keeps the armor-stand helicopter and the plain minecart.
- **Citizens** is unchanged: needed for the K9 dogs, the mounted police and the cops.

## New
### Models
- **A model** is a set of parts (item displays), invisible hitboxes, seats and named hit zones, read from the new `models.yml`. Five cars ship (`sports_car`, `pickup_truck`, `sedan`, `van`, `police_cruiser`) and three helicopters (`police_chopper`, `heavy_chopper`, `scout_chopper`). See [models.md](../features/models.md).
- **`/glw reload models`** reads `models.yml` again. Cars are redrawn within a second. A helicopter in flight keeps its look until it leaves; the next one uses the new model. It prints how many models are loaded, then one line per problem with its severity, line and path. A file that does not parse is not loaded and the old models stay in use.
- **No resource pack.** The models are built from vanilla items. Nothing is downloaded and no pack is shipped.

### Police helicopter
- **Model.** `Cops.Chopper.Model` in `copsncrooks/cops.yml` names the helicopter's model. Left out, the helicopter uses `police_chopper` while `Cops.Chopper.Parts` are the three shipped parts, and uses the Parts otherwise. `Model: ""` keeps the Parts. An unknown id uses the Parts and logs one warning.
- **Types.** `Cops.Chopper.Types` describes helicopter types: model, health, radio name, top speed, height, circle and searchlight. `Type` is the first helicopter's and `Second_Type` the second's. Three ship: `patrol` (the first helicopter, health 100, "Air One"), `heavy` (the second, a large tandem-rotor helicopter, health 250, slower, a wider searchlight, "Air Two") and `scout` (small, health 60, faster, in a tighter circle, "Air Three", not used by default). A key left out of a type takes the value directly under `Cops.Chopper`. A `cops.yml` without types flies as before. See [cops-n-crooks.md](../features/cops-n-crooks.md#police-chopper-copschopper).
- **Room to fly.** The box that keeps a helicopter out of blocks covers its cabin; rotors and tail may pass through blocks, as before. `patrol` keeps the box it had, `heavy` has a larger one and `scout` a smaller one. A shot hits the box of the helicopter's own type and the zones of its model.
- **Hit rule.** With Bartizan 0.6.3 a bullet stops on the helicopter's hitboxes.
- **Health in weapon damage.** A helicopter has the health of its type, or `Cops.Chopper.Health` (default 100) when its type sets none. Every bullet and every shotgun pellet that reaches it takes away its own damage, the gun's distance drop included, so a far shot from a gun with `Damage.Dropoff` takes away less (of the shipped weapons only the pistol has one, see Bartizan 0.6.3 `weapon/pistol.yml`, so pistol shots take away less at range). Eight pellets of 3 take 24. Arrows, melee and blasts take away their damage; one blast on several parts in one tick counts once, with its largest damage. A rocket's direct hit and its blast both count, as on a player. Before Bartizan 0.6.3 a shot takes the gun's base damage once per trigger pull.
- **`Gun_Range`** now applies only without Bartizan 0.6.3. With it, the gun's own range decides.

### Cars
- **Model.** `Model: sports_car` in `items/cars.yml` draws the car on its minecart. A car entry with no `Model`, or an unknown id, stays the plain minecart.
- **More cars.** `pickup_truck` has a model (blue), and there are three new car types: `sedan` (white), `van` (yellow) and `police_cruiser` (black with white doors and a light bar). See the [table of car types](../features/models.md#the-car-types).
- **Police cruiser.** The shipped `Cops.Police_Cars.Car_Type` is `police_cruiser`, which handles as the sports car does and is a little faster (0.9 against 0.8 blocks per tick). A `Car_Type` that `items/cars.yml` does not have falls back to `sports_car` with one warning; before, no police cars came.
- **Colors.** A car type can paint its model: `Paint` in `items/cars.yml` gives a paint slot of the model another material (`Paint: <slot>` on a part in `models.yml`), and `Color_Name` is a word for the color. Both are optional. New car type `sports_car_black`: the sports car with a black body. See [models.md](../features/models.md#colors).
- **A color per car.** One car can have a color of its own over its type's. `/glw car give <name> <amount> <color>` gives one: `/glw car give sports_car 1 blue`. It keeps the color when it is placed, driven, parked, picked up and over a restart, and the police say that color. The colors are `Garage.Palette` in `gadget/gadget_settings.yml`; the sixteen concrete colors ship. The last lore line of a car item names its color (`Car_Color_Line` in `gadget/gadget_messages.yml`). Two cars in different paint do not stack. See [models.md](../features/models.md#colors).
- **The cops name your car.** The suspect description on the radio and in chat says `in a red Sports Car` (`Color_Name` and `Display_Name` of `items/cars.yml`), `on a horse` or `in a vehicle`. Before, a horse and a boat were "in a car" too. New keys `Suspect.In_Named_Car`, `Suspect.On_Horse` and `Suspect.In_Vehicle` in `copsncrooks/wanted_messages.yml`, English and Spanish.
- **More on the radio.** Eight new lines: a police car joins the chase (`Vehicle_Pursuit`, with the color and type of your car and the way you went), you leave your car in sight of a cop (`Suspect_Bailed`), a roadblock is placed (`Roadblock_Set`), your car hits spikes (`Spikes_Hit`), you run a pull-over (`Pull_Over_Fled`), a cop takes you out of the car (`Out_Of_Car`), starts to cuff you (`Cuffing`) and has you in cuffs (`In_Custody`). Each has two wordings in `copsncrooks/cop_radio_messages.yml`, English and Spanish. A server that keeps its own file hears the English ones. See the [table of lines](../features/cops-n-crooks.md#police-radio).
- **Shoot the tyres.** A bullet that meets a car zone stops on the car. A gun hit on a tyre hides that tyre and slows the car by `Vehicle.Flat_Tyre_Speed` (default 0.5, range 0.05 to 0.95). A car that is already slower stays slower. On a car model every part group whose name contains `Tyre` is a tyre.
- **Spike strips.** A car that ran over a spike strip stays without tyres.
- **The driver stays shootable.**
- **A flat tyre stays flat until a garage mends it.** Picking a car up and placing it again no longer gives new tyres: the item keeps the flat tyre, also over a restart, and one lore line says so (`Car_Flat_Tyre_Line` in `gadget/gadget_messages.yml`). A car item with a flat tyre does not stack with one that has whole tyres. A new car and an item from before 0.24.0 have whole tyres. A strip with `Speed_Multiplier: 0` keeps a car stopped over a restart too.
- **Garages.** An admin marks an area with `/glw garage pos1`, `pos2` and `create <name>`, and puts a mechanic in it with `/glw garage mechanic <name>`. The mechanic is a Citizens NPC who takes no damage; `Garage.Mechanic_Name` in `gadget/gadget_settings.yml` is his name. `/glw garage list`, `tp <name>` and `remove <name>` do the rest. Without Citizens the garages are kept and no mechanic appears. See [models.md](../features/models.md#garages).
- **What a mechanic does.** Park a car of yours, or of your gang, in the garage and right click him. **Repaint** gives it a color of the palette, **repair** gives it back its full durability, **new tyres** puts shot and spiked tyres back on. The price is on each entry, and an entry with nothing to do is grey. You pay from your balance: `Garage.Repaint.Price` (500, or the color's own `Price`), `Garage.Repair.Price_Per_Point` (2) and `Garage.Tyres.Price` (150 for each tyre) in `gadget/gadget_settings.yml`. With too little money nothing changes. Police cars are not served.
- **`/glw garage open`** opens the same menu for a player who stands in a garage (`gangland.command.garage.open`, op). Without Citizens every player may use it.
- **Parked cars.** A parked car keeps its heading and its missing tyres over a restart. A car entered keeps its heading.

## Changed
- **Car-sell signs take whole cars only.** A car with a flat tyre or missing durability is refused with `Car_Sell_Worn` (`gadget/gadget_messages.yml`), on a click and on a sneak click.
- **Trade signs check a confirmed sneak click first** (fixed in Keystone 1.17.2 and 1.18.0, KS-SG-10). The money used to move before the item, on `[SELL]`, `[BUY]`, `car-sell` and `car-buy` signs: selling paid a player who had nothing to sell, as often as he liked, and buying charged a player with a full inventory.
- **Resource pack status.** A pack that fails to reload, has an invalid URL or is discarded counts as not loaded for the models. A failed second download no longer keeps the pack look.
- **`Cops.Chopper.Gun_Range` comment** in `copsncrooks/cops.yml` says it applies only without Bartizan 0.6.3.
- **The helicopter's radio lines name the helicopter.** The four `Chopper_*` lines say `%callsign%`, the `Callsign` of its type, in place of the fixed "Air One". A server that keeps its own `cop_radio_messages.yml` goes on saying "Air One" for both until those lines are edited. See [migration-0.24.0.md](../migration-0.24.0.md).
- **You hear the helicopters arrive.** "Air One on station" was sent in the same moment as the wanted announcement and never showed, and the second helicopter's line fell under the first one's cooldown. Each now reports in a little after its launch. The second one needs a callsign of its own (`Types` in `cops.yml`); two helicopters with one callsign report in once.
- **`Cops.Chopper.Hit_Points` is replaced by `Cops.Chopper.Health`.** Hit points counted hits (15); health counts weapon damage (100). An old `Hit_Points` is not read: the helicopter gets the default health, and the console shows one warning per load that names both keys. See [migration-0.24.0.md](../migration-0.24.0.md).
- **Swapping cars is a change of look.** The vehicle is one of the five pieces the cops compare. A car of another type or color now counts as another vehicle, and so does a horse in place of a car. The cops learn it when they see you, so only a swap out of their sight helps. `Disguise.Lost` names the piece `vehicle`.
- **A destroyed car stays destroyed.** Damage to a car with no player behind it (a mob, lava, an explosion with no source, the console's `/damage`) was left to vanilla, which removed the minecart but not the saved car, so the car came back at the next start. That damage now counts as car damage. The bug was already in 0.23.2.
- **Police come for a driver by car.** While you drive a car, no cop is given a horse, so police cars come from wanted level 2 with the shipped config. Before, nearly every new cop outdoors was mounted, and a mounted cop never gets a car. A cop already on a horse keeps it, and mounted police for a suspect on foot are unchanged.
- **Police cars keep up.** A police car drives off as soon as it is sent, and follows you while the cop at the wheel sees you within 48 blocks (`Cops.Spawn.Visibility_Check_Distance`). Before, it was left at the roadside 2 to 6 seconds after it came.
- **A driver is pulled out before the cuffs.** A cop takes a suspect out of a standing car (or off a horse) before he cuffs him, and the car stays parked there with its fuel, durability and tyres. Nobody goes to jail seated: whoever still sits in a vehicle is taken out first. A cuffed or jailed player cannot get into or drive a car, and one a cop is cuffing cannot get back into it. Climbing back into a boat or onto a horse does not hold up the cuffs. Before, a driver was cuffed in his seat, could drive on, and was "jailed" at the arrest spot. New line `Arrest.Taken_Out_Of_Car` in `copsncrooks/wanted_messages.yml`, English and Spanish.
- **The driver of a destroyed car is told.** When gunfire, a blast or any other damage takes the last durability of the car you drive, chat says "Your car is wrecked." (`Car_Wrecked` in `gadget/gadget_messages.yml`). Before, you stood beside it without a word. How much damage a car takes is unchanged.
- **A tyre shot on a parked car is saved at once**, not only when the server stops cleanly.
- **One console line says when Bartizan 0.6.3 is missing**: car zones or helicopter hitboxes are off.
- **Rockets reach their target with Bartizan 0.6.3.** Older Bartizan versions stopped a rocket on its own fireball about two blocks from the shooter. The old crosshair count hid that for the helicopter.
- **Blasts reach cars with Bartizan 0.6.3.** A rocket or grenade that goes off near a car takes durability from it, less the further the car is from the blast and nothing behind cover when the weapon needs line of sight. A direct rocket takes its hit plus its blast. Before, a rocket's blast did nothing to a car and a grenade took its full `Explosion_Damage` from every car in range. A driver's own rocket or grenade damages their own car; their own bullets do not.
- **Car hits follow the gun's range drop with Bartizan 0.6.3.** A gun that has `Damage.Dropoff` takes less from a car at range, as it does from a player. Of the shipped weapons only the pistol has a `Dropoff` (Bartizan 0.6.3 `weapon/pistol.yml`), so a pistol takes less from a car at range; the other shipped weapons are unchanged.
- **The helicopter's hitbox provider follows `/glw reload` and a stop.** It is taken off on reload and on shutdown and put back after a reload, so exactly one is registered and none outlives the helicopter controller.
- **A shot-off tyre no longer stops bullets.** A hidden tyre, or every tyre of a car a spike strip flattened, lets a bullet through to the part behind it or out of the car. The saved tyre state is unchanged.
- **A parked car's cart that survives a crash faces its saved direction again** when the server starts; before, it kept its own facing, which could differ from the model's.
- **A freshly placed or restored car's minecart faces the way it was placed.** A new cart was spawned from its x, y and z only, so it faced yaw 0, and a parked car brought back after a restart could face the wrong way.

## Known issues
- **Models are not solid.** Players walk through them.
- **`/kill` on a car's minecart does not remove the saved car.** It sends no damage event, so the car returns at the next start. Destroy a car by damage or pick it up.

## Not in this release
- A resource pack. Keystone can draw a pack look; Gangland uses none.
- A player-flown helicopter and seats on the chopper.
- Drawn models on servers below Minecraft 1.19.4.
- Furniture. Furniture is a Keystone mechanism (`keystone-model` `FurnitureService`) that Gangland does not offer.

## Docket
- Bugs found while building 0.24.0 are in the bug docket with their status.

## API
- **`gangland-api` 3.2.** Additive. The host provides a `ModelService` bean (Keystone `keystone-model`), and the gadget and cops-n-crooks modules inject it. `NpcCars.factsOf` tells another module what a gadget car is (`CarFacts`: type, name, color name), and `NpcCars.putOut` puts a player out of the one he drives. Both modules declare `Host_Api: 3.2`; the other modules keep `Host_Api: 3.0` and load on a 3.2 host. New subcommand `/glw reload models`.
