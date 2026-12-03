#!/usr/bin/env bash
# Auto-stage, commit, and push kv-tube changes to all 4 git forges:
#   git.khoavo.myds.me, git.khoavo.vndns.net, gitlab.khoavo.myds.me, github.com
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$REPO_ROOT"

REPO_SLUG="${REPO_SLUG:-vndangkhoa/kv-tube}"
GIT_USER="${GIT_USER:-vndangkhoa}"

MESSAGE=""
TAG_NAME=""
PUSH_ALL_TAGS=0
STAGE_MODE="all"
WATCH_MODE=0
WATCH_INTERVAL=15
DRY_RUN=0
STOP_WATCH=0
ASKPASS_FILE=""

cleanup() {
  rm -f "${ASKPASS_FILE:-}"
}
on_signal() {
  STOP_WATCH=1
  cleanup
  exit 0
}
trap cleanup EXIT
trap on_signal INT TERM

usage() {
  cat <<'EOF'
Usage: ./auto-push.sh [options] [commit-message]

Automate staging, secret checking, committing, and pushing kv-tube to all 4 forges
(git.khoavo.myds.me, git.khoavo.vndns.net, gitlab.khoavo.myds.me, github.com).

Options:
  -m, --message <msg>   Commit message (auto-generated from changed files if omitted)
  -t, --tag <tag>       Create/update tag <tag> on HEAD and push it to all 4 forges
      --tags            Push all local tags to all 4 forges
  -a, --all             Stage all changes including untracked files (default)
  -u, --tracked-only    Stage tracked files only (git add -u)
  -w, --watch [secs]    Poll working tree every N seconds (default: 15) and auto-push
  -n, --dry-run         Show planned commit/push actions without changing git state
  -h, --help            Show this help message

Environment overrides:
  SECRETS_FILE          Explicit secrets env file path
  REPO_SLUG             Target owner/repo slug (default: vndangkhoa/kv-tube)
  GIT_USER              Username for token auth (default: vndangkhoa)
EOF
}

die() {
  echo "ERROR: $*" >&2
  exit 1
}

while [ "$#" -gt 0 ]; do
  case "$1" in
    -m|--message)
      [ "$#" -ge 2 ] || die "$1 requires an argument"
      MESSAGE="$2"
      shift 2
      ;;
    -t|--tag)
      [ "$#" -ge 2 ] || die "$1 requires an argument"
      TAG_NAME="$2"
      shift 2
      ;;
    --tags)
      PUSH_ALL_TAGS=1
      shift
      ;;
    -a|--all)
      STAGE_MODE="all"
      shift
      ;;
    -u|--tracked-only)
      STAGE_MODE="tracked"
      shift
      ;;
    -w|--watch)
      WATCH_MODE=1
      if [ "${2:-}" != "" ] && [[ "${2:-}" =~ ^[0-9]+$ ]]; then
        WATCH_INTERVAL="$2"
        shift 2
      else
        shift
      fi
      ;;
    -n|--dry-run)
      DRY_RUN=1
      shift
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    --)
      shift
      if [ "$#" -gt 0 ] && [ -z "$MESSAGE" ]; then
        MESSAGE="$*"
      fi
      break
      ;;
    -*)
      die "unknown option: $1 (see --help)"
      ;;
    *)
      if [ -z "$MESSAGE" ]; then
        MESSAGE="$1"
      else
        MESSAGE="$MESSAGE $1"
      fi
      shift
      ;;
  esac
done

[[ "$WATCH_INTERVAL" =~ ^[1-9][0-9]*$ ]] || die "watch interval must be a positive integer (got: $WATCH_INTERVAL)"

detect_secrets_file() {
  local candidate
  for candidate in \
    "${SECRETS_FILE:-}" \
    "/config/.secrets/.secrets.env" \
    "$(dirname "$REPO_ROOT")/.secrets.env" \
    "/mnt/data/Package Center/.secrets.env"; do
    if [ -n "$candidate" ] && [ -f "$candidate" ]; then
      printf '%s\n' "$candidate"
      return 0
    fi
  done
  return 1
}

RESOLVED_SECRETS_FILE=""
load_secrets() {
  if RESOLVED_SECRETS_FILE="$(detect_secrets_file)"; then
    set -a
    # shellcheck disable=SC1090
    source "$RESOLVED_SECRETS_FILE"
    set +a
  fi
}

