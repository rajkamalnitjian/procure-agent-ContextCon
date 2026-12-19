#!/usr/bin/env bash
# Starts the ProcureAgent demo locally with one command.
#
#   ./start.sh            MySQL in Docker, backend and web app on this machine (hot reload)
#   ./start.sh --reset    same, but wipe the database first for a clean demo
#   ./start.sh --docker   everything in Docker (no Java, Maven or Node needed)
#
# Ctrl-C stops everything it started. MySQL data is kept between runs unless you pass --reset.

set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

MODE=local
RESET=0
OPEN_BROWSER=1
LOG_DIR="$ROOT/logs"
BACKEND_PORT=8080
WEB_PORT=5173
DOCKER_WEB_PORT=3000

# ---------- output helpers ----------
if [ -t 1 ]; then
  BOLD=$'\033[1m'; DIM=$'\033[2m'; RED=$'\033[31m'; GREEN=$'\033[32m'; YELLOW=$'\033[33m'; RESET_C=$'\033[0m'
else
  BOLD=""; DIM=""; RED=""; GREEN=""; YELLOW=""; RESET_C=""
fi
info() { printf '%s==>%s %s\n' "$GREEN" "$RESET_C" "$*"; }
warn() { printf '%s!!%s  %s\n' "$YELLOW" "$RESET_C" "$*" >&2; }
die()  { printf '%sxx%s  %s\n' "$RED" "$RESET_C" "$*" >&2; exit 1; }

usage() {
  sed -n '2,8p' "$0" | sed 's/^# \{0,1\}//'
  cat <<EOF

Options:
  --docker     Run backend and web in Docker too (web on http://localhost:$DOCKER_WEB_PORT)
  --reset      Delete the MySQL volume first, so the demo starts from the seed data
  --no-open    Don't open the browser
  -h, --help   Show this help
EOF
}

for arg in "$@"; do
  case "$arg" in
    --docker) MODE=docker ;;
    --reset) RESET=1 ;;
    --no-open) OPEN_BROWSER=0 ;;
    -h|--help) usage; exit 0 ;;
    *) usage; die "Unknown option: $arg" ;;
  esac
done

# ---------- checks ----------
port_in_use() { lsof -nP -iTCP:"$1" -sTCP:LISTEN >/dev/null 2>&1; }

wait_for_url() { # url, seconds, label, [pid to watch]
  local url=$1 secs=$2 label=$3 pid=${4:-} i=0
  printf '    waiting for %s ' "$label"
  until curl -fsS -o /dev/null "$url" 2>/dev/null; do
    if [ -n "$pid" ] && ! kill -0 "$pid" 2>/dev/null; then echo; return 1; fi
    i=$((i + 2))
    if [ "$i" -ge "$secs" ]; then echo; return 1; fi
    printf '.'
    sleep 2
  done
  printf ' %sready%s\n' "$GREEN" "$RESET_C"
}

ensure_docker() {
  command -v docker >/dev/null 2>&1 || die "Docker is not installed. Install Docker Desktop: https://www.docker.com/products/docker-desktop/"
  if docker info >/dev/null 2>&1; then return; fi
  if [ "$(uname)" = "Darwin" ] && [ -d "/Applications/Docker.app" ]; then
    info "Docker is not running; starting Docker Desktop"
    open -a Docker
    local i=0
    printf '    waiting for Docker '
    until docker info >/dev/null 2>&1; do
      i=$((i + 2)); [ "$i" -ge 120 ] && { echo; die "Docker did not start within 2 minutes. Start Docker Desktop and run this again."; }
      printf '.'; sleep 2
    done
    printf ' %sready%s\n' "$GREEN" "$RESET_C"
  else
    die "Docker is not running. Start it and run this again."
  fi
}

if docker compose version >/dev/null 2>&1; then
  COMPOSE=(docker compose)
elif command -v docker-compose >/dev/null 2>&1; then
  COMPOSE=(docker-compose)
else
  COMPOSE=()
fi

