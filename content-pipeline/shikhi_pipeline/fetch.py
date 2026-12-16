"""Polite fetching of permitted public sources (allowlist + robots.txt + rate limit)."""
from __future__ import annotations

import hashlib
import json
import time
import urllib.request
import urllib.robotparser
from datetime import datetime, timezone
from pathlib import Path
from urllib.parse import urlparse

USER_AGENT = "ShikhiContentBot/0.1 (+https://github.com/Your-Tribal-Chief/Shikhi)"
_last_request: dict[str, float] = {}


class NotPermitted(Exception):
    pass


def load_allowlist(path: str | Path) -> dict:
    return json.loads(Path(path).read_text(encoding="utf-8"))


def check_permitted(url: str, allowlist: dict, robots: urllib.robotparser.RobotFileParser | None = None) -> None:
    host = urlparse(url).hostname or ""
    if urlparse(url).scheme != "https":
        raise NotPermitted("only https sources are fetched")
    domains = {d["domain"]: d for d in allowlist.get("sources", [])}
    entry = next((v for k, v in domains.items() if host == k or host.endswith("." + k)), None)
    if entry is None:
        raise NotPermitted(f"{host} is not in the source allowlist")
    if robots is None:
        robots = urllib.robotparser.RobotFileParser(f"https://{host}/robots.txt")
        robots.read()
    if not robots.can_fetch(USER_AGENT, url):
        raise NotPermitted(f"robots.txt disallows {url}")


def fetch(url: str, allowlist: dict, out_dir: str | Path, min_interval: float = 5.0) -> dict:
    check_permitted(url, allowlist)
    host = urlparse(url).hostname or ""
    wait = min_interval - (time.time() - _last_request.get(host, 0))
    if wait > 0:
        time.sleep(wait)
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=60) as resp:
        data = resp.read()
    _last_request[host] = time.time()
    digest = hashlib.sha256(data).hexdigest()
    out = Path(out_dir)
    out.mkdir(parents=True, exist_ok=True)
    suffix = ".pdf" if data[:5] == b"%PDF-" else (Path(urlparse(url).path).suffix or ".bin")
    path = out / f"{digest[:16]}{suffix}"
    path.write_bytes(data)
    return {
        "url": url,
        "path": str(path),
        "sha256": digest,
        "fetchedAt": datetime.now(timezone.utc).isoformat(),
        "robotsChecked": True,
    }
