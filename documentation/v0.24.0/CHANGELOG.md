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
- **A model** is a set of parts (item displays), invisible hitboxes, seats and named hit zones, read from the new `models.yml`. Three models ship: `police_chopper`, `sports_car` and `sofa`. See [models.md](../features/models.md).
- **`/glw reload models`** reads `models.yml` again and redraws the placed models. It prints how many models are loaded, then one line per problem with its severity, line and path. A file that does not parse is not loaded and the old models stay in use.
- **No resource pack.** The three models are built from vanilla items. Nothing is downloaded and no pack is shipped.

### Police helicopter
- **Model.** `Cops.Chopper.Model` in `copsncrooks/cops.yml` names the helicopter's model. Left out, the helicopter uses `police_chopper` while `Cops.Chopper.Parts` are the three shipped parts, and uses the Parts otherwise. `Model: ""` keeps the Parts. An unknown id uses the Parts and logs one warning.
- **Hit rule.** With Bartizan 0.6.3 a bullet stops on the helicopter's hitboxes.
- **Health in weapon damage.** The helicopter has `Cops.Chopper.Health` (default 100). Every bullet and every shotgun pellet that reaches it takes away its own damage, the gun's distance drop included, so a far shot from a gun with `Damage.Dropoff` takes away less (of the shipped weapons only the pistol has one, see Bartizan 0.6.3 `weapon/pistol.yml`, so pistol shots take away less at range). Eight pellets of 3 take 24. Arrows, melee and blasts take away their damage; one blast on several parts in one tick counts once, with its largest damage. A rocket's direct hit and its blast both count, as on a player. Before Bartizan 0.6.3 a shot takes the gun's base damage once per trigger pull.
- **`Gun_Range`** now applies only without Bartizan 0.6.3. With it, the gun's own range decides.

### Sports car
- **Model.** `Model: sports_car` in `items/cars.yml` draws the car on its minecart. A car entry with no `Model`, or an unknown id, stays the plain minecart.
- **Shoot the tyres.** A bullet that meets a car zone stops on the car. A gun hit on a tyre hides that tyre and slows the car by `Vehicle.Flat_Tyre_Speed` (default 0.5, range 0.05 to 0.95). A car that is already slower stays slower. On a car model every part group whose name contains `Tyre` is a tyre.
- **Spike strips.** A car that ran over a spike strip stays without tyres.
- **The driver stays shootable.**
- **Parked cars.** A parked car keeps its heading and its missing tyres over a restart. A car entered keeps its heading.

### Furniture
- **`/glw furniture place <model>`** puts a model on the block you look at (within 5 blocks), facing you. The model is saved.
- **`/glw furniture list [page]`** lists every saved piece: its short id (the first 8 characters of its UUID), model, world or "world not loaded", block coordinates and state (drawn, model missing, world not loaded, or not drawn while its chunk is not loaded). The console may use it.
- **`/glw furniture remove [id]`** with no id removes the piece of furniture nearest to you, within 3 blocks. With an id (the full UUID or a prefix of at least 4 characters) it removes that piece from anywhere, console included, even in a world that is not loaded. A prefix that matches more than one piece removes nothing and lists the matches. Tab completes the short ids. The reply names the model, the world and the coordinates.
- **Safe removal.** A player sitting on a piece that is removed is stood up first; nothing is left riding and no seat entity stays behind.
- **Sit.** A main-hand click on a piece seats the player on the nearest free seat. A sneaking player or a player in a vehicle is left alone. The `sofa` has two seats.
- Furniture is saved in the new `furniture` table and drawn again after a restart and after a reload.

## Changed
- **Resource pack status.** A pack that fails to reload, has an invalid URL or is discarded counts as not loaded for the models. A failed second download no longer keeps the pack look.
- **`Cops.Chopper.Gun_Range` comment** in `copsncrooks/cops.yml` says it applies only without Bartizan 0.6.3.
- **`Cops.Chopper.Hit_Points` is replaced by `Cops.Chopper.Health`.** Hit points counted hits (15); health counts weapon damage (100). An old `Hit_Points` is not read: the helicopter gets the default health, and the console shows one warning per load that names both keys. See [migration-0.24.0.md](../migration-0.24.0.md).
- **A destroyed car stays destroyed.** Damage to a car with no player behind it (a mob, lava, an explosion with no source, the console's `/damage`) was left to vanilla, which removed the minecart but not the saved car, so the car came back at the next start. That damage now counts as car damage. The bug was already in 0.23.2.
- **A tyre shot on a parked car is saved at once**, not only when the server stops cleanly.
- **One console line says when Bartizan 0.6.3 is missing**: car zones or helicopter hitboxes are off.
- **Rockets reach their target with Bartizan 0.6.3.** Older Bartizan versions stopped a rocket on its own fireball about two blocks from the shooter. The old crosshair count hid that for the helicopter.
- **Blasts reach cars with Bartizan 0.6.3.** A rocket or grenade that goes off near a car takes durability from it, less the further the car is from the blast and nothing behind cover when the weapon needs line of sight. A direct rocket takes its hit plus its blast. Before, a rocket's blast did nothing to a car and a grenade took its full `Explosion_Damage` from every car in range. A driver's own blast damages the car they sit in; a driver's own bullets still do not.
- **Car hits follow the gun's range drop with Bartizan 0.6.3.** A gun that has `Damage.Dropoff` takes less from a car at range, as it does from a player. Of the shipped weapons only the pistol has a `Dropoff` (Bartizan 0.6.3 `weapon/pistol.yml`), so a pistol takes less from a car at range; the other shipped weapons are unchanged.
- **The helicopter's hitbox provider follows `/glw reload` and a stop.** It is taken off on reload and on shutdown and put back after a reload, so exactly one is registered and none outlives the helicopter controller.
- **A shot-off tyre no longer stops bullets.** A hidden tyre, or every tyre of a car a spike strip flattened, lets a bullet through to the part behind it or out of the car. The saved tyre state is unchanged.
- **A parked car's cart that survives a crash faces its saved direction again** when the server starts; before, it kept its own facing, which could differ from the model's.

## Known issues
- **No tyre repair.** Pick the car up and place it again for a new car. A garage is planned and not built.
- **Models are not solid.** Players walk through a sofa.
- **A furniture piece whose world is gone stays in the table** until staff remove it. `/glw furniture list` shows it as `world not loaded`; `/glw furniture remove <id>` deletes it, no server stop needed.
- **`/kill` on a car's minecart does not remove the saved car.** It sends no damage event, so the car returns at the next start. Destroy a car by damage or pick it up.

## Not in this release
- A resource pack. Keystone can draw a pack look; Gangland uses none.
- Tyre repair and a garage.
- A player-flown helicopter and seats on the chopper.
- Drawn models on servers below Minecraft 1.19.4.

## Docket
- Bugs found while building 0.24.0 are in the bug docket with their status.

## API
- **`gangland-api` 3.2.** Additive. The host provides a `ModelService` bean (Keystone `keystone-model`), and the gadget and cops-n-crooks modules inject it. Both declare `Host_Api: 3.2`; the other modules keep `Host_Api: 3.0` and load on a 3.2 host. New command `/glw furniture` (permission `gangland.command.furniture`) and subcommand `/glw reload models`.
