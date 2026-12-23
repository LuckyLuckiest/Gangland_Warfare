# Gadget System

## Overview

The gadget system lives in the `gangland-features/gangland-gadget` module (`org.luckyraven.gangland.gadget`) and
provides three major subsystems:

| Subsystem   | Classes | Purpose                                       |
|-------------|---------|-----------------------------------------------|
| **Car**     | 15      | Drivable vehicles with WASD physics           |
| **Jetpack** | 5       | Velocity-based flight with thrust ramp        |
| **Fuel**    | 1       | Shared fuel registry and consumption API      |
| **Other**   | 17      | Listeners (10), config, wearable addon, enums |

**Total: 38 classes** across 3 packages.

### Module Dependencies

```
gangland-gadget
    depends on ──> gangland-item      (Fuel data model; Wearable moved to gangland-weapon in 0.8.4)
    Depends: weapon (module.yml, runtime module dependency since 0.8.4 -- WeaponService, projectile damage lookup,
                      resolved through Keystone's ModuleLoader, not a compile-time edge)
    depends on ──> gangland-core      (ItemBuilder, ActionBarManager, ParticleUtil)
    depends on ──> plugin-common      (custom logging)
    depends on ──> plugin-persistence (IRepository for ParkedCar)
```

---

## Car System (15 classes)

The car system lets players place, drive, park, pick up, damage, refuel, and destroy vehicles in the
world. Cars are backed by Minecart entities with custom velocity-based movement (no rails required).

### Architecture Diagram

```
                  ╭──────────────────╮
                  │    CarAddon      │  Reads cars.yml, builds Car objects
                  │  (config loader) │
                  ╰────────┬─────────╯
                           │
                           v
                  ╭──────────────────╮
                  │   CarManager     │  Registry: carId ─> Car
                  ╰────────┬─────────╯
                           │
                           v
╭─────────────╮   ╭──────────────────╮   ╭───────────────────╮
│ CarInteract │──>│   CarService     │──>│ VehicleRegistry   │
│  Listener   │   │ (lifecycle API)  │   │ (active sessions) │
╰─────────────╯   ╰────────┬─────────╯   ╰───────────────────╯
                           │
              ╭────────────┼─────────────────╮
              │            │                 │
              v            v                 v
     ╭────────────────╮ ╭──────────────╮ ╭───────────────────╮
     │ MinecartVehicle│ │VehicleSession│ │VehicleMovementTask│
     │ (entity wrap)  │ │              │ │ (tick handler)    │
     ╰────────────────╯ ╰──────────────╯ ╰───────────────────╯
              │                              ^
              v                              │
     ╭──────────────────╮    ╭───────────────────────────╮
     │  ParkedVehicle   │    │ VehicleInputInterceptor   │
     │  (in-world idle) │    │ (Netty packet capture)    │
     ╰──────────────────╯    ╰───────────────────────────╯
              │
              v
     ╭──────────────────╮
     │   ParkedCar      │  DB record (IRepository)
     ╰──────────────────╯
```

### Car (data model)

**File:** `car.gadget.org.luckyraven.gangland.Car`

Immutable `@Builder` value object holding a car type's configuration. Built by `CarAddon` from
`cars.yml`.

| Field             | Type     | Description                                         |
|-------------------|----------|-----------------------------------------------------|
| `carId`           | String   | Unique config key (e.g. `"sports_car"`)             |
| `displayName`     | String   | Colored display name for items and HUD              |
| `itemMaterial`    | Material | Bukkit material for the inventory item              |
| `customModelData` | int      | Custom model data for resource packs                |
| `lore`            | List     | Item lore lines                                     |
| `permission`      | String   | Required permission node (nullable)                 |
| `model`           | String   | Model id from `models.yml` (nullable = plain minecart) |
| `paint`           | Map      | Material by paint slot of the model; empty = the model's own |
| `colorName`       | String   | Word for the car's color, such as `red` (nullable)  |
| `maxSpeed`        | double   | Maximum forward speed (blocks/tick; x 20 = blocks per second) |
| `acceleration`    | double   | Speed gain per tick when W is held                  |
| `deceleration`    | double   | Speed loss per tick when coasting                   |
| `turnSpeed`       | double   | Yaw degrees per tick when A/D is held               |
| `maxHealth`       | double   | Maximum health (unused directly; see maxDurability) |
| `fuelEnabled`     | boolean  | Whether fuel consumption is active                  |
| `fuelKey`         | String   | Reference to a registered Fuel definition           |
| `maxFuel`         | int      | Maximum fuel capacity (ticks)                       |
| `maxDurability`   | int      | Maximum durability (hit points)                     |

**Static helpers:**

- `Car.isCarItem(ItemStack)` -- checks for the `car` NBT tag
- `Car.getCarId(ItemStack)` -- extracts the car config key from an item
- `Car.buildItem()` -- creates an ItemStack with all identifying NBT tags

### CarKey (NBT tags)

```java
public enum CarKey {
	CAR_ID("car"),
	CAR_OWNER("car_owner"),
	CAR_DURABILITY("car_durability"),
	CAR_MAX_DURABILITY("car_max_durability"),
	CAR_EXHAUST_SIDE("car_exhaust_side"),
	CAR_PAINT("car_paint"),            // only on a car with its own paint
	CAR_COLOR_NAME("car_color_name"),
	CAR_TYRE_MULTIPLIER("car_tyre_multiplier"), // only on a car with a burst tyre, as text
	CAR_HIDDEN_PARTS("car_hidden_parts");
}
```

### CarPaint (a color per car, 0.24.0)

`CarPaint(String slots, String colorName)` is one car's own paint over its type's `Paint` and `Color_Name`: the stored text
(`Body=BLUE_CONCRETE,Doors=WHITE_CONCRETE`) and the word for the color. It is immutable and `CarPaint.NONE` is the factory
paint, so every place that carries a car's state copies the reference: `ParkedCar`, `ParkedVehicle`, `VehicleSession`
(`getPaint`/`setPaint`), `Car.buildItem(player, paint)` and `CarPaint.of(item)`. Unlike the hidden parts it does not depend on
flat tyres. `with(slot, material, name)` paints one slot over; the color name is the one of `Body` when that slot is painted,
else of the first painted slot. An entry whose material does not exist stays in the text and is skipped when the car is
drawn. `Car.colorNameOf(paint)` is the car's own name, else the type's.

- `CarModels.paintSlots(car)` lists the slots of a type's model; empty = it cannot be painted.
- `CarModels.repaint(cart, slot, material, colorName)` paints a parked or driven car: the drawn model at once, the car's state,
  and its row. False when the cart is no car or its model lacks the slot.
