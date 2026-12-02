"""Runs the thumbnail Lambda against the local S3 emulator, so photo previews show up in local development.

On AWS, S3 calls the Lambda on every upload. The moto emulator from docker-compose.yml can't call it, so this
script stands in for S3's notifications: it watches the bucket and passes the real handler the same events S3 would
send, a new upload as ObjectCreated and a deleted one as ObjectRemoved.

    cd lambda/thumbnails
    python3 -m venv .venv && .venv/bin/pip install -r requirements-dev.txt
    .venv/bin/python run_local.py           # keep running while you use the app; Ctrl+C to stop
    .venv/bin/python run_local.py --once    # one pass over what's there now

Start the backend with THUMBNAILS_ENABLED=true so the API links the previews. Only for the emulator: it uses the
emulator's dummy credentials and never touches AWS.
"""

import argparse
import logging
import os
import sys
import time
from pathlib import Path
from urllib.parse import quote_plus

import boto3
from botocore.exceptions import ClientError, EndpointConnectionError

sys.path.insert(0, str(Path(__file__).resolve().parent / "src"))
import handler  # noqa: E402  (the real Lambda code, from src/)

log = logging.getLogger("run_local")

ENDPOINT = os.environ.get("S3_ENDPOINT", "http://localhost:5050")
BUCKET = os.environ.get("S3_BUCKET", "claimdesk-documents")


def emulator_client():
    return boto3.client(
        "s3",
        endpoint_url=ENDPOINT,
        region_name="ap-southeast-1",
        aws_access_key_id="test",
        aws_secret_access_key="test",
    )


def event_record(event_name, bucket, key):
    """One record of the event S3 sends to Lambda; S3 URL-encodes the key."""
    return {"eventName": event_name, "s3": {"bucket": {"name": bucket}, "object": {"key": quote_plus(key, safe="/")}}}


def keys_under(s3, bucket, prefix):
    keys = set()
    for page in s3.get_paginator("list_objects_v2").paginate(Bucket=bucket, Prefix=prefix):
        keys.update(obj["Key"] for obj in page.get("Contents", []))
    return keys


def source_key(thumbnail):
    """The upload a thumbnail was made from: the reverse of handler.thumbnail_key, or None for anything else."""
    if thumbnail.startswith(handler.THUMBNAIL_PREFIX) and thumbnail.endswith(".jpg"):
        return thumbnail[len(handler.THUMBNAIL_PREFIX) : -len(".jpg")]
    return None


def sync(s3, bucket, skipped):
    """One pass: preview each upload that has none, and remove previews whose upload is gone.

    ``skipped`` remembers uploads the handler declined (PDFs, files that aren't real images) between passes, so they
    aren't downloaded again every time. Returns the handler's results.
    """
    uploads = keys_under(s3, bucket, handler.SOURCE_PREFIX)
    thumbnails = keys_under(s3, bucket, handler.THUMBNAIL_PREFIX)
    skipped &= uploads  # forget uploads that were deleted

    records = [
        event_record("ObjectCreated:Put", bucket, key)
        for key in sorted(uploads)
        if handler.thumbnail_key(key) not in thumbnails and key not in skipped
    ]
    records += [
        event_record("ObjectRemoved:Delete", bucket, source)
        for source in sorted(map(source_key, thumbnails))
        if source is not None and source not in uploads
    ]
    if not records:
        return []

    results = handler.handler({"Records": records}, None)["results"]
    for result in results:
        if result["result"] == "skipped":
            skipped.add(result["key"])
        log.info("%s: %s", result["key"], result["result"])
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--once", action="store_true", help="make the missing previews once, then exit")
    parser.add_argument("--interval", type=float, default=2.0, help="seconds between checks (default 2)")
    args = parser.parse_args()
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(message)s", datefmt="%H:%M:%S")
    logging.getLogger("botocore").setLevel(logging.WARNING)

    s3 = emulator_client()
    handler._s3 = s3  # the handler would otherwise create a client for real AWS
    skipped = set()
    log.info("Watching s3://%s at %s for uploads (Ctrl+C to stop)", BUCKET, ENDPOINT)
    try:
        while True:
            try:
                sync(s3, BUCKET, skipped)
            except EndpointConnectionError:
                log.warning("Can't reach the S3 emulator at %s. Is `docker compose up -d` running?", ENDPOINT)
            except ClientError as e:
                if e.response["Error"]["Code"] != "NoSuchBucket":
                    raise
                log.warning("No bucket %s yet. The backend creates it when it starts.", BUCKET)
            if args.once:
                return
            time.sleep(args.interval)
    except KeyboardInterrupt:
        pass

if __name__ == "__main__":
    main()
