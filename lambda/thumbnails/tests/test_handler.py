import io

from PIL import Image

import handler
from conftest import BUCKET, s3_event

KEY = "claims/0b6f.../attachment-1"
THUMBNAIL = "thumbnails/claims/0b6f.../attachment-1.jpg"


def image_bytes(fmt, size=(1600, 1200), mode="RGB", **save_args):
    out = io.BytesIO()
    Image.new(mode, size, "teal").save(out, fmt, **save_args)
    return out.getvalue()


def upload(client, key, body):
    client.put_object(Bucket=BUCKET, Key=key, Body=body)
    return handler.handler(s3_event("ObjectCreated:Put", key), None)["results"][0]


def thumbnail(client, key=THUMBNAIL):
    obj = client.get_object(Bucket=BUCKET, Key=key)
    return obj, Image.open(io.BytesIO(obj["Body"].read()))


def test_a_photo_gets_a_small_jpeg_thumbnail(bucket):
    result = upload(bucket, KEY, image_bytes("JPEG"))

    assert result == {"key": KEY, "result": "thumbnail saved", "thumbnail": THUMBNAIL}
    obj, thumb = thumbnail(bucket)
    assert obj["ContentType"] == "image/jpeg"
    assert thumb.format == "JPEG"
    assert thumb.size == (320, 240)  # longest side 320, aspect ratio kept


def test_a_transparent_png_is_flattened_onto_white(bucket):
    upload(bucket, KEY, image_bytes("PNG", size=(400, 400), mode="RGBA"))

    _, thumb = thumbnail(bucket)
    assert thumb.mode == "RGB"
    assert thumb.size == (320, 320)


def test_location_and_other_metadata_are_removed(bucket):
    exif = Image.Exif()
    exif[0x8825] = {1: "N", 2: (13.0, 45.0, 0.0)}  # GPS position
    exif[0x010F] = "PhoneMaker"  # camera make
    upload(bucket, KEY, image_bytes("JPEG", exif=exif))

    _, thumb = thumbnail(bucket)
    assert not thumb.getexif()
    assert "exif" not in thumb.info


def test_the_photo_is_turned_the_way_the_phone_held_it(bucket):
    exif = Image.Exif()
    exif[0x0112] = 6  # orientation: rotate 90 degrees clockwise to display
    upload(bucket, KEY, image_bytes("JPEG", size=(400, 200), exif=exif))

    _, thumb = thumbnail(bucket)
    assert thumb.size == (160, 320)  # now portrait


def test_a_pdf_gets_no_thumbnail(bucket):
    result = upload(bucket, KEY, b"%PDF-1.4\n%%EOF\n")

    assert result["result"] == "skipped"
    assert bucket.list_objects_v2(Bucket=BUCKET, Prefix="thumbnails/")["KeyCount"] == 0


def test_a_file_pretending_to_be_an_image_is_skipped(bucket):
    result = upload(bucket, KEY, b"\x89PNG\r\n\x1a\n not really a png")

    assert result["result"] == "skipped"


def test_a_decompression_bomb_is_refused(bucket):
    # Tiny on disk, but 60 megapixels once decoded
    result = upload(bucket, KEY, image_bytes("PNG", size=(10_000, 6_000), mode="L"))

    assert result["result"] == "skipped"


def test_removing_an_upload_removes_its_thumbnail(bucket):
    upload(bucket, KEY, image_bytes("JPEG"))
    bucket.delete_object(Bucket=BUCKET, Key=KEY)

    result = handler.handler(s3_event("ObjectRemoved:Delete", KEY), None)["results"][0]

    assert result["result"] == "thumbnail deleted"
    assert bucket.list_objects_v2(Bucket=BUCKET, Prefix="thumbnails/")["KeyCount"] == 0


def test_keys_with_spaces_arrive_encoded_and_are_decoded(bucket):
    key = "claims/claim 1/attachment 1"
    upload(bucket, key, image_bytes("JPEG"))

    thumbnail(bucket, "thumbnails/claims/claim 1/attachment 1.jpg")


def test_objects_outside_claims_are_ignored(bucket):
    # Its own thumbnails, for example: even a wrongly set up trigger can't make it loop
    result = upload(bucket, "thumbnails/claims/x/y.jpg", image_bytes("JPEG"))

    assert result["result"] == "ignored"