ensure_askpass() {
  [ -n "$ASKPASS_FILE" ] && [ -f "$ASKPASS_FILE" ] && return 0
  ASKPASS_FILE="$(mktemp)"
  chmod 700 "$ASKPASS_FILE"
  cat >"$ASKPASS_FILE" <<'EOF'
#!/usr/bin/env sh
case "${1:-}" in
  *Username*|*username*) printf '%s\n' "${ASKPASS_USER:-vndangkhoa}" ;;
  *) printf '%s\n' "${ASKPASS_TOKEN:-}" ;;
esac
EOF
}

get_status_lines() {
  if [ "$STAGE_MODE" = "tracked" ]; then
    git -c core.quotePath=false status --porcelain --untracked-files=no
  else
    git -c core.quotePath=false status --porcelain -uall
  fi
}

extract_status_files() {
  local line path
  while IFS= read -r line; do
    [ -z "$line" ] && continue
    path="${line:3}"
    if [[ "$path" == *" -> "* ]]; then
      path="${path##* -> }"
    fi
    printf '%s\n' "$path"
  done
}

check_secret_guard() {
  local f forbidden=()
  local re='(^|/)(\.env(\..*)?|\.secrets.*|cookies\.txt|credentials\.json|.*\.pem|.*\.key|.*\.p12|.*\.jks|id_ed25519.*|id_rsa.*)$'
  for f in "$@"; do
    [[ "$f" == *.example* || "$f" == ".env.example" || "$f" == "cookies.example.txt" ]] && continue
    if [[ "$f" =~ $re ]]; then
      forbidden+=("$f")
    fi
  done
  if [ "${#forbidden[@]}" -gt 0 ]; then
    if [ "$DRY_RUN" -eq 0 ]; then
      git reset -q
    fi
    die "refusing to commit potential secret file(s): ${forbidden[*]}"
  fi
}

scope_for_path() {
  case "$1" in
    android-app/*) echo "android" ;;
    android-tv/*)  echo "android-tv" ;;
    ios-app/*)     echo "ios" ;;
    frontend/*)    echo "frontend" ;;
    backend/*)     echo "backend" ;;
    companion/*)   echo "companion" ;;
    */*)           echo "${1%%/*}" ;;
    *)             echo "root" ;;
  esac
}

generate_commit_message() {
  local files=("$@")
  local count="${#files[@]}"
  local scopes=() names=() seen="|" s f b

  for f in "${files[@]}"; do
    s="$(scope_for_path "$f")"
    if [[ "$seen" != *"|$s|"* ]] && [ "${#scopes[@]}" -lt 3 ]; then
      scopes+=("$s")
      seen="${seen}${s}|"
    fi
    b="$(basename "$f")"
    if [ "${#names[@]}" -lt 3 ]; then
      names+=("$b")
    fi
  done

  local scope_str
  scope_str="$(IFS=,; echo "${scopes[*]}")"
  if [ "$count" -eq 1 ]; then
    printf 'chore(%s): update %s\n' "$scope_str" "${names[0]}"
  else
    local list_str
    list_str="$(printf '%s, ' "${names[@]}")"
    list_str="${list_str%, }"
    if [ "$count" -gt 3 ]; then
      list_str="${list_str}, ..."
    fi
    printf 'chore(%s): update %d files (%s)\n' "$scope_str" "$count" "$list_str"
  fi
}

push_forge() {
  local name="$1" url="$2" token="${3:-}" branch="$4"
  local refs=("refs/heads/$branch")
  [ -n "$TAG_NAME" ] && refs+=("+refs/tags/$TAG_NAME")
  [ "$PUSH_ALL_TAGS" -eq 1 ] && refs+=("--tags")

  if [ "$DRY_RUN" -eq 1 ]; then
    echo "  [dry-run] $name -> $url (${refs[*]})"
    return 0
  fi

  if [ -n "$token" ]; then
    ensure_askpass
    if GIT_TERMINAL_PROMPT=0 GIT_ASKPASS="$ASKPASS_FILE" ASKPASS_USER="$GIT_USER" ASKPASS_TOKEN="$token" \
      git -c credential.helper= push "$url" "${refs[@]}"; then
      return 0
    fi
  else
    if GIT_TERMINAL_PROMPT=0 git push "$url" "${refs[@]}"; then
      return 0
    fi
  fi
  return 1
}

