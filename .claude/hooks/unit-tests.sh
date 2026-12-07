#!/usr/bin/env bash
# Stop hook: runs the unit tests when files under src/ changed since the last green run.
# Exit code 2 shows the failure to the agent so it can fix it before reporting.
cd "$CLAUDE_PROJECT_DIR" || exit 0

# git-path works in worktrees too, where .git is a file
passed_file=$(git rev-parse --git-path claude-src-passed)
failed_file=$(git rev-parse --git-path claude-src-failed)

# Hash of the names and contents of the files under src/; commits do not change it
current=$(find src -type f -print0 | sort -z | xargs -0 sha1sum | git hash-object --stdin)

if [ "$(cat "$passed_file" 2>/dev/null)" = "$current" ]; then
    exit 0
fi

# The agent was already told about this exact failure in this turn: let it stop and report it
if grep -q '"stop_hook_active": *true' && [ "$(cat "$failed_file" 2>/dev/null)" = "$current" ]; then
    exit 0
fi

if output=$(./mvnw -q test 2>&1); then
    echo "$current" > "$passed_file"
    exit 0
fi

echo "$current" > "$failed_file"
echo "Unit tests failed:" >&2
echo "$output" | tail -40 >&2
exit 2
