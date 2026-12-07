#!/usr/bin/env bash
# Phase 4 smoke test against a running stack (backend :8080, frontend :3000).
# Requires the backend to run with REQUIRE_EMAIL_VERIFICATION=false (dev only).
set -u
B=${API_BASE:-http://localhost:8080}/api/v1
F=${FRONTEND_BASE:-http://localhost:3000}
H='Content-Type: application/json'
fail=0
check() { if [ "$2" = "$3" ]; then echo "PASS  $1"; else echo "FAIL  $1 (expected $3, got $2)"; fail=1; fi; }
has() { if echo "$2" | grep -q -- "$3"; then echo "PASS  $1"; else echo "FAIL  $1 (missing: $3)"; fail=1; fi; }
json() { python3 -c "import sys,json;d=json.load(sys.stdin);print($1)"; }

STAMP=$(date +%s)
E="smoke-$STAMP@example.co.za"
curl -s -X POST $B/auth/register -H "$H" -d "{\"email\":\"$E\",\"phone\":\"072 123 4567\",\"fullName\":\"Smoke Test\",\"password\":\"correct-horse-battery\",\"businessName\":\"Smoke $STAMP\",\"businessCategory\":\"SALON\",\"whatsappNumber\":\"072 123 4567\",\"acceptTerms\":true}" >/dev/null
AT=$(curl -s -X POST $B/auth/login -H "$H" -d "{\"email\":\"$E\",\"password\":\"correct-horse-battery\"}" | json "d['accessToken']")
A="Authorization: Bearer $AT"
BID=$(curl -s $B/me -H "$A" | json "d['businesses'][0]['id']")
check "at least six templates offered" "$(curl -s $B/templates -H "$A" | json 'len(d) >= 6')" True

SITE=$(curl -s -X POST $B/businesses/$BID/website -H "$A" -H "$H" -d '{"templateCode":"salon-beauty"}')
SUB=$(echo "$SITE" | json "d['subdomain']")
HERO=$(echo "$SITE" | json "[s['id'] for s in d['pages'][0]['sections'] if s['type']=='HERO'][0]")
check "address from business name" "$SUB" "smoke-$STAMP"

curl -s -X PUT $B/businesses/$BID -H "$A" -H "$H" -d '{"phoneNumber":"072 123 4567","areaServed":"Soweto","openingHours":{"Sat":"09:00-13:00","Mon-Fri":"08:00-17:00"}}' >/dev/null
check "hero edit saved" "$(curl -s -X PUT $B/businesses/$BID/website/sections/$HERO -H "$A" -H "$H" -d '{"content":{"headline":"Smoke Test Braids","subheadline":"Book today"}}' | json "d['content']['headline']")" "Smoke Test Braids"

check "draft not public (api)" "$(curl -s -o /dev/null -w '%{http_code}' $B/public/sites/$SUB)" 404
check "draft not public (page)" "$(curl -s -o /dev/null -w '%{http_code}' $F/site/$SUB)" 404
check "publish needs a plan" "$(curl -s -X POST $B/businesses/$BID/website/publish -H "$A" | json "d.get('code')")" PLAN_REQUIRED
check "free trial starts" "$(curl -s -X POST $B/businesses/$BID/billing/trial -H "$A" -H "$H" -d '{"planCode":"BUSINESS"}' | json "d['state']")" TRIAL
check "publish v1" "$(curl -s -X POST $B/businesses/$BID/website/publish -H "$A" | json "d['publishedVersion']")" 1
check "live (api)" "$(curl -s -o /dev/null -w '%{http_code}' $B/public/sites/$SUB)" 200
check "live (page)" "$(curl -s -o /dev/null -w '%{http_code}' $F/site/$SUB)" 200

PAGE=$(curl -s $F/site/$SUB)
has "page shows headline" "$PAGE" "Smoke Test Braids"
has "page shows hours" "$PAGE" "Mon-Fri"
has "page links WhatsApp" "$PAGE" "wa.me/27721234567"
has "page shows area" "$PAGE" "Soweto"
check "no platform header on customer site" "$(echo "$PAGE" | grep -c 'site-header')" 0
check "editor route" "$(curl -s -o /dev/null -w '%{http_code}' $F/website)" 200
check "unknown site" "$(curl -s -o /dev/null -w '%{http_code}' $F/site/no-such-site)" 404
exit $fail
