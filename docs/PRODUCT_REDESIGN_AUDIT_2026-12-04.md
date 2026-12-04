# Trader — product UX and capture redesign audit

**Date:** 2026-12-04  
**Audited baseline:** `main` at `68e45f737ed7ed12493e1aae231bd3420da3baf1`  
**Status:** product decision and implementation contract; no runtime behavior changed in this increment

## Executive decision

Trader must stop behaving like several small CRM tools joined by a bottom navigation bar.

The product should have one coherent operating model:

**Capture anything → preserve the original → understand what it might represent → let the operator confirm → connect it to the work graph → take an intentional next action.**

A captured item is not automatically a lead, company, buyer requirement, supplier offer, product, job or task. It is first a **capture**. Classification and promotion are separate, reviewable actions.

This is not a visual reskin. The capture boundary, navigation model and screen hierarchy need to be redesigned together. Existing Room records and working sourcing logic must be preserved.

## 1. What the code actually does today

This audit is based on the current source, not a visual inspection of a running APK. The code-level findings are verified; exact pixel-level defects, scrolling behavior and device-specific issues still require a physical-device review.

### Navigation is organized around implementation modules, not user intent

`app/src/main/java/com/yusufculcu/trader/ui/TraderApp.kt` defines seven primary bottom destinations:

- Inbox
- Discover
- Sourcing
- Pipeline
- Activity
- Browser
- AI / Models

The initial destination is Discover. The existing product direction in `docs/PRODUCT_EXPERIENCE.md` and `docs/ROADMAP.md` already describes four workspaces — Discover, Work, Live and Studio — but the app shell has not been migrated to that model.

The result is that users must understand internal feature boundaries before they can understand where to work.

### Capture is split across unrelated entry points

Verified paths:

| Entry point | Current persistence behavior |
|---|---|
| Manual Inbox action | Creates a `ProblemEntity` with user-entered title/context/outcome/constraints |
| Public discovery result — Save | `TraderRepository.captureDiscoveryItem` creates a Research problem and PUBLIC_SOURCE evidence, initially UNREVIEWED |
| Browser page capture | `TraderRepository.captureBrowserPage` creates or attaches a Research problem and BROWSER_PAGE evidence |
| Memo browser share | `SharedBrowserCaptureReviewDialog` reviews page text, then saves it as a Research record or attaches it to an existing Problem |
| Discovery result — Create company dossier | `OrganizationRepository.createFromDiscovery` creates an Organization and attaches the discovery result as a source |
| Supplier offer | `SupplierOfferCreateDialog` calls `SupplierOfferRepository.create` through the dedicated Sourcing workflow |

The Room schema has separate Problem, Evidence, DiscoveryDocument, Organization, OrganizationSource, BuyerRequirement, SupplierOffer and Product entities. There is no neutral, durable Capture entity or common triage queue.

**Important correction:** the audited `main` code does not contain one universal classifier that automatically creates supplier offers from every capture. The observed implementation instead routes capture methods into different domain records based on the screen/action used. The user's “everything becomes an offer” symptom is therefore not reproduced by the inspected main-branch persistence paths. It must not be dismissed: the product has no single capture review boundary, and the exact installed-build/entry-point behavior still needs device reproduction.

### The UI is composed as separate CRUD screens

Verified examples:

- `TraderTheme.kt` defines a hard-coded dark color scheme, but no complete app typography, shape or spacing token system.
- `DiscoveryScreen.kt` is a long vertically scrolling screen combining strategy execution, free-text search, feed setup, source management, run history and result cards.
- `SourcingDeskScreen.kt` combines summary pills, a request selector, offer lists, nested scrolling lists and several edit/review dialogs in one long workspace.
- `OrganizationsScreen.kt` combines company search, dossier management, source/claim/contact editing, requirements and product-related workflows.
- `TraderApp.kt` contains the global shell, multiple screen routes, Inbox and large detail/editor surfaces.

These layouts expose many controls but do not consistently communicate the user's current objective, the next best action or what information is still unknown. Repeated cards and forms do not create a unified experience.

## 2. Research → findings → decision → rationale

### Internal research

- Read the app shell and all seven navigation destinations.
- Traced public discovery, browser capture, Memo browser-share, company creation and supplier-offer persistence paths.
- Inspected the Room entity model and the existing product experience/roadmap documents.
- Confirmed that SupplierOffer creation is a separate explicit repository operation; capture-to-Research and capture-to-Company are separate routes.
- Confirmed that the intended four-workspace model already exists in product documentation but is not reflected in the current app shell.

### External design research

