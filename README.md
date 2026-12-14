# Vehicle Auto-Run Compass Lock

A Wurm Unlimited **client mod** that lets you drive carts, wagons, ridden horses, boats and ships on an exact compass heading.

Double-tap **move forward** while driving. The vehicle swings to the nearest 45° heading (N, NE, E, SE, S, SW, W or NW), autorun switches on, and the vehicle holds that heading exactly until you steer with left or right. It's similar to the heading lock in Wurm Online.

## Install

Requires [Ago's client mod launcher](https://github.com/ago1024/WurmClientModLauncher).

1. Download `VehicleAutoRunCompassLock-<version>.zip` from [Releases](../../releases).
2. Copy the `mods` folder from the zip into `...\steamapps\common\Wurm Unlimited\WurmLauncher\`. You should end up with:
   - `WurmLauncher\mods\headinglock.properties`
   - `WurmLauncher\mods\headinglock\headinglock.jar`
3. Start Wurm Unlimited as usual.

Only the client needs the mod. It works on any server.

Inside the game folder the mod's files and console command use the short name `headinglock` / `hlock`.

## Use

- Drive the vehicle (you must be the driver or commander).
- Double-tap forward. The Event tab shows something like `Heading locked: North-East (45°)`.
- Autorun starts when you let go of forward. Forward or back stops autorun as usual, and the heading stays locked.
- Press left or right to release the lock and steer normally.

### Console commands (F1)

| Command | What it does |
|---|---|
| `hlock status` | Shows whether a heading is locked |
| `hlock on` / `hlock off` | Turns the mod on or off |
| `hlock lock` | Locks now (same as the double tap) |
| `hlock autorun on` / `off` | Turns autorun-on-lock on or off |
| `hlock doubletap 400` | Sets the double-tap window in milliseconds |

### Settings (`mods/headinglock.properties`)

| Setting | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Turns the mod on or off |
| `doubleTapMs` | `350` | Maximum time between the two forward presses, in ms |
| `autorunOnLock` | `true` | Turns on autorun when a heading is locked |
| `includeBoats` | `true` | Also lets boats and ships lock |
| `boatHoldTrack` | `true` | Boats steer slightly into the wind so the track over the water stays on the compass line |
| `showMessages` | `true` | Shows lock and release messages in the Event tab |

## How it works, and why it doesn't wobble

In Wurm Unlimited the client calculates vehicle movement and the server replays the same key presses to check it. A vehicle's heading only changes while a turn key is held, and each turn tick moves it by a whole number of degrees (3° at first). Most headings start as a fraction, like 37.3°. A mod that only taps the turn keys can never land exactly on 45.0°, so it keeps correcting back and forth.

Vehicle Auto-Run Compass Lock turns using normal turn ticks until it is within 1.5° of the target. Then it sets the exact heading and stops sending turn input. From then on the heading is pinned to exactly 0/45/90… so there is nothing left to correct.

The server's copy of the heading can stay up to 1.5° off from yours, because the server only follows whole-degree turns. The server checks how far you moved, not in which direction, so this causes no rubber-banding. At most, other players may see the vehicle model turned by about a degree.

## Boats and ships

Wind pushes a boat sideways a little, separately from its heading. In crosswinds that's about 2–6°, or 4–10 m off course per 100 m. With `boatHoldTrack=true` (the default), the mod works out from the same wind numbers the game uses how far to point into the wind, so the boat's track over the water follows the compass line. That aim is only recalculated when the wind changes, so the boat doesn't weave. Set `boatHoldTrack=false` to lock the bow's heading instead and let the wind carry you.

Boats turn 1° per tick and only while they have wind, so lining up can take about a second. When you're sailing straight into the wind no line can be held, so the boat just keeps its compass heading.

## Building

You need a JDK (8 or newer) and a Wurm Unlimited install with the client mod launcher.

```
build.bat "C:\Program Files (x86)\Steam\steamapps\common\Wurm Unlimited\WurmLauncher"
```

or `./build.sh "/path/to/WurmLauncher"`. The jar ends up in `dist/mods/headinglock/`. The game's own jars aren't included in this repository.

## License

Public domain ([Unlicense](LICENSE)).
