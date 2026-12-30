"""Multi-source open-access art curation pipeline for OpenGallery.

Queries The Met, Cleveland Museum of Art, Library of Congress, and Smithsonian
Open Access APIs and outputs a normalized JSON catalog (metadata + museum URLs
only; no images are stored in the repository).
"""

from __future__ import annotations

import argparse
import json
import time
from io import BytesIO
from pathlib import Path
from typing import Any

import requests
from PIL import Image

SESSION = requests.Session()
SESSION.headers.update({"User-Agent": "OpenGalleryCurator/1.0 (https://github.com/ChrisD-7/opengallery)"})

SOURCE_LABELS = {
    "met": "The Met",
    "cma": "Cleveland Museum of Art",
    "loc": "Library of Congress",
    "smithsonian": "Smithsonian",
}


def get_json(url: str, params: dict[str, Any] | None = None) -> dict[str, Any] | None:
    for attempt in range(3):
        try:
            resp = SESSION.get(url, params=params, timeout=18)
            if resp.status_code in (429, 500, 502, 503, 504):
                time.sleep(1.2 * (attempt + 1))
                continue
            if resp.status_code != 200:
                return None
            return resp.json()
        except Exception:
            time.sleep(1.0 * (attempt + 1))
    return None


def probe_image_size(url: str) -> tuple[int, int] | None:
    try:
        resp = SESSION.get(url, timeout=20, allow_redirects=True)
        if resp.status_code != 200 or len(resp.content) < 2048:
            return None
        with Image.open(BytesIO(resp.content)) as im:
            return im.size
    except Exception:
        return None


def matches_orientation(w: int, h: int, orientation: str) -> bool:
    if w <= 0 or h <= 0:
        return False
    aspect = w / h
    if orientation == "portrait":
        return 0.48 <= aspect <= 1.05 and h >= 700
    if orientation == "landscape":
        return 1.1 <= aspect <= 2.3 and w >= 1000
    return w >= 500 and h >= 500


def fetch_met(query: str, orientation: str, limit: int) -> list[dict[str, Any]]:
    data = get_json(
        "https://collectionapi.metmuseum.org/public/collection/v1.1/search",
        params={"q": query, "hasImages": "true", "limit": 30},
    )
    if not data or not data.get("objectIDs"):
        return []

    results: list[dict[str, Any]] = []
    for oid in data["objectIDs"][:25]:
        if len(results) >= limit:
            break
        time.sleep(0.06)
        obj = get_json(f"https://collectionapi.metmuseum.org/public/collection/v1/objects/{oid}")
        if not obj or not obj.get("isPublicDomain"):
            continue
        small = (obj.get("primaryImageSmall") or "").strip()
        full = (obj.get("primaryImage") or "").strip()
        if not small or not full:
            continue
        size = probe_image_size(small)
        if not size:
            continue
        sw, sh = size
        if orientation == "portrait" and not (0.48 <= (sw / sh) <= 1.05):
            continue
        if orientation == "landscape" and not (1.1 <= (sw / sh) <= 2.3):
            continue
        full_size = probe_image_size(full) or size
        fw, fh = full_size
        if not matches_orientation(fw, fh, orientation):
            continue
        results.append(
            {
                "id": str(oid),
                "source": "met",
                "sourceLabel": SOURCE_LABELS["met"],
                "title": (obj.get("title") or "Untitled").strip(),
                "artist": (obj.get("artistDisplayName") or "Unknown").strip(),
                "date": (obj.get("objectDate") or "").strip(),
                "medium": (obj.get("medium") or "").strip(),
                "imageUrl": small,
                "fullImageUrl": full,
                "objectURL": (obj.get("objectURL") or "").strip(),
                "width": fw,
                "height": fh,
            }
        )
    return results


def fetch_cma(query: str, orientation: str, limit: int) -> list[dict[str, Any]]:
    data = get_json(
        "https://openaccess-api.clevelandart.org/api/artworks/",
        params={"q": query, "cc0": 1, "has_image": 1, "limit": 25},
    )
    if not data or not data.get("data"):
        return []

    results: list[dict[str, Any]] = []
    for item in data["data"]:
        if len(results) >= limit:
            break
        images = item.get("images") or {}
        web = images.get("web") or {}
        prt = images.get("print") or {}
        web_url = (web.get("url") or "").strip()
        full_url = (prt.get("url") or web_url).strip()
        if not web_url:
            continue
        try:
            w = int(web.get("width") or 0)
            h = int(web.get("height") or 0)
        except (TypeError, ValueError):
            w, h = 0, 0
        if w == 0 or h == 0:
            sz = probe_image_size(web_url)
            if not sz:
                continue
            w, h = sz
        if not matches_orientation(w, h, orientation):
            continue
        creators = item.get("creators") or []
        artist = (creators[0].get("description") if creators else "") or "Unknown"
        results.append(
            {
                "id": str(item.get("id")),
                "source": "cma",
                "sourceLabel": SOURCE_LABELS["cma"],
                "title": (item.get("title") or "Untitled").strip(),
                "artist": artist.split("(")[0].strip(),
                "date": (item.get("creation_date") or "").strip(),
                "medium": (item.get("technique") or "").strip(),
                "imageUrl": web_url,
                "fullImageUrl": full_url,
                "objectURL": (item.get("url") or "").strip(),
                "width": w,
                "height": h,
            }
        )
    return results


