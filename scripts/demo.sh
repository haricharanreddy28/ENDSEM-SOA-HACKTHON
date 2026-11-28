#!/usr/bin/env bash
# End-to-end demonstration through the API Gateway (all services must be running).
# Exercises every service, HTTP method, security rule and business rule, and
# prints PASS/FAIL per step. Admin credentials come from local-dev.properties.
set -uo pipefail
cd "$(dirname "$0")/.."
source scripts/local-env.sh
: "${ADMIN_ID:?Set ADMIN_ID (or AUTH_BOOTSTRAP_ADMIN_ID in local-dev.properties)}"
: "${ADMIN_PASSWORD:?Set ADMIN_PASSWORD (or AUTH_BOOTSTRAP_ADMIN_PASSWORD in local-dev.properties)}"

GATEWAY="${GATEWAY:-http://localhost:8000}"
RUN="$(date +%s)"
PASS=0; FAIL=0; BODY=""

json() { python3 -c "import json,sys; print(json.load(sys.stdin)$1)" 2>/dev/null; }

# check <description> <expected-status> <method> <path> [token] [json-body]
check() {
  local description="$1" expected="$2" method="$3" path="$4" token="${5:-}" data="${6:-}"
  local args=(-s -o /tmp/civicvote-demo-body -w '%{http_code}' -X "$method" "$GATEWAY$path")
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$data" ] && args+=(-H 'Content-Type: application/json' -d "$data")
  local code; code=$(curl "${args[@]}")
  BODY=$(cat /tmp/civicvote-demo-body)
  if [ "$code" = "$expected" ]; then
    PASS=$((PASS + 1)); printf '  PASS  %-4s %-64s %s\n' "$method" "$description" "$code"
  else
    FAIL=$((FAIL + 1)); printf '  FAIL  %-4s %-64s got %s, expected %s\n        %s\n' "$method" "$description" "$code" "$expected" "$BODY"
  fi
}

echo "== 1. Security: JWT authentication"
check "Gateway health is public"                          200 GET  /actuator/health
check "Protected endpoint without token"                  401 GET  /elections
check "Garbage token"                                     401 GET  /elections "not.a.jwt"
check "Login with wrong password"                         401 POST /auth/login "" "{\"voterId\":\"$ADMIN_ID\",\"password\":\"wrong-password\"}"
check "Login validation (empty body)"                     400 POST /auth/login "" "{}"
check "Administrator logs in"                             200 POST /auth/login "" "{\"voterId\":\"$ADMIN_ID\",\"password\":\"$ADMIN_PASSWORD\"}"
ADMIN=$(echo "$BODY" | json "['token']")
check "Admin token validated"                             200 GET  /auth/validate "$ADMIN"

echo "== 2. Election Service: elections + candidates (CRUD, relationship)"
check "Invalid election -> field errors"                  400 POST /elections "$ADMIN" '{"electionName":"","electionDate":"tomorrow"}'
check "Create PENDING election with 2 candidates"         201 POST /elections "$ADMIN" "{\"electionName\":\"Student Council $RUN\",\"electionDate\":\"2026-12-01\",\"candidates\":[{\"candidateCode\":\"CAND-A\",\"name\":\"Asha Rao\",\"party\":\"Green\"},{\"candidateCode\":\"CAND-B\",\"name\":\"Ben Thomas\",\"party\":\"Blue\"}]}"
EID=$(echo "$BODY" | json "['electionId']")
echo "        election id: $EID"
check "Same name and date again -> conflict"              409 POST /elections "$ADMIN" "{\"electionName\":\"Student Council $RUN\",\"electionDate\":\"2026-12-01\"}"
check "Add candidate CAND-C"                              201 POST "/elections/$EID/candidates" "$ADMIN" '{"candidateCode":"CAND-C","name":"Chen Li","party":"Red"}'
CID=$(echo "$BODY" | json "['candidateId']")
check "Update candidate CAND-C"                           200 PUT  "/elections/$EID/candidates/$CID" "$ADMIN" '{"candidateCode":"CAND-C","name":"Chen Li Wei","party":"Red"}'
check "Delete candidate CAND-C"                           204 DELETE "/elections/$EID/candidates/$CID" "$ADMIN"
check "List candidates"                                   200 GET  "/elections/$EID/candidates" "$ADMIN"
check "Get election (with candidates)"                    200 GET  "/elections/$EID" "$ADMIN"
check "List PENDING elections (query filter)"             200 GET  "/elections?status=PENDING" "$ADMIN"
check "Open the election"                                 200 PUT  "/elections/$EID" "$ADMIN" "{\"electionName\":\"Student Council $RUN\",\"electionDate\":\"2026-12-01\",\"status\":\"OPEN\"}"
check "Candidates frozen once OPEN"                       409 POST "/elections/$EID/candidates" "$ADMIN" '{"candidateCode":"CAND-D","name":"Dev"}'
check "Open election cannot be deleted"                   409 DELETE "/elections/$EID" "$ADMIN"
check "Missing election"                                  404 GET  /elections/999999999 "$ADMIN"
check "Non-numeric id"                                    400 GET  /elections/abc "$ADMIN"

