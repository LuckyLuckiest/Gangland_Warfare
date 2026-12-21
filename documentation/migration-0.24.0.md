# Migration to 0.24.0 "Models"
[← Back to Documentation Index](./README.md) · [0.24.0 changelog](./v0.24.0/CHANGELOG.md) · [Models guide](./features/models.md)

Upgrade from 0.23.2. Read section 1 before you start the server: this release needs a newer Keystone, and two module
jars are refused by an older Gangland.

## 1. Dependencies
- **Keystone 1.18.0.** Older Keystone stops Gangland at start. Replace the Keystone jar first.
- **gangland-api 3.2.** The cops-n-crooks and gadget modules declare `Host_Api: 3.2`, so an older Gangland refuses those
  two 0.24.0 module jars. Replace the core jar and every module jar together. Do not mix 0.23.2 and 0.24.0 jars. The other
  modules keep `Host_Api: 3.0` and load on a 3.2 host.
- **Bartizan 0.6.3** is needed for bullets to stop on car zones and on the helicopter's hitboxes. With an older Bartizan,
  Gangland still loads, a shot on the helicopter takes the gun's base damage once per trigger pull, and tyres cannot be
  shot.
- **Citizens 2.0.41** or newer, unchanged.
- **Minecraft 1.19.4 or newer** to see drawn models (they are item displays). On an older server the helicopter stays the
  armor-stand body and the cars stay plain minecarts. `/glw furniture place` tells the player that furniture is not
  supported on this server version.
- **No resource pack** is needed or shipped. The three models are built from vanilla items. Keystone can draw a pack look,
  and this release does not use it.

## 2. New and changed files
- **`models.yml`** (new, in the plugin folder). It is copied on the first start. It holds the three models:
  `police_chopper`, `sports_car` and `sofa`. See [models.md](./features/models.md) for the format. Edit it and run
  `/glw reload models`.
- **`copsncrooks/cops.yml`**: the `Cops.Chopper` block gains an optional `Model` key. It is not in the shipped file; the
  shipped file only carries a comment for it. Left out, the helicopter uses `police_chopper` while `Cops.Chopper.Parts` are
  the three shipped parts, and uses the Parts otherwise. To choose:

  | Setting | Result |
  |---------|--------|
  | `Model: police_chopper` (any id from `models.yml`) | that model |
  | `Model: ""` | the Parts, as before 0.24.0 |
  | an id that is not in `models.yml` | the Parts, with one warning |

  Below Minecraft 1.19.4 the Parts are always used.
- **`copsncrooks/cops.yml`**: `Cops.Chopper.Hit_Points` is replaced by `Cops.Chopper.Health`. `Hit_Points` counted hits
  (15). `Health` counts weapon damage, default 100. An old `Hit_Points` is not read: the helicopter gets the default
  health, and the console shows one warning per load that names both keys. To keep your own number, replace the line:

  ```yaml
  Cops:
     Chopper:
        # was: Hit_Points: 15
        Health: 100.0
  ```

  At 100 it takes 15 rifle bullets of 7, 5 full shotgun blasts of 8 pellets of 3, or about 2 direct rockets (30 plus
  its blast, usually 23 to 45). A gun with `Damage.Dropoff` loses damage with distance, so from far away it takes more
  shots. Of the shipped weapons only the pistol has a Dropoff (Bartizan 0.6.3 `weapon/pistol.yml`), so pistol shots
  take away less at range; with the other shipped weapons range makes no difference.
- **`items/cars.yml`**: a car entry gains two optional keys. An existing server keeps its current file, so to draw the
  model on your sports car, add the line below to its entry:

  ```yaml
  sports_car:
     Model: sports_car
  ```

  `Model` is the id of a model in `models.yml`. Absent, or an unknown id, the car stays the plain minecart.
  `Vehicle.Flat_Tyre_Speed` is the speed multiplier after a tyre of the model is shot. Default 0.5, range 0.05 to 0.95. A
  car that is already slower stays slower.
- **Both module `module.yml` files** change `Host_Api` from 3.1 to 3.2. Nothing to do; it is inside the jars.

## 3. Database
All changes add to the schema and are made when the server starts. Nothing is dropped.
- **Parked cars** (table `parked_car`): a new nullable column `hidden_parts` holds the names of the hidden part groups,
  that is the missing tyres. A parked car with no value loads with all its tyres. Its heading (`yaw`) and its
  `tyre_multiplier` were already saved.
- **Furniture** (new table `furniture`): `id`, `model_id`, `world_uid`, `x`, `y`, `z`, `yaw`. Empty until a piece is placed.

