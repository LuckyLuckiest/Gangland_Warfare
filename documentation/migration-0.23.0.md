# Migrating a server to Gangland 0.23.0: K9 handlers, the police chopper and mounted police
[← Back to Documentation Index](./README.md)

Gangland 0.23.0 adds three police units to Cops N Crooks: a K9 dog with its handler, a police helicopter that flies over a
chase, and mounted police on horses. It adds no API surface, no command, no permission and no database table. Upgrade from
**0.22.0**. Replacing the jars is the same job as for 0.22.0: Keystone, the core jar and every module jar go in together.

Every new feature is on by default. A server that does not paste the new blocks gets the built-in defaults (see section 2).

## 1. Dependencies (inherited from 0.22.0, nothing new)

- **Keystone 1.17.0.** Nothing new is needed. `keystone-flight` and the `keystone-npc` bodies that the dog and the
  chopper use are inside `Keystone.jar`. An older Keystone stops Gangland at start.
- **gangland-api 3.0** and `Host_Api: 3.0` in every module. Inherited unchanged. A module built for an older api is
  refused at load with `module.host.incompatible`.
- **Citizens** as before. The K9 dog and the mounted police need its WOLF and HORSE controllers, which every Citizens
  2.0.41+ build has. Without Citizens there are no dogs and no horses; the chopper still flies (its body is Citizens-free).
- **Bartizan** unchanged. cops-n-crooks still needs it.

## 2. New blocks to paste (optional: missing blocks use the defaults)

### `plugins/Gangland_Warfare/copsncrooks/cops.yml`

Paste these into the file in the places shown. Each key is shown with its default and its comment.

**a) Under `Cops.Radio.Priority`**, add these four entries at the end of the list. The code adds the priority keys
whether or not they are listed, so this only documents them:

```yaml
         # 0.23.0
         # K9 and chopper lines skip the squad and player gaps
         - "K9_Found"
         - "K9_Overdue"
         - "K9_Down"
         - "Chopper_Down"
```

**b) Under `Cops.Radio.Cooldown_Ticks`**, add these entries (ticks; 20 per second):

```yaml
         # 0.23.0
         # K9 dog and chopper cooldowns, in ticks (20 per second)
         K9_Attack: 200
         K9_Track: 200
         K9_Found: 100
         K9_Recall: 200
         K9_Back: 0
         K9_Overdue: 0
         K9_Down: 0
         Chopper_Up: 600
         Chopper_Spotted: 200
         Chopper_Lost: 300
         Chopper_Down: 0
```

**c) The `Cops.K9` block** (new; add it under `Cops:` beside the other blocks):

```yaml
   # 0.23.0
   # K9 dog: sent after you at Min_Level and up; the K9, Chopper and Mounted blocks are on by default
   K9:
      # true = dogs on; false = no dogs and no scent recording.
      Enabled: true
      # Lowest wanted level (1..5) that sends a dog after you.
      Min_Level: 2
      # Dog health (>= 1).
      Health: 20.0
      # Dog run speed (0.1..3).
      Speed: 1.35
      # Damage per bite (>= 0).
      Bite_Damage: 4.0
      # Range in blocks at which the dog attacks and sees you (>= 1).
      Attack_Range: 24.0
      # Radius in blocks within which the dog barks (> 0).
      Bark_Radius: 6.0
      # Seconds a scent trail lasts (5..300).
      Scent_Seconds: 60
      # While the dog is out its handler checks on it this often, in seconds (>= 1).
      Check_Interval_Seconds: 5
      # A dog still answering but out this long (attack or track) is called back (>= Check_Interval_Seconds).
      Return_Seconds: 40
      # A dog silent this long worries the party: they fan out and fight (>= Check_Interval_Seconds).
      Overdue_Seconds: 20
      # Radius in blocks (>= 0) around the handler within which the dog answers the call.
      Answer_Radius: 32.0
```

**d) The `Cops.Chopper` block** (new). `Parts` is the chopper model; each part is a vanilla item:

