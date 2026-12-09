#!/usr/bin/env bash
set -euo pipefail

version=$(sed -n 's/^val minestomVersion = "\(.*\)"$/\1/p' build.gradle.kts)
[ -n "$version" ] || { echo "minestomVersion not found in build.gradle.kts" >&2; exit 1; }

repo="${MAVEN_REPO_LOCAL:-$HOME/.m2/repository}"
for artifact in minestom testing; do
  dir="$repo/net/minestom/$artifact/$version"
  mkdir -p "$dir"
  for ext in pom jar module; do
    file="$artifact-$version.$ext"
    curl -fsSL -o "$dir/$file" "https://repo1.maven.org/maven2/net/minestom/$artifact/$version/$file"
  done
  echo "seeded net.minestom:$artifact:$version"
done
