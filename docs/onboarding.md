# Visitor onboarding

Team numbers, host/visitor assignments for both halves, issue links in both
directions, and visitor command logs were submitted separately in a text file
that is not stored in this repository.

## Recorded clean run

[#56 — Onboarding Test 1](https://github.com/The-Fry-Guys/Build_A_PC/issues/56)
was filed by Sarah Wafa (`sarahW05`) on November 17, 2026. Sarah visited in the
first half and hosted in the second half.

The visitor reported:

> Ran perfectly, had no issues and didn't need any clarification

Commands recorded in the issue, reported successful:

```bash
cp .env.example .env
cp client/.env.example client/.env
docker compose up --build
cd api/
./gradlew test
```

## Follow-up

No blockers were reported in #56. A December 1, 2026
[comment by `anntreasajojo`](https://github.com/The-Fry-Guys/Build_A_PC/issues/56#issuecomment-7326661536)
records “Answered.”

The course requires onboarding issues to be labeled `onboarding` and every
reported blocker to be fixed or answered before final submission. The visitor
instructions are the [README](../README.md) and [runbook](runbook.md).
