#!/usr/bin/env bash
# Creates (or resets) the public demo accounts shown on the frontend's sign-in page,
# plus a ready-to-use demo: one OPEN election to vote in and one finished election
# with published results. Run it after the services are up; run again to reset.
# Uses your real admin from local-dev.properties; demo passwords are public by design.
set -uo pipefail
cd "$(dirname "$0")/.."
source scripts/local-env.sh
G="${GATEWAY:-http://localhost:8000}"
DEMO_ADMIN="demo.admin";   DEMO_ADMIN_PASSWORD="DemoAdmin-2026"
DEMO_VOTERS=(demo.voter1 demo.voter2 demo.voter3); DEMO_VOTER_PASSWORD="DemoVoter-2026"
STAMP="$(date '+%d %b %H:%M')"

j() { python3 -c "import json,sys; d=json.load(sys.stdin); print(d$1)" 2>/dev/null; }
post() { curl -s -X POST "$G$1" -H "Authorization: Bearer $2" -H 'Content-Type: application/json' -d "$3"; }
put()  { curl -s -X PUT  "$G$1" -H "Authorization: Bearer $2" -H 'Content-Type: application/json' -d "$3"; }
login() { curl -s -X POST "$G/auth/login" -H 'Content-Type: application/json' -d "{\"voterId\":\"$1\",\"password\":\"$2\"}" | j "['token']"; }

ADMIN=$(login "$ADMIN_ID" "$ADMIN_PASSWORD")
[ -n "$ADMIN" ] || { echo "Cannot log in as $ADMIN_ID: are the services running?"; exit 1; }

echo "Demo admin:"
code=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$G/auth/admins" -H "Authorization: Bearer $ADMIN" \
  -H 'Content-Type: application/json' -d "{\"adminId\":\"$DEMO_ADMIN\",\"password\":\"$DEMO_ADMIN_PASSWORD\"}")
case "$code" in 201) echo "  created $DEMO_ADMIN";; 409) echo "  $DEMO_ADMIN already exists";; *) echo "  failed ($code)"; exit 1;; esac

new_election() { # name, then candidates JSON -> prints election id (opened)
  local id
  id=$(post /elections "$ADMIN" "{\"electionName\":\"$1\",\"electionDate\":\"$(date +%Y-%m-%d)\",\"candidates\":$2}" | j "['electionId']")
  put "/elections/$id" "$ADMIN" "{\"electionName\":\"$1\",\"electionDate\":\"$(date +%Y-%m-%d)\",\"status\":\"OPEN\"}" >/dev/null
  echo "$id"
}

PAST=$(new_election "Club President ($STAMP)" '[{"candidateCode":"MAYA","name":"Maya Iyer","party":"Sports Club"},{"candidateCode":"ARJUN","name":"Arjun Mehta","party":"Coding Club"}]')
OPEN=$(new_election "Student Council Election ($STAMP)" '[{"candidateCode":"ASHA","name":"Asha Rao","party":"Green Campus"},{"candidateCode":"BEN","name":"Ben Thomas","party":"Tech Forward"},{"candidateCode":"CHEN","name":"Chen Li","party":"Unity"}]')
echo "Elections: #$PAST (finished, with results) and #$OPEN (open for voting)"

echo "Demo voters (eligible for #$PAST and #$OPEN):"
for v in "${DEMO_VOTERS[@]}"; do
  code=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$G/auth/voters" -H "Authorization: Bearer $ADMIN" \
    -H 'Content-Type: application/json' -d "{\"voterId\":\"$v\",\"password\":\"$DEMO_VOTER_PASSWORD\",\"eligibleElectionIds\":[$PAST,$OPEN]}")
  if [ "$code" = 409 ]; then
    put "/auth/voters/$v" "$ADMIN" "{\"eligibleElectionIds\":[$PAST,$OPEN],\"enabled\":true,\"password\":\"$DEMO_VOTER_PASSWORD\"}" >/dev/null
    echo "  reset $v"
  else
    echo "  created $v"
  fi
done

# Two demo voters vote in the past election, which is then closed and tallied.
for pair in "demo.voter2:MAYA" "demo.voter3:ARJUN" "demo.voter1:MAYA"; do
  v=${pair%%:*}; c=${pair##*:}
  T=$(login "$v" "$DEMO_VOTER_PASSWORD")
  post /votes "$T" "{\"electionId\":$PAST,\"voterId\":\"$v\",\"candidateId\":\"$c\"}" >/dev/null
done
put "/elections/$PAST" "$ADMIN" "{\"electionName\":\"Club President ($STAMP)\",\"electionDate\":\"$(date +%Y-%m-%d)\",\"status\":\"CLOSED\"}" >/dev/null
post "/results/election/$PAST/tally" "$ADMIN" "" >/dev/null
echo "Published results for #$PAST"
echo
echo "Ready. Sign in at http://localhost:3000 with the demo buttons:"
echo "  admin:  $DEMO_ADMIN / $DEMO_ADMIN_PASSWORD"
echo "  voters: ${DEMO_VOTERS[*]} / $DEMO_VOTER_PASSWORD"