echo "== 3. Auth Service: voter accounts (CRUD)"
V1="voter-a-$RUN"; V2="voter-b-$RUN"
check "Create voter 1"                                    201 POST /auth/voters "$ADMIN" "{\"voterId\":\"$V1\",\"password\":\"demo-password-1\",\"eligibleElectionIds\":[$EID]}"
check "Create voter 2"                                    201 POST /auth/voters "$ADMIN" "{\"voterId\":\"$V2\",\"password\":\"demo-password-2\",\"eligibleElectionIds\":[$EID]}"
check "Duplicate voter -> conflict"                       409 POST /auth/voters "$ADMIN" "{\"voterId\":\"$V1\",\"password\":\"demo-password-1\",\"eligibleElectionIds\":[$EID]}"
check "Short password -> validation error"                400 POST /auth/voters "$ADMIN" "{\"voterId\":\"x-$RUN\",\"password\":\"short\",\"eligibleElectionIds\":[$EID]}"
check "List voters eligible for the election"             200 GET  "/auth/voters?electionId=$EID" "$ADMIN"
check "Get voter 2"                                       200 GET  "/auth/voters/$V2" "$ADMIN"
check "Update voter 2 (eligibility)"                      200 PUT  "/auth/voters/$V2" "$ADMIN" "{\"eligibleElectionIds\":[$EID]}"
check "Voter 1 logs in"                                   200 POST /auth/login "" "{\"voterId\":\"$V1\",\"password\":\"demo-password-1\"}"
VT1=$(echo "$BODY" | json "['token']")
check "Voter 2 logs in"                                   200 POST /auth/login "" "{\"voterId\":\"$V2\",\"password\":\"demo-password-2\"}"
VT2=$(echo "$BODY" | json "['token']")
check "VOTER cannot manage accounts"                      403 GET  /auth/voters "$VT1"
check "VOTER cannot create elections"                     403 POST /elections "$VT1" '{"electionName":"x","electionDate":"2026-12-01"}'

echo "== 4. Voting Service (calls Election Service)"
check "Voter 1 votes CAND-A"                              201 POST /votes "$VT1" "{\"electionId\":$EID,\"voterId\":\"$V1\",\"candidateId\":\"CAND-A\"}"
check "Voter 2 votes CAND-B"                              201 POST /votes "$VT2" "{\"electionId\":$EID,\"voterId\":\"$V2\",\"candidateId\":\"CAND-B\"}"
check "Voting twice -> conflict"                          409 POST /votes "$VT1" "{\"electionId\":$EID,\"voterId\":\"$V1\",\"candidateId\":\"CAND-B\"}"
check "Voting as someone else -> forbidden"               403 POST /votes "$VT2" "{\"electionId\":$EID,\"voterId\":\"$V1\",\"candidateId\":\"CAND-B\"}"
check "Unknown candidate -> bad request"                  400 POST /votes "$VT2" "{\"electionId\":$EID,\"voterId\":\"$V2\",\"candidateId\":\"CAND-Z\"}"
check "Missing candidate field -> validation error"       400 POST /votes "$VT2" "{\"electionId\":$EID,\"voterId\":\"$V2\"}"
check "ADMIN cannot vote (role VOTER only)"               403 POST /votes "$ADMIN" "{\"electionId\":$EID,\"voterId\":\"$ADMIN_ID\",\"candidateId\":\"CAND-A\"}"
check "Voter reads own votes"                             200 GET  "/votes/voter/$V1" "$VT1"
check "Voter cannot read another voter's votes"           403 GET  "/votes/voter/$V2" "$VT1"
check "Voter cannot read all votes"                       403 GET  "/votes/election/$EID" "$VT1"
check "Admin reads all votes (Redis cached)"              200 GET  "/votes/election/$EID" "$ADMIN"
check "Admin reads vote tally"                            200 GET  "/votes/election/$EID/tally" "$ADMIN"

