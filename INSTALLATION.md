# Installation

1. Build the jar (see BUILD.md) or use a jar you built. Requires Paper 26.3 and Java 25.
2. Stop the server, copy `CentricXMC-<version>.jar` into `plugins/`.
3. Start the server. Configs appear in `plugins/CentricXMC/`.
4. Optional: edit `economy.yml`, `shop.yml`, then `/centricxmc reload`.
5. Default storage is SQLite (`plugins/CentricXMC/data.db`). To use MySQL set `type: mysql` in `database.yml`
   and restart (database changes are not applied by reload).

Updating: replace the jar and restart. Schema migrations run automatically; for SQLite a copy of the database is
stored in `plugins/CentricXMC/backups/` first. A database written by a NEWER plugin version is refused, never modified.

Vault and PlaceholderAPI are optional and **not integrated yet**.

## Getting the JAR without a PC (GitHub Actions)
1. Create a new GitHub repository and upload the contents of this project (keep the `.github/workflows/build.yml` file).
2. Open the repository -> **Actions** -> *Build CentricXMC* -> wait for the green check (or press **Run workflow**).
3. Open the finished run -> **Artifacts** -> download `CentricXMC-jar` (a zip containing `CentricXMC-0.1.0-dev.jar`).
4. If the run is red, open it and send me the error text of the failing step; the first build is expected to need small fixes.

## Spawn world (Polonia Kingdom)
1. Upload the folder `polonia` (from `polonia-spawn-world.zip`) to the SERVER ROOT, next to your normal world folder.
   Do NOT change `level-name` in server.properties: your existing world and player data stay untouched.
2. Put `CentricXMC-*.jar` in `plugins/` and restart.
3. On start the plugin loads `polonia` and sets spawn to the main square (12.5, 25, 19.5). New players spawn there,
   `/spawn` returns anyone there, and the spawn world is protected from building (ops can build).
4. Move the spawn with `/setspawn` while standing where you want it. Options are in `plugins/CentricXMC/spawn.yml`.
5. First load upgrades the map files to your server version (one-time, irreversible for that copy: keep the zip).