- `CarService.setPaint(cart, paint)` changes the state and saves the row, and draws nothing.
- `GadgetPhysicsConfig.getGaragePalette()` is `Garage.Palette` as `PaletteColor(id, name, material, price)` by id.

### CarTyres (a flat tyre on the car item, 0.24.0)

`CarTyres(double multiplier, String hidden)` is the tyre state a car takes along on its item. `CarTyres.WHOLE` writes no tag.
The hidden-parts text also holds the damaged tyres, as `Front_Tyre_Left:1` (tyre, colon, shots taken). A car with only
damaged tyres has that tag and no multiplier tag.
`pickupCar`, `VehicleSession.buildReturnItem` and `CarItemRefresher` pass it to `Car.buildItem(player, paint, tyres)`;
`CarInteractListener` reads it with `CarTyres.of(item)` for `placeCar`. The hidden parts are sorted, so the same tyres make the
same item. Of a parked car the record's tyre state is right (a shot writes only there); the `ParkedVehicle`'s own is for a
transient car.

### Garages (0.24.0)

Package `gadget.car.garage`; the table is `garage`.

- `Garage(id, name, world, box, mechanic)` is a record and never changes in place, because its row is written off the main
  thread. `garage.contains(location)` answers for a car's minecart and for a player.
- `GarageRegistry` holds them and saves every change at once: `create`, `placeMechanic`, `remove`, `get(name)` (any case),
  `get(id)`, `at(location)` (the garage a location is in, or null) and `all()`. `create` adds the headroom: one block below
  the lower corner, four above the higher one.
- `GarageMechanics` keeps one NPC per garage with a spot, from 40 ticks after a start or a reload to the next reload or the
  shutdown. `MechanicNpc` is the only class of the two that names a Citizens type; Citizens is optional (`provided` scope, no
  `Plugins` entry), and `GadgetCitizensSafetyTest` checks that no scanned class needs it.
- The NPC carries `GanglandNpcMetadata.MECHANIC_ID` (gangland-api) with the garage's id. The two unprotect listeners of
  cops-n-crooks leave an NPC with that key protected, as they do a trader and a banker.
- `MechanicListener` turns a right click into `GarageMenu.open(player, garage)`. It also makes each body invulnerable, because
  Citizens gives the mechanic a new one whenever his chunk is loaded.
- `GarageCommand` is `/glw garage`. Each sub-command needs `gangland.command.garage` and `gangland.command.garage.<sub>`.
  `open` needs only its own node, and none without Citizens: `runExecute` handles it before the check of the root node.
- `GarageMenu` builds each screen as a new `ChestMenu` on the shared `InventoryService`: the car picker, the services, the
  part picker, the palette. A click never trusts what the screen shows. `usable` looks again whether the garage still exists and the car is parked, in
  the garage, not transient and open to the player by `CarAccessPolicy.canUse`; the price is worked out again, null when there
  is nothing to do, and a price above the shown one only redraws the menu; then the money is taken, then the work is
  done. Work that returns false or throws is paid back. The
  second of two fast clicks finds nothing to do and costs nothing.

### CarManager

**File:** `car.gadget.org.luckyraven.gangland.CarManager`

Simple `Map<String, Car>` registry. Subclassed by `CarAddon` which loads from YAML.

| Method               | Description                      |
|----------------------|----------------------------------|
| `register(key, car)` | Adds a car to the registry       |
| `getCar(key)`        | Case-insensitive lookup          |
| `getCars()`          | Unmodifiable map of all cars     |
| `clear()`            | Removes all entries (for reload) |

### CarAddon (config loader)

**File:** `config.car.gadget.org.luckyraven.gangland.CarAddon`

Extends `CarManager`. Reads `cars.yml` via `FileManager` and constructs `Car` objects.

