# Migration to 0.24.0 "Models"
[← Back to Documentation Index](./README.md) · [0.24.0 changelog](./v0.24.0/CHANGELOG.md) · [Models guide](./features/models.md)

Upgrade from 0.23.2. Read section 1 before you start the server: this release needs a newer Keystone, and two module
jars are refused by an older Gangland.

## 1. Dependencies
- **Keystone 1.18.0.** Older Keystone stops Gangland at start. Put the Keystone jar in with the Gangland jar, in the
  same restart (see the checklist).
- **gangland-api 3.2.** The cops-n-crooks and gadget modules declare `Host_Api: 3.2`, so an older Gangland refuses those
  two 0.24.0 module jars. Replace the core jar and every module jar together. Do not mix 0.23.2 and 0.24.0 jars. The other
  modules keep `Host_Api: 3.0` and load on a 3.2 host.
- **Bartizan 0.6.3** is needed for bullets to stop on car zones and on the helicopter's hitboxes. With an older Bartizan,
  Gangland still loads, a shot on the helicopter takes the gun's base damage once per trigger pull, and tyres cannot be
  shot.
- **These three jars belong together:** Keystone 1.18.0, Bartizan 0.6.3 and Gangland 0.24.0, all from this round. Replace
  them in one restart, also when you already run an earlier test build with the same version numbers. An older Keystone
  1.18.0 build lacks what the cars use to ride and to be clicked. An older Bartizan 0.6.3 build lets the click boxes over
  a parked car stop bullets.
- **Citizens 2.0.41** or newer, unchanged. The gadget module now uses it for the garage mechanics, and it is optional there:
  without Citizens the module loads, no mechanic appears, and every player may open the menu with `/glw garage open`.
- **Minecraft 1.19.4 or newer** to see drawn models (they are item displays). On an older server the helicopter stays the
  armor-stand body and the cars stay plain minecarts.
- **No resource pack** is needed or shipped. The models are built from vanilla items. Keystone can draw a pack look,
  and this release does not use it.

## 2. New and changed files
- **`models.yml`** (new, in the plugin folder). It is copied on the first start. It holds the car models
  `sports_car`, `pickup_truck`, `sedan`, `van` and `police_cruiser`, and the helicopter models `police_chopper`,
  `heavy_chopper` and `scout_chopper`. See [models.md](./features/models.md) for the format. Edit it and run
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
- **`copsncrooks/cops.yml`**: helicopter types. The new keys `Type`, `Second_Type` and `Types` under `Cops.Chopper` give the
  first and the second helicopter their own model, health, speed and radio name. An existing server keeps its file, and
  without these keys both helicopters fly as before. To get the shipped types, add this to your `Cops.Chopper` block:

  ```yaml
  Cops:
     Chopper:
        Type: patrol
        Second_Type: heavy
        Types:
           patrol:
              Model: police_chopper
              Health: 100.0
              Callsign: "Air One"
           heavy:
              Model: heavy_chopper
              Health: 250.0
              Callsign: "Air Two"
              Speed: 9.0
              Beam_Radius: 32.0
           scout:
              Model: scout_chopper
              Health: 60.0
              Callsign: "Air Three"
              Speed: 16.0
              Orbit_Radius: 8.0
              Orbit_Seconds: 15.0
  ```

  A key left out of a type takes the value directly under `Cops.Chopper`, so your own `Health` there no longer counts for a
  type that sets its own. An unknown type id is one warning, and that helicopter uses the values directly under
  `Cops.Chopper`. A `models.yml` kept from a 0.24.0 test build may lack `heavy_chopper` and `scout_chopper`; that
  helicopter then flies the Parts, with one warning.
