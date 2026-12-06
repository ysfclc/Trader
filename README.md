# Trader

**Bring a problem. Find a path. Do the work. Verify the result.**

Trader is one independent Android-first, local-first workspace for turning captured information, needs and opportunities into evidence-backed work and verified outcomes. It is not a collection of separate mini-products, a generic CRM, a public marketplace, a trading terminal or an unrestricted autonomous agent.

## One product, one underlying graph

Every workflow uses the same connected records and lifecycle:

**Problem / goal → source evidence → organizations and people → requirements and offers (when relevant) → comparison and options → human decision → approved next action → observed result → activity history.**

A record is created once and reused across the relevant views. Source facts, user statements, model suggestions, assumptions and unknowns remain distinguishable. AI may help extract, translate, classify and draft; deterministic rules and the operator own decisions. External communication or commitments always require explicit user action.

## First commercial workflow (device acceptance in progress): Industrial Sourcing Desk

The first commercial workflow is a focused operator-controlled sourcing desk for Türkiye ↔ Poland/EU industrial tooling and machining.

It takes a real buyer requirement through supplier-offer capture, source-linked evidence, deterministic comparison, a reasoned human shortlist decision and a shareable brief. It does not certify suppliers, infer technical equivalence, send RFQs, promise representation or make commercial commitments.

The workflow is a specialization of Trader's shared problem/evidence/work graph, not a separate product. Do not start another product lane until this workflow is accepted on the target device.

Specification: [Industrial Sourcing Desk](docs/PRODUCTS/INDUSTRIAL_SOURCING_DESK.md).

## How the current app fits together

These are views and capabilities over the same workspace, not separate products:

- **Inbox** captures a problem, goal or incoming context.
- **Discover** runs bounded public-source research and saves findings as unreviewed evidence.
- **Companies / dossiers** hold organization details, buyer requirements, supplier offers and their source evidence.
- **Sourcing** compares buyer requirements with supplier offers and records the operator's decision.
- **Pipeline** is an operational view over work and opportunities, not a second data silo.
- **Activity** is the shared history of changes and decisions.
- **Browser** is the visible research and evidence-capture surface.
- **AI** is an assisting capability, not a separate chatbot product or a prerequisite for core workflows.

The intended longer-term navigation is Discover / Work / Live / Studio. That is a consolidation of these existing views, not permission to add more destinations or duplicate records. Navigation changes must preserve local data and deep links.

## Current verified boundary

See [the state ledger](docs/STATE.md) for the authoritative current build and task status.

