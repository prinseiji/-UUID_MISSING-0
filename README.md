# Stalker

A harmless ghost for one chosen player. It never damages anyone, and only the target can see it.
It does not touch fog, brightness, FOV or view distance, so nothing here flashes the screen.

Behaviors
- **watcher**: stands far away, peeking out from behind a block when there is one. Put your crosshair on it and
  it vanishes with a sound; look away and it vanishes silently.
  Sometimes, once you look away, something is left where it stood.
- **runner**: starts 8-18 blocks away out of sight (behind blocks if there are any), sprints at you and runs
  straight through you. It follows walkable floor directly instead of using the game's pathfinding, so it can't
  get stuck in holes or stall. Likelier underground, but works anywhere there's floor.
- **behind**: appears 3-6 blocks behind you, out of sight, and stays behind you, staring. It either follows your
  trail or stays directly behind wherever you look (`behind.follow`). Back into it or turn and see it and it vanishes. Turn around and
  see it and it vanishes with the sound. Optionally (`behind.mode: hit`) it punches you once first. It can never
  take your last heart.
- **prop** (`sign` / `jukebox`): no ghost at all. When nobody is looking at the spot, a sign or a jukebox with
  disc 11 is simply there. They stay until `/stalk cleanup`.

It poses as a player called `[UUID_MISSING]`: a player-style name tag, a "joined the game" message and a
tab-list entry, all shown only to the person it's visiting (`ghost:` section of `config.yml`).

## Build (no tools needed on your PC)

1. Create a GitHub repo and upload everything in this folder (keep `.github/` and `pom.xml` at the top level).
2. Open the **Actions** tab and wait for the green check on "Build plugin".
3. Open that run and download the **Stalker** artifact. It contains `Stalker.jar`.

If it's red, copy the error text from the failed step. `Models.java` is the only file that calls BetterModel.

## Match your server

Edit the three lines at the top of `pom.xml` (and `java-version` in `.github/workflows/build.yml`).
Defaults are for Minecraft 26.1.x / Java 25. A 1.21.x setup is written in the comment.

## Install

1. Install **BetterModel** on the server.
2. Convert your model to **Generic Model** in Blockbench, set `STANDING_STILL` to Loop, and save it as
   `plugins/BetterModel/models/stalker.bbmodel`. Run `/bettermodel reload`.
3. BetterModel's generated pack is `plugins/BetterModel/build.zip`. Players need it. For a quick test, download it
   from your host's file manager and put it in `.minecraft/resourcepacks`. For real play the server must send it
   (`resource-pack=` in `server.properties`, pointing at a direct download link). If the ghost looks like pink and black
   checkerboard cubes, the client doesn't have the pack. Quick test: put BetterModel's generated zip in your
   `.minecraft/resourcepacks` folder and enable it.
4. Sounds: load `Stalker-sounds-pack.zip` as a resource pack (or copy its `assets/stalker` folder into the pack you
   already send). No pack? Set `sounds.spotted.key` to a built-in like `minecraft:ambient.cave`.
   Animation names in `config.yml` (`animations:`) must match your model exactly.
5. Optional, for the fake tab-list entry: install the **PacketEvents** plugin (Modrinth, the Spigot/Paper
   version). Without it everything else still works.
6. Put `Stalker.jar` in `plugins/`. **If you had an older version, delete `plugins/Stalker/config.yml`
   first** so the new defaults get written.

## Testing, step by step

1. `/stalk debug` turns on test mode: ghosts get a glowing outline (the target sees it too) and you get
   play-by-play messages, including "the model did NOT attach" if that's the problem.
2. `/stalk trigger showcase <you>` puts the model 4-7 blocks in front of you, idle then running.
   If you can't see it here, the problem is the model or resource pack, not the behaviors.
3. Then try `watcher`, `runner`, `sign`, `jukebox`. Each one tells you where things are and, if it can't start, why.

## Fixing a ghost that faces the wrong way, and taking screenshots

1. `/stalk trigger showcase <you>` puts a ghost in front of you for 30 seconds.
2. If it isn't facing you, try `/stalk yaw 90`, then `-90`, `180`, `0` until it does. It saves, and every ghost uses it.
3. `/stalk freeze` holds every ghost still and pauses all timers (run it again to resume). `/stalk slow` runs the
   runner and behind-you ghosts at 25% speed (`/stalk slow 0.1` for slower, `/stalk slow 1` for normal).

## Commands (permission `stalker.admin`, op by default)

| Command | What it does |
|---|---|
| `/stalk start <player>` | Auto mode: random visits on a timer. Remembered across restarts. |
| `/stalk stop <player\|all>` | Stop and forget. |
| `/stalk trigger <watcher\|runner\|behind\|prop\|sign\|jukebox\|showcase> <player>` | Run one behavior now. |
| `/stalk debug` | Toggle test mode for yourself. |
| `/stalk yaw <degrees>` / `/stalk freeze` / `/stalk slow [factor]` | Facing fix / hold still / slow motion. |
| `/stalk props` / `/stalk cleanup` | List / remove every sign and jukebox it left behind. |
| `/stalk list` / `/stalk reload` | Status / reload `config.yml`. |
| `/stalk <player>` | Shortcut for `start`. |

Everything adjustable (timings, weights, sign messages, the disc, whether it plays) is in `plugins/Stalker/config.yml`.
