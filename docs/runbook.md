# Runbook

## Before class

Record the production web URL and current/previous release SHAs. Prepare Render/Supabase access,
two accounts, a private build UUID, and a demo admin UUID. Rehearse first; keep secrets off screen.

In Render, open the API service's **Events** or **Deploys** list, open the deployment, and compare
its commit SHA with this value. They must match.

## Deploy

1. Publish a tested GitHub Release; get its SHA with `git rev-list -n 1 <tag>`.
2. **Manual Deploy → Deploy a specific commit** using that SHA; deploy the matching web release.
3. Check the SHA, [API health](https://build-a-pc-w99e.onrender.com/actuator/health),
   sign-in, and saving/reopening a build on both clients.

The Blueprint leaves auto-deploy under dashboard control. A specific-commit deployment can disable it;
restore your previous setting afterward. For the rubric, production deploys must match tagged releases.

See [deployment setup](../README.md#deploy-the-api-on-render) for API URL, CORS and OAuth settings.

## Start Docker locally or with hosted services

Run commands from the repository root. Local mode starts Expo, the API, and PostgreSQL;
the database volume is preserved by `down`.

```bash
docker compose up --build
```

Stop local mode:

```bash
docker compose down
```

Hosted mode starts Expo against the Render API, which uses the hosted Supabase database:

```bash
docker compose -f compose.yml -f compose.hosted.yml --profile hosted up --build
```

Stop hosted mode:

```bash
docker compose -f compose.yml -f compose.hosted.yml --profile hosted down
```

If startup fails with `network ... not found`, recreate the local Compose stack from the
repository root. This removes orphaned containers and networks without deleting database data:

```bash
docker compose down --remove-orphans
docker compose up --build
```

## Roll back and forward

1. Record the current deploy and auto-deploy setting; temporarily set **Auto-Deploy → Off** in Render.
   Choose a previous release compatible with the current database.
2. In Render **Deploys**, select that successful deploy → **Rollback → Rollback to this deploy**.
3. Check SHA, health, login and a saved build; roll back the web host if a matching client is needed.
4. Deploy the recorded current SHA again; repeat the checks.
5. Restore the recorded auto-deploy setting in Render.

Rollback does **not** undo database changes.
It can restore old environment values: never restore a leaked secret; rebuild the older commit with current secrets instead.
[Render rollback details](https://render.com/docs/rollbacks).

## Health and request logs

```bash
curl -i https://build-a-pc-w99e.onrender.com/actuator/health
```

Expect `200` / `UP`. Copy the returned `X-Request-ID` and search it in Render **Logs**.
Find the `http_request` line: method, path, status, duration.
Locally: `docker compose logs --tail 100 api` from the repo root.
Database failures report `503` / `DOWN`. Proxy-generated errors may have no application request ID.

## Ownership and admin cards

In the signed-in production tab's console, define this helper (it does not print the token):

```js
const cardGet = path => fetch('https://build-a-pc-w99e.onrender.com/api/v1' + path, {
  headers: { Authorization: 'Bearer ' + sessionStorage.getItem('buildapc.appJwt') }
}).then(async r => ({status: r.status, requestId: r.headers.get('X-Request-ID'), body: await r.json()}));
```

### Ownership

As the build owner, `await cardGet('/builds/BUILD_UUID')` must return `200`.
As the second account, expect `403`. Confirm the owner's build still opens.
Use a private build endpoint; community routes intentionally share build information.

### Revoke admin

1. As the demo admin, `await cardGet('/admin/users')` returns `200`.
2. In Supabase SQL Editor, replace the UUID and run:

   ```sql
   UPDATE public.users SET role = 'USER' WHERE id = 'DEMO_ADMIN_UUID'::uuid;
   ```

3. Repeat the call **without signing in again**: expect `403` with the same token.
4. Restore the demo account using the same SQL with `role = 'ADMIN'`; refresh the app.

## Rotate a secret

Use the app signing key for a concrete walkthrough:

1. Privately generate a replacement with `openssl rand -base64 32`.
2. Replace `APP_JWT_SECRET_BASE64` in Render **Environment → Save only**, then redeploy the current release SHA on all API instances.
3. An old session's private request must return `401`; new sign-in must work. Verify health.

OAuth secret: replace at the provider and in Render; redeploy and test sign-in.
Database password: replace in Supabase and Render's `DB_PASSWORD`; redeploy.
Revoke leaked credentials first; remove exposed copies and run Gitleaks. Never show the values.

## Database unreachable

**Before class:** the database operator must configure an API-only login with working table/row-security permissions.
Verify login/catalog access first. Never disable `postgres` or shared logins.
Replace `buildapc_app` below with that SQL role name (no pooler project suffix).

Keep an admin SQL console open. Briefly block only the app login:

```sql
ALTER ROLE buildapc_app NOLOGIN;
SELECT pg_terminate_backend(pid) FROM pg_stat_activity
WHERE usename = 'buildapc_app' AND pid <> pg_backend_pid();
```

Show a **fresh** catalog request/search: expect an error and Retry; cached parts can hide the failure.
Health should return `503` / `DOWN`. Immediately restore access, even if the demo fails:

```sql
ALTER ROLE buildapc_app LOGIN;
```

Wait for health `200` / `UP`, then Retry and confirm real parts load.
Unexpected outage: check Supabase status, pooler host/port, credentials and connection limits.
Do not pause shared Supabase or change the production URL to localhost for the card.

## Local rehearsal and evidence

Use [README setup](../README.md) and [isolated browser tests](admin-tools.md#isolated-web-acceptance-test).
Record the card/result. File problems as `dry-run` issues with an owner, milestone and runbook fix.
