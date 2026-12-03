# Sprint 4 Retro

Snapshot: 2026-12-02, after PR #66 merged and while PR #68 remained open.

## Planned vs. done

| Sprint 4 milestone scope | Stories | Difficulty units |
|---|---:|---:|
| Assigned / tracked | 4 | 13 |
| Closed and merged | 1 | 4 |
| Still open | 3 | 9 |

Source: [Sprint 4 milestone](https://github.com/The-Fry-Guys/Build_A_PC/milestone/4),
using the existing difficulty labels. The milestone stories were [compatibility
#5](https://github.com/The-Fry-Guys/Build_A_PC/issues/5) (size 5),
[share PC builds #27](https://github.com/The-Fry-Guys/Build_A_PC/issues/27)
(size 3), [70% test coverage #32](https://github.com/The-Fry-Guys/Build_A_PC/issues/32)
(size 1), and [social features #35](https://github.com/The-Fry-Guys/Build_A_PC/issues/35)
(size 4).

Because Sprint 3 ended on November 19, post-sprint work was also checked from
November 20 onward. This included dependency maintenance PRs
[#62](https://github.com/The-Fry-Guys/Build_A_PC/pull/62),
[#63](https://github.com/The-Fry-Guys/Build_A_PC/pull/63),
[#64](https://github.com/The-Fry-Guys/Build_A_PC/pull/64), and
[#65](https://github.com/The-Fry-Guys/Build_A_PC/pull/65). They are still open
and were not counted as Sprint 4 stories.

Social features were completed and merged in [PR #66](https://github.com/The-Fry-Guys/Build_A_PC/pull/66).
The work added community-build browsing, ratings and critiques, database and API
support, client screens and navigation, API tests, and contract/ERD updates.
Coverage and browser acceptance work is in [PR #68](https://github.com/The-Fry-Guys/Build_A_PC/pull/68),
which remains open and therefore is not counted as completed. That PR reports
90% overall coverage and adds browser tests for guest browsing, admin access,
authentication setup, and saving and reopening a budgeted build.

## Carried over

- [Compatibility #5](https://github.com/The-Fry-Guys/Build_A_PC/issues/5): size 5.
- [Share PC builds #27](https://github.com/The-Fry-Guys/Build_A_PC/issues/27): size 3.
- [70% test coverage #32](https://github.com/The-Fry-Guys/Build_A_PC/issues/32): size 1,
  pending PR #68 review and merge.

The social feature implementation is merged, but the community UI and review
workflow still need broader browser and manual mobile verification. The
coverage result in PR #68 should also be confirmed from the final merged
branch.

## What we learned

Full-stack features need coordinated changes across migrations, API contracts,
server authorization, client navigation, and tests. The social feature work
made that dependency visible: backend and client changes landed together, while
the later E2E work addressed behavior that unit and API tests did not cover.
We also learned that milestone and PR status must be kept synchronized; an
implemented change in an open PR should not be counted as completed sprint work.

## Change for next sprint

Update milestone and PR status before sprint review, and add an acceptance
checklist for each story that includes merged code, API/client tests, browser
coverage where appropriate, and manual web/Android verification. Finish the
compatibility and sharing stories before expanding the next feature area.
