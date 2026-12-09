"""
Notes API — a tiny REST backend running on AWS Lambda.

Flow of one request:
  Client (curl) --HTTP--> API Gateway --event(JSON)--> this Lambda --SDK--> DynamoDB

API Gateway turns the HTTP request into a Python dict called `event`.
We read the method + path from it, do the work, and return a dict
that API Gateway turns back into an HTTP response.

Routes:
  GET    /notes          -> list all notes
  POST   /notes          -> create a note   body: {"text": "..."}
  GET    /notes/{id}     -> get one note
  PUT    /notes/{id}     -> replace a note's text   body: {"text": "..."}
  DELETE /notes/{id}     -> delete one note
"""

import base64
import json
import os
import time
from decimal import Decimal
import uuid

import boto3  # AWS SDK for Python, pre-installed in the Lambda Python runtime

# ---------------------------------------------------------------------------
# Code OUTSIDE the handler runs once per "cold start" (when Lambda creates a
# new execution environment). Reusing the client across requests is faster.
# ---------------------------------------------------------------------------
TABLE_NAME = os.environ.get("TABLE_NAME", "notes-lab")  # set by deploy script
_table = None


def get_table():
    """Create the DynamoDB table client lazily (lets unit tests swap it out)."""
    global _table
    if _table is None:
        _table = boto3.resource("dynamodb").Table(TABLE_NAME)
    return _table


def _json_default(value):
    """DynamoDB returns ALL numbers as Decimal, which json.dumps can't handle.
    json.dumps calls this for any type it doesn't know; we turn Decimal into int/float."""
    if isinstance(value, Decimal):
        return int(value) if value == value.to_integral_value() else float(value)
    raise TypeError(f"Object of type {type(value).__name__} is not JSON serializable")


def response(status, body):
    """Shape a return value the way API Gateway (HTTP API, payload v2) expects."""
    return {
        "statusCode": status,
        "headers": {"Content-Type": "application/json"},
        "body": json.dumps(body, default=_json_default),
    }


# ---------------------------------------------------------------------------
# The handler: Lambda calls this function once per request.
# ---------------------------------------------------------------------------
def lambda_handler(event, context):
    # Logs from print() go to CloudWatch Logs automatically.
    method = event["requestContext"]["http"]["method"]
    path = event.get("rawPath", "/")
    print(json.dumps({"method": method, "path": path}))

    parts = [p for p in path.split("/") if p]  # "/notes/abc" -> ["notes", "abc"]

    try:
        if parts == ["notes"] and method == "GET":
            return list_notes()
        if parts == ["notes"] and method == "POST":
            return create_note(event)
        if len(parts) == 2 and parts[0] == "notes" and method == "GET":
            return get_note(parts[1])
        if len(parts) == 2 and parts[0] == "notes" and method == "PUT":
            return update_note(parts[1], event)
        if len(parts) == 2 and parts[0] == "notes" and method == "DELETE":
            return delete_note(parts[1])
        return response(404, {"error": f"No route for {method} {path}"})
    except ValueError as err:  # bad input from the client -> 400
        return response(400, {"error": str(err)})
    except Exception as err:  # anything else is our bug -> 500 (details in logs)
        print(f"ERROR: {err!r}")
        return response(500, {"error": "Internal server error"})


# ---------------------------------------------------------------------------
# Business logic — each function = one database operation.
# ---------------------------------------------------------------------------
def parse_text(event):
    """Read and validate the "text" field from the request body (POST and PUT share this)."""
    raw = event.get("body") or "{}"
    # API Gateway base64-encodes bodies whose Content-Type isn't clearly text
    # (e.g. curl -d without -H 'Content-Type: application/json' sends
    # application/x-www-form-urlencoded). It sets isBase64Encoded so we can undo it.
    if event.get("isBase64Encoded"):
        raw = base64.b64decode(raw).decode("utf-8")
    try:
        data = json.loads(raw)
    except json.JSONDecodeError:
        raise ValueError("Body must be valid JSON")

    text = (data.get("text") or "").strip()
    if not text:
        raise ValueError("Field 'text' is required")
    if len(text) > 500:
        raise ValueError("Field 'text' must be 500 characters or fewer")
    return text


def create_note(event):
    text = parse_text(event)

    note = {
        "id": str(uuid.uuid4())[:8],      # partition key (primary key)
        "text": text,
        "createdAt": int(time.time()),
    }
    get_table().put_item(Item=note)       # INSERT
    return response(201, note)            # 201 = Created


def list_notes():
    # Scan reads the WHOLE table. Fine for a lab; in production you'd Query
    # by key instead, because Scan gets slow and costly as data grows.
    items = get_table().scan(Limit=50).get("Items", [])
    return response(200, {"notes": items, "count": len(items)})


def get_note(note_id):
    item = get_table().get_item(Key={"id": note_id}).get("Item")  # SELECT by key
    if not item:
        return response(404, {"error": "Note not found"})
    return response(200, item)


def update_note(note_id, event):
    text = parse_text(event)              # validate first: bad input -> 400

    existing = get_table().get_item(Key={"id": note_id}).get("Item")
    if not existing:
        return response(404, {"error": "Note not found"})

    # put_item with an EXISTING key replaces the whole item, so we copy over
    # the fields we want to keep (createdAt) and add an updatedAt timestamp.
    note = {
        "id": note_id,
        "text": text,
        "createdAt": int(existing["createdAt"]),
        "updatedAt": int(time.time()),
    }
    get_table().put_item(Item=note)       # UPDATE (by overwriting)
    return response(200, note)            # 200 = OK, return the new version


def delete_note(note_id):
    get_table().delete_item(Key={"id": note_id})  # DELETE by key
    return response(204, {})                       # 204 = No Content
