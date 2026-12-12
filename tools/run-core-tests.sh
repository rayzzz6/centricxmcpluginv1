#!/usr/bin/env bash
# Compiles and runs the Bukkit-free core tests (database, migrations, economy).
# Needs: a JDK (javac), and a sqlite-jdbc jar via SQLITE_JDBC (a Paper server already bundles one).
set -euo pipefail
cd "$(dirname "$0")/.."
: "${SQLITE_JDBC:?set SQLITE_JDBC to a sqlite-jdbc jar or classes dir}"
OUT=$(mktemp -d)
CORE="src/main/java/com/centricxmc/ultimate/database/*.java src/main/java/com/centricxmc/ultimate/economy/*.java src/main/java/com/centricxmc/ultimate/worth/WorthTable.java src/main/java/com/centricxmc/ultimate/worth/Multipliers.java src/main/java/com/centricxmc/ultimate/worth/SellRepository.java src/main/java/com/centricxmc/ultimate/worth/ProgressCache.java"
${JAVAC:-javac} -d "$OUT" $CORE tools/CoreSelfTest.java
java -cp "$OUT:$SQLITE_JDBC" CoreSelfTest