load_env() {
  if [ ! -f .env ]; then
    cp .env.example .env
    info "Created .env from .env.example (add ANTHROPIC_API_KEY there to use Claude)"
  fi
  # Export each KEY=value from .env, unless the caller already set KEY (even to empty). So
  # `ANTHROPIC_API_KEY= ./start.sh` forces scripted mode, which the e2e tests rely on.
  local key value
  while IFS= read -r line || [ -n "$line" ]; do
    case "$line" in ''|\#*) continue ;; esac
    key=${line%%=*}
    value=${line#*=}
    value=${value%\"}; value=${value#\"}; value=${value%\'}; value=${value#\'}
    case "$key" in *[!A-Za-z0-9_]*|'') continue ;; esac
    if [ -z "${!key+set}" ]; then export "$key=$value"; fi
  done < .env
  if is_ollama_url "${LLM_BASE_URL:-}" && [ -z "${LLM_AUTH_TOKEN:-}" ]; then
    check_ollama
  elif [ -n "${LLM_BASE_URL:-}" ] && [ -n "${LLM_AUTH_TOKEN:-}${ANTHROPIC_API_KEY:-}" ]; then
    local via=${LLM_BASE_URL#*://}; via=${via%%/*}
    info "Agent mode: ${BOLD}LLM${RESET_C} via ${via} (agent ${CLAUDE_AGENT_MODEL:-claude-sonnet-5-5}, fast ${CLAUDE_FAST_MODEL:-claude-haiku-5-5})"
    case "$LLM_BASE_URL" in
      *groq.com*) info "Groq free tier: about 8K tokens a minute, so the agent may pause to wait out the limit." ;;
    esac
  elif [ -n "${LLM_BASE_URL:-}" ]; then
    case "$LLM_BASE_URL" in
      *groq.com*) die "LLM_AUTH_TOKEN is empty: put your Groq key (gsk_...) in .env. Get one free at https://console.groq.com/keys, or clear LLM_BASE_URL for scripted mode." ;;
      *openrouter.ai*) die "LLM_AUTH_TOKEN is empty: put your OpenRouter key in .env (https://openrouter.ai/keys), or clear LLM_BASE_URL for scripted mode." ;;
      *) warn "LLM_BASE_URL is set but LLM_AUTH_TOKEN is empty; the backend will send no key to ${LLM_BASE_URL}" ;;
    esac
  elif [ -n "${ANTHROPIC_API_KEY:-}" ]; then
    info "Agent mode: ${BOLD}Claude${RESET_C} (${CLAUDE_AGENT_MODEL:-claude-sonnet-5-5})"
  else
    info "Agent mode: ${BOLD}scripted${RESET_C} (no LLM key in .env; the full flow still works offline)"
  fi
  if [ -n "${CRUSTDATA_API_KEY:-}" ]; then
    info "Suppliers: ${BOLD}real companies via Crustdata${RESET_C} (about 2 credits a request, cached 24h)"
  elif [ "${CRUSTDATA_SNAPSHOTS:-false}" = true ]; then
    info "Suppliers: Crustdata snapshots (offline) plus the catalog"
  else
    info "Suppliers: internal catalog only (set CRUSTDATA_API_KEY in .env for real suppliers)"
  fi
}

# A local Ollama: port 11434, or a localhost / host.docker.internal address.
is_ollama_url() {
  case "$1" in
    *:11434*|http://localhost*|http://127.0.0.1*|http://host.docker.internal*) return 0 ;;
    *) return 1 ;;
  esac
}

# Checks Ollama is running and has the configured models, then fixes the address for the mode.
check_ollama() {
  local host_url=${LLM_BASE_URL/host.docker.internal/localhost}
  host_url=${host_url%/}
  local tags_url=${host_url%/v1}
  local agent=${CLAUDE_AGENT_MODEL:-} fast=${CLAUDE_FAST_MODEL:-}
  [ -n "$agent" ] || die "Set CLAUDE_AGENT_MODEL in .env to an Ollama model (see: ollama list)."
  [ -n "$fast" ] || fast=$agent
  local tags
  if ! tags=$(curl -fsS -m 5 "$tags_url/api/tags" 2>/dev/null); then
    die "Ollama is not answering at $host_url. Start it (open -a Ollama, or: ollama serve), or clear LLM_BASE_URL for scripted mode."
  fi
  local m
  for m in "$agent" "$fast"; do
    # Ollama names models name:tag; a bare name means :latest.
    case "$m" in *:*) ;; *) m="$m:latest" ;; esac
    if ! printf '%s' "$tags" | grep -q "\"name\":\"$m\""; then
      die "Ollama has no model '$m'. Pull it (ollama pull $m) or pick one from: ollama list"
    fi
  done
  # The backend runs on the host in local mode and in a container with --docker.
  if [ "$MODE" = docker ]; then
    export LLM_BASE_URL=${host_url/localhost/host.docker.internal}
    LLM_BASE_URL=${LLM_BASE_URL/127.0.0.1/host.docker.internal}
  else
    export LLM_BASE_URL=$host_url
  fi
  export CLAUDE_FAST_MODEL=$fast
  info "Agent mode: ${BOLD}LLM${RESET_C} via local Ollama at ${LLM_BASE_URL} (agent $agent, fast $fast)"
}

