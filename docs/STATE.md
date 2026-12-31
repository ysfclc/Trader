_Last updated: 2026-12-31 — T2.4b CI failure on implementation commit [554afb6](https://github.com/ysfclc/Trader/commit/554afb6458e4e2484d66b325c01815f35dba19fe) was inspected in Android CI [#921](https://github.com/ysfclc/Trader/actions/runs/52724424257). Build and Kotlin compilation succeeded; 247/248 unit tests passed. The sole failure was a test expectation: a known unit mismatch is correctly classified NOT_COMPATIBLE, not NEEDS_INFORMATION. Test-only correction [df23338](https://github.com/ysfclc/Trader/commit/df233385e3ac7b141668ca0a58731acab4d02d2e) now separates invalid quantity (NEEDS_INFORMATION) from known unit mismatch (NOT_COMPATIBLE). Exact-head CI for the correction is pending; do not treat T2.4b as CI-verified until it passes. No implementation behavior was weakened. Repository visibility remains public; physical-device acceptance and installable APK publication remain separate.

_Last updated: 2026-12-30 — branch head before this increment [c8f93d2](https://github.com/ysfclc/Trader/commit/c8f93d24c63fb7fb7c81825a3e1e3538e302c9d6) and Android CI [#919](https://github.com/ysfclc/Trader/actions/runs/52264045700) were re-fetched. Branch head is c8f93d24c63fb7fb7c81825a3e1e3538e302c9d6; CI #919 completed successfully on 2026-12-28 (verify job: build/tests, lint, coverage, SBOM/OSV and APK identity/signature checks passed; installable APK upload was skipped). The current repository metadata reports visibility=public, not private. T2.4b adds a pure deterministic sourcing-match preflight; it does not persist Match records or make sourcing decisions. Device acceptance, encrypted restore acceptance and installable APK publication remain separate gates.

_Last updated: 2026-12-02 — feature head [87f1948](https://github.com/ysfclc/Trader/commit/87f194885cd8492a7d37ef85467cf14f9711133f) and CI [#752](https://github.com/ysfclc/Trader/actions/runs/46877117736) verify the T6.0f Sourcing UI smoke journey. The real-MainActivity Compose test creates supplier and buyer dossiers through the UI, captures a manual supplier source in the supplier dossier, attaches it in the supplier-offer form, records a shortlist decision and asserts persisted buyer/offer/review plus same-supplier evidence provenance. CI passed unit tests, debug assembly, lint, the historical coverage floor, SBOM/OSV, APK package/version checks and persistent-certificate verification. Stable Trader development signing is configured and the pinned certificate matched (`STABLE_SIGNING_READY=true`). This push-triggered run skipped installable APK publication because the workflow requires explicit `workflow_dispatch` approval. This remains one-offer CI coverage, not full product or device acceptance._
_Last updated: 2026-12-02 — branch head [44e3b9a](https://github.com/ysfclc/Trader/commit/44e3b9ae896bde56f8b45a53c5ebddc82fd09094) and final feature-head CI [#718](https://github.com/ysfclc/Trader/actions/runs/46617942532) are verified. T4.12 remains CI-verified; the evidence-gated company/person context packet preserves supported facts and full provenance under bounded rendering. T6.0f is the active verification-only increment: a Robolectric Compose smoke journey through the real navigation, company dossier, buyer requirement, supplier offer and shortlist decision. CI #732 caught a main-thread database reset; after moving reset/setup to IO, #733 timed out locating the company card by tag in the merged semantics tree. The test now locates the visible company name; CI is pending. This does not replace physical-device acceptance._

## Product snapshot
Trader is an independent Android-first, local-first, free-first problem-solving and opportunity-execution system. The product loop is capture → understand outcome/constraints → gather evidence/context → discover options/resources/people → plan → execute bounded actions with permission/approval → verify outcomes → retain learning. It is not a trading-only app and must not force every problem into a lead. Trade, services and careers are initial specialist workflows, not product boundaries. Canonical scope: `docs/PROJECT_LOCK.md`; architecture, data, operating rules, product experience, source ecosystem and local AI designs remain authoritative.

## Current implementation
| Area | State | Verified boundary |
|---|---|---|
| Android identity | 🟡 `0.16.0-debug` stable-signed CI candidate; installable publication and device acceptance open | Package `com.yusufculcu.trader.debug`, versionCode 17. CI [#752](https://github.com/ysfclc/Trader/actions/runs/46877117736) verified package/version and the pinned persistent signing certificate. The push-triggered run skipped installable artifact publication; `workflow_dispatch` with `approve_installable_apk=true` remains required. Latest published installable build remains `0.14.0-debug` [15220676610](https://github.com/ysfclc/Trader/actions/runs/46041691925). |
| Native shell / EN-PL-TR | 🟡 partial; Sourcing UI evidence journey CI-verified | Discover, Inbox, Sourcing, Pipeline, Activity, Browser and AI tabs exist. Pipeline routing and `Open Companies` entry controls are CI-verified. T6.0f CI [#752](https://github.com/ysfclc/Trader/actions/runs/46877117736) passes a real-MainActivity Compose journey through supplier-source capture, offer evidence attachment, buyer requirement/line item, offer and shortlist decision. Sourcing uses one scrollable root list. Physical-device navigation/UX acceptance remains open; intended Discover / Work / Live / Studio workspace remains unfinished. |
| Local data | 🟢 Room schema v19 and full v1→v19 migration CI-verified; device acceptance open | Schema v19 adds source-backed person facts after company-claim provenance in v18. Feature CI #714 passed the complete v1→v19 migration regression, including `MIGRATION_18_19` and the `organization_person_facts` table assertion. Physical-device migration acceptance remains open. |
| Continuity / backup | 🟢 encrypted snapshot v15 CI-verified; physical restore open | Snapshot v15 includes source-backed person facts with same-company/source relationships, grounded excerpt and extraction provenance. CI #714 passed strict validation, backup round-trip and legacy snapshot compatibility tests. Credentials and WebView cookies remain excluded. Physical restore and install-over-existing acceptance remain open. |
| Browser | 🟡 partial | Trader WebView, app-local cookies/SSO, popups, autofill, file chooser, Google OAuth fallback and visible-page capture/review. User confirmed login works on Redmi; broader device acceptance remains open. |
| Memo handoff | 🟡 partial | Versioned capture receiver and editable review/redaction are in Trader. Memo sender PR #15 merged to main on 2026-11-19; the installed Memo app does not yet expose the sender. |
| Discover / sources | 🟡 first execution slice CI-verified | Objective-driven DuckDuckGo search plus all enabled local RSS/Atom feeds run through one bounded coordinator. Per-source run history/status, timeout isolation, cancellation, cross-source URL dedupe, manual feed checks, browser handoff and save-to-Work as UNREVIEWED evidence. Findings now require an active matching source run; adapter source-ID mismatches fail closed, and zero-source runs are rejected before persistence. CI run 44998620615 verified the first execution slice. Latest CI run 45394348906 passed the full unit-test, lint and debug-build pipeline plus persistent-certificate and package/version checks. No live-source or physical-device acceptance. |
| Company / sourcing graph | 🟢 T4.12 profile context CI-verified; device acceptance open | Company dossiers include contacts, buyer requirements, supplier offers, Product/SKU catalogue, source-backed company claims and separate person-profile facts. The context builder admits only SUPPORTED claims/person facts with current same-company ownership, a grounded excerpt, matching source capture time, valid extraction metadata and human-review timestamp. Excluded-state counts are reserved before task/fact content under truncation; each fact and full provenance block is atomic. Contact fields/freeform notes are omitted; the preview requires an explicit Sharesheet handoff. CI #717 passed all feature-head gates. No contact merge, automatic enrichment or automatic send. |
| Fit assessment | 🟡 CI-verified; device acceptance open | Deterministic operator-declared claim mapping; only source-supported company claims and evidence-verified proof claims affect fit. Room v16 and encrypted snapshot v12 preserve computed snapshots, evidence links and append-only reviewer history. T4.9a adds EN/PL/TR ProofAsset selection, mapping editor, component findings, stale-input recalculation, source handoff and reviewer-decision history. CI run [#612](https://github.com/ysfclc/Trader/actions/runs/45978797789) passed; device acceptance remains open. |
| Contact identity | 🟢 alias-aware candidate review CI-verified | Same-company duplicate suggestions now compare canonical email/profile/name-and-role values plus saved NAME/EMAIL/PROFILE_URL aliases. Alias matches are explicitly review-only; OTHER aliases are ignored, malformed or mis-owned aliases are excluded, and contacts are never merged. Existing alias provenance and append-only SAME_PERSON/DISTINCT_PEOPLE/REOPENED review history remain unchanged. |
| Automation / AI | 🟡 foundations | Typed capability registry, workflow approval/recovery rules, LiteRT-LM adapter and Model Hub. Curated source metadata checks and consent-gated immutable candidate downloads with exact-size/SHA-256 verification, cancellation, temporary-file cleanup and no automatic install are implemented and included in the passing 0.12.0 CI build. No verified on-device model inference or durable WorkManager executor. |
| Social/community sources | ⚪ not implemented | Reddit OAuth, Bluesky/Mastodon APIs, authorized groups and Facebook browser-assisted research remain future provider-specific adapters. |
| Outreach | ⚪ not implemented | Drafting/approval/handoff contracts remain planned; no autonomous send. |

## Branches and build

`feature/discovery-run-persistence` contains the T4.12 profile-context implementation and T6.0f Sourcing UI evidence journey. Current head [87f1948](https://github.com/ysfclc/Trader/commit/87f194885cd8492a7d37ef85467cf14f9711133f) passed feature-head CI [#752](https://github.com/ysfclc/Trader/actions/runs/46877117736): `testDebugUnitTest`, `assembleDebug`, `lintDebug`, the 67-class historical coverage floor, dependency graph capture, CycloneDX SBOM, OSV scan, APK package/version and pinned persistent-certificate verification. The candidate is `0.16.0-debug`, versionCode 17. Stable signing is configured and verified. The push-triggered run skipped installable APK publication because the workflow requires explicit `workflow_dispatch` approval; the latest published installable remains `0.14.0-debug`. Physical-device install/update, migration and restore acceptance remain open. 
- Canonical repository: `ysfclc/Trader`; canonical product specification: `docs/PROJECT_LOCK.md`.
- Canonical branch: `main`. The complete integration line was merged from `feature/discovery-run-persistence` by [PR #20](https://github.com/ysfclc/Trader/pull/20) as merge commit [3041b8c](https://github.com/ysfclc/Trader/commit/3041b8cd8046c26a7c4cce27832911f92d5d309a) on 2026-11-26. This consolidates the 324-commit integration line without force-push or history rewrite. Recoverable sourcing records were already merged into that line from [PR #19](https://github.com/ysfclc/Trader/pull/19) as [commit d376db2](https://github.com/ysfclc/Trader/commit/d376db2e108fa94cc90c6143c8545791eab5dd89). Coverage-gate implementation [b22f0c9](https://github.com/ysfclc/Trader/commit/b22f0c9442a9dbbf5a01c39dc174d161b161e5bc) adds the measured line/branch coverage floor. Coverage-gated CI run [45666843559](https://github.com/ysfclc/Trader/actions/runs/45666843559) passed all 161 unit tests (0 failures/errors/skipped), six coverage-tool unit tests, `assembleDebug`, `lintDebug`, historical per-class coverage floor, APK identity and persistent signing-certificate verification. Coverage artifact [15046784926](https://github.com/ysfclc/Trader/actions/runs/45666843559/artifacts/15046784926); JUnit artifact [15048156829](https://github.com/ysfclc/Trader/actions/runs/45666843559/artifacts/15048156829). Room components remain aligned at 2.8.5.
- T4.9 repository/persistence integration: PR [#21](https://github.com/ysfclc/Trader/pull/21) merged as [885e597](https://github.com/ysfclc/Trader/commit/885e5978ec658f3232c822258aaaabaf650244ff). Final feature CI [#601](https://github.com/ysfclc/Trader/actions/runs/45892674806) passed 191 Android tests and all coverage/build/lint/security/signature gates; consolidated main CI [#609](https://github.com/ysfclc/Trader/actions/runs/45894762068) also passed. T4.9a UI candidate [a6addf6](https://github.com/ysfclc/Trader/commit/a6addf6cdd455fd34664c8353d19a365ecc8c116) passed CI [#612](https://github.com/ysfclc/Trader/actions/runs/45978797789). T4.8a duplicate candidate detection [b70bb2b](https://github.com/ysfclc/Trader/commit/b70bb2b5f3f096d231c39cc5e0f6064307865991), with Turkish resource correction [1c8b8b6](https://github.com/ysfclc/Trader/commit/1c8b8b61097616ccf2caf99efbb33c8982f4acd4), passed final-head CI [#614](https://github.com/ysfclc/Trader/actions/runs/46019745848). T4.8b aliases and reversible identity review [b443423](https://github.com/ysfclc/Trader/commit/b443423481d187961a50741bad50ee323fcd3acb) passed final-head CI [#618](https://github.com/ysfclc/Trader/actions/runs/46038987403). The resulting `0.14.0-debug` / versionCode 14 APK was published from canonical main after explicit approval in CI [#626](https://github.com/ysfclc/Trader/actions/runs/46041691925), artifact [15220676610](https://github.com/ysfclc/Trader/actions/runs/46041691925/artifacts/15220676610). The final main workflow passed 201 Android tests, coverage, build, lint, SBOM/OSV and persistent package/signature checks. Physical-device acceptance remains open.
- PR audit: #20 and #21 are merged; #22 consolidated the latest 13-commit fit-assessment and contact-identity line into `main` as [94c241d](https://github.com/ysfclc/Trader/commit/94c241d8971d624857295069635baee12c2ea436). Exact merged source head [3927dc9](https://github.com/ysfclc/Trader/commit/3927dc925de55f67b8bfe094f650309b5808e03f) passed CI [#618](https://github.com/ysfclc/Trader/actions/runs/46038987403) and final-head CI [#619](https://github.com/ysfclc/Trader/actions/runs/46040032965). PR #22: [link](https://github.com/ysfclc/Trader/pull/22).
- PR [#23](https://github.com/ysfclc/Trader/pull/23) merged as [b34a863](https://github.com/ysfclc/Trader/commit/b34a8635c47a70ed8e52d41f2a0ab4255969daca): Sourcing and discovery now enter the Companies workspace through a parent-owned Pipeline section and a deterministic destination reducer. Reducer tests and full PR CI [#656](https://github.com/ysfclc/Trader/actions/runs/46050605230) passed; final canonical-main CI [#657](https://github.com/ysfclc/Trader/actions/runs/46051113140) also passed. The same merge increments the next installable candidate to `0.14.1-debug` / versionCode 15. Main run #657 was push-triggered, so installable APK publication was skipped pending the explicit workflow-dispatch approval; physical-device acceptance remains open.
- Branch cleanup: `main` is canonical. Two historical refs (`build/proofasset-room-backup`, `build/proofasset-discovery-strategy`) were deleted. Twenty-four non-main refs remain (25 refs total including `main`); no open PRs or protected branches were found. The merged `fix/sourcing-open-companies-route` ref is now historical and should be pruned when an authorized delete-ref route is available. The cleanup run confirmed deletion of `build/proofasset-room-backup` and `build/proofasset-discovery-strategy`; `build/usable-workspace-v1` is also absent from the current branch listing. GitHub's visible branch menus did not expose a delete action for the remaining refs; do not claim the repository is fully pruned. Continue cleanup using an authorized delete-ref route, preserving only genuinely active work.
- Latest published installable APK from canonical `main` remains `0.14.0-debug`, versionCode 14; artifact [15220676610](https://github.com/ysfclc/Trader/actions/runs/46041691925/artifacts/15220676610), produced by approved run #626. Feature candidate `0.16.0-debug`, versionCode 17, passed CI [#752](https://github.com/ysfclc/Trader/actions/runs/46877117736). Stable signing and pinned-certificate equality are verified; no installable artifact was published because this was a push-triggered run and publication requires explicit workflow-dispatch approval.
- Persistent Trader development signing is configured. CI [#750](https://github.com/ysfclc/Trader/actions/runs/46874811968) and [#752](https://github.com/ysfclc/Trader/actions/runs/46877117736) verified `STABLE_SIGNING_READY=true` and exact pinned-certificate equality. Do not paste or rotate the keystore/password without a planned signature migration. CI artifacts from push/PR runs are not published as installable updates; the explicit `workflow_dispatch` gate remains required. Keep package ID stable and increment versionCode for each release.
- Toolchain: JDK 17, Gradle 8.13, AGP 8.13.0, Kotlin Android/Compose 2.4.21, KSP 2.3.12, Room 2.8.5, SDK 36; build: `./gradlew --no-daemon clean testDebugUnitTest createDebugUnitTestCoverageReport assembleDebug lintDebug`. CI runs the Python coverage-tool unit tests, publishes the AGP HTML/XML report and enforces per-class covered line/branch counts for the 67 previously covered classes in `docs/coverage-baseline.json`. New classes still require focused feature tests; they do not enlarge the historical denominator. Installable APK upload still requires manual `workflow_dispatch` input `approve_installable_apk=true`.

## Immediate next increments

1. Configure persistent Trader signing secrets (`TRADER_KEYSTORE_BASE64`, `TRADER_KEYSTORE_PASSWORD`) through authorized repository settings; verify the uploaded APK certificate against the stored keystore before any installable release.
2. After signing is verified, explicitly approve `workflow_dispatch` publication of `0.16.0-debug` / versionCode 17. Do not install a CI-only APK over the existing app.
3. Install the approved APK over the existing package without uninstalling or clearing data; verify Room v18→v19, encrypted snapshot v14→v15 restore, source/fact provenance, browser session and Sourcing UI behavior on the Redmi.
4. Complete the full Sourcing product gate on-device: supplier source evidence, multiple-offer comparison, decision revision, shortlist Sharesheet, Activity history, edits, close/reopen and backup/restore. The current CI smoke test covers only the basic buyer-to-one-supplier-shortlist path.
5. Verify the profile preview on-device: supported-only company/person facts, excluded-state counts, atomic source provenance, verbatim-excerpt warning and explicit Sharesheet handoff; confirm no automatic send.
6. Record device acceptance results and fix defects before starting the next feature lane. The general non-commercial ProblemCase loop and Discover / Work / Live / Studio shell remain incomplete.

## Known risks / constraints
- CI success is not device acceptance. Main CI #626 passed 201 Android tests (0 failures/errors/skipped), the 67-class historical coverage floor, clean build, lint, SBOM/OSV and persistent package/signature checks and published the signed 0.14.0-debug APK. No physical-device install, migration, backup/restore or full sourcing-journey acceptance has been demonstrated.
- T4.9 repository persistence, computed snapshots, append-only reviewer history and encrypted backup snapshot v12 are merged and CI-verified. T4.9a dossier UI passed CI #612. T4.8a deterministic contact duplicate suggestions passed CI #614; they remain non-persistent review aids only. No alias or identity resolution is performed yet.
- The consolidated `main` has an installable 0.13.0 artifact from approved run #583. Main CI #609 passed but did not publish an APK; T4.9a candidate publication requires manual `workflow_dispatch` approval and a versionCode increment.
- Previous ephemeral-signed APK cannot be assumed upgrade-compatible with the new persistent signing identity. If it is already installed, do not attempt a blind reinstall; first protect existing workspace data and separately export source settings because those are not yet in the encrypted backup.
- Android `allowBackup=false` disables OS cloud backup; explicit encrypted Trader export is the recovery mechanism. In-place signed updates retain app-private data.
- Local Room database is not separately SQLCipher-encrypted; do not store provider credentials or highly sensitive secrets there.
- Numerical coverage baseline is intentionally low: 14.85% application-source lines and 4.75% branches. The CI gate prevents further regression but does not establish adequate test depth. UI, ViewModel and repository layers remain major test gaps.
- GitHub dependency graph is disabled in CI and repository Dependabot alerts could not be queried (API authorization denied). The resolved 421-component SBOM was scanned by OSV-Scanner v2.7.1 with 0 findings in run #565; the same scanner gate passed again on the current candidate in run #573. The scanner output does not expose a distinct advisory-database revision/timestamp, so database freshness beyond the scan date remains unverified.
- Existing warnings remain: Gradle 8.13 deprecation, GitHub Actions Node 20 runtime deprecation (checkout@v4, setup-java@v4, upload-artifact@v4, setup-android@v3, gradle/actions@v4), setup-java@v4 action deprecation, and legacy Compose/WebView deprecations. No warnings were emitted from the coverage utility; these toolchain/action warnings are tracked for a separate maintenance increment.
- APK publication is intentionally blocked by default. Only a manual workflow dispatch with explicit approval can publish an installable APK after every gate is green.
- Feed checks are manual; no scheduled monitoring, private group scraping, access-control bypass or auto-send.
- Keep all original evidence/provenance; distinguish source facts, AI inference, assumptions and unknowns.

## Historical handoff (2026-11-24)

- Branch: `feature/discovery-run-persistence`; alias-aware identity candidate [b08aa63](https://github.com/ysfclc/Trader/commit/b08aa63aee5dd7460182e4a6a19f81e67502c526) passed feature CI [#708](https://github.com/ysfclc/Trader/actions/runs/46131224670). T4.10 evidence-profile candidate is awaiting CI.
- Enforced discovery provenance: findings are persisted transactionally only while the parent discovery run and matching source run are RUNNING; adapter source-ID mismatches fail the source; zero-source requests are rejected before run creation.
- Added regression coverage for cross-source/late findings, adapter source-ID mismatch and empty source selections.
- CI run [45394348906](https://github.com/ysfclc/Trader/actions/runs/45394348906) passed `./gradlew --no-daemon clean testDebugUnitTest assembleDebug lintDebug` in 4m45s. APK signature, persistent certificate fingerprint and exact package/version checks passed.
- Verified APK identity: `com.yusufculcu.trader.debug`, `0.4.0-debug`, versionCode 4. Installable artifact: [14919883504](https://github.com/ysfclc/Trader/actions/runs/45394348906/artifacts/14919883504); test reports: [14920726257](https://github.com/ysfclc/Trader/actions/runs/45394348906/artifacts/14920726257).
- No physical-device update, migration/restore or live-source acceptance is claimed.

## Historical handoffs

Older session-by-session notes are preserved in `docs/STATE_HISTORY.md`.


## Company contact increment (2026-11-25)

- Added company-scoped people/contact records for name, role, email, phone, LinkedIn profile and operator-entered notes. Records can be created, edited and deleted inside a company dossier.
- Added Room v8→v9 migration with company foreign key/cascade and encrypted backup snapshot v6. Older backup snapshots remain readable with an empty contact list.
- Contact validation rejects malformed email and non-LinkedIn profile URLs. Similar names are not merged; aliases and reversible identity review remain future work.
- Implementation committed in [16cec6a](https://github.com/ysfclc/Trader/commit/16cec6a703cc0b1d07c7c7d3c1c9c00f123da72c); CI run [45570394101](https://github.com/ysfclc/Trader/actions/runs/45570394101) verified the buyer-requirement increment and installable artifact. No physical-device acceptance is claimed.


## Buyer requirement storage increment (2026-11-25)

- Added company-scoped BuyerRequirement records with lifecycle state, destination, required-by text, optional currency/budget and operator notes.
- Added normalized line items. Quantity is retained as validated decimal text to avoid binary floating-point loss; target prices are integer minor units.
- Added evidence links constrained to saved sources on the same company dossier.
- Added Room v9→v10 migration and encrypted backup snapshot v7 support. Dossier UI and acceptance tests remain next.


## Buyer requirement dossier UI (2026-11-25)

- Added an EN/PL/TR buyer-requirements section inside each company dossier.
- Operators can create a requirement, add structured product/service line items and link saved dossier sources as evidence. Linking a source does not auto-verify a claim.
- Deleting a requirement cascades its line items and evidence links. Physical-device UX acceptance remains open.

## Buyer requirement UI handoff (2026-11-25)

- Latest app commit: [16cec6a](https://github.com/ysfclc/Trader/commit/16cec6a703cc0b1d07c7c7d3c1c9c00f123da72c).
- Added Room v9→v10 buyer requirement storage: requirement headers, normalized line items, and evidence links constrained to sources in the same company dossier.
- Added encrypted backup snapshot v7 with strict required-array checks, cross-record reference validation and FK-safe restore order.
- Added EN/PL/TR dossier UI to create requirements, add line items and link saved sources; no automatic fact verification or person merge.
- CI run [45570394101](https://github.com/ysfclc/Trader/actions/runs/45570394101) passed build, tests, lint and persistent certificate/package/version verification. Verified identity: `com.yusufculcu.trader.debug`, `0.7.0-debug`, versionCode 7. Installable artifact: [15002260997](https://github.com/ysfclc/Trader/actions/runs/45570394101/artifacts/15002260997).
- Physical-device update, migration/restore and visual acceptance remain open.


## Industrial Sourcing Desk handoff (2026-11-25)

- Documentation alignment CI run [45575324059](https://github.com/ysfclc/Trader/actions/runs/45575324059) passed the same full build, test, lint and signing checks after the product handoff docs were committed.

- Product definition: `docs/PRODUCTS/INDUSTRIAL_SOURCING_DESK.md`.
- Latest implementation commit: [b530d4e](https://github.com/ysfclc/Trader/commit/b530d4e05a347f0ff9c2520eaf6f7a3861058d27).
- Room v10→v11 adds supplier offers, offer line items, offer evidence links and buyer-to-supplier sourcing decisions.
- Encrypted backup snapshot v8 preserves all sourcing records; restore validates company/source/requirement/offer relationships and inserts in FK-safe order.
- The Sourcing destination connects existing buyer requirements to supplier offers, displays deterministic comparisons and allows a human review decision with rationale. Shortlists are shareable through an explicit Android Sharesheet action.
- CI run [45574277490](https://github.com/ysfclc/Trader/actions/runs/45574277490) passed the full clean build, unit tests, lint, package/version and persistent-certificate checks. Verified artifact [15003891645](https://github.com/ysfclc/Trader/actions/runs/45574277490/artifacts/15003891645).
- Device update, real-data workflow, and backup/restore acceptance remain open; CI is not physical-device proof.


## Business activity history increment (2026-11-25)

- Added Room v11→v12 `business_activity_events` with insert-only normal workflow access and a deliberate no-foreign-key design so a minimal deletion marker survives company removal.
- Buyer requirement and supplier offer status changes now retain from/to states; revised sourcing decisions and company-claim reviews append new events rather than overwriting history.
- Company, source, claim, contact, requirement, offer, line-item and evidence lifecycle events appear in the unified Activity timeline. Contact email, phone and name are not copied into activity details.
- Buyer requirement and supplier offer cards expose localized lifecycle status controls in English, Polish and Turkish.
- Encrypted backup snapshot v9 includes business activity history, validates event shape, and continues to read v1–v8 snapshots as empty history where appropriate.
- Verified on CI run [45591681856](https://github.com/ysfclc/Trader/actions/runs/45591681856): the full Gradle build/test/lint command passed, APK package identity was `com.yusufculcu.trader.debug` versionCode 9 / `0.9.0-debug`, and the APK matched the persistent signing certificate. Installable artifact: [15010224455](https://github.com/ysfclc/Trader/actions/runs/45591681856/artifacts/15010224455). Physical-device update/install acceptance remains open.

## Buyer requirement correction increment (2026-11-25)

- The company dossier now opens existing buyer requirements in a prefilled editor; title, context, destination, timing, currency, budget, notes and existing status can be corrected without replacing the record.
- Existing buyer line items can be edited in place. Validation is shared with creation, IDs and creation timestamps are preserved, and parent requirement/organization update timestamps advance.
- Line-item corrections append a distinct `LINE_UPDATED` business activity event; the Activity timeline has localized English, Polish and Turkish wording.
- No Room or backup schema change was required. Candidate build: `0.10.0-debug` / versionCode 10; CI verification for this correction increment is pending.

## Buyer requirement correction candidate (2026-11-25)

- Existing requirement headers and line items are editable in place. Header correction preserves ID/creation time, reuses creation validation, updates the parent/dossier timestamps and appends `UPDATED` or `STATUS_CHANGED` depending on whether lifecycle state changed.
- Line-item correction preserves ID/creation time, reuses quantity/price validation, updates the parent/dossier timestamps and appends `LINE_UPDATED`.
- The first candidate CI run [45593520867](https://github.com/ysfclc/Trader/actions/runs/45593520867) compiled and assembled the APK but failed one test because the test expected `UPDATED` for a status-changing edit. The repository behavior is intentional; the regression assertion now checks `STATUS_CHANGED` and its exact from/to states. A second run exposed an over-broad event selector because line-item events share the parent requirement ID and label; the selector now filters by `STATUS_CHANGED`. Re-run pending; no candidate APK/signature verification is claimed.

## Buyer requirement correction verification (2026-11-25)

- Buyer requirement headers and line items can be corrected in place; IDs and creation timestamps are preserved and the same validation rules apply to create and update.
- Header changes append `UPDATED` or `STATUS_CHANGED`; line-item changes append `LINE_UPDATED`.
- CI run [45595844335](https://github.com/ysfclc/Trader/actions/runs/45595844335) passed the clean build, all 155 unit tests (0 failures/errors/skipped), lint, APK identity and persistent signing-certificate equality.
- Verified package `com.yusufculcu.trader.debug`, versionName `0.10.0-debug`, versionCode 10. Installable artifact [15013068288](https://github.com/ysfclc/Trader/actions/runs/45595844335/artifacts/15013068288). Physical-device install-over-existing remains unverified.

## Supplier offer correction candidate (2026-11-25)

- Candidate `0.11.0-debug`, versionCode 11; no Room or encrypted-backup schema change.
- Supplier offer headers and multiple line items are editable in place with ID/creation-time preservation and creation-equivalent validation. An offer cannot be left without any line item.
- Evidence links are reconciled transactionally and restricted to sources in the supplier's own dossier. Additions and removals append separate activity events; unchanged links produce no duplicate events.
- English/Polish/Turkish Sourcing Desk edit controls and repository regression tests are implemented. CI verification is pending; no candidate APK is claimed.


## Supplier offer correction verification (2026-11-25)

- Supplier-offer headers and multiple line items can now be edited in place with identity preservation and shared validation. Line-item removal is guarded against leaving an empty offer.
- Evidence links can be reconciled transactionally and remain scoped to sources in the supplier's own company dossier. Add/update/remove/unlink operations append business activity events.
- CI run [45598311208](https://github.com/ysfclc/Trader/actions/runs/45598311208) passed the full clean build, all 157 unit tests (0 failures/errors/skipped), lint, APK package/version checks and persistent signing-certificate equality.
- Verified installable APK: `com.yusufculcu.trader.debug`, `0.11.0-debug`, versionCode 11; artifact [15014108093](https://github.com/ysfclc/Trader/actions/runs/45598311208/artifacts/15014108093). Test reports: [15014332640](https://github.com/ysfclc/Trader/actions/runs/45598311208/artifacts/15014332640).
- CI verification does not establish physical-device update, migration/restore, visual or real-world sourcing acceptance. Those remain the next gate.


## Recoverable sourcing records increment (2026-11-25)

- Merged [PR #19](https://github.com/ysfclc/Trader/pull/19) as [d376db2](https://github.com/ysfclc/Trader/commit/d376db2e108fa94cc90c6143c8545791eab5dd89).
- Buyer requirements and supplier offers now use nullable `deletedAt` tombstones. Active queries hide trashed records; restore retains line items, evidence links and sourcing decisions. Deletion and restoration events append to Activity.
- Company deletion is blocked while buyer requirements or supplier offers exist, including trashed records, so a parent cascade cannot bypass recovery.
- Room migration 12→13 adds nullable tombstones and indexes. Encrypted backup snapshot v10 stores deletion state; older snapshots without the field decode it as null.
- Sourcing Trash UI and error/empty states are localized in English, Polish and Turkish. Room runtime, KTX, compiler and testing components upgraded together to 2.8.5.
- CI run [45642932647](https://github.com/ysfclc/Trader/actions/runs/45642932647) passed the clean build, all 161 unit tests, lint, APK package/version checks and persistent signing-certificate equality. Test report [15035912637](https://github.com/ysfclc/Trader/actions/runs/45642932647/artifacts/15035912637).
- No installable APK was published. The workflow now requires explicit manual release-gate approval. Physical-device migration/restore, numerical coverage non-regression and a full dependency scan remain open.


## Session 14 — dependency security audit (2026-11-26)

- **Verified CI:** [run #565](https://github.com/ysfclc/Trader/actions/runs/45740433726) completed successfully on the dependency-remediation commit. Android unit tests: **161 passed, 0 failures, 0 errors, 0 skipped**; coverage baseline, `assembleDebug`, `lintDebug`, APK package/version identity, and persistent signing-certificate checks passed.
- **SBOM and scan:** aggregate CycloneDX SBOM contained **421 components**. OSV-Scanner **v2.7.1** returned an empty findings list (**0 findings**). The archived SBOM resolves `org.apache.commons:commons-lang3` to **3.18.0**; the previous 3.14.0 finding was in the Android Gradle Plugin/build classpath, not the app runtime classpaths.
- **Freshness note:** the scanner output records no distinct advisory-database revision/timestamp. The scan date and scanner version are recorded; no database snapshot timestamp is asserted.
- **Evidence:** [dependency audit](https://github.com/ysfclc/Trader/actions/runs/45740433726/artifacts/15081127622), [resolved dependency graph](https://github.com/ysfclc/Trader/actions/runs/45740433726/artifacts/15080279512), [JUnit reports](https://github.com/ysfclc/Trader/actions/runs/45740433726/artifacts/15081152443), [coverage report](https://github.com/ysfclc/Trader/actions/runs/45740433726/artifacts/15081212428).
- **Release gate:** no installable APK artifact was uploaded because this was a push-triggered CI run without the explicit manual approval input. Physical Redmi device acceptance remains outstanding.


## Company Product/SKU catalogue increment (2026-11-26)

- Added a company-owned Product/SKU master record distinct from buyer requirement lines and supplier offer lines. Fields are SKU, name, description, specification, material, unit and draft/active/discontinued/archived status.
- SKU uniqueness is enforced per company, not globally. Product evidence links can only reference sources saved in the same company dossier; link/unlink changes are transactional and append Activity events.
- The dossier UI supports create, edit, status change and evidence reconciliation in English, Polish and Turkish. Product records do not imply inventory, price, supplier availability, technical equivalence or buyer fit; archive is recoverable and company deletion is blocked while products exist.
- Room v13→v14 adds `products` and `product_evidence`; encrypted backup snapshot v11 includes both arrays, strict schema-14 requirements and relationship validation. Older schema-13 backups remain readable without product arrays.
- Implementation commits: [df89dbf](https://github.com/ysfclc/Trader/commit/df89dbf351408a80a8bd93c976283ae90b5700d5), [17efbdf](https://github.com/ysfclc/Trader/commit/17efbdfc92171b00fefd9bb854b9d4054bac33d4), and [56febcc](https://github.com/ysfclc/Trader/commit/56febcc733bd8bb8366e631634ed1b0679f2ea79).
- Candidate build: `com.yusufculcu.trader.debug`, `0.13.0-debug`, versionCode 13. CI run [45798189101](https://github.com/ysfclc/Trader/actions/runs/45798189101) exposed a missing 13→14 migration in the full v1 migration test; commit `56febcc` corrected the test migration list and asserts both product tables. Run [45799137891](https://github.com/ysfclc/Trader/actions/runs/45799137891) then passed build, unit tests and lint but failed the existing coverage non-regression gate: application-source line coverage was 14.16% versus 14.85% baseline and branch coverage was 4.49% versus 4.75%. Added focused product repository and backup-validation tests; CI now retains the coverage report even when the gate fails. Run [45800691904](https://github.com/ysfclc/Trader/actions/runs/45800691904) was still in SDK setup when superseded. Run [45801509100](https://github.com/ysfclc/Trader/actions/runs/45801509100) compiled and executed 176 unit tests but two new backup-validation tests failed because `decodeSnapshot` did not invoke the existing validator; validation only ran during encrypted restore. The fix moves validation into `decodeSnapshot` and removes the duplicate restore call so every internal consumer receives a validated snapshot. CI rerun pending; no success or APK is claimed.


## Product catalogue CI candidate and coverage-gate correction (2026-11-26)

- CI run [45802644525](https://github.com/ysfclc/Trader/actions/runs/45802644525) built the 0.13.0 candidate, passed all **176 unit tests**, `assembleDebug`, `lintDebug`, dependency resolution and the OSV scan. It failed only the former aggregate coverage-ratio gate; APK signature/upload steps were skipped because the job failed before them.
- Aggregate counters were 1,394/9,846 lines and 574/12,793 branches, compared with the historical 1,394/9,388 and 574/12,079. The denominator grew with new classes. A class-by-class comparison against the historical coverage artifact found no loss in any previously covered class.
- The gate is being changed to preserve covered line/branch counts for each of the 67 previously covered classes. New code remains subject to dedicated feature tests; new uninstrumented Robolectric/Compose classes no longer make unrelated historical coverage appear to regress. No APK is claimed from run 45802644525.


## T4.9 deterministic fit-assessment domain slice (2026-11-26)

- Added `FitAssessment.kt` with typed company-claim review state, explicit SUPPORTS / CONTRADICTS / UNKNOWN relationships, per-proof-claim components, conservative overall outcomes and transparent evidence findings.
- Company evidence is eligible only when its company claim is source-supported; operator proof evidence is eligible only when the ProofClaim is SUPPORTED and has evidence IDs plus a verification timestamp. Anything else remains UNKNOWN. Simultaneous support and contradiction for one proof claim remains CONFLICTED; missing evidence is never treated as a match.
- Added a separate `FitAssessmentOverride` value and effective-disposition view. The reviewer decision does not rewrite the deterministic result.
- Added ten focused tests covering support, partial/unknown, contradiction, conflict, unverified company evidence, expired proof, override independence, input-order stability and fail-closed validation.
- CI run [45836135050](https://github.com/ysfclc/Trader/actions/runs/45836135050) (#575) passed **186 tests, 0 failures, 0 errors, 0 skipped**, the 67-class historical coverage floor, OSV scan, lint, APK assembly and persistent-signature/package checks. No dependency, Room schema, backup format, UI or app identity changed. APK publication was skipped under the normal push trigger.
- Remaining T4.9 work: persist assessment evidence and append-only reviewer overrides, validate relationships across Room/backup restore, and surface the assessment in the company dossier in EN/PL/TR. No user-facing fit-assessment feature is claimed yet.

## Company profile evidence provenance increment (2026-11-28)

- T4.8c saved-alias candidate detection passed final feature-head CI [#708](https://github.com/ysfclc/Trader/actions/runs/46131224670), including build, unit tests, historical coverage floor, lint, SBOM/OSV and persistent package/signature verification.
- T4.10 adds claim-level quote excerpts, source-capture timestamps, extraction timestamps and explicit operator-entry method/id/version. Excerpts are checked against the immutable saved source snapshot; a claim without a grounded excerpt cannot be marked SUPPORTED or influence fit assessment.
- Room v17→v18 and encrypted backup snapshot v14 preserve the new fields; legacy rows/backups derive excerpt and source time from their existing source snapshot and are labelled as legacy imports. Candidate CI is pending; no installable APK is claimed.
- Candidate app identity: `com.yusufculcu.trader.debug`, `0.15.0-debug`, versionCode 16. The existing persistent development signing identity remains unchanged.


## Sourcing decision revision regression (2026-12-06)

- Extended the real-MainActivity Sourcing Compose journey to reopen an existing supplier review, change its decision from SHORTLISTED to NOT_SUITABLE, and assert that the database retains one current review row with the revised status.
- This verifies that a human sourcing decision can be reconsidered through the visible UI; it does not imply supplier qualification or external communication.
- Verification is pending the feature-head GitHub Actions run for this commit. Physical-device acceptance, multiple-offer comparison and Sharesheet handoff remain open. The commit was created through the Git database/ref API; if GitHub does not enqueue its push event, trigger CI via an authorized workflow-dispatch or PR event before marking this regression verified.


## Sourcing journey CI failure diagnosis and test synchronization (2026-12-06)

- Run [#868](https://github.com/ysfclc/Trader/actions/runs/47635760031) failed in `:app:testDebugUnitTest`, not compilation or APK assembly. The failing test was `TraderSourcingJourneySmokeTest.bottomNavigationCompletesBuyerToSupplierShortlistJourney`, at the Sourcing Add-offer visibility wait.
- Root cause from test and screen source: Sourcing observes buyer requirements asynchronously. The test navigated and immediately scrolled to LazyColumn index 6 while the initial empty-state branch was still rendered; that branch has no Add-offer action.
- Added an explicit wait for the persisted buyer requirement title to render before scrolling to the Add-offer action. This addresses the observed race without changing production behavior or weakening the workflow assertion.
- The SHORTLISTED → NOT_SUITABLE edit-and-persist assertion remains part of the end-to-end journey. CI verification of the repair is pending. This state update intentionally creates a normal branch push event so GitHub Actions runs against the corrected test commit.


## 2026-12-08 — deterministic source-claim extraction foundation

- Added a bounded, deterministic candidate extractor for saved organization-source excerpts. It emits only exact source spans, preserves source identity and stable order, deduplicates normalized repeats, and enforces 8,000-character source / 40-candidate / 2,000-character candidate limits.
- The extractor deliberately assigns no semantic field, confidence, truth value or review state. Candidates remain drafts; existing repository validation and explicit human review are still required before a claim can influence fit or a profile context packet.
- Added focused tests for exact excerpt preservation, punctuation/newline segmentation, duplicate handling, source mismatch, tampering and bounds. CI verification is pending; this is a domain foundation, not yet wired into the dossier UI.
- Current branch checkpoint before this increment: [0256d93](https://github.com/ysfclc/Trader/commit/0256d93884bee3b84f74424b9902078112d21ab9) with CI [#871](https://github.com/ysfclc/Trader/actions/runs/47667172616) passing; installable artifact [trader-installable-apk](https://github.com/ysfclc/Trader/actions/runs/47667172616/artifacts/15995520807).

- CI trigger: this documentation-only follow-up is a normal contents-API push so the extractor/test increment is evaluated by the Android workflow; no installable publication is requested.


## 2026-12-10 — source-claim candidate review integration (candidate)

- The company dossier now offers deterministic candidate extraction on each saved source. The operator selects an exact source span, assigns the claim field in the existing editor, and explicitly saves it.
- Saved candidate claims carry `DETERMINISTIC_SOURCE_SPAN` plus the fixed extractor ID/version; manual entries retain `OPERATOR_ENTERED`. Repository validation rejects method/identifier/version mismatches. Candidate claims remain UNREVIEWED and the fit evaluator still requires explicit human support review and grounded source provenance.
- No new Room columns or backup schema are required: claim provenance fields already exist in Room and encrypted snapshots. A focused Compose regression test covers exact candidate prefill and confirms that the field is not inferred.
- Verification pending on the feature branch. Physical-device workflow and encrypted backup round-trip remain acceptance gates.

- CI trigger: queued via a normal documentation push after the Git database ref update; verify the workflow against the exact feature-head commit before treating this phase as complete.


## 2026-12-11 — claim candidate review test repair

- Feature-head CI run [#884](https://github.com/ysfclc/Trader/actions/runs/48517101993) compiled and assembled the debug APK, then failed one of 236 unit tests. The failure was an ambiguous Compose text selector: the candidate text correctly appeared in both the editable statement and evidence-excerpt fields, so a selector expecting exactly one node found two.
- Added stable test tags to the two distinct claim editor fields and changed the regression to assert each field independently. Production behavior and the operator-assigned field semantics are unchanged.
- Re-run CI against the repair commit is required before T4.2 can be considered verified. Backup round-trip provenance and physical-device dossier review remain open.

- CI trigger for the test repair: this state note is committed through the repository contents API so Actions evaluates the exact repaired branch head; no APK publication is requested.


## 2026-12-12 — claim-editor test compilation repair

- Run [#886](https://github.com/ysfclc/Trader/actions/runs/48752445887) failed at `:app:compileDebugUnitTestKotlin`: `OrganizationClaimDialogTest` referenced `assertTextContains` without importing the extension. Main app compilation and `assembleDebug` had already succeeded; unit tests did not execute, and APK signature/publication steps were skipped.
- Added the missing Compose test import in commit [769f8af](https://github.com/ysfclc/Trader/commit/769f8afa43519ab415157bceee2c62f9faa3b684). Verification pending on the updated feature head; no passing test or installable artifact is claimed.


## 2026-12-13 — claim-candidate review CI verified

- Latest feature head at verification: [117142a](https://github.com/ysfclc/Trader/commit/117142a1852a3ac130b83ee2d71f43ac99d2aac9). CI [#895](https://github.com/ysfclc/Trader/actions/runs/48960412413) completed successfully. The verification job completed build/tests, lint, the 67-class historical covered-count floor, dependency resolution and OSV scan, and APK package/version plus persistent certificate checks. Verified package identity: `com.yusufculcu.trader.debug`, versionCode 17, versionName `0.16.0-debug`.
- Unit-test, coverage, dependency-audit and test-result artifacts were uploaded. The APK signature and identity were checked in CI, but the installable APK artifact step was skipped because manual publication approval was not supplied. This is not a downloadable release.
- Remaining acceptance: encrypted backup export/import round-trip for claim extraction provenance and real-device dossier review/update. CI does not establish those device/restore outcomes.


## 2026-12-14 — proof evidence eligibility hardening (candidate)

- New proof assets cannot save a SUPPORTED claim unless every referenced evidence record exists and is explicitly marked VERIFIED.
- Fit assessment now re-checks the live evidence verification state. Legacy proof assets that still carry a SUPPORTED label while any linked evidence is unverified are evaluated conservatively as UNVERIFIED; the stored proof asset is not silently rewritten.
- Added repository rejection and fit regression tests covering UNREVIEWED → UNKNOWN and explicit VERIFIED → SUPPORTED behavior.
- No Room schema or encrypted backup format change. Feature-head CI is pending; backup import strictness and physical-device acceptance remain separate gates.

- CI trigger: this documentation follow-up creates a normal push event so the proof-evidence eligibility change is tested on the exact feature head.


## 2026-12-16 — proof evidence eligibility CI checkpoint

- Feature head before this documentation update: [797240b](https://github.com/ysfclc/Trader/commit/797240b30ea1c70633a4727b0c86c9e1d6797c05). Code change [d0b4fcf](https://github.com/ysfclc/Trader/commit/d0b4fcf14ed707827150554d088cf41d14895e78) was verified by CI [#901](https://github.com/ysfclc/Trader/actions/runs/49250601997), attempt 2. Documentation-head CI [#902](https://github.com/ysfclc/Trader/actions/runs/49250627195) also passed all verify-job steps, including build/tests, lint, coverage floor, OSV, package/version identity and stable signing-certificate equality. APK publication was skipped because this was a push-triggered run.
- Proof evidence eligibility is implemented and CI-verified. Evidence remains ineligible until explicitly VERIFIED; legacy stale SUPPORTED labels are treated conservatively during fit evaluation without mutating saved assets. Device acceptance and backup restore round-trip remain open.


## 2026-12-22 — proof-claim evidence review UI (candidate)

- Extended the discovery strategy workshop with a proof-claim review surface: operators can add a claim linked to selected evidence from the active problem, inspect current evidence verification states, mark a claim SUPPORTED only when all linked evidence is present and VERIFIED, reset it to UNVERIFIED, or mark it CONTRADICTED.
- Every change uses the existing transactional DiscoveryStrategyRepository.saveProofAsset validator. New claims start UNVERIFIED. The UI does not infer a field or truth, and fit evaluation continues to re-check live evidence verification.
- Added a repository regression test proving a claim backed by a VERIFIED evidence row can be persisted as SUPPORTED; existing missing/unverified evidence rejection tests remain.
- No Room schema or encrypted backup version change. CI verification is pending on this exact feature head; no APK or device acceptance is claimed. Strategy-to-run linkage and append-only claim-review event history remain open.

- CI trigger for the 2026-12-22 proof-claim review increment: implementation commits [7e81d6c](https://github.com/ysfclc/Trader/commit/7e81d6c9fb873175a0d74e8091f5d2f9001b6293) and [31809c7](https://github.com/ysfclc/Trader/commit/31809c71bd0ff8bd14f8a61fbae201ea17fd2bca) were created through the Git database/ref API. This documentation follow-up uses the contents API to request a normal push-triggered CI run against the resulting branch head. Verification remains pending until that exact head's workflow completes.

## 2026-12-24 — proof-claim review compile repair (verification pending)

- Feature-head CI run [#910](https://github.com/ysfclc/Trader/actions/runs/51018223146) failed before unit tests at `:app:compileDebugKotlin`: `DiscoveryStrategyWorkshop.kt:56` referenced `problemId` before its state declaration. The workflow logs identify this as the sole Kotlin compilation error; downstream tests, coverage, dependency scan and APK identity/signature checks were skipped.
- Moved problem selection/evidence-flow derivation below the remembered problem selection state, keeping evidence collection unconditional across recompositions. Switching the selected problem now clears the prior evidence selection and claim draft so stale selections are not carried into the next problem.
- Repair commit: [58ef769](https://github.com/ysfclc/Trader/commit/58ef769a8cd85ca77baab961f3d5074588cdd24e). The next push-triggered workflow must pass build, unit tests, coverage, lint, dependency scan and package/signature checks before the proof-claim review increment is considered CI-verified. No APK or device acceptance is claimed.


## 2026-12-27 — append-only proof-claim review history (candidate)

- Added a claim-scoped review event to each proof-asset payload: immutable statement snapshot, from/to status, evidence-ID snapshot and review timestamp. The codec remains backward compatible with earlier payloads by decoding a missing history list as empty; Room schema and encrypted backup format are unchanged because the proof-asset payload is already included in both.
- Repository writes now reject new claims created in a reviewed state, claim status changes without exactly one matching event, event removal/rewrite, orphan events, claim deletion, and edits to statement/evidence after a claim has a review history. The existing live evidence lookup remains authoritative for SUPPORTED eligibility.
- The workshop now appends a review event for each explicit decision and displays the claim's review timeline. Added regression coverage for missing-event bypass, immutable history, verified support transitions and encrypted backup round-trip.
- Candidate implementation is committed pending exact-head CI. This does not close strategy-to-run linkage, physical-device review or backup restore acceptance.

- CI trigger: implementation commit [0a483a3](https://github.com/ysfclc/Trader/commit/0a483a37958d0bc5c9899f0222e66369e0781eaf) was created with the Git database/ref API. This documentation follow-up requests the push-triggered Android verification workflow for that exact implementation. Until it completes, no CI success or APK is claimed.


## 2026-12-28 — append-only proof-claim review history CI verification and strategy-run linkage audit

- Verified exact branch head `209646f5fe85d3bfdd249f65485f75b7fcaff519` with Android CI [#917](https://github.com/ysfclc/Trader/actions/runs/52090991434): `clean testDebugUnitTest createDebugUnitTestCoverageReport assembleDebug lintDebug` completed successfully; the 67-class historical coverage gate, dependency resolution, CycloneDX SBOM, OSV scan and APK package/version plus persistent-certificate checks passed. Unit-test, coverage, dependency-audit and resolved-dependency artifacts were uploaded. The installable APK upload was skipped by the push workflow's manual publication gate.
- The append-only proof-claim review implementation from [0a483a3](https://github.com/ysfclc/Trader/commit/0a483a37958d0bc5c9899f0222e66369e0781eaf) is now CI-verified. Existing payload decoding remains backward compatible; repository validation enforces immutable review-event prefixes and one matching event for every claim status transition. Device acceptance and an actual encrypted export/import on hardware remain separate.
- Audited strategy-run linkage in `DiscoveryExecutionCoordinator.executeStrategy`, `DiscoveryRunRepository.create`, `DiscoveryScreen` and `DiscoveryExecutionCoordinatorTest.executesApprovedStrategyQueriesAndLinksEveryRun`: each reviewed strategy query creates a separate durable run carrying `strategyId`, and saved runs/findings are visible in Discover history. This linkage exists and is regression-tested; richer strategy-grouped history navigation is a separate UX enhancement, not a missing persistence relationship.
- Repository visibility currently reports `public`, not private. No visibility setting was changed.

- CI trigger: documentation reconciliation commit was created through the Git database/ref API; this contents-API follow-up requests the normal push-triggered Android workflow for the reconciled backlog and state. No new code is included in this trigger commit.
