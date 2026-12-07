#!/usr/bin/env bash
# Phase 5 smoke test against a running stack (backend :8080, frontend :3000).
# Requires the backend to run with REQUIRE_EMAIL_VERIFICATION=false (dev only), REGISTRAR_PROVIDER=mock
# and PAYMENTS_PROVIDER=mock. Point API_BASE at it, e.g. API_BASE=http://localhost:8081.
set -u
B=${API_BASE:-http://localhost:8080}/api/v1
F=${FRONTEND_BASE:-http://localhost:3000}
BASE_DOMAIN=${PLATFORM_BASE_DOMAIN:-brightwaydigital.co.za}
H='Content-Type: application/json'
fail=0
check() { if [ "$2" = "$3" ]; then echo "PASS  $1"; else echo "FAIL  $1 (expected $3, got $2)"; fail=1; fi; }
has() { if echo "$2" | grep -q -- "$3"; then echo "PASS  $1"; else echo "FAIL  $1 (missing: $3)"; fail=1; fi; }
json() { python3 -c "import sys,json;d=json.load(sys.stdin);print($1)"; }
code() { curl -s -o /dev/null -w '%{http_code}' "$@"; }

STAMP=$(date +%s)
E="p5-$STAMP@example.co.za"
curl -s -X POST $B/auth/register -H "$H" -d "{\"email\":\"$E\",\"phone\":\"072 123 4567\",\"fullName\":\"Phase Five\",\"password\":\"correct-horse-battery\",\"businessName\":\"Five $STAMP\",\"businessCategory\":\"SALON\",\"acceptTerms\":true}" >/dev/null
AT=$(curl -s -X POST $B/auth/login -H "$H" -d "{\"email\":\"$E\",\"password\":\"correct-horse-battery\"}" | json "d['accessToken']")
A="Authorization: Bearer $AT"
BID=$(curl -s $B/me -H "$A" | json "d['businesses'][0]['id']")
SUB=$(curl -s -X POST $B/businesses/$BID/website -H "$A" -H "$H" -d '{"templateCode":"salon-beauty"}' | json "d['subdomain']")
curl -s -X POST $B/businesses/$BID/billing/trial -H "$A" -H "$H" -d '{"planCode":"BUSINESS"}' >/dev/null
curl -s -X POST $B/businesses/$BID/website/publish -H "$A" >/dev/null

# platform address routing through the frontend host router
PAGE=$(curl -s -H "Host: $SUB.$BASE_DOMAIN" $F/)
has "address.$BASE_DOMAIN serves the site" "$PAGE" "Five $STAMP"
check "platform host has no Brightway header" "$(echo "$PAGE" | grep -c 'site-header')" 0
check "unknown address is 404" "$(code -H "Host: nobody-$STAMP.$BASE_DOMAIN" $F/)" 404
check "customer host cannot reach the dashboard" "$(curl -s -H "Host: $SUB.$BASE_DOMAIN" $F/dashboard | grep -c 'Hi Phase')" 0
check "app host still serves the platform" "$(code $F/login)" 200

# buy a domain (mock registrar) and route it
DOM="five-$STAMP.co.za"
check "search shows test mode" "$(curl -s "$B/businesses/$BID/domains/search?name=$DOM" -H "$A" | json "d['testMode']")" True
OWNER="\"registrantName\":\"Phase Five\",\"registrantEmail\":\"$E\",\"phone\":\"0721234567\",\"address\":\"1 Main Road\",\"city\":\"Johannesburg\",\"province\":\"Gauteng\",\"postalCode\":\"2000\",\"country\":\"ZA\""
check "buy needs terms" "$(code -X POST $B/businesses/$BID/domains/buy -H "$A" -H "$H" -d "{\"domain\":\"$DOM\",$OWNER}")" 400
BUY=$(curl -s -X POST $B/businesses/$BID/domains/buy -H "$A" -H "$H" -d "{\"domain\":\"$DOM\",$OWNER,\"acceptTerms\":true}")
check "buy waits for payment" "$(echo "$BUY" | json "d['status']")" AWAITING_PAYMENT
check "unpaid domain not routed" "$(code -H "Host: $DOM" $F/)" 404
# pay on the practice checkout (needs PAYMENTS_PROVIDER=mock)
curl -s -o /dev/null -X POST "$B/public/payments/test/$(echo "$BUY" | json "d['paymentId']")" -H "$H" -d '{"paid":true}'
sleep 1
has "custom domain serves the site" "$(curl -s -H "Host: $DOM" $F/)" "Five $STAMP"
has "www variant serves the site" "$(curl -s -H "Host: www.$DOM" $F/)" "Five $STAMP"
check "certificate allowed for connected domain" "$(code "$B/internal/tls-allowed?domain=$DOM")" 200
check "certificate refused for stranger" "$(code "$B/internal/tls-allowed?domain=stranger-$STAMP.co.za")" 404

# connect an owned domain: pending until DNS proves ownership (no real DNS here, so it must stay pending)
OWN="owned-$STAMP.co.za"
D2=$(curl -s -X POST $B/businesses/$BID/domains/connect -H "$A" -H "$H" -d "{\"domain\":\"$OWN\"}")
check "connect starts pending" "$(echo "$D2" | json "d['status']")" PENDING_VERIFICATION
has "instructions include TXT record" "$D2" "_brightway-verify.$OWN"
DID=$(echo "$D2" | json "d['id']")
check "verify without DNS stays pending" "$(curl -s -X POST $B/businesses/$BID/domains/$DID/verify -H "$A" | json "d['status']")" PENDING_VERIFICATION
check "unverified domain not routed" "$(code -H "Host: $OWN" $F/)" 404

# visitor numbers: only real counts
check "no data yet" "$(curl -s $B/businesses/$BID/analytics -H "$A" | json "d['hasData']")" False
curl -s -o /dev/null -X POST -H "Content-Type: application/json" -H "User-Agent: Mozilla/5.0 (Linux; Android 13) Chrome/120" -d "{\"subdomain\":\"$SUB\",\"path\":\"/\"}" $F/api/visit
sleep 1
check "views counted after a visit" "$(curl -s $B/businesses/$BID/analytics -H "$A" | json "d['totalViews']")" 1
check "pages respond" "$(code $F/domain)" 200
exit $fail
