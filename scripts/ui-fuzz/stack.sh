#!/usr/bin/env bash
# UI 퍼징용 격리 스택: stack.sh up | down | status | logs [service]
set -euo pipefail
cd "$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
export NGINX_PORT="${FUZZ_API_PORT:-18080}" MYSQL_PORT="${FUZZ_MYSQL_PORT:-13306}" REDIS_PORT="${FUZZ_REDIS_PORT:-16379}"
export PUSH_PORT="${FUZZ_PUSH_PORT:-18081}" SCOUTER_WEB_PORT=16180 SCOUTER_COLLECTOR_PORT=16100
compose() { docker compose -p coin-zzickmock-fuzz -f docker-compose.yml -f scripts/ui-fuzz/compose.fuzz.yml "$@"; }
case "${1:-status}" in
  up) compose up -d --build --wait mysql redis scouter-collector backend push-app nginx ;;
  down) compose down -v ;; # 퍼징 전용 volume만 지운다
  status) compose ps; curl -fsS "http://localhost:$NGINX_PORT/actuator/health" || echo "backend: DOWN" ;;
  logs) compose logs --no-color --tail "${LINES_MAX:-200}" "${2:-backend}" ;;
  *) echo "usage: $0 up|down|status|logs [service]" >&2; exit 2 ;;
esac