find_maven() {
  if command -v mvn >/dev/null 2>&1; then command -v mvn; return; fi
  # Fall back to a Maven that another project's wrapper already downloaded.
  local found
  found=$(ls -d "$HOME"/.m2/wrapper/dists/apache-maven-*/*/apache-maven-*/bin/mvn \
              "$HOME"/.m2/wrapper/dists/apache-maven-*/apache-maven-*/bin/mvn 2>/dev/null | sort -V | tail -1 || true)
  [ -n "$found" ] && [ -x "$found" ] && echo "$found"
}

check_java() {
  command -v java >/dev/null 2>&1 || die "Java 21+ is needed for local mode (or run ./start.sh --docker)."
  local major
  major=$(java -version 2>&1 | head -1 | sed -E 's/.*version "([0-9]+).*/\1/')
  [ "${major:-0}" -ge 21 ] 2>/dev/null || die "Java 21+ is needed, found Java $major (or run ./start.sh --docker)."
}

wait_for_mysql() {
  local id i=0
  id=$("${COMPOSE[@]}" ps -q mysql)
  printf '    waiting for MySQL '
  until [ "$(docker inspect --format '{{.State.Health.Status}}' "$id" 2>/dev/null)" = "healthy" ]; do
    i=$((i + 2)); [ "$i" -ge 120 ] && { echo; die "MySQL did not become healthy. See: ${COMPOSE[*]} logs mysql"; }
    printf '.'; sleep 2
  done
  printf ' %sready%s\n' "$GREEN" "$RESET_C"
}

open_browser() {
  [ "$OPEN_BROWSER" = 1 ] || return 0
  if command -v open >/dev/null 2>&1; then open "$1"
  elif command -v xdg-open >/dev/null 2>&1; then xdg-open "$1" >/dev/null 2>&1
  fi
}

banner() { # web url
  cat <<EOF

${BOLD}ProcureAgent is running${RESET_C}
  App      $1
  API      http://localhost:$BACKEND_PORT/api/v1
  Logs     $2

${BOLD}Demo users${RESET_C} (switcher, top right)
  Arjun   requester, ENG        Meera  manager of Arjun
  Neha    requester, OPS        Rohan  manager of Neha
  Kavya   finance, owns escalations

${BOLD}Try${RESET_C}: as Arjun, "Need 20 laptops for the new Bangalore hires, 16GB RAM, under ₹15L total, by Jan 20",
     then approve as Meera. The README has the full 3-minute script.

${DIM}Press Ctrl-C to stop.${RESET_C}
EOF
}

