"""HMAC authentication for requests from the Spring Boot web server.

The shared secret never travels over the wire. Each request carries a signature over
its timestamp, method, path and body hash, so a captured request cannot be altered
and stops working after SIGNATURE_MAX_AGE_SECONDS.
"""
from __future__ import annotations

import hashlib
import hmac
import time

from fastapi import Header, HTTPException, Request, status

from ml import settings


def sign(secret: str, timestamp: str, method: str, path: str, body: bytes) -> str:
    canonical = "\n".join([timestamp, method.upper(), path, hashlib.sha256(body).hexdigest()])
    return hmac.new(secret.encode(), canonical.encode(), hashlib.sha256).hexdigest()


async def verify_signature(request: Request, x_nidaam_timestamp: str = Header(default=""), x_nidaam_signature: str = Header(default="")) -> None:
    unauthorised = HTTPException(status.HTTP_401_UNAUTHORIZED, "Invalid request signature")
    if not settings.SERVICE_SECRET:
        raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE, "ML_SERVICE_SECRET is not configured")
    try:
        sent_at = int(x_nidaam_timestamp)
    except ValueError:
        raise unauthorised from None
    if abs(time.time() - sent_at) > settings.SIGNATURE_MAX_AGE_SECONDS:
        raise unauthorised
    expected = sign(settings.SERVICE_SECRET, x_nidaam_timestamp, request.method, request.url.path, await request.body())
    if not hmac.compare_digest(expected, x_nidaam_signature):
        raise unauthorised
