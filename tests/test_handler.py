"""
Unit tests that run on your laptop with NO AWS account.
We swap the real DynamoDB table for an in-memory fake, so we test only our logic.

Run:  python3 -m unittest discover tests -v
"""
import json
import os
import sys
import unittest
from decimal import Decimal

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "app"))

try:
    import handler
except ModuleNotFoundError:  # boto3 not installed locally -> stub it out
    import types
    sys.modules["boto3"] = types.ModuleType("boto3")
    import handler


class FakeTable:
    """Mimics the 4 DynamoDB Table methods the handler uses, backed by a dict."""
    def __init__(self):
        self.items = {}

    def put_item(self, Item):
        # Like real DynamoDB: numbers come back as Decimal, never int.
        self.items[Item["id"]] = {
            k: Decimal(v) if isinstance(v, (int, float)) else v for k, v in Item.items()
        }

    def get_item(self, Key):
        item = self.items.get(Key["id"])
        return {"Item": dict(item)} if item else {}

    def scan(self, Limit):
        return {"Items": [dict(i) for i in list(self.items.values())[:Limit]]}

    def delete_item(self, Key):
        self.items.pop(Key["id"], None)


def make_event(method, path, body=None):
    """Build the same shape of event API Gateway (HTTP API v2) sends to Lambda."""
    return {"requestContext": {"http": {"method": method}},
            "rawPath": path,
            "body": json.dumps(body) if body is not None else None}


class NotesApiTest(unittest.TestCase):
    def setUp(self):
        handler._table = FakeTable()  # inject the fake

    def call(self, method, path, body=None):
        res = handler.lambda_handler(make_event(method, path, body), None)
        return res["statusCode"], json.loads(res["body"])

    def test_create_then_get(self):
        status, note = self.call("POST", "/notes", {"text": "hello"})
        self.assertEqual(status, 201)
        status, fetched = self.call("GET", f"/notes/{note['id']}")
        self.assertEqual((status, fetched["text"]), (200, "hello"))

    def test_base64_body_from_curl_without_content_type(self):
        # What API Gateway sends for: curl -d '{"text":"hi"}' (no Content-Type)
        import base64
        event = make_event("POST", "/notes")
        event["body"] = base64.b64encode(b'{"text":"hi"}').decode()
        event["isBase64Encoded"] = True
        res = handler.lambda_handler(event, None)
        self.assertEqual(res["statusCode"], 201)
        self.assertEqual(json.loads(res["body"])["text"], "hi")

    def test_list(self):
        self.call("POST", "/notes", {"text": "a"})
        self.call("POST", "/notes", {"text": "b"})
        status, body = self.call("GET", "/notes")
        self.assertEqual((status, body["count"]), (200, 2))

    def test_missing_text_is_400(self):
        status, body = self.call("POST", "/notes", {})
        self.assertEqual(status, 400)
        self.assertIn("text", body["error"])

    def test_delete_then_404(self):
        _, note = self.call("POST", "/notes", {"text": "bye"})
        self.assertEqual(self.call("DELETE", f"/notes/{note['id']}")[0], 204)
        self.assertEqual(self.call("GET", f"/notes/{note['id']}")[0], 404)

    def test_unknown_route_is_404(self):
        self.assertEqual(self.call("PUT", "/users")[0], 404)

    # --- PUT /notes/{id} ----------------------------------------------------
    def test_put_updates_text(self):
        _, note = self.call("POST", "/notes", {"text": "old"})
        status, updated = self.call("PUT", f"/notes/{note['id']}", {"text": "new"})
        self.assertEqual(status, 200)
        self.assertEqual(updated["text"], "new")
        self.assertIn("updatedAt", updated)
        # and a fresh GET sees the change (it was really saved)
        self.assertEqual(self.call("GET", f"/notes/{note['id']}")[1]["text"], "new")

    def test_put_keeps_created_at(self):
        _, note = self.call("POST", "/notes", {"text": "old"})
        _, updated = self.call("PUT", f"/notes/{note['id']}", {"text": "new"})
        self.assertEqual(updated["createdAt"], note["createdAt"])

    def test_put_missing_note_is_404(self):
        status, _ = self.call("PUT", "/notes/nope1234", {"text": "x"})
        self.assertEqual(status, 404)
        self.assertEqual(handler._table.items, {})  # must NOT create it

    def test_put_without_text_is_400(self):
        _, note = self.call("POST", "/notes", {"text": "keep me"})
        self.assertEqual(self.call("PUT", f"/notes/{note['id']}", {})[0], 400)
        self.assertEqual(self.call("GET", f"/notes/{note['id']}")[1]["text"], "keep me")


if __name__ == "__main__":
    unittest.main()
