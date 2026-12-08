#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
docker compose config -q
docker compose ps
docker compose exec -T frontend nginx -t
python3 - <<'PY'
from urllib.request import Request, urlopen
from urllib.error import HTTPError
import json
import re

base = "http://127.0.0.1:8181"
def check(route, status=200, headers=None, data=None):
    request = Request(base+route, data=data, headers=headers or {})
    try:
        reply = urlopen(request, timeout=10)
    except HTTPError as exc:
        reply = exc
    with reply:
        assert reply.status == status, (route, reply.status)
        assert reply.headers.get("X-Content-Type-Options") == "nosniff", route
        print(status, route)
        return reply.read()
html = check("/connexion").decode()
assert "OliveConnect" in html
asset = re.search(r'src="(/assets/[^"]+\.js)"', html).group(1)
assert check(asset)
assert json.loads(check("/api/health")) == {"status":"UP","mongodb":"UP"}
check("/api/auth/me", 401)
check("/api/auth/me", 401, {"Authorization":"Bearer invalid"})
check("/api/auth/login", 401, {"Content-Type":"application/json"},
      b'{"email":"healthcheck@example.invalid","password":"invalid-login"}')
PY