The shipped car types and their models are listed in [models.md](../features/models.md#the-car-types).

**YAML structure:**

```yaml
sports_car:
   Material: "MINECART"
   Display_Name: "&6Sports Car"
   Custom_Model_Data: 100
   Model: sports_car          # optional id from models.yml, drawn on the minecart (1.19.4+)
   Paint:                     # optional: paint slot of the model -> material
      Body: BLACK_CONCRETE
   Color_Name: black          # optional word for the color
   Permission: "gangland.car.sports"
   Drop_On_Death: false
   Droppable: true
   Lore:
      - "&7A fast sports car"
   Vehicle:
      Max_Speed: 0.8          # blocks/tick (16 blocks per second)
      Acceleration: 0.04      # blocks/tick^2
      Deceleration: 0.02      # blocks/tick^2
      Turn_Speed: 4.0          # degrees/tick
      Max_Health: 100.0
      Flat_Tyre_Speed: 0.5    # speed multiplier after a tyre of the model is shot (0.05 to 0.95)
   Fuel:
      Enabled: true
      Fuel_Key: "gasoline"
      Max_Fuel: 6000
   Repair:
      Max_Durability: 500
```

### CarService (core lifecycle API)

**File:** `car.gadget.org.luckyraven.gangland.CarService` ── 659 lines

The central API for the car system. Manages the full vehicle lifecycle:

```
Item in inventory ──> placeCar() ──> Parked in world ──> mountCar() ──> Active session
                                          ^                                  │
                                          │                                  │
                                   parkCar() <────────── dismount (shift) ───╯
                                          │
                                   pickupCar() ──> Item back in inventory
                                          │
                                   destroyCar() ──> Entity removed
```

#### Lifecycle Methods

| Method         | Signature                                                                              | Description                                                                                                                                                                                                                                                                         |
|----------------|----------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **placeCar**   | `(Player, String carId, Location, int fuel, int maxFuel, int durability, ExhaustSide, CarPaint, CarTyres)` | Spawns a Minecart entity at the location. Writes PDC tags. Creates a `ParkedVehicle` in memory and a `ParkedCar` DB record. Returns `true` on success.                                                                                                                              |
| **mountCar**   | `(Player, UUID entityUUID)`                                                            | Moves vehicle from parked to active. Creates a `VehicleSession`, registers in `VehicleRegistry`, injects `VehicleInputInterceptor` into the player's Netty pipeline, and starts `VehicleMovementTask`. Handles entity re-spawn if the Minecart died between reload and interaction. |
| **parkCar**    | `(UUID entityUUID)`                                                                    | Ends an active session. Cancels the movement task, removes the Netty handler, saves fuel/durability to PDC and DB, and returns the vehicle to the parked registry.                                                                                                                  |
| **pickupCar**  | `(Player, UUID entityUUID)`                                                            | Removes a parked vehicle from the world and returns the car item (with saved fuel, durability, exhaust side, paint and tyre state) to the player's inventory. Deletes the DB record.                                                                                                                      |
| **destroyCar** | `(UUID entityUUID, boolean returnItem)`                                                | Destroys an active or parked vehicle. Optionally returns the item to the driver. Handles cleanup of task, Netty handler, registry, entity, and DB record.                                                                                                                           |
| **destroyAll** | `()`                                                                                   | Shutdown hook. Converts all active sessions to parked entries (preserving location and stats for the next server start), then despawns all entities.                                                                                                                                |

#### Persistence Methods

| Method                    | Description                                                                                                                                                        |
|---------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **reloadParkedVehicles**  | Called on plugin enable. Loads all `ParkedCar` records from the DB, force-loads chunks, reclaims surviving Minecart entities (crash recovery), or spawns new ones. |
| **refreshCarDefinitions** | Called after `/glw reload`. Updates the `Car` reference in all parked vehicles and active sessions to reflect config changes.                                      |

#### Fuel and Damage Methods

| Method                         | Description                                                                 |
|--------------------------------|-----------------------------------------------------------------------------|
| **refuelParkedCar(UUID, int)** | Adds fuel to a parked vehicle, capped at max. Updates memory and DB.        |
| **damageParkedCar(UUID, int)** | Applies damage to a parked vehicle. Destroys it if durability reaches zero. |
| **missingDurability(UUID)**    | Points a parked car lacks to its type's maximum; 0 = none or not parked.    |
| **repair(UUID)**               | Maximum durability for a parked car; saves the row. False = nothing to do.  |
| **missingTyres(UUID)**         | Tyres a garage has to replace on a parked car: the burst and the damaged ones, or all of the drawn model after a spike strip (4 with no drawn model). |
| **fitTyres(UUID)**             | New tyres for a parked car; saves the row. The only way a flat or damaged tyre gets whole. False = nothing to do. |

#### PDC (PersistentDataContainer) Keys

Stored on the Minecart entity for crash recovery:

| NamespacedKey      | Type    | Purpose                          |
|--------------------|---------|----------------------------------|
| `car_id`           | STRING  | Config key                       |
| `car_fuel`         | INTEGER | Current fuel level               |
| `car_fuel_max`     | INTEGER | Maximum fuel capacity            |
| `car_durability`   | INTEGER | Current durability               |
| `car_placer`       | STRING  | UUID of the player who placed it |
| `car_exhaust_side` | STRING  | LEFT, RIGHT, or BOTH             |
| `car_db_id`        | STRING  | Stable DB primary key            |
| `car_flat`         | DOUBLE  | Speed multiplier of a flat car   |

### VehicleEntity (interface)

**File:** `entity.vehicle.car.gadget.org.luckyraven.gangland.VehicleEntity`

Abstraction over the underlying Bukkit entity used to represent a drivable car.

```java
public interface VehicleEntity {
	void spawn(Location location);

	void mount(Player player);

	void despawn();

	void updateMovement(double speed, float yaw);

	void setFacing(float yaw);

	boolean isAlive();

	Location getLocation();

	Entity getBukkitEntity();

	UUID getEntityUUID();

	default void wobble(JavaPlugin plugin) { }
}
```

### MinecartVehicle (entity wrapper)

**File:** `entity.vehicle.car.gadget.org.luckyraven.gangland.MinecartVehicle`

Implements `VehicleEntity` using a `Minecart` as the host entity. Key behaviors:

- **Spawn:** `world.spawn(location, Minecart.class)` with `maxSpeed=10.0` (high ceiling so manually
  applied velocity is never internally capped) and `slowWhenEmpty=false`.
- **Movement:** Converts speed + yaw to a direction vector and calls `minecart.setVelocity()` every
  tick. While driven, the cart's derailed velocity modifier is set to 1 on X and Z (the Y factor is kept),
  so the server's ground drag does not halve the speed. `release()` restores the saved modifier on every
  session end, so a parked or ejected car comes to rest.
- **Wobble:** Plays a brief side-to-side shake animation on damage using alternating perpendicular
  velocity impulses over 12 ticks with decaying amplitude.
- **Two constructors:** one for spawning fresh, one for wrapping an existing Minecart (used when
  reclaiming survivors after a crash).

**Movement math:**

```java
double radians = Math.toRadians(yaw);
double dx = -Math.sin(radians) * speed;
double dz = Math.cos(radians) * speed;
minecart.

setVelocity(new Vector(dx, minecart.getVelocity().

getY(),dz));
```

Negative speed naturally produces reverse movement along the same yaw axis. The Y component is
preserved from the entity's current velocity so gravity still works.

### VehicleSession (driver state)

**File:** `vehicle.car.gadget.org.luckyraven.gangland.VehicleSession` ── 151 lines

Represents an active driving session. Created when a player mounts a car, destroyed on park/destroy.

**State tracked:**

| Field               | Type                | Description                                |
|---------------------|---------------------|--------------------------------------------|
| `entity`            | VehicleEntity       | The underlying Minecart wrapper            |
| `car`               | Car                 | Config definition (mutable for hot-reload) |
| `driver`            | Player              | The player driving the car                 |
| `driverUUID`        | UUID                | Cached for use after disconnection         |
| `currentDurability` | int                 | Health remaining                           |
| `currentFuel`       | int                 | Fuel remaining                             |
| `maxFuel`           | int                 | Maximum fuel capacity                      |
| `exhaustSide`       | ExhaustSide         | LEFT, RIGHT, or BOTH (random if not set)   |
| `healthBar`         | BossBar             | Red boss bar showing durability            |
| `task`              | VehicleMovementTask | The tick handler                           |
| `inputForward`      | volatile boolean    | W key state (from Netty thread)            |
| `inputBackward`     | volatile boolean    | S key state                                |
| `inputLeft`         | volatile boolean    | A key state                                |
| `inputRight`        | volatile boolean    | D key state                                |

**Display:**

- **Health:** Red `BossBar` showing `"[heart] CarName -- current/max"` durability, updated every tick.
- **Fuel:** Action bar rendered by `FuelBar.render()`, sent via `ActionBarManager.sendBackground()`.

**Key methods:**

- `damage(int)` -- reduces durability (floor at 0)
- `consumeFuel(int)` -- reduces fuel (floor at 0)
- `addFuel(int)` -- increases fuel (cap at maxFuel)
- `isDestroyed()` -- `currentDurability <= 0`
- `hasFuel()` -- `currentFuel > 0`
- `setInput(fwd, bwd, left, right)` -- called from Netty IO thread
- `buildReturnItem()` -- creates car ItemStack with current durability/fuel/exhaust NBT

### VehicleMovementTask (tick-based physics)

**File:** `vehicle.car.gadget.org.luckyraven.gangland.VehicleMovementTask` ── 195 lines

Extends `BukkitRunnable`, scheduled at `runTaskTimer(plugin, 1L, 1L)` (every tick = 50ms).

#### Physics Diagram

```
                        ╭───────────────────╮
                        │  checkGuards()    │  Entity dead? ─> destroyCar
                        │                   │  Driver offline? ─> parkCar
                        ╰─────────┬─────────╯
                                  │
                        ╭─────────v─────────╮
                        │ Read WASD input   │  From volatile session fields
                        ╰─────────┬─────────╯
                                  │
                    ╭─────────────┼──────────────╮
                    │             │              │
               W && S held   Has fuel?      No fuel
                    │             │              │
               tickBurnout  updateSteering  coastToStop
                    │        updateSpeed         │
                    │             │              │
                    ╰──────┬──────╯──────────────╯
                           │
                  ╭────────v────────╮
                  │  finalizeTick   │  Apply velocity, exhaust particles,
                  │                 │  consume fuel, refresh HUD
                  ╰─────────────────╯
```

#### Steering Logic

```
IF W pressed AND speed ~= 0:
    currentYaw = player's look direction (snap to face direction)
ELSE IF speed > 0 AND (A or D held):
    A -> currentYaw -= turnSpeed
    D -> currentYaw += turnSpeed
ELSE:
    heading preserved (coasting)
```

#### Speed Update Logic

```
IF W (forward):
    speed = min(maxSpeed, speed + acceleration)

IF S (backward):
    IF speed > 0:
        speed = decelerate(speed, deceleration * hardBrakeMultiplier)   // BRAKE first
    ELSE:
        speed = max(-maxSpeed * reverseSpeedRatio, speed - acceleration) // then REVERSE

IF nothing held:
    speed = decelerate(speed, deceleration)                              // coast to stop
```

#### Burnout (W + S simultaneously)

When both forward and backward are held:

1. Speed decelerates at `deceleration * hardBrakeMultiplier` (hard brake).
2. A/D still rotates the heading (drift spin).
3. Tire-smoke particles spawn at the vehicle location.
4. An explosion sound plays at low volume (0.3f) and high pitch (1.5f).
5. Fuel is consumed normally.

#### Deceleration Helper

```java
private double decelerate(double speed, double amount) {
	if (speed > 0) return Math.max(0, speed - amount);
	if (speed < 0) return Math.min(0, speed + amount);
	return 0;
}
```

Moves speed toward zero without overshooting.

### VehicleInputInterceptor (packet-level input)

**File:** `packet.vehicle.car.gadget.org.luckyraven.gangland.VehicleInputInterceptor` -- 157 lines

A Netty `ChannelInboundHandlerAdapter` injected into the player's pipeline at the
`"packet_handler"` position under the name `"gangland_vehicle_input"`.

**Purpose:** Intercepts `ServerboundPlayerInputPacket` on the Netty IO thread and writes WASD state
into the `VehicleSession`'s volatile fields. The main-thread `VehicleMovementTask` reads those
fields each tick.

**Thread safety:** All session input fields are `volatile`. Writes happen on the Netty IO thread;
reads happen on the main server thread.

**NMS version support via reflection:**

| Version    | API                                                                                            |
|------------|------------------------------------------------------------------------------------------------|
| 1.21.2+    | `packet.input()` returns an `Input` record with `forward()`, `backward()`, `left()`, `right()` |
| Pre-1.21.2 | Float accessors `xxa()` and `zza()` on the packet directly                                     |

**Pipeline lifecycle:**

- **Inject:** On `mountCar()` --
  `channel.pipeline().addBefore("packet_handler", HANDLER_NAME, new VehicleInputInterceptor(session))`
- **Remove:** On `parkCar()` / `destroyCar()` -- `channel.pipeline().remove(HANDLER_NAME)`

**Channel retrieval:** Uses reflection to walk `CraftPlayer -> ServerPlayer.connection -> Connection.channel`.

### VehicleRegistry

**File:** `vehicle.car.gadget.org.luckyraven.gangland.VehicleRegistry`

Dual-index `ConcurrentHashMap` registry tracking all active sessions:

| Index            | Key         | Value          |
|------------------|-------------|----------------|
| `byEntity`       | Entity UUID | VehicleSession |
| `playerToEntity` | Player UUID | Entity UUID    |

| Method                   | Description                        |
|--------------------------|------------------------------------|
| `register(session)`      | Adds to both indexes               |
| `unregister(entityUUID)` | Removes from both                  |
| `getByEntity(UUID)`      | Lookup by Minecart UUID            |
| `getByPlayer(UUID)`      | Lookup by driver UUID              |
| `isPlayerDriving(UUID)`  | Check if a player is in any car    |
| `getAllSessions()`       | All active sessions (for shutdown) |
| `clear()`                | Remove all entries                 |

### ParkedVehicle (in-world idle state)

**File:** `vehicle.car.gadget.org.luckyraven.gangland.ParkedVehicle`

In-memory representation of a placed-but-not-driven car. Holds a reference to the live
`VehicleEntity` plus serializable state (fuel, durability, placer UUID, exhaust side).

| Method          | Description                     |
|-----------------|---------------------------------|
| `damage(int)`   | Reduces durability (floor at 0) |
| `addFuel(int)`  | Increases fuel                  |
| `isDestroyed()` | `durability <= 0`               |

### ParkedCar (database record)

**File:** `car.gadget.org.luckyraven.gangland.ParkedCar`

Pure data record persisted via `IRepository<ParkedCar>`. Contains only serializable fields -- no
live entity references.

| Field         | Type        | Description                  |
|---------------|-------------|------------------------------|
| `dbId`        | String      | Stable UUID primary key      |
| `carId`       | String      | Config key                   |
| `world`       | String      | World name                   |
| `x/y/z`       | double      | Coordinates                  |
| `yaw`         | float       | Facing direction             |
| `fuel`        | int         | Current fuel (mutable)       |
| `maxFuel`     | int         | Maximum fuel capacity        |
| `durability`  | int         | Current durability (mutable) |
| `placerUUID`  | UUID        | Who placed it (nullable)     |
| `exhaustSide` | ExhaustSide | LEFT/RIGHT/BOTH (nullable)   |
| `paint`       | CarPaint    | Own paint, never null (mutable) |

### ExhaustSide

```java
public enum ExhaustSide {
	LEFT,
	RIGHT,
	BOTH;

	public static ExhaustSide random();         // random from all 3 values

	public static ExhaustSide fromString(String); // with random fallback
}
```

Assigned randomly on first mount and persisted in the car item's NBT so it never changes between
sessions. Controls which side(s) exhaust particles spawn from.

### GadgetPhysicsConfig (interface)

**File:** `config.gadget.org.luckyraven.gangland.GadgetPhysicsConfig`

Contract interface for physics constants loaded from the module's own `gadget/gadget_settings.yml` (since 0.15.1).
The implementation, `GadgetSettings`, lives in the gadget module and parses the file once per load and reload.

#### Car Constants

| Method                        | Description                                       | Example Value |
|-------------------------------|---------------------------------------------------|---------------|
| `getCarReverseSpeedRatio()`   | Fraction of max speed when reversing              | `0.5`         |
| `getCarHardBrakeMultiplier()` | Multiplier on deceleration for hard brake / S key | `3.0`         |
| `getCarFuelConsumePerTick()`  | Fuel units consumed per tick while moving         | `1`           |
| `getNpcCornerSpeed()`         | Police-car bend speed, blocks/tick (0 = off)      | `0.3`         |
| `getNpcCornerAngle()`         | Bend angle in degrees for sharp bends (10..90)    | `45.0`        |

Police cars (NPC-driven cars) slow down for sharp bends. `Npc_Corner_Speed` (default `0.3`, which is 6 blocks per second; `0` or less turns it off) is the speed they take a bend at. `Npc_Corner_Angle` (default `45`, clamped to 10 to 90 degrees) is the bend angle that counts as sharp. Player-driven cars are not affected.

#### Jetpack Constants

| Method                        | Description                                      | Example Value |
|-------------------------------|--------------------------------------------------|---------------|
| `getJetpackThrustRampTicks()` | Ticks to ramp from 10% to 100% ascend power      | `20`          |
| `getJetpackDescentAccel()`    | Downward acceleration per tick (m/tick^2)        | `0.022`       |
| `getJetpackMaxDescentSpeed()` | Terminal descent speed (negative = downward)     | `-0.5`        |
| `getJetpackHorizInfluence()`  | Horizontal speed delta per tick (m/tick)         | `0.03`        |
| `getJetpackMaxHorizSpeed()`   | Maximum horizontal speed while airborne (m/tick) | `0.25`        |

---

### Car events, speed multiplier and hotwire (0.20.0)

**Events** (`org.luckyraven.gangland.events.vehicle`, in `gangland-api`; all fired by gangland-gadget):

| Event                  | Fires when                                                                 | Cancellable |
|------------------------|----------------------------------------------------------------------------|-------------|
| `CarEnterEvent`        | A player mounts a gadget car                                               | No          |
| `CarExitEvent`         | A player dismounts voluntarily (`CarDismountListener`, parked=true only)   | No          |
| `CarMoveEvent`         | The car moves; throttled to one event every `Car_Events.Move_Interval_Ticks` (minimum 1) | No |
| `CarDamageEvent`       | Punch, melee swing or environmental damage (`CarDamageListener`, `CarWeaponDamageListener`); damager may be null | Yes     |
| `CarTheftAttemptEvent` | A hotwire starts (owner may be null); cancel = no hotwire                  | Yes         |

`CarMoveEvent` speed is the applied speed (current speed x multiplier) in blocks/s, counted over moving ticks only.
Quit, force-park and destroy paths fire no `CarExitEvent`. Bullets and weapon explosions (`CarDamageMath`) fire no `CarDamageEvent`; a melee weapon's swing does, once per car.

**Speed multiplier.** `VehicleSession.setSpeedMultiplier(double)` scales the speed `VehicleMovementTask` applies.
Values are clamped to 0..2; NaN resets to 1.0; the default is 1.0.

**Hotwire** (`car/theft/HotwireService`). A player who may not use a car holds the lockpick in the main hand and
right-clicks it within `Hotwire.Max_Distance` blocks (`CarEntityInteractListener` calls `start`):

1. `HotwireService.start` checks the lockpick and fires `CarTheftAttemptEvent`; a cancelled event never starts.
2. A repeating task steps every 10 ticks for `Hotwire.Seconds` x 2 steps (6 s by default). Moving out of range,
   losing the lockpick, or quitting cancels with no crime.
3. On success the lockpick is consumed (`Hotwire.Consume_Lockpick`, first matching stack in the inventory), the thief
   is granted `canMount` for the car (`CarAccessPolicy.grant`), `CrimeService.commit(thief, Crimes.CAR_THEFT, location)`
   runs, and the car is marked stolen.
4. The grant lives only in memory: it is lost on restart. Ownership never transfers (docket T-73). `canUse` (pickup and
   refuel) stays with the owner and gang mates.

**Configuration** (`gadget/gadget_settings.yml`; all keys optional, code defaults shown):

| Key                              | Default   |
|----------------------------------|-----------|
| `Car_Events.Move_Interval_Ticks` | `4`       |
| `Hotwire.Enable`                 | `true`    |
| `Hotwire.Seconds`                | `6`       |
| `Hotwire.Max_Distance`           | `3.0`     |
| `Hotwire.Consume_Lockpick`       | `true`    |
| `Hotwire.Lockpick_Item`          | `lockpick` |
| `Garage.Palette` (0.24.0)        | the sixteen concrete colors |
| `Garage.Mechanic_Name` (0.24.0)  | `Mechanic` |
| `Garage.Repaint.Price` (0.24.0)  | `500` (a car type's `Repaint` wins over it, and a palette color's own `Price` over both) |
| `Garage.Repair.Price_Per_Point` (0.24.0) | `2` |
| `Garage.Tyres.Price` (0.24.0)    | `150` |
| `Garage.Repaint.Enable`, `Garage.Repair.Enable`, `Garage.Tyres.Enable` (0.24.0) | `true` |
| `Garage.Cars.<id>.Repaint`, `.Repair_Per_Point`, `.Tyre` (0.24.0) | unset = the shared price (the shipped file sets `sports_car`, `sports_car_black` and `sedan`) |

Messages (`gadget/gadget_messages.yml`): `Hotwire_Progress`, `Hotwire_Done`, `Hotwire_Cancel`, `Hotwire_No_Lockpick`.

**Wrecked car (0.24.0).** `CarService.destroyCar` ends every drive whose car has no durability left. A player who drove it gets
`Car_Wrecked` in chat, and the debug line is `CAR_EVENT wrecked <player> car=<type>`. An NPC driver gets neither.

Migration notes: the keys are optional and have no legacy fallback; existing configs keep working without edits.

### NPC-driven cars and NpcCars (0.23.1)

`gangland-api` 3.1 `NpcCars` (`org.luckyraven.gangland.vehicle`) lets another module drive a car with no dependency on
this one. The gadget module offers it through the `npcCars` bean in `GadgetModuleConfig`, a `GadgetNpcCars` adapter over
`CarService`. The cops-n-crooks police cars are the first user.

- **Transient cars.** `spawn` makes a parked car that is never saved and is gone after a restart. `remove` deletes a car
  from `spawn` that is parked or NPC-driven, and does nothing while a player sits in it (a dead or invalid passenger does
  not count). A non-null owner refuses a player; a player reaches the car only through the owner rule (a lockpick hotwire).
- **NPC-driven sessions.** `seat` puts the driver in a parked car from `spawn` and starts the drive. `steer(car, forward,
  path)` holds until the next call: the car drops path points it reaches within 3 blocks, accelerates while `forward`,
  coasts through sharp turns, and brakes when the path is empty or `forward` is false. It never reverses. A bend sharper
  than `Gadgets.Car.Npc_Corner_Angle` (45) slows the car to `Gadgets.Car.Npc_Corner_Speed` (0.3) until it is through; both
  are in `gadget/gadget_settings.yml` and affect NPC drives only.
- **Facts (api 3.2, 0.24.0).** `factsOf(entity)` answers what any gadget car is, driven or parked, a player's or an NPC's:
  `CarFacts` with the type id, the name without color codes and the car's own color name, else the `Color_Name`. Empty for anything else.
- **Ending a drive.** `park` ejects the driver and leaves the car parked. `VehicleEntity.release` hands the car back to
  vanilla drag, so a parked car does not keep the driven speed.

## Jetpack System (5 classes)

The jetpack system provides velocity-based flight for players wearing a jetpack wearable in the
chestplate slot. It does NOT use Bukkit's `setFlying(true)` -- all movement is driven by
`player.setVelocity()` each tick. `setAllowFlight(true)` is used solely to suppress Spigot's
anti-cheat kick.

### Architecture Diagram

```
╭─────────────────────╮     ╭──────────────────╮     ╭────────────────────────╮
│ JetpackEquipListener│────>│ JetpackService   │────>│ JetpackSession         │
│ (chestplate events) │     │ (lifecycle API)  │     │ (per-player state)     │
╰─────────────────────╯     ╰────────┬─────────╯     ╰────────────────────────╯
                                     │                          ^
╭────────────────────────╮           │                          │
│JetpackActivateListener │────>      │                          │
│ (join/quit)            │           v                          │
╰────────────────────────╯   ╭──────────────────╮    ╭────────────────────────╮
                             │ JetpackTask      │    │JetpackInputInterceptor │
╭─────────────────────────╮  │ (tick physics)   │───>│ (Netty packet capture) │
│JetpackFallDamageListener│  ╰──────────────────╯    ╰────────────────────────╯
│ (cancel fall damage)    │
╰─────────────────────────╯
```

### JetpackService (lifecycle manager)

**File:** `jetpack.gadget.org.luckyraven.gangland.JetpackService` -- 166 lines

| Method                            | Description                                                                                                                 |
|-----------------------------------|-----------------------------------------------------------------------------------------------------------------------------|
| `activate(Player, Wearable)`      | Creates session, starts tick task, sets `allowFlight(true)`, injects Netty handler. No-op if already active.                |
| `deactivate(Player)`              | Cancels task, sets `flying(false)` and `allowFlight(false)`, removes Netty handler.                                         |
| `isActive(Player)`                | Checks if player has an active session.                                                                                     |
| `getSession(Player)`              | Returns the session or null.                                                                                                |
| `scheduleChestplateCheck(Player)` | Next-tick check: if wearing a jetpack wearable, activate; otherwise deactivate. Called by equip/join listeners.             |
| `refreshSessions()`               | Hot-reload: updates wearable references in all sessions. Deactivates sessions for offline players or non-jetpack wearables. |
| `deactivateAll()`                 | Shutdown hook: cancels all tasks, resets flight state, removes all Netty handlers.                                          |

### JetpackSession (per-player state)

**File:** `jetpack.gadget.org.luckyraven.gangland.JetpackSession`

| Field             | Type             | Description                                  |
|-------------------|------------------|----------------------------------------------|
| `player`          | Player           | The player using the jetpack                 |
| `jetpackWearable` | Wearable         | The wearable definition (mutable for reload) |
| `task`            | JetpackTask      | The active tick handler                      |
| `thrusting`       | boolean          | Currently ascending                          |
| `gliding`         | boolean          | Currently descending/coasting in air         |
| `glideModeActive` | boolean          | Glide mode toggled on (hover in place)       |
| `inputJump`       | volatile boolean | Space key (from Netty thread)                |
| `inputForward`    | volatile boolean | W key                                        |
| `inputBackward`   | volatile boolean | S key                                        |
| `inputLeft`       | volatile boolean | A key                                        |
| `inputRight`      | volatile boolean | D key                                        |
| `inputSneak`      | volatile boolean | Shift key                                    |

### JetpackTask (tick-based physics)

**File:** `jetpack.gadget.org.luckyraven.gangland.JetpackTask` -- 232 lines

Extends `BukkitRunnable`, runs every tick (50ms). All physics constants sourced from
`GadgetPhysicsConfig`.

#### Vertical Physics Diagram

```
                   ╭──────────────────╮
                   │  checkGuards()   │  Offline? ─> deactivate
                   │                  │  Not wearing jetpack? ─> deactivate
                   ╰────────┬─────────╯
                            │
                   ╭────────v─────────╮
                   │ handleGlideToggle│  Sneak+Space (combo) toggles glide mode
                   ╰────────┬─────────╯
                            │
               ╭────────────┼────────────╮
               │            │            │
          Glide mode    Space held    Airborne,
          active        + has fuel    no thrust
               │            │            │
               v            v            v
           newY = 0     ASCEND:       DESCEND:
        (hover/glide)   ramp thrust   apply gravity
                        particles     glide particles
                            │            │
               ╭────────────┴────────────╯
               │
               v
        applyHorizontalPhysics()  (WASD influence while airborne)
               │
               v
        player.setVelocity(newX, newY, newZ)
```

#### Thrust Ramp

Thrust power ramps from 10% to 100% of `ascendPower` over `thrustRampTicks` ticks:

```java
double ramp = Math.min(thrustTicks / (double) physicsConfig.getJetpackThrustRampTicks(), 1.0);
newY =Math.

min(currentY +jetpack.getAscendPower() *(0.1+0.9*ramp),jetpack.

getMaxSpeedY());
```

This creates a smooth liftoff feel -- the player doesn't instantly shoot upward.

#### Descent Physics

When airborne with no thrust:

```java
newY =Math.

max(currentY -physicsConfig.getJetpackDescentAccel(),
                physicsConfig.

getJetpackMaxDescentSpeed());
```

Descent gradually accelerates each tick until hitting the terminal descent speed.

#### Horizontal Physics

While airborne, WASD applies directional influence in the player's look direction:

```java
// Normalize input direction vector
// Apply per-tick influence
newX +=dx *physicsConfig.

getJetpackHorizInfluence();

newZ +=dz *physicsConfig.

getJetpackHorizInfluence();

// Cap horizontal speed
double horizSpeed = Math.sqrt(newX * newX + newZ * newZ);
if(horizSpeed >physicsConfig.

getJetpackMaxHorizSpeed()){
newX =newX /horizSpeed *physicsConfig.

getJetpackMaxHorizSpeed();

newZ =newZ /horizSpeed *physicsConfig.

getJetpackMaxHorizSpeed();
}
```

Vanilla air drag decelerates when no key is held.

#### Glide Mode

Toggled by pressing Sneak + Space simultaneously while airborne:

- Sets vertical velocity to `0.0` (hover/level flight).
- Consumes fuel at the normal rate.
- Deactivates when: landing on ground, pressing Space alone, or fuel runs out.

#### Fuel Efficiency Trait

The `FUEL_EFFICIENT` wearable trait reduces consumption:

```java
int capped = Math.min(fuelEfficientLevel, WearableTrait.FUEL_EFFICIENT.getMaxLevel());
double reduction = capped * WearableTrait.FUEL_EFFICIENT.getEffectPerLevel();
return Math.

max(1,(int)(baseRate *(1.0-reduction)));
```

#### Sound System

Plays flight sounds every 10 ticks:

- **Thrusting:** Plays `thrustDefaultSound` and/or `thrustCustomSound`.
- **Gliding:** Plays `glideDefaultSound` and/or `glideCustomSound`.

### JetpackInputInterceptor (packet capture)

**File:** `packet.jetpack.gadget.org.luckyraven.gangland.JetpackInputInterceptor`

Netty handler named `"gangland_jetpack_input"`. Same architecture as `VehicleInputInterceptor` but
captures additional keys:

| Key   | Session Field   | Purpose             |
|-------|-----------------|---------------------|
| Space | `inputJump`     | Thrust (ascend)     |
| W     | `inputForward`  | Forward horizontal  |
| S     | `inputBackward` | Backward horizontal |
| A     | `inputLeft`     | Left strafe         |
| D     | `inputRight`    | Right strafe        |
| Shift | `inputSneak`    | Glide toggle combo  |

Supports the same two NMS APIs as the vehicle interceptor (1.21.2+ `Input` record vs pre-1.21.2
float accessors), plus `jump()` / `jumping()` and `shift()` / `shiftKeyDown()`.

---

## Fuel System

### FuelService (runtime API)

**File:** `fuel.gadget.org.luckyraven.gangland.FuelService` -- 261 lines

Central fuel operations API. Manages a registry of `Fuel` definitions and provides methods to
consume, add, and query fuel from items in player inventories.

#### Registry

| Method                         | Description                             |
|--------------------------------|-----------------------------------------|
| `registerFuel(Fuel)`           | Adds a fuel definition (called at init) |
| `getFuel(String fuelKey)`      | Lookup by key                           |
| `findFuelByMaterial(Material)` | Find fuel def matching a material type  |

#### Inventory Fuel Operations

These work with fuel items (e.g. gasoline cans) in the player's inventory:

| Method                                    | Description                                |
|-------------------------------------------|--------------------------------------------|
| `findFuelSlot(Player, String fuelKey)`    | Returns slot index, uses cached hint first |
| `findFuelItem(Player, String fuelKey)`    | Returns the ItemStack                      |
| `hasFuel(Player, String fuelKey)`         | Whether the item has remaining fuel        |
| `getFuelLevel(Player, String fuelKey)`    | Current fuel of the first matching item    |
| `getMaxFuelLevel(Player, String fuelKey)` | Max fuel of the first matching item        |
| `consumeFuel(Player, String, int)`        | Consume fuel, update NBT in-place          |
| `addFuel(Player, String, int)`            | Add fuel, cap at max, update NBT           |

#### Slot Caching

A `Map<UUID, Map<String, Integer>>` caches the last-known inventory slot per player per fuel key.
This avoids a full inventory scan every tick. The cache is cleared on disconnect via
`clearCache(UUID)`.

#### Wearable (Chestplate) Fuel Operations

These read/write fuel directly from the player's equipped chestplate (used by jetpacks):

| Method                                 | Description                            |
|----------------------------------------|----------------------------------------|
| `hasFuelOnWearable(Player)`            | Check chestplate fuel NBT              |
| `consumeFuelFromWearable(Player, int)` | Deduct fuel and update chestplate item |
| `getWearableFuelLevel(Player)`         | Read current fuel from chestplate      |
| `getWearableMaxFuelLevel(Player)`      | Read max fuel from chestplate          |

### Fuel Data Model (gangland-item module)

The `Fuel` class lives in `gangland-item` (`fuel.item.org.luckyraven.gangland.Fuel`). It is a `@Builder` data
object plus static NBT helpers.

**FuelKey NBT constants:**

| Key            | Purpose               |
|----------------|-----------------------|
| `FUEL_ID`      | Fuel type identifier  |
| `FUEL_CURRENT` | Current fuel level    |
| `FUEL_MAX`     | Maximum fuel capacity |

**Static helpers on `Fuel`:**

| Method                           | Description                             |
|----------------------------------|-----------------------------------------|
| `isFuelItem(ItemStack)`          | Has the fuel NBT tag?                   |
| `getFuelKey(ItemStack)`          | Read the fuel type ID                   |
| `getCurrentFuel(ItemStack)`      | Read current fuel from NBT              |
| `getMaxFuel(ItemStack)`          | Read max fuel from NBT                  |
| `setCurrentFuel(ItemStack, int)` | Write current fuel, return updated item |

### FuelBar (action bar display)

**File:** `fuel.item.org.luckyraven.gangland.FuelBar`

Renders a 20-segment fuel gauge for the action bar:

```
fuel_icon Fuel ||||||||||||||||||| current/max
               ^─── green (filled) + gray (empty)
```

Used by `VehicleMovementTask`, `JetpackTask`, `FuelHoldDisplayListener`, and
`CarEntityInteractListener`.

---

## Wearable System

### WearableAddon (config loader)

**File:** `wearable.gadget.org.luckyraven.gangland.WearableAddon`

Extends `WearableService`. Reads `wearables.yml` via `FileManager` and constructs `Wearable`
objects. Each wearable can optionally include a Jetpack section.

**YAML structure (wearables.yml):**

```yaml
jetpack_mk1:
   Material: "LEATHER_CHESTPLATE"
   Name: "&bJetpack MK1"
   Permission: "gangland.wearable.jetpack_mk1"
   Base_Damage_Reduction: 0.15
   Leather_Color: "#3498DB"
   Lore:
      - "&7A basic jetpack"
   Traits:
      fuel_efficient: 2
   Jetpack:
      Fuel_Key: "gasoline"
      Fuel_Consumption_Rate: 2
      Ascend_Power: 0.35
      Glide_Descent_Rate: -0.05
      Max_Speed_Y: 0.8
      Max_Fuel: 3600
      Sound:
         Thrust:
            Default_Sound:
               Sound: "ENTITY_BLAZE_SHOOT"
               Volume: 0.5
               Pitch: 1.5
         Glide:
            Default_Sound:
               Sound: "ENTITY_PHANTOM_FLAP"
               Volume: 0.3
               Pitch: 1.0
```

---

## Listeners (12 total)

### Car Listeners

| Listener                      | Events Handled                                                                             | Purpose                                                                                                                                                             |
|-------------------------------|--------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **CarInteractListener**       | `PlayerInteractEvent` (RIGHT_CLICK_BLOCK)                                                  | Right-click car item on block to place vehicle. Reads fuel/durability/exhaust from NBT. Consumes item.                                                              |
| **CarEntityInteractListener** | `PlayerInteractEntityEvent`                                                                | Right-click parked entity to mount (or refuel with fuel can). Shift+right-click reserved.                                                                           |
| **CarDamageListener**         | `VehicleDamageEvent`, `ProjectileHitEvent`, `EntityDamageEvent`, `WeaponEntityDamageEvent` | Routes all damage sources to car durability. Melee uses weapon damage if held. Shift+left-click picks up parked car. Explosions check for throwable grenade damage. |
| **CarDismountListener**       | `EntityDismountEvent`                                                                      | Parks the car on dismount. Cancels accidental ejects (non-shift, non-death). Teleports player to safe exit location.                                                |
| **MechanicListener** | `NPCRightClickEvent`, `NPCSpawnEvent` (only with Citizens) | Opens the garage of the clicked mechanic. Makes his body invulnerable and weightless each time he spawns. |

### Jetpack Listeners

| Listener                      | Events Handled                                                          | Purpose                                                                                                |
|-------------------------------|-------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------|
| **JetpackEquipListener**      | `InventoryClickEvent`, `PlayerInteractEvent`, `PlayerToggleFlightEvent` | Schedules chestplate check on equip/unequip. Cancels `toggleFlight` events for active jetpack players. |
| **JetpackActivateListener**   | `PlayerJoinEvent`, `PlayerQuitEvent`                                    | Auto-activates jetpack on join (if wearing one). Deactivates on quit.                                  |
| **JetpackFallDamageListener** | `EntityDamageEvent` (FALL cause)                                        | Cancels fall damage for players with active jetpack sessions.                                          |

### Fuel Listeners

| Listener                    | Events Handled                                                                           | Purpose                                                                                                                 |
|-----------------------------|------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------|
| **FuelRefuelListener**      | `PlayerInteractEvent`, `InventoryClickEvent`                                             | Handles refueling: right-click with material item, inventory cursor interactions, fuel can to wearable transfer.        |
| **FuelHoldDisplayListener** | `PlayerItemHeldEvent`, `EntityPickupItemEvent`, `PlayerDropItemEvent`, `PlayerQuitEvent` | Shows fuel bar on action bar while holding a fuel item. Runs a repeating display task. Clears slot cache on disconnect. |

### Wearable Listener

| Listener                  | Events Handled        | Purpose                                                                                   |
|---------------------------|-----------------------|-------------------------------------------------------------------------------------------|
| **WearableEquipListener** | `InventoryClickEvent` | Blocks equipping wearables the player lacks permission for (drag to slot or shift-click). |

---

## Cross-Module Integration Points

### gangland-gadget -> gangland-item

- `Fuel` -- NBT read/write helpers, `FuelBar` renderer, `FuelKey` constants
- `Wearable` -- jetpack wearable data model, `WearableTrait` enum

### gangland-gadget -> gangland-weapon

Since 0.8.4 this is a **runtime module dependency**: `gangland-gadget/src/main/resources/module.yml` declares
`Depends: - weapon`, resolved by Keystone's `ModuleLoader` at load time rather than a Maven compile edge (gadget's
own `gangland-weapon` pom dependency is `provided`). The wearable stack (`WearableAddon`, `WearableService`, the
`/glw item wearable` commands, converter/refresher/serializer) also moved into the weapon module in 0.8.4 -- it is
no longer gadget's own code, only a dependency gadget still reads from.

