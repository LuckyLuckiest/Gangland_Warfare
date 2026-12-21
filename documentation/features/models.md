# Models
[← Back to Documentation Index](../README.md) · [0.24.0 changelog](../v0.24.0/CHANGELOG.md) · [Migration to 0.24.0](../migration-0.24.0.md)

A **model** is a drawn object made of vanilla items. It is a set of parts (item displays), invisible hitboxes, seats and named
hit zones, read from `models.yml` in the plugin folder. Gangland ships three: the police helicopter, the sports car and
a sofa. Models need **Minecraft 1.19.4 or newer** (item displays) and **Keystone 1.18.0**. No resource pack is needed or shipped.

## The three shipped models
| Id | Used by | Parts | Hit zones | Seats |
|----|---------|-------|-----------|-------|
| `police_chopper` | The police helicopter (`Cops.Chopper.Model`) | Cabin, nose, glass, stripes, engine, mast, a spinning hub and rotor, tail boom, stabilizer and fin, tail rotor, skids and struts, searchlight, red and blue beacons | `Cabin`, `Tail`, `Rotor`, `Tail_Rotor`; hitboxes `Front`, `Rear` | none |
| `sports_car` | The car `sports_car` (`Model: sports_car` in `items/cars.yml`) | Body, hood, roof, glass, grille, head and tail lights, spoiler, spinning wheels with hubcaps | `Body`, and `Front_Tyre` and `Rear_Tyre` on both sides (`Front_Tyre_Right`, `Front_Tyre_Left`, `Rear_Tyre_Right`, `Rear_Tyre_Left`) | none (the minecart seats the driver) |
| `sofa` | Furniture (`/glw furniture place sofa`) | Base, back, arms, legs, cushions | hitboxes `Inner_Right`, `Inner_Left`, `Outer_Right`, `Outer_Left` | two (`Seat_Right`, `Seat_Left`) |

## models.yml
Everything sits under the top key `Models`, then one key per model id. A model has a `Built` section (the parts) and may have
`Hitboxes`, `Zones` and `Seats`. Key names are capitalised with underscores.

```yaml
Models:
   sofa:
      Built:
         Base:
            Material: RED_CONCRETE
            Width: 2.0
      Hitboxes:
         Inner:
            Right: 0.25
            Up: -1.0
            Mirror: true
      Seats:
         Seat:
            Right: 0.46
            Up: 0.53
            Mirror: true
```

### Part keys (under `Built`)
Only `Material` is required. A part with nothing under it is an error.

| Key | Meaning | Default |
|-----|---------|---------|
| `Material` | The item shown. `LEGACY_` materials and `AIR` are refused. | required |
| `Custom_Model_Data` | Resource-pack model number. | 0 (vanilla) |
| `Right`, `Up`, `Forward` | Centre of the part in blocks from the model's origin, -8 to 8. | 0 |
| `Pitch`, `Yaw`, `Roll` | Tilt in degrees. Plus is nose down, clockwise, right side down. | 0 |
| `Width`, `Height`, `Length` | Size in blocks, above 0 and up to 16. | 1.0 |
| `Mirror` | `true` adds the same part on the other side. Needs `Right` other than 0. | false |
| `Spin_Axis`, `Spin_Speed` | `Pitch`, `Yaw` or `Roll`; degrees per second, -900 to 900, about the part's own centre. | none, 0 |
| `Copies` | Draws the bar this many times, evenly turned about `Spin_Axis` (2 = a cross, 4 = a round wheel). | 1 |
| `Group` | A name. Hiding the group hides every part with it (a shot-off tyre or rotor). | none |
| `Hidden` | `true` = the group starts hidden (a wreck look to swap in). Needs `Group`. | false |

With `Mirror: true`, a part's `Group` and a zone's name get `_Right` and `_Left`: `Front_Tyre` becomes `Front_Tyre_Right` and
`Front_Tyre_Left`. Two zones may not end up with the same name.

### Hitboxes, seats and zones
- **Hitbox** (`Hitboxes`): an invisible armor stand that a gun or a blow can hit. Keys `Right`, `Up`, `Forward` (the bottom
  centre of the stand), `Mirror`, and `Small` (a small stand). A hitbox with nothing under it uses all defaults.
- **Seat** (`Seats`): where a player sits on a placed model. Keys `Right`, `Up`, `Forward`, `Mirror`. Seats work on furniture only.
- **Zone** (`Zones`): a named box in the model's own axes, with no entity. A bullet is tested against zones, which is how a
  shot finds a car and which part of it was hit. Keys `Right`, `Up`, `Forward` (the centre), `Width`, `Height`, `Length`
  (default 1.0), `Mirror`.

### Limits
| Limit | Value |
|-------|-------|
| Parts per model, after `Copies` and `Mirror` (hidden parts count) | 48 |
| Hitboxes, after `Mirror` | 8 |
| Seats, after `Mirror` | 8 |
| Zones, after `Mirror` | 16 |
| Offsets (`Right`, `Up`, `Forward`) | -8 to 8 blocks |
| Sizes | above 0, up to 16 |
| `Spin_Speed` | -900 to 900 |

