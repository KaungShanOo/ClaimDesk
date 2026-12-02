"""Makes a small JPEG preview of every photo uploaded to a claim.

Runs as an AWS Lambda on the documents bucket's S3 events:

- ObjectCreated under ``claims/{claimId}/{attachmentId}``: if the file is a PNG or JPEG, save a thumbnail at
  ``thumbnails/claims/{claimId}/{attachmentId}.jpg``. PDFs and anything that isn't a real image are skipped.
- ObjectRemoved under ``claims/``: delete its thumbnail too. The API deletes uploads that fail its checks, so no
  thumbnail outlives its file.

Thumbnails go under a different prefix than the bucket notification watches, so writing one never triggers the
function again.
"""

import io
import logging
import os
import warnings
from urllib.parse import unquote_plus

import boto3
from PIL import Image, ImageOps, UnidentifiedImageError

log = logging.getLogger()
log.setLevel(logging.INFO)

SOURCE_PREFIX = "claims/"
THUMBNAIL_PREFIX = "thumbnails/"
MAX_SIDE = int(os.environ.get("THUMBNAIL_MAX_SIDE", "320"))
IMAGE_FORMATS = {"PNG", "JPEG"}

# Uploads are at most 10 MB, but a small file can still decode into a huge image ("decompression bomb"). 50
# megapixels covers any phone camera. Pillow checks the size from the header, before decoding any pixels.
Image.MAX_IMAGE_PIXELS = 50_000_000

_s3 = None


def s3():
    """Created on first use, so tests can patch AWS before the client exists."""
    global _s3
    if _s3 is None:
        _s3 = boto3.client("s3")
    return _s3


def handler(event, context):
    results = [handle_record(record) for record in event.get("Records", [])]
    return {"results": results}


def handle_record(record):
    bucket = record["s3"]["bucket"]["name"]
    # S3 event keys are URL-encoded ("my photo.jpg" arrives as "my+photo.jpg")
    key = unquote_plus(record["s3"]["object"]["key"])
    if not key.startswith(SOURCE_PREFIX):
        return {"key": key, "result": "ignored"}

    target = thumbnail_key(key)
    if record["eventName"].startswith("ObjectRemoved"):
        s3().delete_object(Bucket=bucket, Key=target)
        log.info("Deleted thumbnail %s", target)
        return {"key": key, "result": "thumbnail deleted"}

    original = s3().get_object(Bucket=bucket, Key=key)["Body"].read()
    thumbnail = make_thumbnail(original)
    if thumbnail is None:
        log.info("Not an image, no thumbnail: %s", key)
        return {"key": key, "result": "skipped"}

    s3().put_object(Bucket=bucket, Key=target, Body=thumbnail, ContentType="image/jpeg")
    log.info("Saved thumbnail %s", target)
    return {"key": key, "result": "thumbnail saved", "thumbnail": target}


def thumbnail_key(key):
    return f"{THUMBNAIL_PREFIX}{key}.jpg"


def make_thumbnail(data):
    """A JPEG no larger than MAX_SIDE on either side, or None if the data isn't a PNG or JPEG.

    The thumbnail carries no metadata: phone photos often hold the GPS position where they were taken, and a
    preview shown to adjusters doesn't need it.
    """
    try:
        # Pillow only warns between 1x and 2x its pixel limit (and fails above); refuse those too
        with warnings.catch_warnings():
            warnings.simplefilter("error", Image.DecompressionBombWarning)
            image = Image.open(io.BytesIO(data))
        with image:
            if image.format not in IMAGE_FORMATS:
                return None
            # Phones store "rotate this" as metadata; apply it before the metadata is dropped
            image = ImageOps.exif_transpose(image)
            image.thumbnail((MAX_SIDE, MAX_SIDE))
            if image.mode not in ("RGB", "L"):
                image = flatten(image)
            out = io.BytesIO()
            # A new image from the pixels only, so no EXIF, ICC or text chunks carry over
            Image.frombytes(image.mode, image.size, image.tobytes()).save(out, "JPEG", quality=80, optimize=True)
            return out.getvalue()
    except (UnidentifiedImageError, Image.DecompressionBombError, Image.DecompressionBombWarning, OSError) as e:
        log.warning("Couldn't read image: %s", e)
        return None


def flatten(image):
    """JPEG has no transparency: put transparent PNGs on white."""
    rgba = image.convert("RGBA")
    background = Image.new("RGB", rgba.size, "white")
    background.paste(rgba, mask=rgba.getchannel("A"))
    return background