- **`copsncrooks/cop_radio_messages.yml`** (and `_es`): the four helicopter lines say `%callsign%` in place of `Air One`. An
  existing server keeps its file, so it goes on saying "Air One" for every helicopter type. If you use types, replace the
  four entries under `Lines`:

  ```yaml
  Lines:
     Chopper_Up:
        - "%callsign% on station over %place%."
     Chopper_Spotted:
        - "%callsign%: spotlight on the suspect near %place%!"
     Chopper_Lost:
        - "%callsign%: lost him under cover."
     Chopper_Down:
        - "%callsign% is going down! %callsign% is down!"
  ```

- **`copsncrooks/cop_radio_messages.yml`** (and `_es`): eight new entries under `Lines`, for a chase with a car and for an
  arrest. An existing server keeps its file and still hears all eight, with the English text built into the jar. That is so
  for a Spanish file you keep too. To translate or change them, copy them from the new file; to mute one, give it an empty list:

  ```yaml
  Lines:
     Vehicle_Pursuit:
        - "In pursuit of a %vehicle%, heading %direction%."
        - "He's running in a %vehicle%, heading %direction%!"
     Suspect_Bailed:
        - "He's out of the car, on foot!"
        - "He left the car, he's on foot now!"
     Roadblock_Set:
        - "Roadblock is up near %place%."
        - "We have the road closed near %place%."
     Spikes_Hit:
        - "Spikes got him, his tyres are gone!"
        - "He hit the spikes, he won't get far!"
     Pull_Over_Fled:
        - "He ran the stop, %vehicle%, heading %direction%."
        - "Driver failed to stop, %vehicle%, heading %direction%."
     Out_Of_Car:
        - "Out of the car, hands where I can see them!"
        - "Get out of the car, now!"
     Cuffing:
        - "Cuffing him, cover me."
        - "Putting the cuffs on, watch my back."
     # muted
     In_Custody: []
  ```

- **`copsncrooks/cops.yml`**: `Cops.Radio.Cooldown_Ticks` gains the same eight keys and `Cops.Radio.Priority` gains
  `Spikes_Hit`, `Out_Of_Car` and `In_Custody`. A file you keep needs no change: a missing cooldown uses the shipped number,
  and the three are priority lines whatever your list says.
- **`items/cars.yml`**: a car entry gains four optional keys. An existing server keeps its current file, so to draw the
  model on your sports car, add the line below to its entry:

  ```yaml
  sports_car:
     Model: sports_car
  ```

  `Model` is the id of a model in `models.yml`. Absent, or an unknown id, the car stays the plain minecart.
  `Vehicle.Flat_Tyre_Speed` is the speed multiplier after a tyre of the model burst. Default 0.5, range 0.05 to 0.95. A
  car that is already slower stays slower.

  `Paint` gives the model's paint slots other materials, and `Color_Name` is a word for the color. To get the shipped
  black sports car, copy its whole `sports_car_black` entry from the new file. The lines that make it black are:

  ```yaml
  sports_car_black:
     Model: sports_car
     Paint:
        Body: BLACK_CONCRETE
     Color_Name: black
  ```

  The slot `Body` is in the shipped `models.yml`. A `models.yml` kept from a 0.24.0 test build does not have it: the car
  stays red with one console warning. Delete that file to get the new one, or add `Paint: Body` to the red parts.

  The new file also gives `pickup_truck` a model and adds the types `sedan`, `van` and `police_cruiser`. To get them on a
  server that keeps its own `items/cars.yml`, copy the whole entries `sedan`, `van` and `police_cruiser` from the new file
  (it is inside the gadget module jar), and add these lines to your `pickup_truck`:

  ```yaml
  pickup_truck:
     Model: pickup_truck
     Paint:
        Body: BLUE_CONCRETE
     Color_Name: blue
  ```

  A `models.yml` kept from a 0.24.0 test build does not have the new models, and a car type whose model is missing stays
  the plain minecart. Delete that file to get the new one, or copy the new models into it.
