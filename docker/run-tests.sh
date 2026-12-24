#!/usr/bin/env bash
# Runs the suite, then builds the Allure report whatever the outcome,
# and exits with the suite's status so a failing test fails the build.
set -u

mvn -B test -Dapi.baseUrl="${API_BASE_URL}"
status=$?

mvn -B -q allure:report || echo "The Allure report could not be built" >&2

exit "${status}"
