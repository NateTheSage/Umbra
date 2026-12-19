#!/usr/bin/env python3
"""Refreshes the privacy enhancer's instance lists (app/src/main/res/raw/instances.json).

Instances come from LibRedirect's maintained list (github.com/libredirect/instances,
data.json, GPL-3.0). Each service's pattern and display names stay as written here; only
the hosts change. Only plain HTTPS hosts are kept: the app moves a link to an instance by
replacing its host, so an instance with a path, a port or another scheme can't work.

    python3 -I scripts/update-privacy-instances.py path/to/data.json

Review the diff before committing: the hosts are third-party data.
"""
import json
import re
import sys
from urllib.parse import urlsplit

OUT = "app/src/main/res/raw/instances.json"

# service, display name, host pattern (matched against the whole host), [(frontend, LibRedirect key)]
SERVICES = [
    ("fandom", "Fandom", r"(?:[a-zA-Z0-9-]+\.)?(?:fandom|wikia)\.com", [("breezeWiki", "breezeWiki")]),
    ("imdb", "IMDb", r"(?:www\.|m\.|)imdb\.com", [("libremdb", "libremdb")]),
    ("imgur", "imgur", r"([im]\.)?(stack\.)?imgur\.(com|io)", [("rimgo", "rimgo")]),
    ("instagram", "Instagram", r"(www\.)?instagram\.com", [("kittygram", "kittygram"), ("proxigram", "proxigram")]),
    ("medium", "Medium", r"(.*\.)*medium\.com", [("scribe", "scribe"), ("libMedium", "libMedium")]),
    ("quora", "Quora", r"([a-zA-Z0-9-]+\.)*quora\.com", [("quetre", "quetre")]),
    # Most Reddit links open in the app; this covers pages it can't show (wikis and such).
    ("reddit", "Reddit", r"(.*?\.)?redd((\.?it)|(it\.com))", [("redlib", "redlib")]),
    ("reuters", "Reuters", r"(www\.|)reuters\.com", [("neuters", "neuters")]),
    ("tiktok", "TikTok", r"(www\.|)tiktok\.com", [("proxiTok", "proxiTok")]),
    ("twitter", "Twitter", r"(www\.|mobile\.|)(twitter|x)\.com", [("nitter", "nitter")]),
    ("wikipedia", "Wikipedia", r"(?:[a-z]+\.)*wikipedia\.org", [("wikimore", "wikimore"), ("wikiless", "wikiless")]),
    ("youtube", "YouTube", r"(?:www\.)?youtu(?:be\.com|\.be)", [
        ("invidious", "invidious"), ("piped", "piped"),
        ("pipedMaterial", "pipedMaterial"), ("cloudtube", "cloudtube"),
    ]),
    ("youtubeMusic", "YouTube Music", r"music\.youtube\.com", [("hyperpipe", "hyperpipe")]),
]

HOST = re.compile(r"^(?=.{1,253}$)([a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z][a-z0-9-]{1,62}$")


def host_of(url: str):
    parts = urlsplit(url.strip())
    if parts.scheme != "https" or parts.port or parts.username or parts.query or parts.fragment:
        return None
    if parts.path not in ("", "/"):
        return None
    host = (parts.hostname or "").lower()
    return host if HOST.match(host) else None


def main(path: str) -> None:
    data = json.load(open(path, encoding="utf-8"))
    out = []
    for service, name, pattern, frontends in SERVICES:
        redirects = []
        for frontend, key in frontends:
            hosts = []
            for url in data.get(key, {}).get("clearnet", []):
                host = host_of(url)
                if host and host not in hosts:
                    hosts.append(host)
            if hosts:
                redirects.append({"name": frontend, "instances": hosts})
            else:
                print(f"warning: no usable {frontend} instances; left out", file=sys.stderr)
        if redirects:
            out.append({"service": service, "name": name, "pattern": pattern, "redirect": redirects})
        else:
            print(f"warning: {service} has no frontend left; left out", file=sys.stderr)
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(out, f, indent=2, ensure_ascii=False)
        f.write("\n")
    print(f"{OUT}: {len(out)} services, {sum(len(r['instances']) for s in out for r in s['redirect'])} instances")


if __name__ == "__main__":
    main(sys.argv[1])
