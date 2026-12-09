# Trader integration readiness audit — 2026-12-09

## Scope and baseline

Repository: `ysfclc/Trader`  
Canonical branch: `main`  
Canonical head inspected: `68e45f737ed7ed12493e1aae231bd3420da3baf1` (2026-12-04)  
Package contract: `com.yusufculcu.trader.debug`  
No local checkout was assumed; all findings below came from repository contents and GitHub API data.

The repository README and product contract still require one connected evidence/work graph, operator-confirmed classification and promotion, no external communication without explicit action, and physical-device acceptance before the first commercial workflow is called complete.

## Open product branches

| PR | Head | Exact-head CI | Current boundary |
|---|---|---|---|
| [#29](https://github.com/ysfclc/Trader/pull/29) | `2246032d` | No successful exact-head result established in this audit | Neutral capture schema/UI foundation; promotion lifecycle and device acceptance remain open. |
| [#31](https://github.com/ysfclc/Trader/pull/31) | `95562c4` | [#866 failed](https://github.com/ysfclc/Trader/actions/runs/47606246031) | Four-workspace navigation slice; build/test gate must be repaired and rerun. |
| [#32](https://github.com/ysfclc/Trader/pull/32) | `e60e51e` | [#811 passed](https://github.com/ysfclc/Trader/actions/runs/47327184960) | Reviewable capture intake and UX foundation; 213 tests, migration/backup tests, signing/package and SBOM/OSV passed. Device visual/share acceptance remains open. |
| [#33](https://github.com/ysfclc/Trader/pull/33) | `ebd4a79` | [#872 cancelled](https://github.com/ysfclc/Trader/actions/runs/47692940100) | Integration of capture/workspace and evidence-backed profile lines; Room 20 / backup 16 reconciliation is not accepted. |

The later [run #875](https://github.com/ysfclc/Trader/actions/runs/48027005473) passed on `feature/discovery-run-persistence` at `95b4e519`. That SHA is not one of the PR heads above and is not canonical main. It is not evidence for the PR #33 integration.

## Integration risk

PR #33 combines two independent schema-19 and backup-snapshot-15 histories. The integration must preserve both histories, not select one migration chain and assume the other is equivalent.

Before merge, prove:

- Canonical main and each supported branch-origin database can migrate to Room schema 20 without dropping or reinterpreting records.
- Both source histories can be exported/imported through snapshot 16 with strict validation and correct FK-safe restore ordering.
- Required capture and profile arrays are validated, including cross-record ownership and source/evidence references.
- Malformed, incomplete, wrong-passphrase and tampered backups fail before destructive replacement; the current workspace remains unchanged.
- The full test, coverage non-regression, lint, SBOM/OSV, package/version and persistent signing-certificate checks pass on the exact final integration SHA.
- Device acceptance separately covers visual navigation, real Android share intake, install-over-existing, Room migration and encrypted backup restore.

## Decision

Keep PR #33 draft until all integration gates pass. Do not infer success from PR #32's separate passing workflow. Keep APK upload behind the existing manual `approve_installable_apk` workflow input. No feature branch was merged and no installable APK was published as part of this audit.

The canonical product gate remains physical-device acceptance of the sourcing workflow and data continuity. This audit is documentation/traceability work only; it does not authorize a new product lane.