```yaml
   # Police chopper: flies over a chase; one or two depending on the wanted level
   Chopper:
      # true = chopper on; false = no chopper.
      Enabled: true
      # Lowest wanted level (1..5) that sends a chopper.
      Min_Level: 3
      # Wanted level (0 = never, else Min_Level..5) from which a second chopper comes.
      Second_Min_Level: 5
      # Blocks above the suspect's last known position (8..64).
      Above: 25.0
      # Circle radius in blocks around that last known position (0..48; 0 = hover in place).
      Orbit_Radius: 12.0
      # Seconds for one orbit (>= 5).
      Orbit_Seconds: 30.0
      # Blocks from you at which the chopper spawns (16..96).
      Spawn_Distance: 48.0
      # Radius in blocks of the searchlight beam (>= 1).
      Beam_Radius: 24.0
      # Hit points before the chopper goes down (>= 1).
      Hit_Points: 15
      # How far a player's Bartizan gun shot can hit the chopper, in blocks (>= 8).
      Gun_Range: 96.0
      # Seconds of search time bought when a chopper goes down (>= 0).
      Search_Time_Bought: 30
      # Seconds from going down to the crash (>= 1).
      Crash_Seconds: 8
      # The three vanilla-item parts that make up the chopper model. Each pivot must sit inside the helicopter
      # box (half width 1.5, half height 1.0); an invalid part is skipped with one warning.
      # If every part is dropped the default three parts are used.
      Parts:
         # Body part: gray concrete block at the centre
         - Material: GRAY_CONCRETE
           # Resource-pack custom model data (0 = vanilla)
           Custom_Model_Data: 0
           # Offset to the right in blocks
           Right: 0.0
           # Offset up in blocks
           Up: 0.0
           # Offset forward in blocks
           Forward: 0.0
           # true draws the part at a smaller scale
           Small: false
         # Tail part: small gray concrete behind the body (Forward -1.4)
         - Material: GRAY_CONCRETE
           # Resource-pack custom model data (0 = vanilla)
           Custom_Model_Data: 0
           # Offset to the right in blocks
           Right: 0.0
           # Offset up in blocks
           Up: 0.2
           # Offset forward in blocks
           Forward: -1.4
           # true draws the part at a smaller scale
           Small: true
         # Top part: iron trapdoor on the roof
         - Material: IRON_TRAPDOOR
           # Resource-pack custom model data (0 = vanilla)
           Custom_Model_Data: 0
           # Offset to the right in blocks
           Right: 0.0
           # Offset up in blocks
           Up: 0.9
           # Offset forward in blocks
           Forward: 0.0
           # true draws the part at a smaller scale
           Small: false
```

**e) The `Cops.Mounted` block** (new):

```yaml
   # Police horses: mounted cops, sent from wanted level Min_Level and up
   Mounted:
      # true = mounted cops on; false = no mounted cops.
      Enabled: true
      # Lowest wanted level (1..5) that sends mounted cops.
      Min_Level: 2
      # Horse speed (0.1..3).
      Speed: 1.6
      # Chance (0..1) that a player's hit knocks the rider off.
      Knock_Off_Chance: 0.25
      # Blocks (0..64) a dismounted cop may be from his waiting horse and still remount it. 0 = never remount.
      Remount_Radius: 24
      # A freed police horse nobody takes is removed after this many seconds (>= 10).
      Free_Horse_Seconds: 120
```

### `copsncrooks/cop_radio_messages.yml` and `cop_radio_messages_es.yml` (optional)

Under `Lines:`, add the eleven lines below. Without them the code's built-in lines speak (English only).

```yaml
   # 0.23.0: a K9 handler releases the dog on the suspect.
   K9_Attack:
      - "Release the dog! Get him, boy!"
      - "K9 going in!"
   # 0.23.0: the dog has the suspect's scent and is tracking.
   K9_Track:
      - "Dog's got the scent. Find him, boy!"
   # 0.23.0: the dog has found the suspect; %distance% and %direction% are from the handler.
   K9_Found:
      - "Dog's barking, %distance% blocks %direction%! He's there!"
   # 0.23.0: the handler recalls the dog.
   K9_Recall:
      - "Here, boy! Come back!"
   # 0.23.0: the dog is back with its handler.
   K9_Back:
      - "Dog's back with me."
   # 0.23.0: the dog has not come back in time; the squad fans out.
   K9_Overdue:
      - "My dog's not answering! Fan out, find him!"
   # 0.23.0: the dog was shot or downed.
   K9_Down:
      - "They got the dog! K9 down!"
   # 0.23.0: the helicopter goes on station; %place% is where it is orbiting.
   Chopper_Up:
      - "Air One on station over %place%."
   # 0.23.0: the helicopter spots the suspect; %place% is where he was seen.
   Chopper_Spotted:
      - "Air One: spotlight on the suspect near %place%!"
   # 0.23.0: the helicopter lost the suspect under cover.
   Chopper_Lost:
      - "Air One: lost him under cover."
   # 0.23.0: the helicopter is shot down.
   Chopper_Down:
      - "Air One is going down! Air One is down!"
```

