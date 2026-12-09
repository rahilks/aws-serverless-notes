# 30-Minute AWS Backend Lab: A Serverless Notes API

You'll build a real REST API on AWS, call it with `curl`, look at its logs, then delete it.

```
   You (curl)                      AWS (your project's Region, e.g. us-east-2)
 ┌───────────┐   HTTPS   ┌──────────────┐  event  ┌──────────┐  SDK call  ┌───────────┐
 │  client   │ ────────▶ │ API Gateway  │ ──────▶ │  Lambda  │ ─────────▶ │ DynamoDB  │
 └───────────┘ ◀──────── │ (front door) │ ◀────── │ (your    │ ◀───────── │ (database)│
               JSON resp └──────────────┘  dict   │  Python) │            └───────────┘
                                                  └────┬─────┘
                                     IAM role ─────────┘  print() ──▶ CloudWatch Logs
```


> 📱 **Android client:** [`android/`](android/README.md) is a Jetpack Compose app that uses this API.

## What you'll learn

| Backend concept | AWS service that does it here | Plain-English meaning |
|---|---|---|
| REST API, routes, HTTP status codes | **API Gateway** (HTTP API) | The public URL that takes requests and hands them to your code |
| Server / compute | **Lambda** | Runs your function only when a request comes in. No server to manage, and it costs nothing when idle |
| Database (CRUD) | **DynamoDB** | A NoSQL key-value table. You look up items by their key |
| Authorization between services | **IAM** roles and policies | Says which service may call which, and what it may do |
| Logging / observability | **CloudWatch Logs** | Where your `print()` output ends up |
| Rate limiting | API Gateway throttling | Protects your backend and your bill |
| Unit testing with fakes | `unittest` + a fake table | Testing your logic without the cloud |

**Cost:** fractions of a cent, and all of it falls in the free tier. Step 7 deletes everything.

## Timeline (about 30 min)

| Min | Step |
|---|---|
| 0–3 | 0. Sign in and run the tests locally |
| 3–8 | 1. Create the database |
| 8–12 | 2. Create the IAM role |
| 12–16 | 3. Deploy the Lambda function |
| 16–20 | 4. Create the API |
| 20–25 | 5. Call it + 6. read the logs |
| 25–30 | Challenge, then 7. clean up |

Run every command from this folder (`aws-backend-lab/`).

---

## Step 0: Sign in and test locally

```bash
aws login
```
Your CLI session uses temporary credentials, which expire. `aws login` gets you fresh ones.

```bash
aws sts get-caller-identity
```
This asks AWS who you are. If it prints your account ID, your credentials work.

```bash
aws configure get region
```
This should print your project's selected Region (`us-east-2` on this machine). To confirm it, open AWS Settings → View all projects → Overview → Additional Info → Region. Every resource in this lab is created there.

```bash
python3 -m unittest discover tests -v
```
**What's happening:** this runs [tests/test_handler.py](tests/test_handler.py). It replaces DynamoDB with a `FakeTable`, a plain Python dict, and sends fake API Gateway events to your handler. That's how you test business logic quickly without touching the cloud. You should see 5 tests pass.

**Read the code now (2 minutes):** open [app/handler.py](app/handler.py). Look for three things:
1. **`lambda_handler(event, context)`**: Lambda calls this function once per request. `event` is the HTTP request turned into a dict.
2. **Routing**: the `if parts == ["notes"] and method == "GET"` lines. This is all a "router" in a web framework really does.
3. **`response(status, body)`**: you return a dict, and API Gateway turns it back into a real HTTP response.

---

## Step 1: Create the database (DynamoDB)

```bash
./scripts/01_create_table.sh
```

**What it does:** creates a table called `notes-lab` with a **primary key** named `id`.

**How it works:**
- DynamoDB stores **items** (think JSON objects). Every item must have the key attribute (`id`). Any other fields are optional and can differ from item to item. That's the "schemaless" part of NoSQL.
- Lookups **by key** (`get_item`) are fast at any size. `scan` reads the whole table, which is fine for a lab but is the classic thing to avoid in production.
- `PAY_PER_REQUEST` means you never size servers or capacity. You pay per read and write.

**Compare to SQL:** `put_item` ≈ `INSERT`, `get_item` ≈ `SELECT … WHERE id=?`, `delete_item` ≈ `DELETE`, `scan` ≈ `SELECT *` (with no index).

**Look at it:** open the AWS Console → DynamoDB → Tables → `notes-lab`.

---

## Step 2: Create the permissions (IAM role)

```bash
./scripts/02_create_role.sh
```

**What it does:** creates a **role**, which is an identity your Lambda function "puts on" when it runs.

**How it works:** a role has two separate policies:
1. **Trust policy** ([iam/trust-policy.json](iam/trust-policy.json)): **who** may use this role. Here that's only the Lambda service.
2. **Permission policies**: **what** the role may do.
   - `AWSLambdaBasicExecutionRole` lets the function write logs.
   - Our inline policy allows exactly 4 DynamoDB actions on exactly 1 table.

This is **least privilege**: give code only the access it needs. If this function were ever compromised, it still couldn't touch other tables or services.

> 💡 By default, AWS denies everything. Nothing can call anything unless a policy allows it. Most "AccessDenied" errors you'll ever hit come from IAM.

---

## Step 3: Deploy the code (Lambda)

```bash
./scripts/03_deploy_lambda.sh
```

**What it does:** zips `app/handler.py` and creates the function `notes-lab-api`.

**How it works:** the key settings in the script are:

