#!/usr/bin/env bash
# Live JWT / Spring Security demonstration through the API Gateway.
# Admin credentials come from local-dev.properties (or ADMIN_ID / ADMIN_PASSWORD).
set -uo pipefail
cd "$(dirname "$0")/.."
source scripts/local-env.sh
G="${GATEWAY:-http://localhost:8000}"
step() { printf '\n\033[1m%s\033[0m\n' "$1"; }
call() { curl -s -w '   -> HTTP %{http_code}\n' "$@"; echo; }
token_of() { python3 -c "import json,sys; print(json.load(sys.stdin).get('token',''))" 2>/dev/null; }
decode() { python3 -c "
import base64,json,sys,datetime
h,p,_=sys.argv[1].split('.')
d=lambda s: json.loads(base64.urlsafe_b64decode(s+'='*(-len(s)%4)))
c=d(p)
for k in ('iat','exp'): c[k]=str(datetime.datetime.fromtimestamp(c[k]))
print('   header :', d(h)); print('   payload:', json.dumps(c))" "$1"; }

step "1. Login with WRONG password (expect 401)"
call -X POST $G/auth/login -H 'Content-Type: application/json' -d "{\"voterId\":\"$ADMIN_ID\",\"password\":\"wrong\"}"

step "2. Login with correct password -> signed HS256 JWT"
ADMIN=$(curl -s -X POST $G/auth/login -H 'Content-Type: application/json' \
  -d "{\"voterId\":\"$ADMIN_ID\",\"password\":\"$ADMIN_PASSWORD\"}" | token_of)
if [ -z "$ADMIN" ]; then echo "   Login failed: check the services are running and local-dev.properties."; exit 1; fi
echo "   token  : ${ADMIN:0:60}..."
decode "$ADMIN"

step "3. Protected endpoint WITHOUT a token (expect 401)"
call $G/elections

step "4. Same endpoint WITH the token (expect 200)"
call $G/auth/validate -H "Authorization: Bearer $ADMIN"

step "5. TAMPERED token: payload changed to role ADMIN, original signature kept (expect 401)"
H=${ADMIN%%.*}; S=${ADMIN##*.}
P=$(printf '{"iss":"civicvote-auth","aud":"civicvote-api","sub":"hacker","role":"ADMIN","iat":%s,"exp":9999999999}' "$(date +%s)" | base64 | tr '+/' '-_' | tr -d '=\n')
call $G/elections -H "Authorization: Bearer $H.$P.$S"

step "6. Token signed with an ATTACKER's secret (expect 401)"
FAKE=$(python3 -c "
import base64,hmac,hashlib,json,time
b=lambda x: base64.urlsafe_b64encode(json.dumps(x).encode()).rstrip(b'=').decode()
h=b({'alg':'HS256'}); n=int(time.time())
p=b({'iss':'civicvote-auth','aud':'civicvote-api','sub':'hacker','role':'ADMIN','iat':n,'exp':n+3600})
s=base64.urlsafe_b64encode(hmac.new(b'attacker-secret-attacker-secret-1234',(h+'.'+p).encode(),hashlib.sha256).digest()).rstrip(b'=').decode()
print(h+'.'+p+'.'+s)")
call $G/elections -H "Authorization: Bearer $FAKE"

step "7. Expired tokens are rejected (unit test JwtSupportTest.rejectsExpiredToken)"

step "8. Role-based access: log in as a VOTER and try an ADMIN action (expect 403)"
VID="jwt-demo-$(date +%s)"
curl -s -o /dev/null -X POST $G/auth/voters -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' \
  -d "{\"voterId\":\"$VID\",\"password\":\"jwt-demo-password\",\"eligibleElectionIds\":[1]}"
VOTER=$(curl -s -X POST $G/auth/login -H 'Content-Type: application/json' \
  -d "{\"voterId\":\"$VID\",\"password\":\"jwt-demo-password\"}" | token_of)
decode "$VOTER"
call -X POST $G/elections -H "Authorization: Bearer $VOTER" -H 'Content-Type: application/json' \
  -d '{"electionName":"x","electionDate":"2026-12-01"}'

step "9. Same request with the ADMIN token (expect 201)"
call -X POST $G/elections -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' \
  -d "{\"electionName\":\"JWT demo $VID\",\"electionDate\":\"2026-12-01\"}"

step "10. CORS: browser preflight from an allowed origin vs an unknown one"
curl -s -o /dev/null -D - -X OPTIONS $G/elections -H 'Origin: http://localhost:3000' -H 'Access-Control-Request-Method: GET' \
  | grep -iE '^HTTP|^access-control-allow-origin'
curl -s -o /dev/null -D - -X OPTIONS $G/elections -H 'Origin: http://evil.example' -H 'Access-Control-Request-Method: GET' \
  | grep -iE '^HTTP'

curl -s -o /dev/null -X DELETE "$G/auth/voters/$VID" -H "Authorization: Bearer $ADMIN"
