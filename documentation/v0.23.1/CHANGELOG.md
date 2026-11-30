# 0.23.1 Changelog - Police cars
[← Back to Documentation Index](../README.md)

Read [migration-0.23.1.md](../migration-0.23.1.md) before you start the server. It lists the block to paste, the database change (none) and the behaviour that changed. Upgrade from 0.23.0. Police cars are on by default; a server that does not paste the new block gets the built-in defaults. Cars now drive twice as fast as before, so read section 2 of the migration note first.

## Requires
- **Keystone 1.17.0**, unchanged from 0.23.0.
- **gangland-api 3.1** and `Host_Api: 3.1` in the gadget and cops-n-crooks modules. A 0.23.0 host refuses those two modules; the other modules stay on `Host_Api: 3.0`. Update all the jars together.
- **The gadget module** is needed for police cars. Without it the cops chase on foot and the log says so once.
- **Citizens** and **Bartizan** as before.

## New
### Police cars
- **A police car joins the chase** from wanted level 2, while you drive a gadget car and a cop has just seen you. One cop gets into a car about 32 blocks behind you and follows the road you drove, not a straight line. At most 2 cars run in one chase.
- **Getting out.** When you stop and get out, the cop stops and gets out within 10 blocks of you or at the end of your trail, and comes at you on foot. His car stays where he left it.
- **Getting back in.** If you drive off in his sight and his car is within 24 blocks, he walks back, gets in and drives after you in the same car. A cop who is heading home does not walk back.
- **Sent home.** Clear your wanted level and every police car of that chase vanishes; the cop walks home. A car stuck for 5 seconds with its cop driving is removed, and that cop gets no other car. A wrecked car or one lost with its chunk is removed too.
- **A dead cop's car** stays, locked. A lockpick hotwires it (`Car_Theft`, as for any car) and you can drive it off. If nobody takes it within 120 seconds, it is removed.
- **Cornering.** A police car slows to 6 blocks per second for a bend sharper than 45 degrees. The knobs are `Gadgets.Car.Npc_Corner_Speed` and `Gadgets.Car.Npc_Corner_Angle` in `gadget/gadget_settings.yml`.
- **Never saved.** Police cars are gone after a restart and cannot be picked up.

### Prisoner transport pickup
- **The escort walks to you first.** When you are cuffed and a transport is called, the lead escort walks up to the prisoner instead of the prisoner being brought to an escort up to 48 blocks away. Once he is within the leash distance, the walk to the station goes on exactly as in 0.23.0.
- **Thirty seconds at most.** If he cannot reach you in 30 seconds, you are brought to him as in 0.23.0. Your gang still gets the alert and can still rescue you while he is on his way.

## Changed
- **Cars drive at their `Max_Speed`.** A car used to move at about half its `Max_Speed`. Now it moves at `Max_Speed` (times 20 = blocks per second: `sports_car` 16, `pickup_truck` 10). Every car is about twice as fast as in 0.23.0, accelerates and brakes over twice the distance, and turns on a circle twice as wide.
- **Keep the old feel.** On an existing server, halve `Max_Speed`, `Acceleration` and `Deceleration` of each car in `items/cars.yml` (`Turn_Speed` stays).
- **Speeds cops see.** The pull-over `Speed_Limit` (12 blocks per second) and roadblocks (over 6) now compare with the real speed.

## Config
- **`Cops.Police_Cars`** (new, in `copsncrooks/cops.yml`): `Enabled`, `Min_Level`, `Car_Type`, `Max_Per_Chase`, `Bail_Distance`, `Remount_Radius`, `Free_Car_Seconds`. Defaults are built in, so pasting is optional.
- **`Gadgets.Car.Npc_Corner_Speed`** (0.3) and **`Gadgets.Car.Npc_Corner_Angle`** (45) in `gadget/gadget_settings.yml`. They affect police cars only.
- **`items/cars.yml`** comments now state the real speeds (`Max_Speed` 0.8 = 16 blocks per second). No value changed.

## For module authors
- **`gangland-api` 3.1** adds `org.luckyraven.gangland.vehicle.NpcCars`: `spawn`, `seat`, `steer`, `park` and `remove`. The gadget module provides it; resolve it per call with `container.getAllInstances(NpcCars.class)`. None means no NPC cars. Additive only: nothing in 3.0 changed.
- **`VehicleEntity.release`** hands a car back to vanilla drag when an NPC stops driving it, so a parked or removed police car does not keep the driven speed.

## Debug lines
- **`POLICE_CAR <player> cop=<id> car=<id> body=<id> state=<state> at=<x>,<y>,<z>`**, once per change. States: `spawned`, `parked`, `remounted`, `stalled`, `wrecked`, `abandoned`, `freed`, `stolen`, `expired`.
- **`TRANSPORT pickup <name> result=<reached|timeout> after=<ms>`**, once per transport whose escort had to walk to the prisoner.

## Fixed
- **T-1033** the prisoner was teleported to a far-away escort on the first tick of a transport. The escort now walks to the prisoner first (30 seconds at most).
- **T-1059** cars moved at half their `Max_Speed` because the server's ground drag halved a minecart's speed off its rails. Cars now move at `Max_Speed`.

## Known limits
- **A stolen police car comes back.** A police car that a player took and parked is no longer tracked, so it returns with its chunk until the server restarts.
- **A hotwire stays valid.** A player who hotwired a police car keeps that access until the car is gone.
- **Nothing persists.** A restart mid-chase leaves no police car.
- **A wide, gently rounded turn:** a police car measures a bend from the way it came in, so on a wide turn that bends a little at a time it can enter at full speed and slow down only for the second half.
- **A parked police car at the end of your trail:** a second police car that follows your trail to its end can stop against the first car where its cop got out and push it about half a block.
- **A police car that stopped behind you close to a corner:** when it pulls away it is already pointed into the bend and can take the rest of it faster than the corner speed. It stays on the road.
- **A bend of almost exactly the corner angle:** after a bend within a fraction of a degree of `Npc_Corner_Angle` a police car can stay at the corner speed for 20 to 50 blocks of straight road before it speeds up again.
- **Stopping just past a very sharp corner:** if you stop 10 to 14 blocks past a corner of about 105 degrees or more, the police car behind you can take the rest of that corner at 10 to 11 blocks per second and run up to 2 blocks off the road before it reaches you.

## Docket
- **T-1033** and **T-1059** are fixed (see Fixed). Bugs found while building 0.23.1 are in the bug docket with their status.

## API
- **`gangland-api` 3.1**, additive (`NpcCars`). Replaces 3.0 as the `Host_Api` line of the gadget and cops-n-crooks modules. No command, no permission and no database change.
