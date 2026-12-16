# SUZEK Milestone 0 audit

Date: 2026-12-10. Branch: feature/suzek-foundation, based on main at 68e45f7.
Specification: SUZEK Product and Engineering Specification v1.0, 9 December 2026, supplied by Yusuf.
This audit is based on reading the canonical repository documents listed in specification section 13 and inspecting the actual source, migrations, backup codec, discovery adapters, navigation and tests. Where documents and source disagree, source wins and the disagreement is noted.

## Sequencing note

The README and roadmap say feature expansion should wait for physical device acceptance of the Industrial Sourcing Desk on the Redmi Note 12 Pro 5G. Yusuf supplied the SUZEK specification on 2026-12-10 and directed building it on this repository. That instruction supersedes the sequencing gate. It does not close the gate. Device acceptance remains open and is recorded as a risk in the implementation ledger. No result in this branch should be read as device acceptance.

## Baseline facts verified in source

The Android package is com.yusufculcu.trader with a .debug suffix on debug builds, so the installed identity is com.yusufculcu.trader.debug. Version code is 15 and version name is 0.14.1, with a -debug suffix on debug builds. Signing uses a stable keystore only when TRADER_KEYSTORE_PATH and TRADER_KEYSTORE_PASSWORD are present in the environment, which is how CI signs the installable candidate. Local builds without those variables use the default debug key and are not installable over the persistent-signed app.

Room is at schema version 17 with 32 entities and no destructive migration fallback. A missing migration is a hard failure, which is the correct posture and is preserved. Migrations 1 to 17 are additive and hand written. The encrypted backup snapshot is version 13 with database schema version 17. Snapshot format versions 1 to 13 and database schema versions 3 to 17 are readable. Restore replaces the workspace inside one transaction after strict validation. Credentials and WebView cookies are excluded from backup.

There are 208 unit tests in 45 files, all JVM tests, 30 of them Robolectric. There are no androidTest sources. One Compose smoke test drives the real TraderApp against Room through Pipeline, Companies, a buyer dossier, a requirement, a supplier offer with evidence and a shortlist decision.

The user interface is hand rolled tab state, not Navigation Compose. Tabs are Inbox, Discover, Sourcing, Pipeline, Activity, Browser and AI. Discover is the default. There are no deep links to tabs or records. Strings exist in English, Polish and Turkish with 576 keys in each locale.

## Feature map

Implemented and CI verified according to repository state, with device acceptance still open for all of it: ProblemCase capture and archive, source linked evidence, plan steps, context packet share handoff, company dossiers with sources and reviewed claims, contacts with aliases and append only identity review, buyer requirements with line items and evidence, supplier offers with line items and evidence, deterministic sourcing comparison with a human shortlist decision, product and SKU catalogue, append only business activity, deterministic fit assessment with reviewer override history, proof assets and discovery strategies, bounded DuckDuckGo and RSS or Atom discovery with durable run history, WebView browser with visible page capture, workflow runs and steps with idempotency and exact payload approvals, capability registry, encrypted backup and restore, English Polish and Turkish strings.

Partial: navigation consolidation, discovery scheduling and source health aggregation, browser tabs and task controls, workflow execution, local model inference, entity resolution beyond same company contacts, and the edit and correction lifecycle.

Missing: a universal entity, role and relationship graph. Universal observations and claims with claim classes and supersession. A neutral Need and Capability model covering recruitment, services, assets and partnerships. Persistent matches with rule versions and match states. Introductions with consent and attribution. Deals, fee agreements and commission events. A versioned agent bridge with durable inbox and outbox. Bidirectional missing side discovery. A Field workspace with inspectors and trace mode. Social and community connectors. Any external send.

Broken or stale points found in source: the capability registry marks web.public.search as NOT_IMPLEMENTED even though DuckDuckGo discovery performs public search outside the capability system, so the registry understates one real capability and must not be treated as the source registry. The published 0.14.0 build contains a Sourcing to Companies navigation defect that is fixed in the unpublished 0.14.1 candidate. The Memo sender is not exposed in the installed Memo app, so that handoff cannot be exercised end to end. Room schema JSON export is configured but no schema directory is committed, so generated schema files need an explicit decision.

Unverified: physical device install over existing data, Room migration on device, backup restore on device, live source behaviour, browser session persistence across process death, and on device model inference. None of these is claimed by this branch.

## Mapping from current records to SUZEK concepts

Organizations, organization people and products become graph entities. Roles become entity role records in context, so one organization can be buyer in one relationship and supplier in another without duplication. Organization sources, evidence records and discovery documents become observations. Organization claims become claims with a claim class and verification status derived from their existing review state, without upgrading their meaning. Buyer requirements become trade needs. Supplier offers become trade capabilities plus offers. Fit assessments stay as they are; the new matcher generalises their unknown handling and reviewer separation rather than replacing them. The thin opportunity record per ProblemCase stays as a case tracker; the new opportunity record is match linked and separate. Workflow runs, steps, events and approvals stay as the execution bookkeeping layer; the agent bridge adds durable messages beside them. Discovery strategies stay; missing side tasks and source instances are added beside them.

Legacy records are never deleted or rewritten by the graph layer. Graph rows created from legacy records carry a legacy reference type and identifier and a deterministic identifier, so projecting twice creates nothing twice. The legacy record remains the original; the graph row is the connected view of it.

## Decisions recorded for this build

One additive Room migration, version 17 to 18, creates all SUZEK tables. The alternative was one migration per milestone. A single migration means one device migration to verify while device acceptance is already open, and empty tables for later milestones are honest as long as the ledger says which milestone gives each table behaviour. Backup snapshot version moves from 13 to 14 in the same step, with older snapshots decoding the new tables as empty.

New tables use a suzek_ prefix. This avoids colliding with existing names such as opportunity_records and makes provenance of new records obvious in the schema. The specification names map directly onto the prefixed tables and the mapping is documented in the data model document.

The Field workspace is added as an eighth tab appended at the end of the tab enum, so restored saved state keeps its meaning. Existing tabs, records and the smoke test path are untouched. Consolidation toward Field, Discover, Opportunities, Live and Studio is documented as a later step that needs its own acceptance pass, because removing tabs before device acceptance would risk the only verified user paths.

The agent bridge is a durable message contract inside the app. There is no Muse API available to this Android app, so the bridge does not pretend to call one. It records tasks, proposals, approvals and results with operation identifiers and idempotency keys, and exposes capability declarations that say plainly what is available, what needs the user, and what is not implemented. An external executor can be attached later against the same contract.

Introductions use the existing user handoff routes: share sheet, mailto and tel, plus browser open. The app records consent basis, approved scope, exact approval bound to a payload hash, and whether the outcome is handed off, confirmed, ambiguous or replied. It never simulates a send.

Money is stored as integer minor units with an ISO currency code, matching existing buyer and supplier records. Percentages are stored as basis points. A commission can only become earned with an accepted fee agreement and trigger evidence. Scenario estimates are labelled as estimates and never stored as earned.

## Risks carried forward

Device acceptance is open and this branch increases what needs verifying on the device: one Room migration, one backup snapshot version, and a new tab. GitHub is not connected in the build environment, so this branch is committed locally and CI has not run on it. Local test and build results are recorded in the implementation ledger with exact commands. The backup row cap of 100000 total rows will matter sooner with graph and event tables; it is left unchanged in this branch and noted for a deliberate decision. The local Room database is not separately encrypted; that existing limitation is unchanged and no secrets may be stored in the new tables.
