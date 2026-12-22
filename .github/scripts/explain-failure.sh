#!/usr/bin/env bash
# Shows on the run's own page why Gradle failed, so that nobody has to search through the log.
# Usage: explain-failure.sh <file with Gradle's output>

show() {
  message=$(sed -e 's/%/%25/g' -e 's/\r//g' | sed -z 's/\n/%0A/g')
  echo "::error title=Why it failed::$message"
}
export -f show

# GitHub shows up to ten messages per step, and cuts each one off at 4096 characters.
awk '/error: |Error: |FAILED|^\* What went wrong/ { found = 1 } found' "$1" |
  grep -vE '^$|^> Task [^ ]+( [A-Z-]+)?$|^\* Try:|^> Run with --|^> Get more help' |
  head -c 35000 |
  split --line-bytes=3500 --filter='bash -c show'
