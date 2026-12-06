# Demo script

Prepare the production web URL, Android build, two demo accounts, and current/previous release SHAs.
Confirm [runbook prerequisites](runbook.md#before-class). Production rehearsal remains required.

## Product walkthrough

1. Create a fresh account live. Demonstrate GitHub and Google sign-in on web and Android.
2. Build a PC, show an incompatibility and its explanation, then correct it.
3. Set a budget, save, and reopen the build on the other platform.
4. Show admin tools. Close with issue-linked planned-versus-shipped results.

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