- Android's [layout and navigation guidance](https://developer.android.com/design/ui/mobile/guides/layout-and-content/layout-and-nav-patterns) recommends three to five primary navigation destinations on compact devices. Trader currently exposes seven.
- Android's [Compose app-bar guidance](https://developer.android.com/develop/ui/compose/components/app-bars) treats app bars as access to key page tasks and navigation, not a dumping ground for every feature.
- Material Design's [app-bar guidelines](https://m3.material.io/components/app-bars/guidelines) recommend contextual page titles and a restrained number of prominent actions.
- Android's [Material 3 Compose design-system guidance](https://developer.android.com/develop/ui/compose/designsystems/material3) provides a coherent component, color, typography and surface system that should replace ad-hoc per-screen styling.

### Decision

Use four primary workspaces:

1. **Discover** — find new signals, run reviewed strategies, inspect source health and candidate evidence.
2. **Work** — the connected record graph and the operator's queue: untriaged captures, problems, organizations, people, requirements, offers, products and follow-ups.
3. **Live** — browser sessions, active/recent runs, approvals, checkpoints, failures, cancellation and takeover.
4. **Studio** — editable dossiers, comparisons, research briefs and other deliverables.

Browser, AI, Activity, Pipeline and Sourcing become contextual capabilities or views inside these workspaces. They are not seven equal-level destinations.

A persistent **Capture** action is available from the main shell. The default first-run destination should be Work, where the user can see what has been captured and what needs attention. Discover remains a deliberate place to find new information, not a mandatory starting point.

## 3. Capture contract — the highest-priority product correction

### Capture is a neutral source record

Every supported entry point should create or update a neutral capture record first. The raw input and provenance must survive even if the user later rejects a suggestion or promotes it into another entity.

Proposed record responsibilities:

- stable capture ID and deduplication key;
- capture method (manual note, shared text/URL, browser page, discovery result, file/document, later screenshot or voice);
- original title/text or a bounded content reference;
- canonical source URL/document reference where applicable;
- captured-at timestamp and source timestamp where known;
- content hash and parser/version provenance where applicable;
- triage state (UNREVIEWED, REVIEWED, DISMISSED);
- optional suggested classification, suggestion reason and confidence;
- operator-confirmed classification and destination link, if promoted.

Do not copy credentials, cookies, hidden form values, OAuth query parameters or private app storage into capture records. Preserve existing source-specific limits and review/redaction behavior.

### Classification is not promotion

The UI must distinguish:

- **Captured:** raw material is preserved.
- **Suggested:** Trader/AI proposes what it might be.
- **Confirmed:** the operator chooses or corrects the classification.
- **Promoted:** an explicit action creates/links a domain record.
- **Verified:** a separate evidence-review decision supports a claim.

“Not sure yet” and “Keep in inbox” are valid outcomes. A capture must never be forced into an offer merely because it mentions a product, price, company, job or commercial term.

### Domain meanings must stay distinct

| Type | Meaning | Required guard |
|---|---|---|
| Research / signal | Information worth retaining or investigating | No business entity inferred automatically |
| Problem / goal | A problem or desired outcome the operator wants to solve | Keep the operator's own objective separate from source text |
| Organization | A real company or institution | Identity must be reviewed; an article headline is not a company name |
| Person | A person connected to an organization | Preserve source and identity uncertainty; never silently merge |
| Buyer requirement | A buyer's expressed need/request | Evidence must support buyer-side demand |
| Supplier capability | A supplier's process, equipment, material or production capability | Separate capability schema required; do not imply stock, price or a commercial commitment |
| Supplier offer | A supplier's explicit willingness to supply a specified item | Existing SupplierOffer + line item; require supplier organization and source evidence; do not infer missing commercial terms |
| Product / SKU | A product identity or catalogue item | Does not imply stock, price, capacity or availability |
| Job / role | An employer's vacancy or hiring need | Keep employer, role and source distinct |
| Service need | An organization's problem that a service may address | Do not convert a general article into a sales opportunity |
| Task / follow-up | An intentional next action | Must have an explicit owner/action; never inferred as completed |

A supplier offer is never the catch-all for a commercial-looking page. Buyer demand, supplier capability, supplier offer, product identity, company identity and generic research are separate concepts.

### Human review and AI boundaries

- AI may suggest a type and extract candidate fields, with source excerpts and an explanation.
- Deterministic validation owns schema, URL safety, field bounds, duplicate keys and state transitions.
- The operator confirms classification and promotion.
- A low-confidence or ambiguous item remains unclassified.
- No AI suggestion can mark a source claim VERIFIED or create a commercial commitment.
- Corrections are auditable and reversible; raw source material is not silently rewritten.

## 4. New interaction model

### Global Capture

