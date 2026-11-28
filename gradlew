#!/usr/bin/env sh
set -eu
PROPERTIES="$(dirname "$0")/gradle/wrapper/gradle-wrapper.properties"
DIST_URL="$(sed -n 's/^distributionUrl=//p' "$PROPERTIES" | sed 's/\\:/:/g')"
case "$DIST_URL" in
  https://services.gradle.org/distributions/gradle-*.zip) ;;
  *) echo "Unsupported Gradle distribution URL" >&2; exit 2 ;;
esac
ARCHIVE="${DIST_URL##*/}"
VERSION="${ARCHIVE#gradle-}"
VERSION="${VERSION%.zip}"
VERSION="${VERSION%-bin}"
VERSION="${VERSION%-all}"
CACHE="${GRADLE_USER_HOME:-$HOME/.gradle}/nimatiq-distributions"
GRADLE_HOME="$CACHE/gradle-$VERSION"
if [ ! -x "$GRADLE_HOME/bin/gradle" ]; then
  mkdir -p "$CACHE"
  TMP="$CACHE/gradle-$VERSION.zip"
  if command -v curl >/dev/null 2>&1; then
    curl -fL "$DIST_URL" -o "$TMP"
  elif command -v wget >/dev/null 2>&1; then
    wget -O "$TMP" "$DIST_URL"
  else
    echo "Install curl or wget and unzip before building" >&2
    exit 127
  fi
  unzip -q -o "$TMP" -d "$CACHE"
  rm -f "$TMP"
fi
if command -v aapt2 >/dev/null 2>&1; then
  exec "$GRADLE_HOME/bin/gradle" "-Pandroid.aapt2FromMavenOverride=$(command -v aapt2)" "$@"
fi
exec "$GRADLE_HOME/bin/gradle" "$@"
