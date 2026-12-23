# Models
[← Back to Documentation Index](../README.md) · [0.24.0 changelog](../v0.24.0/CHANGELOG.md) · [Migration to 0.24.0](../migration-0.24.0.md)

A **model** is a drawn object made of vanilla items. It is a set of parts (item displays), invisible hitboxes, seats and named
hit zones, read from `models.yml` in the plugin folder. Gangland ships three
helicopters and five cars.
Furniture is a Keystone mechanism (`keystone-model` `FurnitureService`) that Gangland does not offer.
Models need **Minecraft 1.19.4 or newer** (item displays) and **Keystone 1.18.0**. No resource pack is needed or shipped.

## The shipped models
| Id | Used by | Parts | Hit zones | Seats |
|----|---------|-------|-----------|-------|
| `police_chopper` | The helicopter type `patrol`, and a police helicopter without a type | Cabin, nose, glass, stripes, engine, mast, a spinning hub and rotor, tail boom, stabilizer and fin, tail rotor, skids and struts, searchlight, red and blue beacons | `Cabin`, `Tail`, `Rotor`, `Tail_Rotor`; hitboxes `Front`, `Rear` | none |
| `sports_car` | The cars `sports_car` and `sports_car_black` (`Model: sports_car` in `items/cars.yml`) | Body, hood, roof, glass, grille, head and tail lights, spoiler, spinning wheels with hubcaps | `Body`, and `Front_Tyre` and `Rear_Tyre` on both sides (`Front_Tyre_Right`, `Front_Tyre_Left`, `Rear_Tyre_Right`, `Rear_Tyre_Left`) | none (the minecart seats the driver) |
| `pickup_truck` | The car `pickup_truck` | A high cab, an open bed with a tailgate, a front bumper | As `sports_car`, and `Cab` | none |
| `sedan` | The car `sedan` | Four doors with handles, a hood and a trunk | As `sports_car`, and `Cabin` | none |
| `van` | The car `van` | A tall closed box behind a short hood | As `sports_car`, and `Cabin` | none |
| `police_cruiser` | The car `police_cruiser`, which the police drive | The shape of the sedan in black with white doors, and a red and blue light bar on the roof | As `sports_car`, and `Cabin` | none |
| `heavy_chopper` | The helicopter type `heavy`, the second helicopter | A long transport body, a rotor at each end on a pylon, two engines, fuel pods, wheels | `Cabin`, `Tail`, `Rotor_Front`, `Rotor_Rear`; hitboxes `Front`, `Middle` and `Rear` on both sides, `Pylon` | none |
| `scout_chopper` | The helicopter type `scout`, which no helicopter uses by default | A small glass cabin, a thin tail boom, one rotor, a tail rotor, skids | `Cabin`, `Tail`, `Rotor`, `Tail_Rotor`; hitboxes `Front`, `Rear` | none |

### The car types
Displays is the number of item displays a player's game draws for one car. No car model has more than 40. The helicopters have
32 (`police_chopper`), 37 (`heavy_chopper`) and 25 (`scout_chopper`).

| Type in `items/cars.yml` | Model | Color (`Color_Name`) | Displays | `Max_Speed` | `Max_Health` | `Max_Durability` | Fuel |
|---|---|---|---|---|---|---|---|
| `sports_car` | `sports_car` | red | 33 | 0.8 | 100 | 500 | none |
| `sports_car_black` | `sports_car` | black | 33 | 0.8 | 100 | 500 | none |
| `pickup_truck` | `pickup_truck` | blue | 40 | 0.5 | 200 | 800 | gasoline, 10600 |
| `sedan` | `sedan` | white | 37 | 0.65 | 130 | 600 | gasoline, 5600 |
| `van` | `van` | yellow | 36 | 0.55 | 170 | 700 | gasoline, 8000 |
| `police_cruiser` | `police_cruiser` | black and white | 39 | 0.9 | 150 | 650 | none |

## models.yml
Everything sits under the top key `Models`, then one key per model id. A model has a `Built` section (the parts) and may have
`Hitboxes`, `Zones` and `Seats`. Key names are capitalised with underscores.