- Android package: `com.yusufculcu.trader.debug`. Feature candidate: `0.16.0-debug`, versionCode 17; feature CI [#752](https://github.com/ysfclc/Trader/actions/runs/46877117736) passed unit tests, debug assembly, lint, the historical coverage floor, SBOM/OSV and APK package/version/persistent-certificate verification. Stable Trader development signing secrets are configured and the pinned certificate matched (`STABLE_SIGNING_READY=true`). This push-triggered run skipped installable APK publication; it did not publish an artifact for installation.
- Latest published installable build remains `0.14.0-debug`, versionCode 14, artifact [15220676610](https://github.com/ysfclc/Trader/actions/runs/46041691925/artifacts/15220676610). The canonical-main candidate is `0.14.1-debug`, versionCode 15, commit [b34a863](https://github.com/ysfclc/Trader/commit/b34a8635c47a70ed8e52d41f2a0ab4255969daca). The feature candidate's stable signing is now verified, but no `0.16.0-debug` installable artifact has been published: publication requires a deliberate `workflow_dispatch` with `approve_installable_apk=true`.
- Room schema v19 and encrypted backup snapshot v15 are implemented and CI-verified. The real-MainActivity smoke journey now captures a manual supplier source through the dossier UI, attaches it to the supplier offer and verifies same-company provenance, alongside buyer requirement, line item and shortlist persistence. It remains one-offer coverage; multiple-offer comparison, decision revision, Sharesheet handoff, backup/restore, physical install-over-existing, Room v16→v19 migration, snapshot v12→v15 restore and device UX acceptance remain open.
- Discover is a bounded, user-triggered search/feed workflow, not continuous monitoring. Live-source and device acceptance remain open.
- Workflow state and approvals are persisted, but execution is still manually driven. There is no durable WorkManager capability executor.
- The model catalogue/download foundation exists, but verified on-device inference and real-device performance acceptance are not complete. Core sourcing must remain usable without an installed model.
- The Industrial Sourcing Desk is not yet accepted as reliable daily-use software until the real-device completion gate passes.

## The only active delivery sequence

1. Persistent Trader signing secrets are configured. CI [#750](https://github.com/ysfclc/Trader/actions/runs/46874811968) and [#752](https://github.com/ysfclc/Trader/actions/runs/46877117736) confirmed the stable key is available and the APK certificate matches the pinned certificate. Do not paste, rotate or replace the keystore/password without a planned signature migration.
2. Only after a fresh encrypted backup and explicit release-gate review, dispatch the Android workflow with `approve_installable_apk=true` for `0.16.0-debug` / versionCode 17. Push-triggered CI deliberately skips installable APK publication.
3. On the Redmi Note 12 Pro 5G, export a fresh encrypted workspace backup, then install the persistently signed `0.16.0-debug` APK over the existing package without uninstalling or clearing storage. Confirm package `com.yusufculcu.trader.debug`, Room v16→v19 migration, and that existing records, preferences and browser session survive.
4. Verify encrypted backup snapshot v12→v15 on-device: export, close/reopen, restore into a controlled test workspace, and confirm companies, contacts, aliases, fit assessments, sourcing records, evidence and review history survive. Never overwrite the only copy of real data during the test.
5. Complete the full sourcing journey: buyer dossier and requirement; supplier dossier, offer and source evidence; multiple-offer comparison; record and revise decisions; share the shortlist; inspect Activity; edit and restore records; close/reopen; export and restore. Record every broken control, crash, misleading status and missing step.
6. Fix observed regressions and repeat affected acceptance checks. Only after this device gate passes should implementation expand into the general non-commercial ProblemCase loop and the unified Discover / Work / Live / Studio workspace. Keep outreach and external actions user-approved.

This is the active release gate: no feature is considered usable merely because its screen or repository test exists. CI #752 verifies one real-MainActivity offer journey including supplier-source capture and evidence attachment, but not multi-offer comparison, share delivery, backup/restore or device UX. Stable signing is verified; installable artifact publication still requires explicit workflow-dispatch approval, and physical-device acceptance remains open.

Do not expand the Product/SKU catalogue or start Match, Quote, Deal, social connectors, autonomous outreach or another product specialization in parallel with this acceptance work.

## Product and engineering laws

1. One canonical repository: `ysfclc/Trader`. The repository and its current state ledger are the source of truth.
2. One connected data graph; do not duplicate records or create parallel mini-products.
3. Evidence before claims. Unknown remains unknown.
4. AI proposes; validated code and the operator decide.
5. No external action without visible scope and explicit user approval.
6. Free-first, local-first and replaceable adapters. No dependency on Memo, EBO, n8n, Unipile, paid AI or a hosted CRM.
7. No fake progress: attempted, completed and verified are different states.
8. CI success is not device acceptance. A screen or source file is not proof that a workflow works.
9. Preserve the fresh-start ledger, user decisions, regressions and acceptance evidence. Never silently drop scope.
10. Work one complete vertical slice at a time; do not widen scope before the current gate passes.

## Canonical documents

- [Project lock](docs/PROJECT_LOCK.md) — product intent and non-goals
- [State ledger](docs/STATE.md) — current implementation, verification and next actions
- [Task ledger](docs/TASKS.md) — ordered implementation backlog
- [Roadmap](docs/ROADMAP.md) — phase gates
- [Architecture](docs/ARCHITECTURE.md) — system boundaries and layers
- [Product experience](docs/PRODUCT_EXPERIENCE.md) — unified interaction model
- [Industrial Sourcing Desk](docs/PRODUCTS/INDUSTRIAL_SOURCING_DESK.md) — first workflow and completion gate
- [Data model](docs/DATA_MODEL.md) — records and relationships
- [Operating rules](docs/OPERATING_RULES.md) — safety, evidence and approval
- [Workflow runtime](docs/WORKFLOW_RUNTIME.md) — durable lifecycle and current executor limitations
- [Capability registry](docs/CAPABILITY_REGISTRY.md) — declared capabilities and availability
- [Local AI architecture](docs/LOCAL_AI_ARCHITECTURE.md) — model, context and orchestration direction
- [Android build and signing](docs/ANDROID_BUILD.md) — toolchain and update safety
- [Coverage matrix](docs/COVERAGE.md) — requirement-to-test traceability
- [Risk register](docs/RISKS.md) — known product and engineering risks
- [Changelog](CHANGELOG.md) — dated implementation and verification history