- `WeaponService` -- checks if an item is a weapon (for melee damage in `CarDamageListener`)
- `ProjectileDamageListener.getDamageForProjectile()` -- reads weapon projectile damage
- `ThrowableAction.pendingVehicleExplosionDamage` -- grenade explosion damage for vehicles
- `WeaponEntityDamageEvent` -- custom damage event for incendiary/biological weapons

### gangland-gadget -> gangland-core

- `ItemBuilder` -- NBT tag manipulation
- `ActionBarManager` -- action bar display
- `ChatUtil` -- color code formatting
- `ParticleUtil` -- exhaust, burnout, jetpack flame/glide, explosion particles
- `PlayerUtil.isOnGround()` -- ground detection for jetpack
- `SoundEffect` (keystone-common `sound` package) -- vanilla/custom sound playback

### gangland-gadget -> plugin-persistence

- `IRepository<ParkedCar>` -- CRUD for parked vehicle database records
- `FileManager` / `FileHandler` -- YAML config file loading

### gangland-gadget -> gangland-impl (contract interfaces)

- `GadgetPhysicsConfig` -- physics constants from `gadget/gadget_settings.yml`

These follow the project convention: feature modules define the interface, `gangland-impl` provides
the implementation. Feature modules never import `Settings` or `Messages` directly.