The `_es` file takes the same keys in Spanish.

### `copsncrooks/wanted.yml` (optional: the defaults price both crimes)

Under `Wanted.Heat.Crimes`:

```yaml
         # 0.23.0 stealing a horse
         Horse_Theft: 60
         # 0.23.0 shooting a police chopper out of the sky
         Chopper_Down: 250
```

Neither crime joins `Witnesses.Crimes`, so neither needs a witness report.

### `copsncrooks/wanted_messages.yml` and `wanted_messages_es.yml` (optional: the defaults print in English)

| Key path | English default | Where |
|---|---|---|
| `Hud.Chopper_Overhead` | `"&e⚠ Chopper overhead. Get under a roof."` | the warning above you while a chopper sees you |
| `Crimes.Horse_Theft` | `"Horse theft"` | the charge sheet and the star card |
| `Crimes.Chopper_Down` | `"Shooting down a police chopper"` | the charge sheet and the star card |
| `Pursuit_Report.Choppers_Down` | `"&7Choppers downed: &f%count%"` | the pursuit report (only when at least one went down) |

### Turning a feature off

- **K9 dogs:** `Cops.K9.Enabled: false`. No dogs, no scent recording.
- **Police chopper:** `Cops.Chopper.Enabled: false`. Or keep it and set `Second_Min_Level: 0` to stop the second chopper only.
- **Mounted police:** `Cops.Mounted.Enabled: false`.

## 3. Database

None. Nothing persists. Dogs, horse NPCs and chopper bodies are transient and are removed on every removal path. A
freed police horse is not saved either, until a player rides it off (it is then his, see the changelog).

## 4. Behaviour changes

- **Dogs** come out from wanted level 2, on foot. One dog per chase. A dog is not counted in `Max_Per_Player`.
- **Police choppers** come from wanted level 3 and a second one at level 5. Each has its own hit points (15) and cooldown.
  A chopper circles over the squad's last known position and lights you with a searchlight in the open. While it lights
  you, you glow for everyone, and the glow clears when the light goes.
- **Shooting down a chopper** is a crime (`Chopper_Down`, 250 heat). **Stealing a police horse** is a crime (`Horse_Theft`,
  60 heat). Killing a police dog is assaulting its handler; it does not book `Kill_Cop`.
- **Mounted police** come at wanted level 2 in open country (sky visible, no turf claim). A mounted cop who is cuffing,
  guarding, posted, warning, on patrol or in overwatch dismounts on foot and his horse waits where he got off. He mounts it
  again while pursuing or in combat within `Remount_Radius` (default 24) blocks of it, or rides it home when he heads home
  within that radius. Set `Remount_Radius: 0` to never remount: the horse still waits during the chase and is removed when
  the cop heads home.
- **Scanner map:** the debug line `SCANNER_MAP` gains `choppers=<n>`, and each live chopper shows as a white pointer.
- **Chase rundown:** the pursuit report adds a `Choppers downed: n` line only when a chopper went down. The lines are in
  this order: Header, Ending, Duration, Peak, Cops_Down, Choppers_Down, Busts, Cost, and Breakers last (when above zero).

## 5. Checking the upgrade

1. Stop the server. Replace `Keystone.jar` (1.17.0), the core jar and every jar in `modules/` together.
2. Start once. Read the log for `module.host.incompatible` or `module.dependency.missing`; both mean a jar was missed.
3. Paste the blocks in section 2 (or leave them out to take the defaults). Restart.
4. Start a wanted chase on a test copy: a dog at 2 stars, a chopper at 3, a horse in open country.