echo "== 5. Result Service (calls Election + Voting Services)"
check "Tally refused while OPEN"                          409 POST "/results/election/$EID/tally" "$ADMIN"
check "Close the election"                                200 PUT  "/elections/$EID" "$ADMIN" "{\"electionName\":\"Student Council $RUN\",\"electionDate\":\"2026-12-01\",\"status\":\"CLOSED\"}"
check "Closed election cannot reopen"                     409 PUT  "/elections/$EID" "$ADMIN" "{\"electionName\":\"Student Council $RUN\",\"electionDate\":\"2026-12-01\",\"status\":\"OPEN\"}"
check "Voting after close -> conflict"                    409 POST /votes "$VT2" "{\"electionId\":$EID,\"voterId\":\"$V2\",\"candidateId\":\"CAND-A\"}"
check "Voter cannot tally"                                403 POST "/results/election/$EID/tally" "$VT1"
check "Admin tallies results"                             201 POST "/results/election/$EID/tally" "$ADMIN"
RID=$(echo "$BODY" | json "[0]['resultId']")
echo "        results: $(echo "$BODY" | json "" | head -c 220)"
check "Tally twice -> conflict"                           409 POST "/results/election/$EID/tally" "$ADMIN"
check "Voter reads results"                               200 GET  "/results/election/$EID" "$VT1"
check "Correct a result"                                  200 PUT  "/results/$RID" "$ADMIN" "{\"electionId\":$EID,\"candidateId\":\"CAND-A\",\"candidateName\":\"Asha Rao\",\"voteCount\":1}"
check "Withdraw published results"                        204 DELETE "/results/election/$EID" "$ADMIN"
check "Tally again after withdrawal"                      201 POST "/results/election/$EID/tally" "$ADMIN"
check "Unknown election tally"                            404 POST "/results/election/999999999/tally" "$ADMIN"

echo "== 6. Cleanup and CORS"
check "Delete voter 2"                                    204 DELETE "/auth/voters/$V2" "$ADMIN"
check "Deleted voter is gone"                             404 GET  "/auth/voters/$V2" "$ADMIN"
check "Create a PENDING election to delete"               201 POST /elections "$ADMIN" "{\"electionName\":\"Temp $RUN\",\"electionDate\":\"2026-12-02\"}"
TMP=$(echo "$BODY" | json "['electionId']")
check "Delete PENDING election"                           204 DELETE "/elections/$TMP" "$ADMIN"
CORS=$(curl -s -o /dev/null -D - -X OPTIONS "$GATEWAY/elections" -H 'Origin: http://localhost:3000' \
  -H 'Access-Control-Request-Method: GET' | grep -i '^access-control-allow-origin' | tr -d '\r')
if [ "$CORS" = "Access-Control-Allow-Origin: http://localhost:3000" ] || [ "$CORS" = "access-control-allow-origin: http://localhost:3000" ]; then
  PASS=$((PASS + 1)); printf '  PASS  %-4s %-64s %s\n' OPTIONS "CORS preflight from http://localhost:3000" "allowed"
else
  FAIL=$((FAIL + 1)); printf '  FAIL  %-4s %-64s %s\n' OPTIONS "CORS preflight from http://localhost:3000" "${CORS:-no header}"
fi

echo
echo "Passed: $PASS  Failed: $FAIL"
[ "$FAIL" -eq 0 ]