- **`copsncrooks/cops.yml`**: the shipped `Cops.Police_Cars.Car_Type` is now `police_cruiser`. An existing server keeps its
  file, so its police keep driving the type named there (`sports_car` until you change it). To put them in the cruiser,
  copy the `police_cruiser` entry into `items/cars.yml` first, then set:

  ```yaml
  Cops:
     Police_Cars:
        Car_Type: police_cruiser
  ```

  A `Car_Type` that `items/cars.yml` does not have now falls back to `sports_car` with one console warning. Before, no
  police cars came. When `sports_car` is missing too, still none come.

  The cruiser's `Max_Speed` is 0.9, a little above the sports car's 0.8. If your `items/cars.yml` has a `police_cruiser`
  from a 0.24.0 test build, set it to 0.9 yourself. Police who keep driving `sports_car`, or a cruiser at 0.8, stay behind a
  sports car at full speed and never close in. The shipped `Bail_Distance` (10) needs no change for 0.9.
- **`gadget/gadget_settings.yml`** gains the block `Garage`: the mechanic's name, the prices of a garage and `Palette`, the
  colors a car can be painted in. A file you keep needs no change: without the block the values below and the sixteen concrete
  colors are used. To change them, copy the block from the new file (it is inside the gadget module jar); once `Palette` is
  there, only the colors in it exist. The keys, with one color:

  ```yaml
  Garage:
     Mechanic_Name: Mechanic
     Repaint:
        Enable: true
        Price: 500
     Repair:
        Enable: true
        Price_Per_Point: 2
     Tyres:
        Enable: true
        Price: 150
     Palette:
        light_blue:
           Name: light blue
           Material: LIGHT_BLUE_CONCRETE
  ```

  `Name` is the word the police say. A color can have a `Price` of its own, in place of `Repaint.Price`. `Price_Per_Point` is
  for one point of durability, `Tyres.Price` for one tyre. 0 is free. A negative price, or one that is not a number, is one
  console warning, and the value above is used. Your `car-buy` signs give a car its purchase price, so set these beside
  your signs.

  | New key under `Garage` | Default | What it does |
  |---|---|---|
  | `Repaint.Enable`, `Repair.Enable`, `Tyres.Enable` | `true` | `false` takes the service out of the menu. |
  | `Cars.<id>.Repaint` | unset: `Repaint.Price` | What a repaint of this car type costs. A color's own `Price` still wins. |
  | `Cars.<id>.Repair_Per_Point` | unset: `Repair.Price_Per_Point` | What one point of durability costs on this car type. |
  | `Cars.<id>.Tyre` | unset: `Tyres.Price` | What one tyre costs on this car type. |

  The new file sets `Cars` for `sports_car` and `sports_car_black` (1000, 4, 300) and for `sedan` (350, 1.5, 100), so a
  fresh install charges more for a sports car and less for a sedan than the shared prices. A file you keep gets none of
  these: add them by hand.
- **`gadget/gadget_settings.yml`** also gains `Gadgets.Car.Tyres`. A file without the block behaves as below, so tyres now
  take two shots with no file change, and a tyre that was hit once goes flat by itself after 60 seconds. `Leak_Seconds: 0` turns that off. `Shots_To_Burst: 1` bursts a tyre with the first shot, and an empty `Sound` is silent.

  ```yaml
  Gadgets:
     Car:
        Tyres:
           Shots_To_Burst: 2
           Shot_Gap_Ticks: 4
           Leak_Seconds: 60
           Damaged_Sound:
              Sound: ENTITY_ZOMBIE_ATTACK_IRON_DOOR
              Volume: 0.6
              Pitch: 0.7
           Burst_Sound:
              Sound: ENTITY_FIREWORK_ROCKET_LARGE_BLAST
              Volume: 1.5
              Pitch: 1.2
  ```

- **Police cars.** No new key. `Cops.Police_Cars.Free_Car_Seconds` (120) now also removes a police car a player took and
  left. A `copsncrooks/cops.yml` you keep has the old comment on it; only the comment is out of date.
- **Both module `module.yml` files** change `Host_Api` from 3.1 to 3.2. Nothing to do; it is inside the jars.

