# Trader integration readiness audit — 2026-12-29

## Canonical baseline

- Repository: `ysfclc/Trader`; canonical branch: `main`.
- Main ref inspected: `86901445e3c36e5d5323769fe71c466bfe8b8be8` (documentation-only commits after the last application-code commit).
- Last application-code commit on main: `d85463fbf7a2c551c3363f423186971a795db03c`.
- Android debug identity remains `com.yusufculcu.trader.debug`; the canonical candidate documented by README is `0.14.1-debug`, versionCode 15. The last published installable artifact remains `0.14.0-debug`; publication of a newer installable candidate requires the workflow's explicit manual approval.
- Main's latest observed push CI for `8690144` completed successfully: Gradle tests/coverage, clean build, lint, SBOM/OSV and persistent package/signature verification passed. APK upload was skipped because this was a push event.

## SUZEK branch evidence

- Open PR [#35](https://github.com/ysfclc/Trader/pull/35), head `2213aecef28066693197b7ca9a48af5064821e19`, proposes SUZEK universal demand/supply graph, typed matcher, Field workspace, approvals/trace, deals/commission, Room v18 and encrypted backup snapshot v14.
- Exact-head Android CI [#907](https://github.com/ysfclc/Trader/actions/runs/49787879706) and push CI [#906](https://github.com/ysfclc/Trader/actions/runs/49787875639) both completed successfully. The exact-head job passed coverage utility tests, Gradle test/coverage/build/lint, CycloneDX/SBOM, OSV scan and persistent package/signature verification. CI confirmed package `com.yusufculcu.trader.debug`, versionCode 16 and versionName `0.15.0-debug`.
- Persistent installable APK upload was skipped. CI success does not establish physical-device upgrade, migration, encrypted restore or commercial workflow acceptance.
- PR #35's description reports 216/217 local tests; that local statement is not substituted for the exact-head CI result and was not independently reproduced in this run.

## Integration collision and hold decision

| PR | Current evidence | Integration risk / boundary |
|---|---|---|
| [#29](https://github.com/ysfclc/Trader/pull/29) | Older broad product/capture redesign proposal | Overlaps the later capture and workspace implementation; not a separate merge unit. |
| [#31](https://github.com/ysfclc/Trader/pull/31) | Older UX/navigation branch; its prior exact-head CI failed | Superseded/overlapping navigation work; physical visual acceptance still required. |
| [#32](https://github.com/ysfclc/Trader/pull/32) | Exact-head CI reported passing 213 unit/UI tests and migration/backup checks | Independently adds Room 17→18 capture intake and encrypted backup support. It is not automatically compatible with PR #35's different 17→18 migration. |
| [#33](https://github.com/ysfclc/Trader/pull/33) | Draft consolidation proposal; its recorded exact-head workflow was cancelled | Attempts to reconcile independent schema-19 / backup-snapshot-15 histories using Room 20 / snapshot 16. This is not a validated merge path. |
| [#34](https://github.com/ysfclc/Trader/pull/34) | Documentation-only audit branch from Dec 9 | Its canonical-main baseline and PR status are stale; this audit supersedes its snapshot. |
| [#35](https://github.com/ysfclc/Trader/pull/35) | Ready-for-review; exact-head CI #907 passed | SUZEK Room 18 / backup 14 proposal; must not be merged independently of the competing Room 18 capture history or without explicit operator approval. |

**Decision:** Keep canonical main unchanged and do not merge PR #35 or combine PRs #29–#35 in this run. The project lock and README require the first Industrial Sourcing Desk workflow to pass physical-device acceptance before another product lane is started. Main is Room v17 / backup snapshot v13; PR #35's schema 18 / snapshot 14 and PR #32's separate schema 18 migration cannot simply be stacked. PR #33 is an unverified attempted reconciliation, not proof that the histories are compatible.

## Required order

1. Obtain the installable canonical `0.14.1-debug` candidate through the explicitly approved workflow-dispatch path; do not uninstall or clear existing app data.
2. Export a fresh encrypted backup, install over the existing package signed by the same persistent development certificate, and verify Room migration, records, preferences and browser state.
3. Exercise the complete Industrial Sourcing Desk flow on the target device, including evidence, comparison, shortlist decision, Activity and close/reopen persistence.
4. Only after that gate, choose one canonical capture/schema line and produce a single tested migration/backup reconciliation plan. Test every supported legacy database and backup snapshot path before any merge.
5. Keep all external communications and commercial commitments operator-approved.

## Scope of this run

Documentation and GitHub evidence audit only. No application source, Room schema, backup format, package ID, signing identity, release artifact or user data was changed.