One action opens a lightweight capture surface. It should support the currently working modalities first: note, pasted text/URL, Android share, Trader browser and public discovery. File, screenshot and voice are later increments, not fake buttons.

Saving is fast: preserve the item and return the user to the work they were doing. Classification can happen immediately or later.

### Capture review

The review screen answers, in this order:

1. What did Trader capture?
2. Where did it come from?
3. What is known versus inferred?
4. Is there a duplicate or an existing related record?
5. What does the operator want to do with it?

Offer explicit actions such as Keep in inbox, Link to existing record, Create a record of a confirmed type, or Dismiss. Show the exact destination before promotion. Never silently create a company from an article title or a supplier offer from a product mention.

### Work

Work is not a pipeline dashboard. It is the connected workspace and queue, with clear views such as Needs review, Active work, Organizations, Requirements & offers, Products and Follow-ups. A record is created once and appears in relevant filtered views.

### Visual and interaction quality bar

- Material 3 components and app-level tokens for color, typography, spacing, shape and motion.
- Light and dark themes; do not make a single dark palette the only experience.
- Four primary destinations, contextual secondary navigation and one clear primary action per screen.
- Page titles describe the current task; no generic CRM labels or dense all-purpose dashboards.
- Avoid nested scrolling containers and long screens that combine unrelated workflows.
- Progressive disclosure: show the next useful action first; move advanced fields into focused detail/edit flows.
- Every screen has intentional loading, empty, error, offline and permission states.
- TalkBack labels, logical focus order, scalable text, adequate contrast and touch targets are acceptance criteria.
- English, Polish and Turkish remain supported; no new hard-coded user-facing English strings.

## 5. Implementation sequence and gates

### Step 1 — Neutral capture persistence (next engineering increment)

- Add a Room-backed Capture entity and DAO without changing existing Problem, Evidence, Organization, BuyerRequirement, SupplierOffer or Product semantics.
- Migrate Room v17 → v18.
- Extend encrypted backup snapshot v13 → v14 with strict validation and backward compatibility.
- Route the existing manual note, browser capture, Memo share and public discovery save paths into the neutral capture store.
- Keep existing promotion flows available only as explicit user actions; do not silently migrate existing records.
- Add repository, migration, backup round-trip, duplicate and provenance tests.

**Exit:** all current capture entry points preserve source material in one neutral inbox; none creates a supplier offer or other domain entity automatically.

### Step 2 — Capture inbox and review UI

- Build one capture queue with source, title, time, review state and suggested type.
- Add explicit classification, link-existing, promote, dismiss and undo/reopen actions.
- Add source excerpts and field-level provenance to the review experience.
- Test state restoration, process recreation, offline behavior, TalkBack and all three locales.

**Exit:** an operator can capture ambiguous material, leave it unclassified and return later without losing source or context.

### Step 3 — Replace the app shell

- Move to Discover / Work / Live / Studio.
- Put Sourcing and Pipeline inside Work; Activity inside relevant record history and Live; Browser and AI inside contextual capabilities.
- Preserve deep links, back behavior, records and navigation state.
- Add adaptive navigation for larger windows.

**Exit:** no more than four primary destinations on compact screens; each destination has one clear job.

### Step 4 — Redesign screens around real tasks

Redesign Work, Discover, Live and Studio as coherent flows, using real records and explicit empty/error/offline states. Remove duplicate CRUD entry points only after their replacements are tested.

### Release gate

No APK/AAB is produced by this design increment. A later runtime increment must pass clean build, all tests, coverage floor, lint, dependency/security scan, package/signature continuity, backup/migration checks, visual/a11y review and physical Redmi acceptance before publication.

## 6. Non-goals and safeguards

- No fake sample companies, supplier offers or market data.
- No automatic qualification, supplier certification, stock/price/capacity inference or technical-equivalence claims.
- No bulk scraping, hidden browser actions or unapproved external communication.
- No deletion/recreation of existing business records to fit the new UX.
- No broad navigation rewrite before neutral capture persistence and migration are safe.
- No new paid service as a requirement for capture, classification or core workflows.

## 7. Evidence and remaining unknowns

**Verified from source:** seven tabs; current theme definition; the capture and persistence paths listed above; absence of a neutral Capture entity in the inspected Room model; dedicated SupplierOffer repository creation path.

**Not verified:** the exact on-device screen appearance, which installed APK/build the user is currently testing, and the precise entry-point sequence that produced the observed “everything as offer” behavior. The current main-branch paths do not reproduce universal offer auto-classification. That symptom must be captured in a device acceptance case before changing any existing business data.

**Rollback:** this document-only branch changes no application code, schema, backup format, signing or runtime behavior. It can be reverted as one documentation commit.