| Setting | Value | Why |
|---|---|---|
| `--runtime` | `python3.13` | The language environment. `boto3`, the AWS SDK, is already included |
| `--handler` | `handler.lambda_handler` | Which `file.function` Lambda should call |
| `--role` | the role from Step 2 | The permissions your code runs with |
| `--environment` | `TABLE_NAME=notes-lab` | Config goes in environment variables, not in the code |
| `--architectures` | `arm64` | Graviton processors, about 20% cheaper |
| `--timeout` | `10` | Stop runaway requests after 10 seconds |

**Cold start vs. warm:** the first request starts a fresh environment and runs the code at the top of the file, which is slower. Later requests reuse it, which is fast. That's why `get_table()` caches the client in a global variable.

**Test the function directly, without an API:**
```bash
aws lambda invoke --function-name notes-lab-api \
  --cli-binary-format raw-in-base64-out \
  --payload '{"requestContext":{"http":{"method":"GET"}},"rawPath":"/notes"}' \
  out.json && cat out.json && rm out.json
```

---

## Step 4: Open the front door (API Gateway)

```bash
./scripts/04_create_api.sh
```

**What it does:** creates a public HTTPS URL and connects it to your function.

**How it works:**
1. **`create-api --target <lambda>`** ("quick create") makes three things in one call:
   - a **`$default` route** that catches every method and path
   - a **proxy integration**, which forwards the whole request to Lambda
   - an auto-deployed **`$default` stage**, which is the live version of the API
2. **Throttling** limits it to 5 requests per second (burst of 10), so a leaked URL can't run up a bill.
3. **`lambda add-permission`** is a resource-based policy on the *function* itself. It says: "API Gateway, for this API only, may invoke me." Step 2 controlled what Lambda can do. This controls *who can call* Lambda.

**Why HTTP API and not REST API?** HTTP API is up to ~70% cheaper and has lower latency. Choose REST API only when you need its extra features: API keys and usage plans, WAF, request validation, or caching.

---

## Step 5: Call your API

```bash
./scripts/05_test_api.sh
```

The script runs a full **CRUD** cycle. Watch the status codes:

| Request | Expected | Meaning |
|---|---|---|
| `POST /notes` | **201** Created | New note saved, and the response includes its `id` |
| `GET /notes` | **200** OK | Lists notes |
| `GET /notes/{id}` | **200** OK | One note |
| `PUT /notes/{id}` | **200** OK | Text replaced (added in the Challenge; 404 if the id doesn't exist) |
| `POST /notes` with `{}` | **400** Bad Request | Input validation: the *client's* mistake |
| `DELETE /notes/{id}` | **204** No Content | Deleted |
| `GET /notes/{id}` again | **404** Not Found | It's gone |

**Try your own calls:**
```bash
curl -s -X POST "$(cat .api_url)/notes" -d '{"text":"hello from curl"}'
```

```bash
curl -s "$(cat .api_url)/notes"
```

Then open the DynamoDB console → `notes-lab` → **Explore table items** to see your data stored there.

---

## Step 6: Read the logs (CloudWatch)

```bash
aws logs tail /aws/lambda/notes-lab-api --since 10m
```

**What you'll see:**
- Your `print()` lines, for example `{"method": "POST", "path": "/notes"}`.
- A `REPORT` line for each request, showing **Duration**, **Billed Duration**, **Memory Used** and, on cold starts, **Init Duration**. Compare the first request with later ones and you'll see the cold start.

Add `--follow` to stream new log lines live while you `curl` from another terminal tab.

---

## 🏆 Challenge (if you have time): add `PUT /notes/{id}`

1. In [app/handler.py](app/handler.py), add a route for `PUT` that calls `get_table().put_item(...)` with the same `id` and the new `text`. Return 404 if the note doesn't exist.
2. Add `"dynamodb:UpdateItem"` to the policy in `02_create_role.sh` only if you use `update_item`. `put_item` is already allowed.
3. Add a test in [tests/test_handler.py](tests/test_handler.py) and run the tests.
4. Redeploy. The script updates the existing function:
   ```bash
   ./scripts/03_deploy_lambda.sh
   ```

This is the real backend loop: **change → test locally → deploy → verify → check logs**.

---

## Step 7: Clean up

```bash
./scripts/99_cleanup.sh
```

This deletes the API, the function, its logs, the role and the table, in reverse order of creation. The table's data is gone for good. Everything is tagged `project=notes-lab`, so you can also find any leftovers by searching that tag in the console.

---

## Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `Your session has expired` | Run `aws login` |
| `AccessDeniedException` on a call that worked before | Your project may have hit a spend limit. Check AWS Settings → Billing |
| `The role defined for the function cannot be assumed` | IAM hadn't propagated yet. Wait 10 seconds and re-run step 3 |
| API returns `{"message":"Internal Server Error"}` | Lambda crashed or isn't allowed to run. Check Step 6 logs, and that step 4's `add-permission` ran |
| API returns `{"error":"Internal server error"}` (lowercase) | Your code caught an error. The details are in the logs |
| `TypeError: Object of type Decimal is not JSON serializable` in logs | DynamoDB returns numbers as `Decimal`; `response()` converts them via `_json_default` |
| `ResourceConflictException` / `already exists` | That step already ran. Continue with the next step, or run cleanup and start over |
| `{"message":"Too Many Requests"}` | The throttling from step 4 is working 🙂 |

## Where to go next

- **Infrastructure as Code:** these scripts are *imperative* ("do this, then that"). Real teams describe the same resources *declaratively* in **AWS SAM**, **CDK**, or **CloudFormation**, so a single command creates, updates, or deletes the whole stack. Rewriting this lab as a SAM `template.yaml` is a good next exercise.
- **Authentication:** right now anyone with the URL can call the API. Adding a **Cognito JWT authorizer** to the HTTP API is the usual next step.
- **Better queries:** add a `userId` partition key and `createdAt` sort key, so you can `Query` one user's notes in order instead of using `Scan`.
