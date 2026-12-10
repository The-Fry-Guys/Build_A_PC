# Demo script

Prepare the production web URL, Android build, two demo accounts, and current/previous release SHAs.
Confirm [runbook prerequisites](runbook.md#before-class). Production rehearsal remains required.

## Production sign-in checklist

Android Google sign-in uses the native `{idToken}` flow specified in
[Appendix I §4.3](../project_requirements/cst438-docs/projects/p3/appendix_i_auth.md#43-google-two-code-paths).
The API verifies the Google token and issues the app JWT. Google web and GitHub
use Authorization Code + PKCE. [Auth sequence](auth-sequence.md)

1. Record the release tag and commit SHA, the deployed web and API SHAs, and the
   filename and SHA-256 of the Android APK built from that release.
2. Confirm the APK targets `https://build-a-pc-w99e.onrender.com/api/v1`. Use
   `aapt dump badging <apk>` for its package and
   `apksigner verify --print-certs <apk>` for the signer's SHA-1. Match the pair
   to the Android OAuth client in Google Cloud. Match the APK's public Google
   web client ID to `GOOGLE_WEB_CLIENT_ID` on the Render API.
3. On the [deployed web client](https://build-a-pc-bprm.onrender.com/) and the
   signed APK on a Google Play-enabled device or emulator, run the four checks
   below. Use one verified email for GitHub and a different verified email for
   Google to avoid the expected cross-provider `409`. For each row, sign in,
   confirm the account appears in Profile, then log out. On Android, also reopen
   a saved build from the live API.

| Client | Provider | Release result |
| --- | --- | --- |
| Web | GitHub | Pending |
| Web | Google | Pending |
| Android | GitHub | Pending |
| Android | Google | Pending |

For each result, record the date and release SHA. For a failure, note the step,
error message, and API request ID if available.

On 2026-12-09, the deployed web home and `/auth` returned HTTP 200. The Render
API health check returned UP. A signed local candidate from
`3e53d15` (`app-release.apk`) contains the hosted API URL and both configured
OAuth client IDs. The candidate's package is `com.anonymous.client`.

- Signer SHA-1 `11:77:CC:68:D4:D3:F0:A3:9F:48:0A:23:75:5D:A3:75:A0:C7:0A:29`
- APK SHA-256 `8cf07e5c10103352960be697f45a439c695db1428c05c3c301966f2ab4297f7a`

## Product walkthrough

1. Create a fresh account live. Demonstrate GitHub and Google sign-in on web and Android.
2. Build a PC, show an incompatibility and its explanation, then correct it.
3. Set a budget, save, and reopen the build on the other platform.
4. Show admin tools. Close with the [planned-versus-shipped report](prd.md#7-final-planned-versus-shipped)
   on the final slide. Show each acceptance criterion, its status, and its issue link where available.

## Web error checks

| Response | Expected feedback and recovery |
| --- | --- |
| 401 during compatibility | Explain that the session ended and warn about draft changes before offering sign-in. |
| 403 opening a build | Explain the access denial and offer a list refresh while keeping the user signed in. |
| 404 opening a stale build | Explain that the build is missing. Refresh the list to drop the stale entry. |
| 500 loading parts or saving | Show a server error and offer a retry. A failed save keeps the name and selected parts. |

Browser coverage: [web error scenarios](../client/src/test/e2e/web-errors.spec.ts)
and [catalog outage recovery](../client/src/test/e2e/outage.spec.ts).

## Drawn scenario card

| Card | Runbook steps | Expected result |
| --- | --- | --- |
| Another user's resource | [Ownership](runbook.md#ownership) | Owner gets 200; second account gets 403. |
| Rollback and forward | [Rollback](runbook.md#roll-back-and-forward) | Previous release works; current release is restored. |
| Health and log line | [Request logs](runbook.md#health-and-request-logs) | Health response ID matches one request log. |
| Revoke admin | [Admin revocation](runbook.md#revoke-admin) | Same JWT gets 403 after role removal. |
| Leaked secret | [Rotation](runbook.md#rotate-a-secret) | Explain replacement/redeploy; old key rejected, new login works. |
| Database unreachable | [Database outage](runbook.md#database-unreachable) | Fresh request shows error; recovery restores real data. |

Follow the card on production. Restore changed roles/access and the current release afterward.
Each member explains their PR, its design and covering test. File findings as described in the runbook.
