#!/usr/bin/env bash
# Keeps the checkout current with origin/master. Runs from Claude Code hooks:
# on session start, and before `run-android` / `run-ios` installs the app.
#
# - Main checkout on master: fast-forward pull. Never merges, rebases or stashes.
# - Worktree or any other branch: fetch only, then report how far behind origin/master it is.
# Always exits 0, so a network or git failure never blocks the session or the install.

event=$(cat | sed -n 's/.*"hook_event_name" *: *"\([^"]*\)".*/\1/p')
cd "${CLAUDE_PROJECT_DIR:-.}" 2>/dev/null || exit 0
git rev-parse --git-dir >/dev/null 2>&1 || exit 0

branch=$(git branch --show-current)
is_main_checkout=false
[ "$(git rev-parse --git-dir)" = "$(git rev-parse --git-common-dir)" ] && is_main_checkout=true

if $is_main_checkout && [ "$branch" = "master" ]; then
  before=$(git rev-parse HEAD)
  if out=$(git pull --ff-only --quiet origin master 2>&1); then
    after=$(git rev-parse HEAD)
    if [ "$before" = "$after" ]; then
      msg="master is up to date with origin."
    else
      msg="Pulled master: $(git rev-list --count "$before..$after") new commit(s) ($(git log --oneline -1 HEAD))."
    fi
  else
    msg="Auto-pull of master failed; working on the local state. git said: $(echo "$out" | tail -1)"
  fi
else
  if git fetch --quiet origin master 2>/dev/null; then
    behind=$(git rev-list --count HEAD..origin/master)
    if [ "$behind" = "0" ]; then
      msg="Fetched origin/master; branch '$branch' already contains it."
    else
      msg="Fetched origin/master; branch '$branch' is $behind commit(s) behind it. Not merged automatically."
    fi
  else
    msg="Could not fetch origin/master (offline?)."
  fi
fi

msg=${msg//\"/\'}
if [ "$event" = "SessionStart" ]; then
  printf '{"systemMessage":"%s","hookSpecificOutput":{"hookEventName":"SessionStart","additionalContext":"%s"}}\n' "$msg" "$msg"
else
  printf '{"systemMessage":"%s"}\n' "$msg"
fi
exit 0
