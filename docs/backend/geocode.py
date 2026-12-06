"""
Adressesøgning til OvervaagNav: GET /api/v1/geocode

Tynd proxy foran Photon (OSM-geokoder). Appen taler kun med nav.blitzen.dk, så tredjeparten
aldrig ser brugerens IP-adresse, og søgninger kan ikke kobles til et device_uuid.

Indsæt i FastAPI-appen:

    from geocode import router as geocode_router
    app.include_router(geocode_router)

Afhængighed: httpx (pip install httpx).

Miljøvariabler:
    PHOTON_URL   Default https://photon.komoot.io (offentlig demo-server, fair-use).
                 Skift til fx http://photon:2322 når I kører Photon selv i docker-compose.
"""

import asyncio
import os
import time
from collections import OrderedDict
from typing import Optional

import httpx
from fastapi import APIRouter, HTTPException, Query

router = APIRouter()

PHOTON_URL = os.getenv("PHOTON_URL", "https://photon.komoot.io").rstrip("/")
IS_PUBLIC_PHOTON = "komoot.io" in PHOTON_URL

# Danmark inkl. Bornholm (Photon: minLon,minLat,maxLon,maxLat)
DK_BBOX = "8.0,54.5,15.2,57.8"

CACHE_TTL_S = 24 * 3600
CACHE_MAX = 2000
_cache: "OrderedDict[str, tuple[float, list]]" = OrderedDict()

# Den offentlige Photon-server beder om fair brug: max ca. 1 kald/sekund samlet fra os.
_throttle_lock = asyncio.Lock()
_last_call = 0.0

_client = httpx.AsyncClient(
    timeout=httpx.Timeout(8.0),
    # Ingen brugerdata videresendes: kun vores egen User-Agent, ingen klient-IP/headers.
    headers={"User-Agent": "OvervaagNav-backend/1.0 (+https://nav.blitzen.dk)"},
)


def _cache_get(key: str) -> Optional[list]:
    hit = _cache.get(key)
    if not hit:
        return None
    ts, value = hit
    if time.monotonic() - ts > CACHE_TTL_S:
        _cache.pop(key, None)
        return None
    _cache.move_to_end(key)
    return value


def _cache_put(key: str, value: list) -> None:
    _cache[key] = (time.monotonic(), value)
    _cache.move_to_end(key)
    while len(_cache) > CACHE_MAX:
        _cache.popitem(last=False)


def _normalize(feature: dict) -> Optional[dict]:
    props = feature.get("properties") or {}
    coords = (feature.get("geometry") or {}).get("coordinates") or []
    if len(coords) < 2:
        return None
    lon, lat = coords[0], coords[1]

    street = props.get("street")
    housenumber = props.get("housenumber")
    postcode = props.get("postcode")
    city = props.get("city") or props.get("district") or props.get("county")
    name = props.get("name")

    # Rene veje kommer som name uden street.
    if not street and props.get("osm_key") == "highway":
        street = name

    street_line = " ".join(p for p in [street, housenumber] if p)
    city_line = " ".join(p for p in [postcode, city] if p)
    if street_line:
        label = ", ".join(p for p in [street_line, city_line] if p)
    else:
        label = ", ".join(p for p in [name, city_line] if p)
    if not label:
        return None

    return {
        "label": label,
        "street": street,
        "housenumber": housenumber,
        "postcode": postcode,
        "city": city,
        "latitude": lat,
        "longitude": lon,
    }


@router.get("/api/v1/geocode")
async def geocode(
    q: str = Query(..., min_length=3, max_length=200),
    limit: int = Query(8, ge=1, le=10),
    lat: Optional[float] = Query(None, ge=-90, le=90),
    lon: Optional[float] = Query(None, ge=-180, le=180),
):
    global _last_call

    params = {"q": q.strip(), "limit": limit, "bbox": DK_BBOX, "lang": "default"}
    # Afrund bias til ~1 km, uanset hvad klienten sender.
    if lat is not None and lon is not None:
        params["lat"] = round(lat, 2)
        params["lon"] = round(lon, 2)

    key = repr(sorted(params.items())).lower()
    cached = _cache_get(key)
    if cached is not None:
        return cached

    if IS_PUBLIC_PHOTON:
        async with _throttle_lock:
            wait = 1.0 - (time.monotonic() - _last_call)
            if wait > 0:
                await asyncio.sleep(wait)
            _last_call = time.monotonic()

    try:
        resp = await _client.get(f"{PHOTON_URL}/api", params=params)
        resp.raise_for_status()
        data = resp.json()
    except (httpx.HTTPError, ValueError):
        # Bevidst ingen logning af søgeteksten.
        raise HTTPException(status_code=502, detail="Geocoder unavailable")

    results, seen = [], set()
    for feature in data.get("features", []):
        item = _normalize(feature)
        if item and item["label"] not in seen:
            seen.add(item["label"])
            results.append(item)

    _cache_put(key, results)
    return results