```yaml
Models:
   sports_car:        # an excerpt of the shipped car
      Built:
         Body:
            Material: RED_CONCRETE
            Paint: Body
            Up: 0.625
            Width: 2.25
            Height: 0.5
            Length: 5.55
      Zones:
         Body:
            Up: 0.9375
            Width: 2.25
            Height: 1.125
            Length: 5.55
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
| `Paint` | A paint slot name: letters, digits and `_`. A car type can give every part of the slot another material (see [Colors](#colors)). | none |
| `Hidden` | `true` = the group starts hidden (a wreck look to swap in). Needs `Group`. | false |

With `Mirror: true`, a part's `Group` and a zone's name get `_Right` and `_Left`: `Front_Tyre` becomes `Front_Tyre_Right` and
`Front_Tyre_Left`. Two zones may not end up with the same name.

### Hitboxes, seats and zones
- **Hitbox** (`Hitboxes`): an invisible armor stand that a gun or a blow can hit. Keys `Right`, `Up`, `Forward` (the bottom
  centre of the stand), `Mirror`, and `Small` (a small stand). A hitbox with nothing under it uses all defaults.
- **Seat** (`Seats`): where a player sits on a placed model. Keys `Right`, `Up`, `Forward`, `Mirror`. No Gangland model uses seats: a car seats its driver in the minecart.
- **Zone** (`Zones`): a named box in the model's own axes, with no entity. A bullet is tested against zones, which is how a
  shot finds a car and which part of it was hit. Keys `Right`, `Up`, `Forward` (the centre), `Width`, `Height`, `Length`
  (default 1.0), `Mirror`. A zone also stops a bullet where it holds only air. Give a car with a high roof two zones, one
  for the lower body and one for the cabin, so a shot over the hood goes on.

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
`/glw reload models` reads `models.yml` again. Cars are redrawn within a second. A helicopter in flight keeps its look until it leaves; the next one uses the new model. It prints how many models are loaded, then one line
per problem. A file that does not parse is not loaded, and the old models stay in use.

## The police helicopter
The type of a helicopter names its model: `Cops.Chopper.Types.<id>.Model` in `copsncrooks/cops.yml`. `Type` is the type of
the first helicopter (shipped: `patrol`) and `Second_Type` of the second (`heavy`). The types are described in
[cops-n-crooks.md](./cops-n-crooks.md#police-chopper-copschopper).

`Cops.Chopper.Model` is the model of a helicopter without a type, and of a type without a `Model`. Left out, it is `police_chopper` while
`Cops.Chopper.Parts` are the three shipped parts. `Model: ""` keeps the Parts. An unknown id uses the Parts with one warning.
Below Minecraft 1.19.4 the Parts are always used. The rest of the helicopter is in [cops-n-crooks.md](./cops-n-crooks.md).

**The hit rule.** A helicopter has the `Health` of its type, counted in weapon damage; each shipped type sets its own (`patrol`
100, `heavy` 250, `scout` 60). `Cops.Chopper.Health` (100) applies to a file without types and to a type without the key. With Bartizan 0.6.3 a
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

**Room to fly.** The box that keeps a helicopter out of blocks covers its cabin. Rotors and tail may pass through blocks, as
before. The box is larger for `heavy_chopper` and smaller for `scout_chopper`; the sizes are in
[cops-n-crooks.md](./cops-n-crooks.md#police-chopper-copschopper). The size of a model of your own is not known to Gangland,
so it gets the box of `police_chopper`, 1.5 blocks to each side of its middle. If you make a shipped model larger in
`models.yml`, the box does not grow with it. A shot hits the box and the zones of the model.

## The cars
`Model` (for example `Model: sports_car`) in the car's entry in `items/cars.yml` draws the model on the minecart. A car with no `Model`, or an unknown id,
stays the plain minecart.
- **While somebody drives,** a player or an NPC, the model rides the minecart: its parts are passengers of the cart, so the
  driver sits in the car at any speed. When the driver gets out, the parts get off and stand where the car stands, and he
  is put on the ground beside it, or over it when neither side has room. If the server refuses the
  ride, the model follows the cart by position and tries again every second.
- **Clicking a car.** A parked car can be clicked anywhere on its drawn body, bumpers included. Invisible boxes over the body
  take the click for the car; they are there while the car is parked and gone while it is driven. A car on a trader's
  or a sign's display has none. A click on the body does what a click on the minecart does:

  | Click | What happens |
  |-------|--------------|
  | Right click, a car you may drive | You get in, with a weapon in your hand too. That click does not fire it. With a weapon in hand you do not get in while you hold the trigger after a shot, or while you stand inside the drawn body: those clicks stay with the weapon. |
  | Right click, a car you may not drive, no weapon | The refusal, or the hotwire with a lockpick in your hand. |
  | Right click, a car you may not drive, a weapon in your hand | No message. The weapon does what it does anywhere else: it fires, throws, sprays, charges or scopes. |
  | Right click while sneaking | You do not get in. A gun that fires on right click fires. |
  | Left click | A punch takes 1 durability. A sword or a tool takes its attack damage (without enchantments), less when you hit again too soon. A melee weapon takes its damage once per click. |
  | Sneak and left click, no weapon | The owner picks the car up. |

  The hotwire stops when the thief is more than `Hotwire.Max_Distance` (3.0 blocks, `gadget/gadget_settings.yml`) from the
  body of the car. A hotwire that was started from further away goes on until the thief steps back from there.
- **Zones.** With Bartizan 0.6.3 a bullet that meets one of the car's zones stops on the car and does its normal damage. A gun
  hit on a tyre zone damages that tyre instead, and costs no durability.
- **Shooting a tyre.** The first shot damages a tyre, the second one bursts it. A damaged tyre looks and drives as before; a
  burst one is gone and slows the car. Each tyre counts its own shots. A damaged tyre also goes flat by itself after a minute, on a parked car and on a driven one, with the burst sound. The minute starts again after a restart, and when the car is picked up and placed. Hits on the same tyre within 0.2 seconds, such as
  the pellets of a shotgun blast or one tap of an automatic gun, count as one shot. The other pellets and bullets damage the car. Police cars follow the same rules. The settings are in `gadget/gadget_settings.yml`, under
  `Gadgets.Car.Tyres`, and a file without them has these values:

  | Key | Shipped | What it is |
  |-----|---------|------------|
  | `Shots_To_Burst` | 2 | Shots at one tyre until it bursts. 1 = the first one bursts it, and a lower value is 1. |
  | `Shot_Gap_Ticks` | 4 | Hits on the same tyre within this many ticks of a shot that counted are still that shot (1 to 100). They damage the car instead of the tyre. It keeps an automatic gun from bursting a tyre with one tap. 1 = every bullet counts. |
  | `Leak_Seconds` | 60 | Seconds after which a tyre that was hit and holds goes flat by itself. 0 = never, it holds until the next shot. |
  | `Damaged_Sound` | `ENTITY_ZOMBIE_ATTACK_IRON_DOOR`, volume 0.6, pitch 0.7 | Played at a tyre that was hit and holds. |
  | `Burst_Sound` | `ENTITY_FIREWORK_ROCKET_LARGE_BLAST`, volume 1.5, pitch 1.2 | Played at a tyre that bursts. |

  A sound has `Sound` (a vanilla sound name), `Volume` and `Pitch`. An empty name is silent. A name the server does not know is
  silent too, with one console warning per load.
- **Tyres.** On a car model every part group whose name contains `Tyre` is a tyre: shown on a healthy car, hidden on a bare one.
  No other group of a car model, hidden or not, may carry that word.
- **Flat tyre.** `Vehicle.Flat_Tyre_Speed` is the speed multiplier after a tyre burst. Default 0.5, range 0.05 to 0.95. A car
  that is already slower stays slower.
- **Spike strips.** A spike strip bursts all tyres at once, damaged or not, with one `Burst_Sound` for the car. The car stays
  without tyres, and one whose tyres were all shot off already makes no sound.
- **Blasts.** With Bartizan 0.6.3 a rocket or grenade blast takes durability from a car in range, with the falloff and cover
  rules a player gets. A driver's own rocket or grenade damages their own car; their own bullets do not.
- **Driver.** The driver of a modelled car stays shootable.
- **Wrecked.** Every hit on the car takes durability, police gunfire included. At zero the car is destroyed, and the player
  who drove it is told so (`Car_Wrecked` in `gadget/gadget_messages.yml`). Debug line: `CAR_EVENT wrecked <player>
  car=<type>`.
- **Parked cars.** A parked car keeps its heading and its missing and damaged tyres over a restart (`hidden_parts` column of
  `parked_car`).
- **New tyres come from a garage only.** A flat tyre stays with the car when it is parked, picked up, placed again and over a
  restart, and so does a damaged one. The item keeps it on two tags (`car_tyre_multiplier`, `car_hidden_parts`) and says so in one lore line
  (`Car_Flat_Tyre_Line` in `gadget/gadget_messages.yml`, `""` turns it off). A car item with a flat tyre does not stack with
  one that has whole tyres. A damaged tyre is an entry with a colon and the shots it took, such as `Front_Tyre_Left:1`, in the
  same tag and column as the hidden parts. Such an item has no lore line of its own and does not stack with a whole car
  either. A new car (shop, sign, `/glw car give`) and an item from before 0.24.0 have whole tyres.
- **Debug lines.** `CAR_EVENT pickup <player> car=<type> tyres=<multiplier> hidden=<parts>` and `CAR_EVENT place` with the same
  values, both only for a car with a flat or damaged tyre; `CAR_EVENT tyre hit <cart uuid> tyre=<part> shots=<n> of=<n>` and
  `CAR_EVENT tyre burst <cart uuid> tyre=<part>` for a shot; `CAR_EVENT repair <cart uuid> car=<type> points=<n> durability=<n>` and
  `CAR_EVENT tyres <cart uuid> car=<type> fitted=<n>`.

### Colors
A car type in `items/cars.yml` can paint its model, so one model comes in several colors. Both keys are optional.

```yaml
sports_car_black:
   Material: MINECART
   Display_Name: "&8Black Sports Car"
   Model: sports_car
   Paint:
      Body: BLACK_CONCRETE
   Color_Name: black