A model that breaks a rule is skipped, and every problem of that model is reported together with its key path and line, for
example `Models.police_chopper.Built.Cabin.Width`. An unknown key is a warning with a "did you mean" hint, and the model still
loads. The `Pack` look (a second set of parts for players who loaded a resource pack) exists in Keystone and no shipped
model uses it.

### Reloading
`/glw reload models` reads `models.yml` again and redraws the placed models. It prints how many models are loaded, then one line
per problem. A file that does not parse is not loaded, and the old models stay in use.

## Furniture
Furniture is a placed model that is saved and that players sit on. Staff need `gangland.command.furniture`.

| Command | Does |
|---------|------|
| `/glw furniture` | Help page. |
| `/glw furniture place <model>` | Puts the model on the block you look at (within 5 blocks), facing you. Tab completes the model ids. |
| `/glw furniture list [page]` | Lists every saved piece, seven a page: short id (the first 8 characters of its UUID), model, world (or "world not loaded"), block coordinates and state. The console may use it. |
| `/glw furniture remove [id]` | With no id, removes the piece nearest to you, within 3 blocks (players only). With an id, removes that piece from anywhere, console included: the full UUID or a prefix of at least 4 characters. Tab completes the short ids. |

- A piece is saved in the `furniture` table and is drawn again after a restart and after a reload.
- A main-hand click on a piece seats the player on the nearest free seat. A sneaking player and a player in a vehicle are left alone.
- A piece whose model was removed from `models.yml` is kept and not drawn until the model is back.
- Models are not solid. Players walk through a sofa.
- The states in the list: `drawn`; `model missing` (the model is not in `models.yml`); `world not loaded`; `not drawn` (world and
  model are there, its chunk is not loaded or its last draw failed).
- A prefix that matches more than one piece removes nothing and lists the matches with their full ids. Two pieces can share
  the short id; then give the full id.
- Removing a piece a player sits on stands the player up first. Nothing is left riding and no seat entity stays behind.
- The reply names the model, the world and the coordinates of the removed piece.

## The police helicopter
`Cops.Chopper.Model` in `copsncrooks/cops.yml` picks the helicopter's model. Left out, it is `police_chopper` while
`Cops.Chopper.Parts` are the three shipped parts. `Model: ""` keeps the Parts. An unknown id uses the Parts with one warning.
Below Minecraft 1.19.4 the Parts are always used. The rest of the helicopter is in [cops-n-crooks.md](./cops-n-crooks.md).

**The hit rule.** A helicopter has a health of 100 (`Cops.Chopper.Health`), counted in weapon damage. With Bartizan 0.6.3 a
bullet stops on the helicopter's hitboxes, and the gun's own range decides how far it flies. Without it,
`Cops.Chopper.Gun_Range` decides.
- Every bullet and every shotgun pellet that reaches the helicopter takes away its own damage. Eight pellets of 3 take 24.
- The damage is the one Bartizan gives the bullet where it stops, the gun's distance drop included. A gun with `Damage.Dropoff` takes away less from far away; of the shipped weapons only the pistol has one (Bartizan 0.6.3 `weapon/pistol.yml`), the others take the same at every range.
- Damage on a part (an arrow, melee, a blast) takes away its Bukkit damage. One blast on several parts in one tick counts once,
  with its largest damage. Each arrow counts on its own.
- A rocket that hits the helicopter directly also blasts it. Both count, as they do on a player hit directly.
- A Bartizan bullet never reaches the helicopter twice: Bartizan's bullets skip armor stands, so a bullet meets the helicopter
  only as a ray target.
- Before Bartizan 0.6.3 a shot takes the gun's base damage once per trigger pull, with no pellets and no distance drop.
- `Cops.Chopper.Hit_Points` (a count of hits) is no longer read. A server that still has it gets the default health and one
  warning per load.

## The sports car
`Model: sports_car` in the car's entry in `items/cars.yml` draws the model on the minecart. A car with no `Model`, or an unknown id,
stays the plain minecart.
- **Zones.** With Bartizan 0.6.3 a bullet that meets one of the car's zones stops on the car and does its normal damage. A hit
  on a tyre zone hides that tyre and slows the car.
- **Tyres.** On a car model every part group whose name contains `Tyre` is a tyre: shown on a healthy car, hidden on a bare one.
  No other group of a car model, hidden or not, may carry that word.
- **Flat tyre.** `Vehicle.Flat_Tyre_Speed` is the speed multiplier after a tyre is shot. Default 0.5, range 0.05 to 0.95. A car
  that is already slower stays slower.
- **Spike strips.** A car that ran over a spike strip stays without tyres.
- **Driver.** The driver of a modelled car stays shootable.
- **Parked cars.** A parked car keeps its heading and its missing tyres over a restart (`hidden_parts` column of `parked_car`).
- **No repair.** There is no tyre repair in this release. Pick the car up and place it again for a new car. A garage is a
  planned feature and is not built.

## Limits to know
- Drawn models need Minecraft 1.19.4 or newer. On an older server the helicopter keeps its armor-stand body, cars stay plain
  minecarts, and `/glw furniture place` says furniture is not supported.
- Bullets stop on car zones and helicopter hitboxes only with Bartizan 0.6.3 or newer.
- Models are not solid.
- A furniture piece whose world is gone stays in the table until staff remove it: `/glw furniture list` shows it as
  `world not loaded`, and `/glw furniture remove <id>` deletes it from anywhere.
