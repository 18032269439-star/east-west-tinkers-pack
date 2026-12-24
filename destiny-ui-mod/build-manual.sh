#!/usr/bin/env bash
# Offline fallback build for this workspace, used when ForgeGradle cannot
# download Mojang libraries through the sandbox proxy (certificate errors).
# It compiles against the local named 1.20.1 client jar, then reobfuscates
# official names to SRG with tools/ReobfMod2.java.
set -euo pipefail
cd "$(dirname "$0")"

JAVA_HOME="${JAVA_HOME:-$HOME/workspace/.jdk/jdk-17.0.20.1+1}"
JAVAC="$JAVA_HOME/bin/javac"
JAVA="$JAVA_HOME/bin/java"
JAR="$JAVA_HOME/bin/jar"
PACK_DIR="$(cd .. && pwd)"
MOD_VERSION="$(grep '^mod_version=' gradle.properties | cut -d= -f2)"
SERVER_LIBS="${SERVER_LIBS:-$PACK_DIR/server/libraries}"
CLIENT_LIBS="${CLIENT_LIBS:-$HOME/workspace/mcclient/libraries}"
CLIENT_NAMED="${CLIENT_NAMED:-$HOME/workspace/.tools/client-named.jar}"
CLIENT_MAPPINGS="${CLIENT_MAPPINGS:-$HOME/workspace/.tools/client_mappings.txt}"
MCP_CONFIG="${MCP_CONFIG:-$HOME/workspace/.tools/mcp_config.zip}"
FORGE_UNIVERSAL="$SERVER_LIBS/net/minecraftforge/forge/1.20.1-47.4.29/forge-1.20.1-47.4.29-universal.jar"
ASM_JAR="$SERVER_LIBS/org/ow2/asm/asm/9.6/asm-9.6.jar"

find_jar() {
    local found
    found=$(find "$SERVER_LIBS" "$CLIENT_LIBS" -path "*$1" -print -quit 2>/dev/null || true)
    if [[ -z "$found" ]]; then
        echo "Missing local dependency jar: $1" >&2
        exit 1
    fi
    printf '%s' "$found"
}

CP="$CLIENT_NAMED:$FORGE_UNIVERSAL"
for dep in \
    'net/minecraftforge/fmlloader/1.20.1-47.4.29/fmlloader-1.20.1-47.4.29.jar' \
    'net/minecraftforge/fmlcore/1.20.1-47.4.29/fmlcore-1.20.1-47.4.29.jar' \
    'net/minecraftforge/javafmllanguage/1.20.1-47.4.29/javafmllanguage-1.20.1-47.4.29.jar' \
    'net/minecraftforge/eventbus/6.2.33/eventbus-6.2.33.jar' \
    'org/spongepowered/mixin/0.8.5/mixin-0.8.5.jar' \
    'com/mojang/brigadier/1.1.8/brigadier-1.1.8.jar' \
    'com/mojang/authlib/4.0.43/authlib-4.0.43.jar' \
    'com/mojang/datafixerupper/6.0.8/datafixerupper-6.0.8.jar' \
    'com/mojang/logging/1.1.1/logging-1.1.1.jar' \
    'com/google/code/gson/gson/2.10/gson-2.10.jar' \
    'com/google/guava/guava/31.1-jre/guava-31.1-jre.jar' \
    'org/joml/joml/1.10.5/joml-1.10.5.jar' \
    'org/lwjgl/lwjgl-glfw/3.3.1/lwjgl-glfw-3.3.1.jar' \
    'org/lwjgl/lwjgl/3.3.1/lwjgl-3.3.1.jar' \
    'com/electronwill/night-config/core/3.6.4/core-3.6.4.jar' \
    'org/apache/logging/log4j/log4j-api/2.19.0/log4j-api-2.19.0.jar' \
    'org/slf4j/slf4j-api/2.0.1/slf4j-api-2.0.1.jar' \
    'net/java/dev/jna/jna/5.12.1/jna-5.12.1.jar' \
    'org/ow2/asm/asm/9.6/asm-9.6.jar' \
    'org/ow2/asm/asm-tree/9.6/asm-tree-9.6.jar' \
    'net/minecraftforge/mergetool/1.1.5/mergetool-1.1.5-api.jar' \
    'io/netty/netty-buffer/4.1.82.Final/netty-buffer-4.1.82.Final.jar' \
    'io/netty/netty-common/4.1.82.Final/netty-common-4.1.82.Final.jar' \
    'io/netty/netty-transport/4.1.82.Final/netty-transport-4.1.82.Final.jar' \
    'io/netty/netty-codec/4.1.82.Final/netty-codec-4.1.82.Final.jar'; do
    CP="$CP:$(find_jar "$dep")"
done

rm -rf build/manual-classes build/manual-resources build/manual-tools build/libs
mkdir -p build/manual-classes build/manual-resources build/manual-tools build/libs
find src/main/java -name '*.java' > build/sources.txt
"$JAVAC" -proc:none -encoding UTF-8 -cp "$CP" -d build/manual-classes @build/sources.txt
cp -R src/main/resources/. build/manual-resources/
MOD_VERSION="$MOD_VERSION" python3 - <<'PY'
from pathlib import Path
for path in Path('build/manual-resources').rglob('*'):
    if path.is_file() and path.suffix in {'.toml', '.mcmeta', '.json'}:
        text = path.read_text(encoding='utf-8')
        text = text.replace('${mod_id}', 'destinyui')
        text = text.replace('${mod_name}', 'Destiny Stone UI')
        import os
        text = text.replace('${mod_version}', os.environ['MOD_VERSION'])
        text = text.replace('${minecraft_version}', '1.20.1')
        text = text.replace('${minecraft_version_range}', '[1.20.1,1.21)')
        text = text.replace('${forge_version}', '47.4.29')
        text = text.replace('${forge_version_range}', '[47,)')
        text = text.replace('${loader_version_range}', '[47,)')
        text = text.replace('${mod_license}', 'All Rights Reserved')
        text = text.replace('${mod_authors}', 'Qinglian')
        text = text.replace('${mod_description}', 'Destiny Stone independent GUI for the East-West Tinkers modpack.')
        path.write_text(text, encoding='utf-8')
PY
cp -R build/manual-resources/. build/manual-classes/
"$JAR" --create --file build/destinyui-dev.jar -C build/manual-classes .
MCP_CONFIG="$MCP_CONFIG" python3 - <<'PY'
import os, zipfile
with zipfile.ZipFile(os.environ['MCP_CONFIG']) as z:
    data = z.read('config/joined.tsrg')
open('build/joined.tsrg', 'wb').write(data)
PY
"$JAVAC" -cp "$ASM_JAR" -d build/manual-tools tools/ReobfMod2.java
"$JAVA" -cp "build/manual-tools:$ASM_JAR" ReobfMod2 \
    "$CLIENT_MAPPINGS" build/joined.tsrg "$CLIENT_NAMED" \
    build/destinyui-dev.jar build/libs/destinyui-$MOD_VERSION.jar "$FORGE_UNIVERSAL"
"$JAR" --describe-module --file build/libs/destinyui-$MOD_VERSION.jar >/dev/null 2>&1 || true
ls -lh build/libs/destinyui-$MOD_VERSION.jar