## 3. Database
All changes add to the schema and are made when the server starts. Nothing is dropped.
- **Parked cars** (table `parked_car`): a new nullable column `hidden_parts` holds the names of the hidden part groups,
  that is the missing tyres. A parked car with no value loads with all its tyres. Its heading (`yaw`) and its
  `tyre_multiplier` were already saved. Two more nullable columns, `paint` and `color_name`, hold the car's own paint and the
  word for its color. A car with no value keeps the color of its type.
- **Garages** (new table `garage`): one row per garage, with its area and the mechanic's spot. Garages are made with
  `/glw garage`; a server without one has an empty table.
- **Car items** are not in the database. An item gains up to four tags: `car_paint` and `car_color_name` on a car with a color
  of its own, `car_tyre_multiplier` and `car_hidden_parts` on one with a burst or damaged tyre. A damaged tyre is an
  entry such as `Front_Tyre_Left:1` in `car_hidden_parts` and in `parked_car.hidden_parts`; it needs no new column. An item from before 0.24.0 has none of them
  and is a car in its factory color with whole tyres.
- **No furniture table.** Furniture is a Keystone mechanism (`keystone-model` `FurnitureService`) that Gangland does not offer. A `furniture` table left by a 0.24.0 test build
  stays as it is: Gangland neither reads nor drops it.

## 4. Behaviour changes to read first
- **Helicopter hits.** With Bartizan 0.6.3 a shot is tested against the helicopter's hitboxes, so `Cops.Chopper.Gun_Range`
  no longer applies; the gun's own range decides. A hit takes away the damage of that bullet, not one point. Every bullet
  and every shotgun pellet that reaches the helicopter deals its own damage, the gun's distance drop included, as on a
  player. Arrows, melee and blasts take away their damage; one blast on several parts in one tick counts once, with its
  largest damage. A rocket's direct hit and its blast both count, as on a player hit directly. With an older Bartizan a
  shot takes the gun's base damage once per trigger pull, with no pellets and no distance drop.
- **Cars on the sports car model.** A bullet stops on the car's zones. The first gun hit on a tyre damages it, the second
  bursts it, which hides it and slows the car. On a car model every part group whose name contains `Tyre` is a tyre. A car that ran over a spike strip stays without
  tyres. The driver stays shootable. A parked car keeps its heading and its missing tyres over a restart.
- **Blasts and range on cars (Bartizan 0.6.3).** A rocket or grenade blast now takes durability from a car in range,
  with the falloff and cover rules a player gets; a direct rocket takes its hit plus its blast. A grenade no longer takes
  its full `Explosion_Damage` from every car in range. A driver's own rocket or grenade damages their own car; their own bullets do not. A gun with
  `Damage.Dropoff` takes less from a car at range; of the shipped weapons only the pistol has one (Bartizan 0.6.3
  `weapon/pistol.yml`), the others are unchanged. Check `Max_Health` and `Max_Durability` in `items/cars.yml`
  against your explosives.
- **Picking a car up gives no new tyres.** Up to 0.23 a car with flat tyres was whole again once it was picked up and placed.
  Now a burst or damaged tyre goes onto the item and comes back with the car; only a garage fits new tyres. A car item from before
  0.24.0 has no such tag and is placed with whole tyres. A car item with a flat tyre has a lore line and does not stack with
  one that has whole tyres. `gadget/gadget_messages.yml`: the shipped text of `Car_Tyres_Shredded` told players to pick the car
  up. A file you keep still says so: change it to `&cYour tyres are shredded! &7Only a garage fits new ones.`
