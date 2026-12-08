#!/bin/sh

# Find the directory of this script
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"

# Path to the Maven wrapper jar
WRAPPER_JAR="$SCRIPT_DIR/.mvn/wrapper/maven-wrapper.jar"

# Path to the properties file
PROPS_FILE="$SCRIPT_DIR/.mvn/wrapper/maven-wrapper.properties"

# Build MAVEN_OPTS from properties file
MAVEN_OPTS=""
if [ -f "$PROPS_FILE" ]; then
  DIST_URL=$(grep "^distributionUrl=" "$PROPS_FILE" | cut -d'=' -f2-)
  WRAPPER_URL=$(grep "^wrapperUrl=" "$PROPS_FILE" | cut -d'=' -f2-)
  if [ -n "$DIST_URL" ]; then
    MAVEN_OPTS="$MAVEN_OPTS -Dmaven.wrapper.distributionUrl=$DIST_URL"
  fi
  if [ -n "$WRAPPER_URL" ]; then
    MAVEN_OPTS="$MAVEN_OPTS -Dmaven.wrapper.properties.url=$WRAPPER_URL"
  fi
fi

if [ -n "$JAVA_HOME" ]; then
  JAVA="$JAVA_HOME/bin/java"
else
  JAVA=java
fi

exec "$JAVA" $MAVEN_OPTS -jar "$WRAPPER_JAR" "$@"