def fetch_loc(query: str, orientation: str, limit: int) -> list[dict[str, Any]]:
    data = get_json(
        "https://www.loc.gov/pictures/search/",
        params={"q": query, "fo": "json", "c": 20},
    )
    if not data or not data.get("results"):
        return []

    results: list[dict[str, Any]] = []
    for item in data["results"]:
        if len(results) >= limit:
            break
        img = item.get("image") or {}
        thumb_url = (img.get("full") or "").strip()
        if not thumb_url or "tile.loc.gov" not in thumb_url:
            continue
        # LoC service URLs typically expose a larger `r.jpg` alongside `_150px.jpg`
        high_url = thumb_url.replace("_150px.jpg", "r.jpg")
        sz = probe_image_size(high_url)
        if not sz:
            high_url = thumb_url
            sz = probe_image_size(thumb_url)
        if not sz:
            continue
        w, h = sz
        if orientation == "portrait" and not (0.48 <= (w / h) <= 1.05):
            continue
        if orientation == "landscape" and not (1.1 <= (w / h) <= 2.3):
            continue
        if w < 300 or h < 300:
            continue
        pk = str(item.get("pk") or len(results))
        links = item.get("links") or {}
        results.append(
            {
                "id": pk,
                "source": "loc",
                "sourceLabel": SOURCE_LABELS["loc"],
                "title": (item.get("title") or "Untitled").strip(),
                "artist": (item.get("creator") or "Library of Congress").strip(),
                "date": (item.get("created_published_date") or "").strip(),
                "medium": (item.get("medium") or "Archival Print / Drawing").strip(),
                "imageUrl": high_url,
                "fullImageUrl": high_url,
                "objectURL": (links.get("item") or "").strip(),
                "width": w,
                "height": h,
            }
        )
    return results


def fetch_smithsonian(query: str, orientation: str, limit: int) -> list[dict[str, Any]]:
    data = get_json(
        "https://api.si.edu/openaccess/api/v1.0/search",
        params={
            "q": f"{query} AND online_media_type:Images",
            "api_key": "DEMO_KEY",
            "rows": 20,
        },
    )
    rows = (data or {}).get("response", {}).get("rows") or []
    results: list[dict[str, Any]] = []
    for row in rows:
        if len(results) >= limit:
            break
        dnr = (row.get("content") or {}).get("descriptiveNonRepeating") or {}
        media_list = (dnr.get("online_media") or {}).get("media") or []
        chosen = None
        for m in media_list:
            usage = m.get("usage") or {}
            if usage.get("access") == "CC0" and m.get("content"):
                chosen = m
                break
        if not chosen:
            continue
        img_url = chosen["content"].strip()
        w = int(chosen.get("width") or 0)
        h = int(chosen.get("height") or 0)
        if w == 0 or h == 0:
            sz = probe_image_size(img_url)
            if not sz:
                continue
            w, h = sz
        if not matches_orientation(w, h, orientation):
            continue
        freetext = (row.get("content") or {}).get("freetext") or {}
        names = freetext.get("name") or []
        artist = (names[0].get("content") if names else "") or "Smithsonian Institution"
        dates = freetext.get("date") or []
        date_str = (dates[0].get("content") if dates else "") or ""
        results.append(
            {
                "id": str(row.get("id") or len(results)),
                "source": "smithsonian",
                "sourceLabel": SOURCE_LABELS["smithsonian"],
                "title": (row.get("title") or "Untitled").strip(),
                "artist": artist.strip(),
                "date": date_str.strip(),
                "medium": "",
                "imageUrl": img_url,
                "fullImageUrl": img_url,
                "objectURL": (dnr.get("record_link") or "").strip(),
                "width": w,
                "height": h,
            }
        )
    return results


ADAPTERS = {
    "met": fetch_met,
    "cma": fetch_cma,
    "loc": fetch_loc,
    "smithsonian": fetch_smithsonian,
}


def interleave(buckets: list[list[dict[str, Any]]], limit: int) -> list[dict[str, Any]]:
    out: list[dict[str, Any]] = []
    seen: set[tuple[str, str]] = set()
    idx = 0
    while len(out) < limit:
        progressed = False
        for bucket in buckets:
            if idx < len(bucket):
                item = bucket[idx]
                key = (item["source"], item["id"])
                if key not in seen:
                    seen.add(key)
                    out.append(item)
                    if len(out) >= limit:
                        break
                progressed = True
        if not progressed:
            break
        idx += 1
    return out


def main() -> None:
    parser = argparse.ArgumentParser(description="Curate CC0/public-domain art catalogs for OpenGallery.")
    parser.add_argument("--query", default="Renaissance", help="Comma-separated or single search query")
    parser.add_argument("--sources", default="met,cma,loc,smithsonian", help="Comma-separated sources: met,cma,loc,smithsonian")
    parser.add_argument("--orientation", default="portrait", choices=["portrait", "landscape", "any"])
    parser.add_argument("--limit", type=int, default=28)
    parser.add_argument("--out", required=True, help="Output catalog.json path")
    args = parser.parse_args()

    queries = [q.strip() for q in args.query.split(",") if q.strip()]
    sources = [s.strip().lower() for s in args.sources.split(",") if s.strip().lower() in ADAPTERS]
    if not queries or not sources:
        raise SystemExit("Provide at least one valid query and source.")

    per_bucket = max(4, args.limit // max(1, len(sources)))
    buckets: list[list[dict[str, Any]]] = []
    for src in sources:
        combined: list[dict[str, Any]] = []
        for q in queries:
            if len(combined) >= per_bucket:
                break
            combined.extend(ADAPTERS[src](q, args.orientation, per_bucket - len(combined)))
        buckets.append(combined)

    catalog = interleave(buckets, args.limit)
    out_path = Path(args.out)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(catalog, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    counts: dict[str, int] = {}
    for item in catalog:
        counts[item["sourceLabel"]] = counts.get(item["sourceLabel"], 0) + 1
    print(f"Curated {len(catalog)} artworks -> {out_path}")
    for k, v in counts.items():
        print(f"  - {k}: {v}")


if __name__ == "__main__":
    main()
