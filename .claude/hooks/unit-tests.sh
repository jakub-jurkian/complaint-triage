#!/usr/bin/env bash
# Stop hook: runs the unit tests when files under src/ changed since the last run.
# Exit code 2 shows the failure to the agent so it can fix it before reporting.
cd "$CLAUDE_PROJECT_DIR" || exit 0

state_file=.git/claude-src-state
current=$({
    git diff HEAD -- src
    git ls-files --others --exclude-standard -z -- src | xargs -0 -r git hash-object
} | git hash-object --stdin)

if [ -f "$state_file" ] && [ "$(cat "$state_file")" = "$current" ]; then
    exit 0
fi
echo "$current" > "$state_file"

if ! output=$(./mvnw -q test 2>&1); then
    echo "Unit tests failed:" >&2
    echo "$output" | tail -40 >&2
    exit 2
fi
