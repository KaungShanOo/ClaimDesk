"""The local stand-in for S3's notifications (run_local.py), against moto's in-memory S3."""

import io

from PIL import Image

import run_local
from conftest import BUCKET

PHOTO = "claims/c1/photo"
PDF = "claims/c1/receipt"


def jpeg():
    out = io.BytesIO()
    Image.new("RGB", (800, 600), "teal").save(out, "JPEG")
    return out.getvalue()


def keys(client, prefix):
    return run_local.keys_under(client, BUCKET, prefix)


def test_previews_uploads_that_have_none_and_skips_pdfs_after_one_look(bucket):
    bucket.put_object(Bucket=BUCKET, Key=PHOTO, Body=jpeg())
    bucket.put_object(Bucket=BUCKET, Key=PDF, Body=b"%PDF-1.7 not an image")
    skipped = set()

    run_local.sync(bucket, BUCKET, skipped)

    assert keys(bucket, "thumbnails/") == {"thumbnails/claims/c1/photo.jpg"}
    assert skipped == {PDF}
    # Nothing left to do: neither the previewed photo nor the PDF is fetched again
    assert run_local.sync(bucket, BUCKET, skipped) == []


def test_removes_the_preview_of_a_deleted_upload(bucket):
    bucket.put_object(Bucket=BUCKET, Key=PHOTO, Body=jpeg())
    run_local.sync(bucket, BUCKET, set())
    bucket.delete_object(Bucket=BUCKET, Key=PHOTO)

    run_local.sync(bucket, BUCKET, set())

    assert keys(bucket, "thumbnails/") == set()


def test_keys_with_spaces_survive_the_round_trip_through_url_encoding(bucket):
    key = "claims/c1/my photo"
    bucket.put_object(Bucket=BUCKET, Key=key, Body=jpeg())

    run_local.sync(bucket, BUCKET, set())

    assert keys(bucket, "thumbnails/") == {"thumbnails/claims/c1/my photo.jpg"}
