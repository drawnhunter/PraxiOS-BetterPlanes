#!/bin/sh
set -eu
BASE=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
JAVA=${JAVA_HOME:+$JAVA_HOME/bin/java}
if [ -z "${JAVA:-}" ]; then JAVA=java; fi
exec "$JAVA" --enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow -Dmaven.multiModuleProjectDirectory="$BASE" -classpath "$BASE/.mvn/wrapper/maven-wrapper.jar" org.apache.maven.wrapper.MavenWrapperMain "$@"
