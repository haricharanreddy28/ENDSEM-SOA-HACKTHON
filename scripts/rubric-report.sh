#!/usr/bin/env bash
# Prints evidence for each evaluation rubric row. Services must be running
# (scripts/start-all.sh or "0 - Start All CivicVote Services" in Spring Tools).
set -uo pipefail
cd "$(dirname "$0")/.."
source scripts/local-env.sh
line() { printf '\n==================== %s ====================\n' "$1"; }

line "1. Microservices Design and Service Discovery"
echo "Services registered in Eureka (http://localhost:8761):"
curl -s -H 'Accept: application/json' http://localhost:8761/eureka/apps | python3 -c "
import json,sys
for a in json.load(sys.stdin)['applications']['application']:
    i=a['instance'][0]; print('  %-18s %s:%-5s %s' % (a['name'], i['ipAddr'], i['port']['\$'], i['status']))"
echo "Centralized configuration served by the Config Server (http://localhost:8888):"
for svc in auth-service election-service voting-service result-service api-gateway; do
  curl -s "http://localhost:8888/$svc/default" | python3 -c "
import json,sys
d=json.load(sys.stdin); print('  %-17s <- %s' % (d['name'], ', '.join(s['name'].split('/')[-1] for s in d['propertySources'])))"
done
echo "Health of each service:"
for p in 8761:eureka 8888:config 8080:auth 8081:election 8082:voting 8083:result 8000:gateway; do
  printf '  %-9s %s\n' "${p#*:}" "$(curl -s http://localhost:${p%%:*}/actuator/health)"
done

line "2-4. REST APIs, Security, CRUD (end-to-end through the gateway)"
scripts/demo.sh | sed 's/^/  /'

line "3. Security configuration in code"
echo "  Spring Security filter chains:"
grep -l "SecurityFilterChain\|SecurityWebFilterChain" -r src/main/java | sed 's/^/    /'
echo "  @PreAuthorize role checks: $(grep -r "@PreAuthorize" src/main/java | wc -l | tr -d ' ') endpoints"

line "4. Database Integration"
for db in civicvote_auth civicvote_election civicvote_voting civicvote_result; do
  printf '  %-20s tables: %s\n' "$db" "$(psql -d "$db" -Atc "select string_agg(table_name, ', ' order by table_name) from information_schema.tables where table_schema='public'" 2>/dev/null)"
done
echo "  Relationships (foreign keys):"
psql -d civicvote_election -Atc "select '    candidates.election_id -> elections.election_id ('||count(*)||' candidates)' from candidates" 2>/dev/null
psql -d civicvote_auth -Atc "select '    auth_account_elections.account_id -> auth_accounts.account_id ('||count(*)||' rows)' from auth_account_elections" 2>/dev/null
echo "  Repository query methods: $(grep -rhoE '^\s+(List|Optional|boolean|long)<?[A-Za-z]*>? (find|exists|count|delete)[A-Za-z]+' src/main/java/com/civicvote/*/repository | wc -l | tr -d ' ')"
echo "  @Transactional service methods: $(grep -r "@Transactional" src/main/java | wc -l | tr -d ' ')"

line "Tests (unit + integration)"
rm -rf target/surefire-reports; mvn -q -B test > /tmp/rubric-mvn.log 2>&1; echo "  mvn test exit code: $?"
grep -h "Tests run" target/surefire-reports/*.txt | sed -E 's/^Tests run: ([0-9]+), Failures: ([0-9]+), Errors: ([0-9]+).* - in com\.civicvote\.(.*)$/  \4: \1 tests, \2 failures, \3 errors/'
grep -h "Tests run" target/surefire-reports/*.txt | awk -F'[ ,]+' '{t+=$3;f+=$5;e+=$7} END {print "  TOTAL: " t " tests, " f " failures, " e " errors"}'

line "5. Team Coordination and Code Management"
if git rev-parse --git-dir >/dev/null 2>&1 && [ "$(git rev-parse --show-toplevel)" = "$(pwd)" ]; then
  echo "  Branches: $(git branch -a --format='%(refname:short)' | tr '\n' ' ')"
  echo "  Commits: $(git rev-list --count HEAD)"
  echo "  Contributors:"; git shortlog -sne HEAD | sed 's/^/    /'
  echo "  Recent commits:"; git log --oneline -10 | sed 's/^/    /'
else
  echo "  Not a git repository yet."
fi
