#!/usr/bin/env bash
# Shows on the run's own page why Gradle failed, so that nobody has to search through the log.
# Usage: explain-failure.sh <file with Gradle's output>

show() {
  message=$(sed -e 's/%/%25/g' -e 's/\r//g' | sed -z 's/\n/%0A/g')
  echo "::error title=Why it failed::$message"
}
export -f show

# For tests on an emulator, Gradle only says that some failed. The details are in its reports.
failed_tests() {
  find app/build/outputs/androidTest-results -name '*.xml' -exec cat {} + 2> /dev/null |
    awk '/<testcase/ { test = $0 } /<failure/ { print test; lines = 8 } lines-- > 0 { print substr($0, 1, 600) }'
}

# GitHub shows up to ten messages per step, and cuts each one off at 4096 characters.
{ failed_tests; awk '/error: |Error: |FAILED|^\* What went wrong/ { found = 1 } found' "$1"; } |
  grep -vE '^$|^> Task [^ ]+( [A-Z-]+)?$|^\* Try:|^> Run with --|^> Get more help' |
  head -c 35000 |
  split --line-bytes=3500 --filter='bash -c show'