- **Garages are the only way to get tyres and durability back.** Make one right after the upgrade, before players are back:
  `/glw garage pos1`, `pos2`, `create <name>`, `mechanic <name>`. The command is new in 0.24.0. See
  [models.md](./features/models.md#garages).
- **A `car-sell` sign takes whole cars only.** It used to pay the full price whatever the state of the car, which would be a
  cheap way round the garage. A car with a burst or damaged tyre or a missing point of durability is refused (`Car_Sell_Worn`), and
  beside one the whole car is taken. An ordinary `[SELL]` sign with `car:<type>` on it does not look at the state: replace
  it with a `car-sell` sign.
- **Every trade sign checks a confirmed sneak click like a click**, the ordinary `[SELL]` and `[BUY]` signs too. Before, the
  money moved first: selling paid a player who had nothing to sell, and buying with a full inventory charged him for
  nothing. The check is in Keystone 1.18.0. A server that stays on an older Gangland with Keystone 1.17 gets it from
  Keystone 1.17.2.
- **A strip with `Speed_Multiplier: 0`** (`copsncrooks/roadblocks.yml`) stops a car, and it now stays stopped over a restart.
  Before, a restart gave such a car whole tyres. A garage gets it going again.

- **The cops name your vehicle, and swapping cars is a change.** The suspect description says `in a red Sports Car`, `on a
  horse` or `in a vehicle` where it said `in a car` for all of them. For a disguise the vehicle is still one piece of five, but
  a car of another type or color now counts as another vehicle, and so does a horse in place of a car. The color word is
  `Color_Name` in `items/cars.yml`: a file you keep has none, so add it to your cars (`Color_Name: red` for `sports_car`), or the
  cops say `in a Sports Car`.

- **No horses for a driver.** While the suspect drives a car of the gadget module, no cop is put on a horse; police cars
  come instead. This needs no config change. Before, with `Cops.Mounted` and `Cops.Police_Cars` both on, nearly every new
  cop outdoors got a horse and a mounted cop never gets a car, so police cars hardly came. If you run with
  `Cops.Police_Cars.Enabled: false`, a driver now meets cops on foot only.

- **Police cars keep up.** A police car drives off as soon as it is sent, and stays on the suspect's trail while the cop at the
  wheel sees him within `Cops.Spawn.Visibility_Check_Distance` (48). Before, it was given up a few seconds after the start
  because the gap had passed `Alert_Range` (40). A smaller `Visibility_Check_Distance` in a file you keep shortens the chase.

- **A driver is pulled out before the cuffs.** Whoever is cuffed or jailed while seated in a car, on a horse or in any other
  vehicle is taken out first; a car stays parked where it stood. Before, a driver was cuffed in his seat, could drive on, and
  stayed at the arrest spot instead of going to jail. A cuffed or jailed player can no longer get into a car, nor can one
  a cop is cuffing. This needs no config change. Replace the gadget and the cops-n-crooks jar together: with an older gadget jar of a 0.24.0 test build the
  arrest of a driver fails.

- **Police cars do not stay behind.** When a chase ends, its police cars go within a second, a dead cop's car too, so it can
  no longer be stolen then. A police car a player took and left goes after `Free_Car_Seconds`.
- **Clicking cars (1.19.4+).** A parked car is clicked anywhere on its drawn body. With a weapon in hand you get into a car
  you may drive, and that click does not fire. At a car you may not drive the message is gone while you hold a weapon, and
  the weapon works as it does anywhere else. A driver who gets out stands beside the car.
- **Weapons against cars.** A melee weapon damages a car once per swing, so it may do less than before with the same config.
  A swing now fires `CarDamageEvent`. A gun fired by a right click at a parked car damages it.
- **Hotwiring** measures `Hotwire.Max_Distance` to the body of the car.

## 5. Commands and permissions
| Command | Permission | Does |
|---------|------------|------|
| `/glw reload models` | `gangland.command.reload` | Reloads `models.yml`. Cars are redrawn within a second; a helicopter in flight keeps its look until it leaves. |
| `/glw car give <name> <amount> <color>` | as before | The new optional `<color>` is an id of `Garage.Palette`, such as `blue`. |
| `/glw garage` | `gangland.command.garage` (op) | Shows the help. Each command below, `open` excepted, needs this one and its own. |
| `/glw garage pos1`, `/glw garage pos2` | `gangland.command.garage.pos1`, `.pos2` (op) | Sets a corner of a new garage at your feet. |
| `/glw garage create <name>` | `gangland.command.garage.create` (op) | Makes a garage between the two corners. |
| `/glw garage mechanic <name>` | `gangland.command.garage.mechanic` (op) | Puts or moves the mechanic to where you stand. He needs Citizens. |
| `/glw garage remove <name>` | `gangland.command.garage.remove` (op) | Removes the garage and its mechanic. |
| `/glw garage list` | `gangland.command.garage.list` (op) | Lists the garages. |
| `/glw garage tp <name>` | `gangland.command.garage.tp` (op) | Teleports you to a garage. |
| `/glw garage open` | `gangland.command.garage.open` (op); without Citizens none | Opens the menu of the garage you stand in. |

## 6. New message keys
The four `Chopper_*` lines of `copsncrooks/cop_radio_messages.yml` take the new placeholder `%callsign%`
(section 2). A file you keep says "Air One" for every helicopter type until you edit those lines. The
second helicopter's arrival is heard only when it has a callsign of its own, so without `Types` in `cops.yml` you hear one
arrival line. With `Types` and the old lines, "Air One on station" is said twice at wanted level 5.

The same file has eight new lines (section 2): `Vehicle_Pursuit`, `Suspect_Bailed`, `Roadblock_Set`, `Spikes_Hit`,
`Pull_Over_Fled`, `Out_Of_Car`, `Cuffing` and `In_Custody`. A file you keep has no entry for them, and players hear the
English text of section 2.

New keys. A file you keep that lacks one uses the English text below, so add them to translate or change them:

| File | Key | Text |
|------|-----|------|
| `copsncrooks/wanted_messages.yml` | `Suspect.In_Named_Car` | `in a %color% %car%` |
| `copsncrooks/wanted_messages.yml` | `Suspect.On_Horse` | `on a horse` |
| `copsncrooks/wanted_messages.yml` | `Suspect.In_Vehicle` | `in a vehicle` |
| `copsncrooks/wanted_messages.yml` | `Suspect.Named_Car` | `%color% %car%` (`%vehicle%` of the radio lines) |
| `copsncrooks/wanted_messages.yml` | `Suspect.Vehicle` | `vehicle` (`%vehicle%` when it is not a car of `items/cars.yml`) |
| `copsncrooks/wanted_messages.yml` | `Arrest.Taken_Out_Of_Car` | `&cYou are pulled out of your car.` (`""` turns it off) |
| `gadget/gadget_messages.yml` | `Car_Wrecked` | `&cYour car is wrecked.` (`""` turns it off; this file has no Spanish version) |
| `gadget/gadget_messages.yml` | `Car_Flat_Tyre_Line` | `&cFlat tyre` (lore line of a car item with a flat tyre; `""` turns it off) |
| `gadget/gadget_messages.yml` | `Car_Color_Line` | `&7Color: &f%color%` (last lore line of a car item; `""` turns it off) |
| `gadget/gadget_messages.yml` | `Car_Color_Unknown` | `&cThere is no car color '%color%'.` |
| `gadget/gadget_messages.yml` | `Car_Color_Not_Paintable` | `&cThe car '%name%' cannot be painted.` |
| `gadget/gadget_messages.yml` | `Car_Sell_Worn` | `&cThat car is damaged. A garage has to fix it before you can sell it.` |
| `gadget/gadget_messages.yml` | `Garage_Park_Inside` | `&cPark your car inside the garage first.` |
| `gadget/gadget_messages.yml` | `Garage_Not_Inside` | `&cStand inside a garage first.` |
| `gadget/gadget_messages.yml` | `Garage_Car_Gone` | `&cThat car is no longer parked in this garage.` |
| `gadget/gadget_messages.yml` | `Garage_Work_Failed` | `&cThe mechanic could not do that. You do not pay for it.` |
| `gadget/gadget_messages.yml` | `Garage_Menu_Pick_Car`, `Garage_Menu_Services`, `Garage_Menu_Pick_Part`, `Garage_Menu_Pick_Color`, `Garage_Menu_Repaint`, `Garage_Menu_Repair`, `Garage_Menu_Tyres`, `Garage_Menu_Price`, `Garage_Menu_Price_From`, `Garage_Menu_Durability`, `Garage_Menu_Missing_Tyres`, `Garage_Menu_Nothing_To_Do` | The titles, entries and lore lines of the garage menu; see the shipped file. |
| `gadget/gadget_messages.yml` | `Garage_Corner_Set`, `Garage_Corners_Missing`, `Garage_Corners_Two_Worlds`, `Garage_Name_Taken`, `Garage_Created`, `Garage_Unknown`, `Garage_Removed`, `Garage_Mechanic_Outside`, `Garage_Mechanic_Placed`, `Garage_Mechanic_No_Citizens`, `Garage_List_Entry`, `Garage_List_No_Mechanic`, `Garage_List_Empty`, `Garage_Teleported`, `Garage_World_Missing` | The answers of `/glw garage`, for admins; see the shipped file. |

The gadget module's texts are English only, the garage menu included. What you paid and a short balance are told in the
server's language, with the messages the trade signs use. The color words of `Garage.Palette` are not translated either: on a server in
another language, set each `Name` yourself.

The Spanish texts are in the shipped `copsncrooks/wanted_messages_es.yml`: `en un %car% %color%`, `a caballo`, `en un
vehículo`, `%car% %color%`, `vehículo` and `&cTe sacan a la fuerza de tu auto.` `Suspect.In_Car` stays and is said only without the gadget module.

Changed text: `Car_Tyres_Shredded` in `gadget/gadget_messages.yml` names the garage (section 4). `Disguise.Lost` ends `%changes% of head, chest, legs, boots, vehicle must differ.` in place of `on foot / in a car`.
A file you keep has the old words, which still work.

## 7. Checklist
1. Stop the server. Replace Keystone, the core jar and every module jar together, before the next start. The Gangland jar and
   the Keystone 1.18.0 jar go in together in one restart: the gadget module's `CarModels` calls Keystone's
   `ModelInstance.rayHit` with a zone filter, `ModelInstance.paint`, `ride`, `leave` and `clickable`, and
   `ModelService.paintSlots`, and an earlier 1.18.0 test build lacks them. Use a Keystone 1.18.0 jar built from commit
   360b2ce or later.
2. Update Bartizan to 0.6.3 in the same restart, if you use it. Use this round's build (commit 4ef3542 or later).
3. If you keep your own `items/cars.yml`: add `Model: sports_car` to the sports car and the `pickup_truck` lines of section 2,
   copy the entries `sports_car_black`, `sedan`, `van` and `police_cruiser`, then set `Car_Type: police_cruiser` in your
   `copsncrooks/cops.yml`.
4. Replace `Hit_Points` with `Health` under `Cops.Chopper` in `copsncrooks/cops.yml` if you keep your own copy.
5. For the helicopter types: add `Type`, `Second_Type` and `Types` to `Cops.Chopper`, and put `%callsign%` in the four
   `Chopper_*` lines of your own `copsncrooks/cop_radio_messages.yml` (section 2).
6. If you keep your own `copsncrooks/cop_radio_messages.yml` and your players do not read English, copy the eight new lines of
   section 2 into it, and `Suspect.Named_Car` and `Suspect.Vehicle` into your `copsncrooks/wanted_messages.yml`.
7. Start the server. Check the console for `models.yml` lines, or run `/glw reload models`.
8. Make a garage, so that players can get tyres and durability back (section 4).
9. If you keep your own `gadget/gadget_settings.yml`, add the `Garage.Cars` prices you want. If your
   `gadget/gadget_messages.yml` comes from an earlier 0.24.0 test build, set `Garage_Menu_Missing_Tyres` to
   `&7Tyres to replace: &f%amount%`: the number now includes damaged tyres.
