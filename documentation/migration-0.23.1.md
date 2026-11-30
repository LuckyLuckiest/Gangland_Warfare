# Migrating a server to Gangland 0.23.1: police cars and faster cars
[← Back to Documentation Index](./README.md)

Gangland 0.23.1 adds police cars to Cops N Crooks, makes the prisoner escort walk up to the prisoner instead of pulling him
across the map, and fixes cars moving at half their `Max_Speed`. It adds no command, no permission and no database table.
Upgrade from **0.23.0**. Replace the jars together: Keystone, the core jar and every module jar.

Police cars are on by default. A server that does not paste the new block gets the built-in defaults (see section 3). Cars
now drive twice as fast as before on an existing server (see section 2), so read that section before you start.

## 1. Dependencies

- **gangland-api 3.1.** The gadget and cops-n-crooks modules declare `Host_Api: 3.1`, so a 0.23.0 host refuses them
  (`module.host.incompatible`). Every other module stays on `Host_Api: 3.0` and still loads. Replace every jar together.
- **Keystone 1.17.0**, unchanged from 0.23.0.
- **Citizens** and **Bartizan** as before. Police cars need the gadget module (it builds and drives the car). Without it
  the cops chase on foot and the log says so once.

## 2. Cars reach their Max_Speed

A car used to move at about half its `Max_Speed`: the server's ground drag halved the speed of a minecart off its rails. From 0.23.1 a car moves at `Max_Speed`, so every car is about twice as fast, accelerates and brakes over twice the distance, and turns on a circle twice as wide. The speed shown to cops (pull-over `Speed_Limit` 12 blocks per second, roadblocks over 6) is now the real one.

To keep 0.23.0's feel, halve `Max_Speed`, `Acceleration` and `Deceleration` of each car in `items/cars.yml` (`Turn_Speed` stays). Nothing to do otherwise.

## 3. New block to paste (optional: a missing block uses the defaults)

### `plugins/Gangland_Warfare/copsncrooks/cops.yml`

Paste this under `Cops:`, beside the other blocks (for example after `Mounted`). The keys are shown with their defaults and
comments:

```yaml
   # Police cars: cops chase drivers in cars, sent from wanted level Min_Level and up. Sharp bends slow them to Gadgets.Car.Npc_Corner_Speed (0.3) in the gadget module's gadget_settings.yml; Gadgets.Car.Npc_Corner_Angle (45) sets what counts as sharp.
   Police_Cars:
      # true = cops chase drivers in police cars (needs the gadget module); false = never.
      Enabled: true
      # Lowest wanted level (1..5) that sends police cars.
      Min_Level: 2
      # The car type cops drive: an id from the gadget module's items/cars.yml (unknown id = no police cars).
      Car_Type: sports_car
      # Most police cars in one chase at a time, driven or waiting (0..6; 0 = none).
      Max_Per_Chase: 2
      # A driving cop stops and gets out when a suspect who is not driving is this many blocks away (4..32). The margin relies on the early brake; a Car_Type faster than 0.8 blocks per tick needs a larger distance.
      Bail_Distance: 10.0
      # A cop walks back to his waiting car when it is within this many blocks (0..64; 0 = never gets back in).
      Remount_Radius: 24.0
      # A police car whose cop died is removed after this many seconds unless a player sits in it (>= 10).
      Free_Car_Seconds: 120
```

### `plugins/Gangland_Warfare/gadget/gadget_settings.yml`

Two new keys decide how a police car takes a sharp bend. Add them under `Gadgets.Car`, after `Fuel_Consume_Per_Tick`. They
do not change player cars:

```yaml
      # Speed (blocks per tick) police cars (NPC-driven cars only) slow to for a sharp bend. 0.3 is 6 blocks per second. 0 = off.
      Npc_Corner_Speed: 0.3
      # Bend angle in degrees (10 to 90) that counts as sharp, so police cars slow down for it. Player cars are not affected.
      # A police car that slowed for a bend speeds up again once it has turned by this angle and the road ahead is straight, or once the bend is behind it or off its trail.
      Npc_Corner_Angle: 45.0
```

`Car_Type` must be an id from the gadget module's `items/cars.yml`. A `Car_Type` faster than 0.8 blocks per tick (16 blocks
per second) needs a larger `Bail_Distance`, because the car stops 1.5 to 4 blocks short of a stopped target and a released
car slides about one block.

## 4. Database

No change. Police cars are never saved: a restart removes every one of them, and a car left on the road is gone with it.

## 5. Behaviour changes

- **Police cars.** From wanted level 2, while you drive a gadget car and a cop has just seen you, one cop gets into a police
  car about 32 blocks behind you and follows the road you drove, not a straight line. At most `Max_Per_Chase` cars (2) run
  in one chase.
- **Getting out.** If you stop and get out, the cop stops and gets out when he is within `Bail_Distance` of you or at the end
  of your trail, and comes at you on foot. His car stays where he left it. If you drive off in his sight and the car is
  within `Remount_Radius` (24 blocks), he walks back, gets in and drives after you in the same car. A cop who is heading
  home does not walk back to his car.
- **Stuck and wrecked.** A police car that cannot move for 5 seconds while the cop is driving it is removed, and that cop is
  not given another car. A car that is wrecked or lost with its chunk is removed too.
- **When the chase ends.** Clear your wanted level and every police car of that chase vanishes; the cop walks home.
- **A dead cop's car.** The car stays, locked. A lockpick hotwires it (`Car_Theft` as for any car) and you can drive it off.
  If nobody takes it within `Free_Car_Seconds` (120), it is removed.
- **Prisoner transport.** The escort now walks to the prisoner first. You are no longer brought to an escort that spawned up
  to 48 blocks away. If he cannot reach you within 30 seconds, you are brought to him as in 0.23.0, and the walk to the
  station goes on as before. Your gang is still alerted and can still rescue you while he is on his way.
- **Faster cars.** See section 2.