run_once() {
  local branch
  branch="$(git symbolic-ref --short HEAD 2>/dev/null)" || die "detached HEAD; checkout a branch before running"

  local status_output
  status_output="$(get_status_lines)"

  local changed_files=()
  if [ -n "$status_output" ]; then
    while IFS= read -r line; do
      [ -n "$line" ] && changed_files+=("$line")
    done < <(printf '%s\n' "$status_output" | extract_status_files)
  fi

  if [ "${#changed_files[@]}" -gt 0 ]; then
    if [ "$DRY_RUN" -eq 1 ]; then
      check_secret_guard "${changed_files[@]}"
      local planned_msg="$MESSAGE"
      [ -n "$planned_msg" ] || planned_msg="$(generate_commit_message "${changed_files[@]}")"
      echo "[dry-run] secrets file: ${RESOLVED_SECRETS_FILE:-none (using system git credentials)}"
      echo "[dry-run] branch: $branch | stage mode: $STAGE_MODE"
      echo "[dry-run] files (${#changed_files[@]}): ${changed_files[*]}"
      echo "[dry-run] commit message: $planned_msg"
    else
      if [ "$STAGE_MODE" = "tracked" ]; then
        git add -u
      else
        git add -A
      fi

      local staged_files=()
      while IFS= read -r line; do
        [ -n "$line" ] && staged_files+=("$line")
      done < <(git -c core.quotePath=false diff --cached --name-only)

      if [ "${#staged_files[@]}" -gt 0 ]; then
        check_secret_guard "${staged_files[@]}"
        local commit_msg="$MESSAGE"
        [ -n "$commit_msg" ] || commit_msg="$(generate_commit_message "${staged_files[@]}")"
        git commit -m "$commit_msg"
      else
        echo "No uncommitted changes — syncing current branch ($branch) to all forges."
      fi
    fi
  else
    echo "No uncommitted changes — syncing current branch ($branch) to all forges."
    [ "$DRY_RUN" -eq 1 ] && echo "[dry-run] secrets file: ${RESOLVED_SECRETS_FILE:-none (using system git credentials)}"
  fi

  if [ -n "$TAG_NAME" ]; then
    if [ "$DRY_RUN" -eq 1 ]; then
      echo "[dry-run] tag: $TAG_NAME -> HEAD"
    else
      git tag -f "$TAG_NAME"
    fi
  fi

  local forges=(
    "forgejo-myds|https://git.khoavo.myds.me/${REPO_SLUG}.git|${FORGEJO_TOKEN:-}"
    "forgejo-vndns|https://git.khoavo.vndns.net/${REPO_SLUG}.git|${FORGEJO_TOKEN:-}"
    "gitlab|https://gitlab.khoavo.myds.me/${REPO_SLUG}.git|${GITLAB_PAT:-}"
    "github|https://github.com/${REPO_SLUG}.git|${GITHUB_PAT:-}"
  )

  local entry name url token status_list=() failures=0
  for entry in "${forges[@]}"; do
    IFS='|' read -r name url token <<<"$entry"
    echo "Pushing to $name ($url)..."
    if push_forge "$name" "$url" "$token" "$branch"; then
      status_list+=("$name=OK")
    else
      status_list+=("$name=FAIL")
      failures=$((failures + 1))
    fi
  done

  echo "Push summary: ${status_list[*]}"
  return "$failures"
}

load_secrets

if [ "$WATCH_MODE" -eq 1 ]; then
  echo "Watching $REPO_ROOT every ${WATCH_INTERVAL}s (mode: $STAGE_MODE, dry-run: $DRY_RUN)..."
  pending_snapshot=""
  while [ "$STOP_WATCH" -eq 0 ]; do
    cur_snapshot="$(get_status_lines)"
    if [ -n "$cur_snapshot" ]; then
      if [ "$cur_snapshot" = "$pending_snapshot" ]; then
        echo "[$(date '+%H:%M:%S')] Changes settled; running commit & push..."
        run_once || echo "WARN: push cycle finished with errors; will retry on next change." >&2
        pending_snapshot=""
      else
        pending_snapshot="$cur_snapshot"
        echo "[$(date '+%H:%M:%S')] Changes detected; waiting ${WATCH_INTERVAL}s to settle..."
      fi
    else
      pending_snapshot=""
    fi
    sleep "$WATCH_INTERVAL"
  done
else
  run_once
fi
