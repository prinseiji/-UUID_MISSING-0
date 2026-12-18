# Stalker

A harmless ghost for one chosen player. It never damages anyone, and only the target can see it.

Behaviors: **watcher** (far away in fog, vanishes when the screen leaves it), **sign** (leaves a message,
runs for cover, vanishes once it's read), **cave** (ambushes from behind blocks and runs through the player).

## Build (no tools needed on your PC)

1. Create a GitHub repo and upload everything in this folder (keep `.github/` and `pom.xml` at the top level).
2. Open the repo's **Actions** tab. The "Build plugin" workflow runs on every push. Wait for the green check.
3. Open that run and download the **Stalker** artifact. It contains `Stalker.jar`.
4. Optional: push a tag like `v1.0.0` and the jar is attached to a GitHub Release automatically.

If the build is red, open the failed step and copy the error text. Most likely causes are on lines 4-9 of
`pom.xml` (server version) or `Models.java` (the only file that calls BetterModel).

## Match your server

Edit the three lines at the top of `pom.xml` (and `java-version` in `.github/workflows/build.yml`).
Defaults are for Minecraft 26.1.x / Java 25. A 1.21.x setup is written in the comment.

## Install

1. Install **BetterModel** on the server.
2. Convert your model to **Generic Model** in Blockbench, set `STANDING_STILL` to Loop, and save it as
   `plugins/BetterModel/models/stalker.bbmodel`. Then run `/bettermodel reload`.
3. Make sure players receive BetterModel's generated resource pack.
4. Drop `Stalker.jar` in `plugins/` and restart.

## Commands (permission `stalker.admin`, op by default)

| Command | What it does |
|---|---|
| `/stalk start <player>` | Auto mode: random visits on a timer. Remembered across restarts. |
| `/stalk stop <player\|all>` | Stop and forget. |
| `/stalk trigger <watcher\|sign\|cave> <player>` | Run one behavior right now (testing). Tells you why if it can't. |
| `/stalk list` | Who is being stalked, and what it's doing. |
| `/stalk reload` | Reload `config.yml`. |
| `/stalk <player>` | Shortcut for `start`. |

Testing tips: `watcher` needs open ground ahead, `cave` needs the player underground, and `sign`
needs something to hide behind nearby.

Everything adjustable (timings, fog thickness, sign messages) is in `plugins/Stalker/config.yml`.
