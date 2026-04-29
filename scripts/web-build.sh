#!/usr/bin/env bash
set -euo pipefail

MAVEN_REPO="${MAVEN_REPO:-.m2}"

mvn -f app/pom.xml -Dmaven.repo.local="${MAVEN_REPO}" package -DskipTests "$@"
