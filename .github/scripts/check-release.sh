#!/usr/bin/env bash
# Checks that a release tag is ready to publish, before anything is built.
#
#   .github/scripts/check-release.sh v1.2.0
#
# 1. The tag matches the app's version name: v<securo.versionName> (gradle.properties).
# 2. Compared with the previous release tag, these went up:
#    - securo.versionCode (gradle.properties): Android refuses an update with a lower code;
#    - the local database version (SecuroDatabase.kt `version = N`): a release always starts
#      from a fresh cache, rebuilt by the next sync.
# 3. The database version's schema is exported (app-database/schemas/.../<N>.json).
# 4. securo.minimumServer and securo.supportedServer (gradle.properties) name Securo releases,
#    like 0.14.5 and 0.26: Preferences shows the range, since Securo's API doesn't report the
#    server's version.
#
# The first release (no earlier tag) only runs checks 1, 3 and 4.
set -euo pipefail

TAG="${1:?usage: check-release.sh <tag>}"
DB_FILE="app-database/src/main/kotlin/SecuroDatabase.kt"
SCHEMA_DIR="app-database/schemas/com.usesecuro.appdatabase.SecuroDatabase"

fail() { echo "::error::$1"; exit 1; }

# The value of `key=value` in gradle.properties at a revision.
gradle_property() { git show "$1:gradle.properties" | sed -n "s/^$2=//p" | tr -d '[:space:]'; }

# The `version = N` inside @Database(...) at a revision.
db_version() { git show "$1:$DB_FILE" | sed -n 's/^[[:space:]]*version[[:space:]]*=[[:space:]]*\([0-9][0-9]*\),.*/\1/p' | head -1; }

version_name=$(gradle_property "$TAG" securo.versionName)
version_code=$(gradle_property "$TAG" securo.versionCode)
database=$(db_version "$TAG")

[[ "$version_name" =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.]+)?$ ]] ||
    fail "securo.versionName is missing or isn't MAJOR.MINOR.PATCH (like 0.1.0) in gradle.properties."
[[ "$version_code" =~ ^[0-9]+$ ]] || fail "securo.versionCode is missing or not a number in gradle.properties."
[[ "$database" =~ ^[0-9]+$ ]] || fail "Could not read the database version from $DB_FILE."
minimum_server=$(gradle_property "$TAG" securo.minimumServer)
supported_server=$(gradle_property "$TAG" securo.supportedServer)
for server in minimum_server supported_server; do
    [[ "${!server}" =~ ^[0-9]+\.[0-9]+(\.[0-9]+)?$ ]] ||
        fail "securo.${server%_server}Server is missing from gradle.properties or isn't a Securo version (like 0.26)."
done

echo "Tag $TAG: versionName $version_name, versionCode $version_code, database version $database, supports Securo $minimum_server to $supported_server"

[[ "$TAG" == "v$version_name" ]] ||
    fail "Tag $TAG doesn't match securo.versionName ($version_name). Tag the release v$version_name, or change securo.versionName."

git cat-file -e "$TAG:$SCHEMA_DIR/$database.json" 2>/dev/null ||
    fail "$SCHEMA_DIR/$database.json is not committed. Build the app once (Room exports it) and commit the file."

previous=$(git describe --tags --abbrev=0 --match 'v*' "$TAG^" 2>/dev/null || true)
if [[ -z "$previous" ]]; then
    echo "No earlier release tag: first release."
    exit 0
fi

previous_code=$(gradle_property "$previous" securo.versionCode)
previous_database=$(db_version "$previous")
# Releases from before securo.versionCode existed had versionCode = 1.
previous_code=${previous_code:-1}

echo "Previous release $previous: versionCode $previous_code, database version $previous_database"

((version_code > previous_code)) ||
    fail "securo.versionCode ($version_code) must be higher than in $previous ($previous_code)."
((database > previous_database)) ||
    fail "The database version in $DB_FILE ($database) must be higher than in $previous ($previous_database)."

echo "Release checks passed."
