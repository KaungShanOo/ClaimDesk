import os
import sys
from pathlib import Path

import boto3
import pytest
from moto import mock_aws

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "src"))

BUCKET = "claimdesk-documents"


@pytest.fixture
def bucket(monkeypatch):
    """An in-memory S3 bucket (moto): no AWS account or network needed."""
    for name, value in {
        "AWS_ACCESS_KEY_ID": "test",
        "AWS_SECRET_ACCESS_KEY": "test",
        "AWS_DEFAULT_REGION": "ap-southeast-1",
    }.items():
        monkeypatch.setenv(name, value)
    with mock_aws():
        client = boto3.client("s3")
        client.create_bucket(Bucket=BUCKET, CreateBucketConfiguration={"LocationConstraint": "ap-southeast-1"})
        import handler

        monkeypatch.setattr(handler, "_s3", client)
        yield client


def s3_event(event_name, key, bucket=BUCKET):
    """The shape of the event S3 sends to Lambda, with the key URL-encoded as S3 does."""
    from urllib.parse import quote_plus

    return {
        "Records": [
            {
                "eventName": event_name,
                "s3": {"bucket": {"name": bucket}, "object": {"key": quote_plus(key, safe="/")}},
            }
        ]
    }
