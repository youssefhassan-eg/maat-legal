#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يبعت إشعار تحديث لكل الأجهزة المشتركة في موضوع "updates" بعد نشر إصدار.

Sends one update notification to every device subscribed to the "updates" topic, right after a release is published. Standard library only: the JWT is signed with the openssl command, so the
job needs no pip installs.

Secret: FCM_SERVICE_ACCOUNT_JSON holds the Firebase service account JSON as text.
When the secret is missing the script prints one line and exits 0, so the release never fails because of the notification.
"""
import base64
import json
import os
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request

SCOPE = "https://www.googleapis.com/auth/firebase.messaging"
TOPIC = "updates"


def b64(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def post_json(url: str, payload: dict, headers: dict) -> dict:
    body = json.dumps(payload).encode("utf-8")
    req = urllib.request.Request(url, data=body, headers=headers, method="POST")
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def post_form(url: str, fields: dict) -> dict:
    body = urllib.parse.urlencode(fields).encode("utf-8")
    req = urllib.request.Request(
        url, data=body, headers={"Content-Type": "application/x-www-form-urlencoded"}, method="POST"
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))
def access_token(sa: dict) -> str:
    """توكن من حساب الخدمة عن طريق JWT موقّع بـopenssl."""
    now = int(time.time())
    header = {"alg": "RS256", "typ": "JWT"}
    claims = {
        "iss": sa["client_email"],
        "scope": SCOPE,
        "aud": sa.get("token_uri", "https://oauth2.googleapis.com/token"),
        "iat": now,
        "exp": now + 3600,
    }
    signing_input = b64(json.dumps(header).encode()) + "." + b64(json.dumps(claims).encode())
    with tempfile.TemporaryDirectory() as tmp:
        key_path = os.path.join(tmp, "key.pem")
        fd = os.open(key_path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
        with os.fdopen(fd, "w") as f:
            f.write(sa["private_key"])
        sig = subprocess.run(
            ["openssl", "dgst", "-sha256", "-sign", key_path],
            input=signing_input.encode(),
            stdout=subprocess.PIPE,
            check=True,
        ).stdout
    assertion = signing_input + "." + b64(sig)
    token_uri = sa.get("token_uri", "https://oauth2.googleapis.com/token")
    return post_form(token_uri, {
        "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer",
        "assertion": assertion,
    })["access_token"]


def main() -> int:
    raw = os.environ.get("FCM_SERVICE_ACCOUNT_JSON", "").strip()
    if not raw:
        print("FCM_SERVICE_ACCOUNT_JSON is not set; skipping the update notification.")
        return 0
    sa = json.loads(raw)
    project = sa.get("project_id") or os.environ.get("FCM_PROJECT_ID", "")
    if not project:
        print("No project_id in the service account; skipping the update notification.")
        return 0

    tag = (os.environ.get("RELEASE_TAG") or "").strip()
    name = (os.environ.get("RELEASE_NAME") or tag).strip()
    url = (os.environ.get("RELEASE_URL") or "").strip()
    version = tag[1:] if tag.lower().startswith("v") else tag
    title = os.environ.get("NOTIFY_TITLE") or "تحديث جديد في ماعت"
    body = os.environ.get("NOTIFY_BODY") or "الإصدار %s نزل. افتح التطبيق للتحديث." % (version or tag)

    token = access_token(sa)
    message = {
        "message": {
            "topic": TOPIC,
            "notification": {"title": title, "body": body},
            "data": {"version": version, "name": name, "url": url, "title": title, "body":body},
            "android": {"priority": "normal", "notification": {"channel_id": "maat_updates"}},
        }
    }
    endpoint = "https://fcm.googleapis.com/v1/projects/%s/messages:send" % project
    try:
        result = post_json(endpoint, message, {
            "Authorization": "Bearer " + token,
            "Content-Type": "application/json; UTF-8",
        })
    except urllib.error.HTTPError as e:
        print("FCM refused the message: %s %s" % (e.code, e.read().decode("utf-8", "replace")))
        return 1
    print("Sent to topic '%s': %s" % (TOPIC, json.dumps(result)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