# ---------- shared setup ----------
[ ${#COMPOSE[@]} -gt 0 ] || die "Docker Compose is not available. Install Docker Desktop."
ensure_docker
load_env

if [ "$RESET" = 1 ]; then
  warn "Resetting: deleting the MySQL volume (all requests, orders and payments) and starting from seed data"
  "${COMPOSE[@]}" down -v --remove-orphans >/dev/null 2>&1 || true
fi

# ---------- docker mode ----------
if [ "$MODE" = docker ]; then
  for p in 3306 "$BACKEND_PORT" "$DOCKER_WEB_PORT"; do
    if port_in_use "$p" && [ -z "$("${COMPOSE[@]}" ps -q 2>/dev/null)" ]; then
      die "Port $p is already in use by another program. Stop it and run this again."
    fi
  done
  info "Building and starting MySQL, backend and web in Docker (the first build takes a few minutes)"
  "${COMPOSE[@]}" up --build -d
  stop_docker() { echo; info "Stopping containers (data is kept)"; "${COMPOSE[@]}" stop >/dev/null 2>&1 || true; }
  trap stop_docker EXIT
  trap 'exit 130' INT TERM
  wait_for_url "http://localhost:$BACKEND_PORT/actuator/health" 300 "backend" \
    || die "Backend did not start. See: ${COMPOSE[*]} logs backend"
  wait_for_url "http://localhost:$DOCKER_WEB_PORT" 60 "web app" || die "Web app did not start. See: ${COMPOSE[*]} logs web"
  banner "http://localhost:$DOCKER_WEB_PORT" "${COMPOSE[*]} logs -f backend"
  open_browser "http://localhost:$DOCKER_WEB_PORT"
  "${COMPOSE[@]}" logs -f --since 0s backend web
  exit 0
fi

# ---------- local mode ----------
check_java
MVN=$(find_maven) || true
[ -n "${MVN:-}" ] || die "Maven not found. Install it (brew install maven) or run ./start.sh --docker."
command -v npm >/dev/null 2>&1 || die "Node.js and npm are needed for local mode (or run ./start.sh --docker)."

for p in "$BACKEND_PORT" "$WEB_PORT"; do
  port_in_use "$p" && die "Port $p is already in use (an old run?). Stop it, e.g. kill \$(lsof -t -iTCP:$p -sTCP:LISTEN)"
done
if port_in_use 3306 && [ -z "$("${COMPOSE[@]}" ps -q mysql 2>/dev/null)" ]; then
  die "Port 3306 is used by another MySQL. Stop it so the demo database can start."
fi

mkdir -p "$LOG_DIR"
BACKEND_PID=""
WEB_PID=""

kill_tree() { # kills a process and all its children (mvn forks the Java app)
  local pid=$1 child
  for child in $(pgrep -P "$pid" 2>/dev/null); do kill_tree "$child"; done
  kill "$pid" 2>/dev/null || true
}

cleanup() {
  trap - EXIT INT TERM
  echo
  info "Stopping"
  if [ -n "$WEB_PID" ]; then kill_tree "$WEB_PID"; fi
  if [ -n "$BACKEND_PID" ]; then kill_tree "$BACKEND_PID"; fi
  "${COMPOSE[@]}" stop mysql >/dev/null 2>&1 || true
  info "Stopped (MySQL data is kept; use --reset for a clean demo)"
}
trap cleanup EXIT
trap 'exit 130' INT TERM

info "Starting MySQL"
"${COMPOSE[@]}" up -d mysql >/dev/null
wait_for_mysql

info "Starting backend (logs: logs/backend.log)"
(cd backend && exec "$MVN" -B -q spring-boot:run) >"$LOG_DIR/backend.log" 2>&1 &
BACKEND_PID=$!

if [ ! -d web/node_modules ] || [ web/package-lock.json -nt web/node_modules ]; then
  info "Installing web dependencies"
  (cd web && npm ci --no-audit --no-fund >"$LOG_DIR/npm-install.log" 2>&1) \
    || die "npm ci failed. See logs/npm-install.log"
fi

if ! wait_for_url "http://localhost:$BACKEND_PORT/actuator/health" 300 "backend (first run downloads dependencies)" "$BACKEND_PID"; then
  warn "Backend failed to start. Last lines of logs/backend.log:"
  tail -25 "$LOG_DIR/backend.log" >&2
  exit 1
fi

info "Starting web app (logs: logs/web.log)"
(cd web && exec npm run dev -- --port "$WEB_PORT" --strictPort) >"$LOG_DIR/web.log" 2>&1 &
WEB_PID=$!
if ! wait_for_url "http://localhost:$WEB_PORT" 60 "web app" "$WEB_PID"; then
  warn "Web app failed to start. Last lines of logs/web.log:"
  tail -25 "$LOG_DIR/web.log" >&2
  exit 1
fi

banner "http://localhost:$WEB_PORT" "logs/backend.log, logs/web.log"
open_browser "http://localhost:$WEB_PORT"

# Stay up while both processes live; if one dies, say which and stop the rest.
while true; do
  if ! kill -0 "$BACKEND_PID" 2>/dev/null; then
    warn "Backend stopped. Last lines of logs/backend.log:"; tail -25 "$LOG_DIR/backend.log" >&2; exit 1
  fi
  if ! kill -0 "$WEB_PID" 2>/dev/null; then
    warn "Web app stopped. Last lines of logs/web.log:"; tail -25 "$LOG_DIR/web.log" >&2; exit 1
  fi
  sleep 2
done
