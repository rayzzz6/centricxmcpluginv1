# Building

Requirements: JDK 25, internet access (Gradle downloads the Paper API).

```
gradle wrapper        # once, if the wrapper files are not present
./gradlew build
```
Output: `build/libs/CentricXMC-<version>.jar`.

**Verify before building:** `gradle.properties` -> `paperApiVersion` was written without internet access and must be
checked against the Paper 26.3 coordinates in the Paper documentation. `plugin.yml` uses `api-version: '1.21'`
on purpose until the plugin has been tested on 26.3.

## Core tests (database, migrations, economy)
`tools/run-core-tests.sh` compiles and runs the Bukkit-free core against SQLite (50 checks).
Set `SQLITE_JDBC` to any sqlite-jdbc jar (a Paper server bundles one).
