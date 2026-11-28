#!/usr/bin/env bash
# Starts all seven services in the background, in dependency order:
# Eureka -> Config Server -> Auth, Election, Voting, Result -> Gateway.
# Logs go to ./logs/<service>.log; stop everything with scripts/stop-all.sh.
# Required env: JWT_SECRET (32+ bytes), DB_PASSWORD (may be empty for trust auth),
# and on first run AUTH_BOOTSTRAP_ADMIN_ID / AUTH_BOOTSTRAP_ADMIN_PASSWORD (20+ chars).
set -euo pipefail
cd "$(dirname "$0")/.."

# Load local development values (local-dev.properties) if present.
source scripts/local-env.sh

: "${JWT_SECRET:?Set JWT_SECRET to a random value of at least 32 bytes}"
export DB_PASSWORD="${DB_PASSWORD-}"

for port in 8761 8888 8080 8081 8082 8083 8000 3000; do
  if lsof -iTCP:"$port" -sTCP:LISTEN > /dev/null 2>&1; then
    echo "Port $port is already in use; stop the old services first (scripts/stop-all.sh)." >&2
    exit 1
  fi
done

mvn -q -B -DskipTests compile dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
CP="target/classes:$(cat target/classpath.txt)"
mkdir -p logs

start() { # name main-class profile port
  echo "Starting $1 on port $4..."
  nohup java -cp "$CP" "$2" --spring.profiles.active="$3" > "logs/$1.log" 2>&1 &
  echo $! > "logs/$1.pid"
}

wait_for() { # name url
  for _ in $(seq 1 90); do
    if curl -sf "$2" > /dev/null; then echo "  $1 is up"; return 0; fi
    sleep 1
  done
  echo "  $1 did not start; see logs/$1.log" >&2
  exit 1
}

start eureka   com.civicvote.eureka.EurekaServerApplication     eureka   8761
wait_for eureka http://localhost:8761/actuator/health
start config   com.civicvote.config.ConfigServerApplication     config   8888
wait_for config http://localhost:8888/actuator/health

start auth     com.civicvote.auth.AuthServiceApplication         auth     8080
start election com.civicvote.election.ElectionServiceApplication election 8081
start voting   com.civicvote.voting.VotingServiceApplication     voting   8082
start result   com.civicvote.result.ResultServiceApplication     result   8083
for s in auth:8080 election:8081 voting:8082 result:8083; do
  wait_for "${s%%:*}" "http://localhost:${s##*:}/actuator/health"
done

start gateway  com.civicvote.gateway.ApiGatewayApplication       gateway  8000
wait_for gateway http://localhost:8000/actuator/health

echo "Waiting for Eureka registrations..."
for _ in $(seq 1 60); do
  apps=$(curl -s -H 'Accept: application/json' http://localhost:8761/eureka/apps \
    | grep -o '"name":"[A-Z-]*"' | sort -u | wc -l | tr -d ' ' || true)
  [ "$apps" -ge 6 ] && break
  sleep 2
done
curl -s -H 'Accept: application/json' http://localhost:8761/eureka/apps | grep -o '"name":"[A-Z-]*"' | sort -u || true
echo "Starting web frontend on port 3000..."
nohup python3 -m http.server 3000 --bind 127.0.0.1 --directory frontend > logs/frontend.log 2>&1 &
echo $! > logs/frontend.pid
wait_for frontend http://localhost:3000/index.html

echo "All services are running. Gateway: http://localhost:8000  Frontend: http://localhost:3000"