## 4. Behaviour changes to read first
- **Helicopter hits.** With Bartizan 0.6.3 a shot is tested against the helicopter's hitboxes, so `Cops.Chopper.Gun_Range`
  no longer applies; the gun's own range decides. A hit takes away the damage of that bullet, not one point. Every bullet
  and every shotgun pellet that reaches the helicopter deals its own damage, the gun's distance drop included, as on a
  player. Arrows, melee and blasts take away their damage; one blast on several parts in one tick counts once, with its
  largest damage. A rocket's direct hit and its blast both count, as on a player hit directly. With an older Bartizan a
  shot takes the gun's base damage once per trigger pull, with no pellets and no distance drop.
- **Cars on the sports car model.** A bullet stops on the car's zones. A gun hit on a tyre hides it and slows the car. On a
  car model every part group whose name contains `Tyre` is a tyre. A car that ran over a spike strip stays without
  tyres. The driver stays shootable. A parked car keeps its heading and its missing tyres over a restart.
- **Blasts and range on cars (Bartizan 0.6.3).** A rocket or grenade blast now takes durability from a car in range,
  with the falloff and cover rules a player gets; a direct rocket takes its hit plus its blast. A grenade no longer takes
  its full `Explosion_Damage` from every car in range. A driver's own blast damages their car. A gun with
  `Damage.Dropoff` takes less from a car at range; of the shipped weapons only the pistol has one (Bartizan 0.6.3
  `weapon/pistol.yml`), the others are unchanged. Check `Max_Health` and `Max_Durability` in `items/cars.yml`
  against your explosives.
- **No tyre repair.** Pick the car up and place it again for a new car. A garage is a planned feature and is not built.
- **Furniture.** Staff place it with `/glw furniture place <model>`, see every saved piece with `/glw furniture list` and
  remove one with `/glw furniture remove` (the nearest) or `/glw furniture remove <id>` (any piece, from anywhere, console
  included). Players sit with a main-hand click; a player sitting on a removed piece is stood up. Models are not solid.
- **A piece whose world is gone** stays in the `furniture` table, shown as `world not loaded` in the list. Remove it with
  `/glw furniture remove <id>`; there is no need to stop the server and delete the row.

## 5. Commands and permissions
| Command | Permission | Does |
|---------|------------|------|
| `/glw furniture` | `gangland.command.furniture` | Furniture help page. |
| `/glw furniture place <model>` | `gangland.command.furniture` | Places a model as furniture on the block you look at. |
| `/glw furniture list [page]` | `gangland.command.furniture` | Lists every saved piece: short id, model, world, coordinates, state. |
| `/glw furniture remove [id]` | `gangland.command.furniture` | No id: the piece nearest to you, within 3 blocks. An id (full UUID or 4+ characters): that piece, from anywhere. |
| `/glw reload models` | `gangland.command.reload` | Reloads `models.yml` and redraws placed models. |

## 6. New message keys
In `message/message_en.yml` and `message/message_es.yml`. Each key has a code fallback.
- `Commands.Furniture.Placed` = `Placed furniture &b%model%&7.`
- `Commands.Furniture.Removed` = `Removed furniture &b%model%&7 in &b%world%&7 at &b%x% %y% %z%&7.`
- `Commands.Furniture.List_Line` = `&7- &b%id% &f%model% &7in &f%world% &7at &f%x% %y% %z% &8(%state%&8)`
- `Commands.Furniture.State.Drawn` = `&adrawn`
- `Commands.Furniture.State.Model_Missing` = `&cmodel missing`
- `Commands.Furniture.State.World_Not_Loaded` = `&cworld not loaded` (also stands in for the world name)
- `Commands.Furniture.State.Not_Drawn` = `&enot drawn, its chunk is not loaded`
- `Errors.Furniture.Unknown_Model` = `There is no model named &c%model%&7.`
- `Errors.Furniture.Look_At_Block` = `Look at the block you want to place it on.`
- `Errors.Furniture.Unsupported` = `Furniture is not supported on this server version.`
- `Errors.Furniture.Place_Failed` = `Furniture &c%model%&7 could not be placed.`
- `Errors.Furniture.Nothing_Near` = `There is no furniture within 3 blocks.`
- `Errors.Furniture.List_Empty` = `There is no saved furniture.`
- `Errors.Furniture.Id_Too_Short` = `Give at least 4 characters of the furniture id.`
- `Errors.Furniture.Id_Unknown` = `No furniture has an id starting with &c%id%&7.`
- `Errors.Furniture.Id_Ambiguous` = `&c%id%&7 matches more than one piece, nothing removed. Give more of the id:`
- A page past the end of the list reuses `Errors.Permissions.Page_Out_Of_Range`.

The English text is shown; the Spanish file carries the same keys.

## 7. Checklist
1. Stop the server. Replace Keystone, the core jar and every module jar together.
2. Update Bartizan to 0.6.3 if you want shootable tyres and helicopter hitboxes.
3. Add `Model: sports_car` to the sports car in `items/cars.yml` if you keep your own copy.
4. Replace `Hit_Points` with `Health` under `Cops.Chopper` in `copsncrooks/cops.yml` if you keep your own copy.
5. Start the server. Check the console for `models.yml` lines, or run `/glw reload models`.
