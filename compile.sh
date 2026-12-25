#!/bin/bash
# Kompilasi core lokal (tanpa Gradle) memakai jar di folder tools bengkel.
TOOLS=~/workspace/bengkel-life-simulator/tools
PROJ=$(cd "$(dirname "$0")" && pwd)
CP=$TOOLS/gdx-1.14.2.jar:$TOOLS/kotlin-stdlib-2.0.21.jar
mkdir -p "$PROJ/build/classes"
$TOOLS/jdk-17.0.21.1+2/bin/java -cp $TOOLS/kotlin-compiler-embeddable-2.0.21.jar:$TOOLS/kotlin-stdlib-2.0.21.jar:$TOOLS/annotations-13.0.jar:$TOOLS/trove4j-1.0.20200330.jar:$TOOLS/kotlinx-coroutines-core-jvm-1.8.0.jar \
  org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -cp $CP -d "$PROJ/build/classes" \
  $(find "$PROJ/core/src" -name '*.kt') > "$PROJ/build/compile.log" 2>&1
EXIT=$?
grep -v "^warning:" "$PROJ/build/compile.log" | head -60
if [ $EXIT -ne 0 ]; then
  echo COMPILE_FAILED
  exit $EXIT
fi
echo COMPILE_OK