```

- **`Paint`** maps a paint slot of the model to a material. The slots are the `Paint` names of the model's parts in
  `models.yml`. Every shipped car model has `Body` (every part in the body color), and `police_cruiser` also has
  `Doors`. A slot left out keeps the material in
  `models.yml`.
- **`Color_Name`** is a word for the color, such as `red`. The police say it before the car's `Display_Name` when they
  describe a suspect who drives it: `in a red Sports Car`. A type without it is `in a Sports Car`. See
  [cops-n-crooks.md](./cops-n-crooks.md#masks-outfits-and-disguises-0200-reworked-in-0215-difficulty-in-0216).
- A material that is not an item is one console warning with the car and the key, for example `Paint.Body`. A slot the
  model does not have is one warning per car type each time `cars.yml` or `models.yml` is loaded, within a second and
  also when no such car is in the world. The other slots still apply.
- Two car types ship on the model `sports_car`: `sports_car` (red, the model's own material) and `sports_car_black`.

**A color per car.** `Paint` and `Color_Name` are the factory color of a type. One car can have a paint and a color name of its
own on top of it.
- `/glw car give <name> <amount> <color>` gives a car in a color of the palette, for example
  `/glw car give sports_car 1 blue`. It paints the slot `Body`, or the model's first slot when it has no `Body`. A car type
  with no model, or a model with no paint slot, cannot be painted.
- **The palette** is `Garage.Palette` in `gadget/gadget_settings.yml`: an id, a `Name` (the word for the color), a `Material`
  and an optional `Price`. The sixteen concrete colors ship. A color whose `Material` is not an item is one console warning
  and is left out.
- The car keeps its color when it is placed, driven, parked, picked up and over a restart (columns `paint` and `color_name` of
  `parked_car`, tags `car_paint` and `car_color_name` on the item). The police say its own color name.
- The last lore line of a car item is its color: its own, or the `Color_Name` of its type. `Car_Color_Line` in
  `gadget/gadget_messages.yml` is the text; `""` turns it off. Two cars in different paint do not stack.
- A paint slot or a material that no longer exists is skipped without a warning, and the type's color shows there.
- Debug lines: `CAR_EVENT paint <cart uuid> car=<type> paint=<slot>=<MATERIAL> color=<name>` each time a car with its own
  paint is drawn or repainted, and `CAR_EVENT give <player> car=<type> amount=<n> paint=<slot>=<MATERIAL> color=<name>`.

## Garages

A garage is a marked area with a mechanic in it. He repaints a car, repairs it and fits new tyres, for money.

### For players
1. Drive into the garage and get out. The mechanic works on parked cars only.
2. Right click the mechanic. With no car of yours inside he says `Park your car inside the garage first.` With several you
   pick one from a list, which shows the color and the durability of each.
3. Click a service. Its price is on it. A grey entry has nothing to do.

| Service | What you get | Price | Key in `gadget/gadget_settings.yml` |
|---------|--------------|-------|-----|
| Repaint | Another color. Pick it from the palette; a model with more than one paint slot, such as the cruiser, asks for the part first. | 500 | `Garage.Repaint.Price`, a car type's `Repaint`, or the color's own `Price` |
| Repair | Full durability. The tyres stay as they are. | 2 for each missing point | `Garage.Repair.Price_Per_Point`, or a car type's `Repair_Per_Point` |
| New tyres | Every missing or damaged tyre replaced, full speed again. | 150 for each of them | `Garage.Tyres.Price`, or a car type's `Tyre` |

The prices above are the shared ones; a sports car pays more and a sedan less, as shipped (see below).

- Your cars are the ones you placed and those of your gang. `gangland.cars.bypass` opens every car. A police car is never
  served, and a car you hotwired is not yours.
- You pay from your balance, never more than the menu shows: when a car was hit while you looked at the menu, your click
  only shows the new price, and the next one pays it. With too little money nothing happens to the car. If the work fails,
  you get your money back.
- When the car was entered, picked up, destroyed or moved out in the meantime, the next click closes the menu, says so and
  costs nothing.
- The police say the new color. A repaint out of their sight counts as one changed piece of your description, the vehicle.
  It takes no stars off.
- A `car-sell` sign buys whole cars only. One with a flat or damaged tyre or missing durability has to go to a garage first.

### For admins
Only an admin makes a garage, with `/glw garage`:

1. Stand on one corner and use `/glw garage pos1`, then on the opposite corner and use `/glw garage pos2`. The corners are
   taken at your feet, in one world.
2. `/glw garage create <name>`. The name is one word, and no two garages have the same name, whatever the case. The area runs
   from one block below the lower corner to four blocks above the higher one, so two corners on a floor hold a car and a
   player.
3. Stand where the mechanic shall stand, face where he shall face, and use `/glw garage mechanic <name>`. Outside the area it
   is refused. The same command moves him.

`/glw garage list`, `/glw garage tp <name>` and `/glw garage remove <name>` do the rest. A car is in a garage when its minecart
is inside the area. Where two areas overlap, the mechanic of either garage serves a car in the shared part, and
`/glw garage open` takes the older garage.

- **The mechanic** is a Citizens NPC named by `Garage.Mechanic_Name` in `gadget/gadget_settings.yml`. He takes no damage, also
  with the cops-n-crooks module installed. He appears two seconds after a start or a reload.
- **`/glw garage open`** opens the same menu for a player who stands in a garage. With Citizens it needs
  `gangland.command.garage.open` (op by default) and no other permission.
- **Without Citizens** the garages and the mechanics' spots are kept, no mechanic appears, and the console says so once. They
  appear when Citizens is installed. Until then every player may use `/glw garage open`; the game does not suggest the
  command to a player without `gangland.command.garage`, so put it on a sign.
- **Prices.** 0 is free. A negative price, or one that is not a number, is one console warning per load, and the shared price
  is used (for a shared price, the shipped one). A car has no price in the shipped files (your `car-buy` signs set it), so
  set the garage's prices beside your signs.
- **Prices per car type.** `Garage.Cars.<id>`, with the id from `items/cars.yml`, may hold any of `Repaint`,
  `Repair_Per_Point` and `Tyre`. A value there replaces the shared price for that type; what is left out stays shared. A
  color's own `Price` still wins over the type's `Repaint`. An id that `items/cars.yml` does not have is one console warning
  per load.

  | Car type | Repaint | Repair, per point | Tyre |
  |----------|---------|-------------------|------|
  | `sports_car`, `sports_car_black` | 1000 | 4 | 300 |
  | `sedan` | 350 | 1.5 | 100 |
  | every other | 500 | 2 | 150 |

  So a sports car at half its 500 points costs 1000 to repair and four tyres cost 1200.
- **Turning a service off.** `Enable: false` under `Garage.Repaint`, `Garage.Repair` or `Garage.Tyres` takes it out of the
  menu. A menu that was open during the reload sells nothing of it. A file without these keys has all three on.
- A list shows at most 54 entries: colors past the 54th of a palette of your own are not offered.
- Debug lines: `CAR_EVENT garage corner`, `create`, `remove`, `mechanic`, `tp` and `open`, each with the player and the garage,
  `CAR_EVENT mechanic spawn`, `CAR_EVENT mechanic remove` and `CAR_EVENT garages loaded=<n>`. `open` also has `cars=<n>`, the
  player's cars inside. The money: `CAR_EVENT garage pay <player> garage=<name> car=<type> service=<repaint|repair|tyres>
  price=<n> balance=<n>` after the charge, `garage short` with the same values when the balance is too low, and `garage
  refund` when the work failed. `CAR_EVENT garage gone <player> garage=<name> cart=<uuid>` when the car or the garage was
  gone at the click.

## Limits to know
- Drawn models need Minecraft 1.19.4 or newer. On an older server the helicopter keeps its armor-stand body, cars stay plain
  minecarts that are clicked on the minecart itself, a garage sells no repaint, and `/glw car give` refuses a color.
- Bullets stop on car zones and helicopter hitboxes only with Bartizan 0.6.3 or newer.
- Models are not solid.
