#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

JAVAC_BIN="javac"
JAVA_BIN="java"

# On macOS, /usr/bin/javac is a stub without a JDK; look up Java 17+ or Eclipse's bundled JDK cleanly
if ! "$JAVAC_BIN" -version >/dev/null 2>&1; then
    if command -v /usr/libexec/java_home >/dev/null 2>&1 && /usr/libexec/java_home -v 17+ >/dev/null 2>&1; then
        JDK_HOME="$(/usr/libexec/java_home -v 17+)"
        JAVAC_BIN="$JDK_HOME/bin/javac"
        JAVA_BIN="$JDK_HOME/bin/java"
    else
        ECLIPSE_BIN="$(ls -d /Applications/Eclipse.app/Contents/Eclipse/plugins/org.eclipse.justj.*/jre/bin 2>/dev/null | head -n 1 || true)"
        if [ -n "$ECLIPSE_BIN" ] && [ -x "$ECLIPSE_BIN/javac" ]; then
            JAVAC_BIN="$ECLIPSE_BIN/javac"
            JAVA_BIN="$ECLIPSE_BIN/java"
        else
            echo "Error: Java 17+ JDK was not found. Install JDK 17+ or run Main.java in Eclipse."
            exit 1
        fi
    fi
fi

mkdir -p bin
"$JAVAC_BIN" --release 17 -d bin $(find src -name '*.java')
exec "$JAVA_BIN" -cp "bin:resources" com.denguewatch.Main
