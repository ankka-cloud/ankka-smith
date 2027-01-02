#!/bin/sh
# Keeps some edges running beside the service `ankka local up` started: two, or as many as it is
# told. Each has one meeting's seat and exits when that is over, so each is started again.
cd "$(dirname "$0")/.." || exit
export SMITH_URL="${SMITH_URL:-http://localhost:9000}"
export SMITH_VENUE_KEY="${SMITH_VENUE_KEY:-local-venue}"
export SMITH_SPEECH_VENUES="${SMITH_SPEECH_VENUES:-ws://localhost:8089,ws://localhost:8080}"
export SMITH_SPEECH_VENUE_KEY="${SMITH_SPEECH_VENUE_KEY:-local}"
uv sync --quiet --project edge || exit

keeps() {
  trap 'kill "$edge" 2>/dev/null; exit' TERM
  while :; do
    edge/.venv/bin/smith-edge &
    edge=$!
    wait "$edge"
    sleep 1
  done
}

# Only what this started is stopped with it.
kept=""
trap 'kill $kept 2>/dev/null; wait; exit' INT TERM
n=0
while [ "$n" -lt "${1:-2}" ]; do
  n=$((n + 1))
  keeps &
  kept="$kept $!"
done
wait
