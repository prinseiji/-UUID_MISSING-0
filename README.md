# Stalker

A harmless ghost for one chosen player. It never damages anyone, and only the target can see it.
It does not touch fog, brightness, FOV or view distance, so nothing here flashes the screen.

Behaviors
- **watcher**: stands far away, barely visible. Vanishes when the screen leaves it or when it's looked at.
  Sometimes, once you look away, something is left where it stood.
- **runner**: starts out of sight (behind blocks if there are any), sprints at you and runs straight through you.
  Likelier underground, but works anywhere there's floor.
- **prop** (`sign` / `jukebox`): no ghost at all. When nobody is looking at the spot, a sign or a jukebox with
  disc 11 is simply there. They stay until `/stalk cleanup`.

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
3. Make sure players receive BetterModel's generated resource pack.
4. Put `Stalker.jar` in `plugins/`. **If you had an older version, delete `plugins/Stalker/config.yml`
   first** so the new defaults get written.

## Testing, step by step

1. `/stalk debug` turns on test mode: ghosts get a glowing outline (the target sees it too) and you get
   play-by-play messages, including "the model did NOT attach" if that's the problem.
2. `/stalk trigger showcase <you>` puts the model 4-7 blocks in front of you, idle then running.
   If you can't see it here, the problem is the model or resource pack, not the behaviors.
3. Then try `watcher`, `runner`, `sign`, `jukebox`. Each one tells you where things are and, if it can't start, why.

## Commands (permission `stalker.admin`, op by default)

| Command | What it does |
|---|---|
| `/stalk start <player>` | Auto mode: random visits on a timer. Remembered across restarts. |
| `/stalk stop <player\|all>` | Stop and forget. |
| `/stalk trigger <watcher\|runner\|prop\|sign\|jukebox\|showcase> <player>` | Run one behavior now. |
| `/stalk debug` | Toggle test mode for yourself. |
| `/stalk props` / `/stalk cleanup` | List / remove every sign and jukebox it left behind. |
| `/stalk list` / `/stalk reload` | Status / reload `config.yml`. |
| `/stalk <player>` | Shortcut for `start`. |

Everything adjustable (timings, weights, sign messages, the disc, whether it plays) is in `plugins/Stalker/config.yml`.
