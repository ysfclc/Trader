# Trader — Product and UX Foundation
**Date:** 2026-12-04  
**Status:** Design baseline for implementation on `ux/workspace-navigation-capture-clarity`  
**Scope:** Product boundary, capture semantics, information architecture, design tokens, component contracts and acceptance states. This document does not claim implementation or device acceptance.

## 1. Product contract

Trader is a personal problem-solving and opportunity-execution system. It connects:

**Context → evidence → options → plan → tools/actions → verified outcome.**

It must support personal problems, research, projects, careers, services and trade. Company discovery and outreach are priority workflows, not the product boundary. Industrial sourcing is a specialist workspace over the same shared graph; it must not define the meaning of every capture or every screen.

### Primary user jobs
1. Bring a situation, goal, question or useful information into Trader without having to classify it perfectly at capture time.
2. Understand what is known, unknown, assumed and evidenced.
3. Find relevant sources, people, organizations, products or possible paths when useful.
4. Decide what to do next and create a plan.
5. Use tools and capabilities with visible progress, clear approvals and safe recovery.
6. Verify what happened and preserve the result and its provenance.

### Non-goals
- A generic CRM or a pipeline-first interface.
- A public marketplace or trading terminal.
- Automatic conversion of arbitrary text/pages into offers, leads, organizations or tasks.
- A bulk scraper or autonomous external sender.
- A collection of peer tabs for every capability.

## 2. Domain model and capture contract

### Existing records to preserve
The current Room model already contains ProblemCase (`problem_cases`), Evidence (`evidence_records`), PlanStep, ActivityEvent, optional Opportunity, WorkflowRun/Step/Event, ProofAsset, DiscoveryStrategy/Run, SourceRun, DiscoveryDocument, Organization, OrganizationSource/Claim/Person and identity-review records, BuyerRequirement and line items/evidence, SupplierOffer and line items/evidence, Product and evidence, FitAssessment and supporting evidence/overrides, and sourcing review/activity records.

These are not to be replaced with a parallel schema. Existing IDs, foreign-key relationships, timestamps, source references, state history and encrypted backup round-trips must remain intact.

### Proposed intake envelope: Capture

Introduce a distinct immutable intake record so capture and classification are not the same operation.

| Field | Contract |
|---|---|
| id | Stable UUID |
| schemaVersion | Explicit payload schema version |
| sourceKind | MANUAL, ANDROID_SHARE_TEXT, ANDROID_SHARE_URL, TRADER_BROWSER, MEMO_BROWSER, DISCOVERY, FILE_IMPORT, OTHER_KNOWN |
| sourceUri | Sanitized URI, nullable |
| sourceLabel | Human-readable source/app/site, nullable |
| titleAtCapture | Original title, nullable |
| rawText | Original received text; never overwritten by edited text |
| payloadHash | SHA-256 of canonical original payload |
| capturedAt | Device timestamp |
| reviewState | UNCLASSIFIED, IN_REVIEW, RESOLVED, DISMISSED |
| destinationType | Nullable until resolved; explicit typed destination enum |
| destinationId | Nullable until resolved; must reference an existing destination |
| reviewedAt / dismissedAt | Nullable lifecycle timestamps |
| dispositionNote | User-authored explanation for dismissal or unusual routing |

**Invariant:** UNCLASSIFIED and IN_REVIEW records have no destination. RESOLVED records require a supported destination type and an existing destination ID. DISMISSED records require a timestamp and retain the original payload. No unknown destination is silently coerced to another type.

The first destinations are:
- CASE — create or attach to a general ProblemCase.
- EVIDENCE — attach to an existing ProblemCase, Organization, BuyerRequirement, SupplierOffer or Product only through a destination-specific validated relation.
- RESEARCH — create a general research case with source-linked, UNREVIEWED evidence.
- TASK — create a task only after the user explicitly chooses task intent and supplies the minimum required action.
- SUPPLIER_OFFER — only from the sourcing flow after explicit supplier identity, offer intent and required details are confirmed.
- BUYER_REQUIREMENT — only from the sourcing flow after explicit buyer/requirement intent and required details are confirmed.
- DISMISSED — retain the capture with a user-selected reason; do not erase it as a side effect.

A page, title, keyword, URL or model prediction can suggest a destination, but cannot resolve it. Suggestions must be labelled as suggestions and must never persist a typed commercial record before user confirmation.

### ProblemCase semantics

Keep ProblemCase as the universal user-owned problem, question, objective or situation. It remains valid without an opportunity, organization, supplier or buyer requirement. Its category is not a catch-all entity discriminator. A case may have an optional specialization, but that specialization is explicit and must not mutate the source capture.

Keep Opportunity as an optional profile created only by an explicit user action. A generic case detail must not show a blank opportunity panel or lead with pipeline stages.

### Evidence and provenance

Keep original capture separate from derived claims. Evidence remains source-linked and defaults to UNREVIEWED. “Verified” means the user reviewed/accepted the evidence according to the existing contract; it must not imply independent fact-checking by Trader.

For every extracted or normalized value retain:
- source/capture reference and captured timestamp;
- original text/value and normalized value;
- extraction method/version (user, deterministic parser, AI suggestion);
- review state and reviewer decision;
- uncertainty, contradiction or expiry where applicable.

Unknown values are never treated as satisfied requirements. AI output is a proposal, not a fact or a classification decision.

### Capture state flow

`RECEIVED → UNCLASSIFIED → IN_REVIEW → RESOLVED`

Alternative terminal route: `IN_REVIEW → DISMISSED`.

Retry/recovery rules:
- Process death leaves the record in its last persisted state; it must not silently resolve it.
- Reopening an unresolved capture restores the original content and source metadata.
- Duplicate detection may suggest an existing destination; it cannot attach automatically when identity or intent is ambiguous.
- A changed destination or edited content requires a new review confirmation.
- Discard is a soft disposition; raw payload and provenance remain available until the user invokes an explicit retention/deletion policy.

### Migration and backup contract

- Add a Room migration only after checking the actual current schema version and generated schema.
- Backfill existing generic captured ProblemCases as historical records; do not invent missing raw payloads or source metadata.
- Never auto-convert historical ProblemCases to offers, requirements, organizations or tasks.
- Keep old records readable and editable.
- Bump the encrypted backup snapshot version only with complete encode/decode support, strict validation, legacy import tests and round-trip tests for the new Capture entity.
- A failed restore must not partially replace the live workspace.
- Test Room migration from every supported version and encrypted backup compatibility before any APK is called install-ready.

## 3. Information architecture

Four primary destinations, aligned with the existing product experience contract:

### Discover
Purpose: find relevant information and opportunities using user-approved strategies and sources.
- Overview: recent signals, saved strategies, source health.
- Strategy detail: proof asset, problem signatures, target constraints, source selection.
- Run detail: bounded progress, per-source status, cancellation, errors and retrieved results.
- Candidate detail: source evidence, organization match uncertainty, next research action.
- Empty: explain how to add a source or create a strategy; no seeded/demo records.
- Error: identify failed source and retry conditions; never silently switch sources.

### Work
Purpose: the persistent workspace and shared graph.
- Inbox: unresolved captures and general cases; capture source and review state always visible.
- Cases: user problems, research and projects; evidence, context, desired outcome, plan and activity.
- Organizations: dossiers, people, claims, sources and identity-review queue.
- Sourcing: buyer requirements, supplier offers, products, evidence and fit assessments.
- Opportunities: optional career/service/trade relationship tracking.
- Activity: chronological user-visible history with links to affected records.

Inbox is a view, not a different data model. Sourcing and Opportunities are contextual workspaces, not the identity of Trader.

### Live
Purpose: visible runtime and action control.
- Active/recent workflow runs.
- Browser session and tabs.
- Approval checkpoints, current target/origin, exact proposed action and payload.
- Pause, stop, take over, retry only when safe, and review uncertain outcomes.
- Empty: no active run, with clear way back to Discover or Work.
- Error/recovery: interrupted actions surface NEEDS_REVIEW where side effects may have occurred; no blind retry.

### Studio
Purpose: prepare and refine durable outputs.
- Research briefs and dossiers.
- Comparison and fit reports.
- Outreach drafts and other deliverables.
- Model/provider settings and local model catalogue.
- Every generated output links to its source manifest and revision context.
- Empty/loading/error states must distinguish “not created”, “generating”, “failed” and “saved”.

### Navigation behavior
- Bottom navigation: Discover, Work, Live, Studio only.
- Work uses an in-workspace secondary navigation or contextual filter for Inbox, Cases, Organizations, Sourcing, Opportunities and Activity.
- Browser belongs to Live; it is not a peer product destination.
- Model/provider management belongs to Studio.
- Deep links preserve the destination and nested Work section. Back returns to the previous context, not always the Discover root.
- A selected record opens a focused detail view with a clear back path and no persistent duplicate top-level tab bar.

## 4. Screen interaction contract

Every screen implements loading, populated, empty, error, permission/blocked, and recovery states where applicable.

| Screen | Entry | Primary action | Edge/recovery states |
|---|---|---|---|
| Capture review | Android share, manual capture, browser capture, discovery save | Review and choose a destination | Empty payload, unsupported MIME, malformed URL, duplicate suggestion, process restart, dismissal |
| Inbox | Work → Inbox | Review an unresolved capture or open a case | No captures, mixed source kinds, failed resolution, archived item |
| Case detail | Inbox/case link | Clarify outcome, add evidence, plan next step | No evidence, no plan, optional opportunity absent, archived/read-only |
| Organization dossier | Candidate or Work → Organizations | Review identity and source-backed claims | Possible duplicate, no people, stale source, contradicted claim |
| Sourcing workspace | Work → Sourcing | Create/review buyer requirement or supplier offer | Missing supplier/buyer identity, incomplete specs, unverified values, no fit candidates |
| Discovery strategy | Discover | Run bounded source search | No source configured, unsupported source, permission/terms block, rate limit |
| Discovery run | Discover → run | Inspect result and save evidence | Partial source failure, cancellation, duplicate candidate, empty result |
| Live run | Live | Approve, pause, stop, take over or verify | Interrupted run, changed payload, uncertain external side effect |
| Browser | Live → Browser | Navigate and capture selected visible content | Login/MFA/CAPTCHA, origin change, private session, download, renderer failure |
| Studio document | Studio | Edit/revise/export/share | No sources, stale claims, generation failure, conflicting revisions |

### Detail hierarchy
A generic ProblemCase detail prioritizes:
1. Situation and desired outcome.
2. Known / unknown / assumed context.
3. Evidence and source.
4. Current plan and next action.
5. Activity/history.
6. Optional specialization (opportunity or sourcing relation) only when one exists or the user requests it.

A supplier offer detail prioritizes supplier identity, offer lines/specification, price/availability/lead time, source evidence, verification and fit. It must not be presented as a generic note.

## 5. Design tokens

Tokens are semantic, not screen-specific. Implement as a single Compose theme layer with light and dark schemes; components may not hardcode their own palette.

### Color

| Token | Light | Dark | Meaning |
|---|---|---|---|
| background | #F7F8F5 | #111613 | App canvas |
| surface | #FFFFFF | #1B221E | Primary raised surface |
| surfaceSubtle | #EFF2ED | #222B25 | Quiet grouping |
| border | #DFE5DE | #303B33 | Dividers and outlines |
| textPrimary | #18221B | #F0F4EF | Main content |
| textSecondary | #647168 | #A6B2A8 | Supporting content |
| textDisabled | #9AA49C | #657169 | Disabled content |
| accent | #246B50 | #83C6A0 | Primary action and focus |
| success | #26734D | #83C99B | Confirmed positive state |
| warning | #98651B | #E8BD70 | Attention / uncertainty |
| danger | #B44747 | #F09A93 | Destructive / failure |
| info | #356B9A | #8CBCEB | Informational state |

Use semantic state colors with text/icon labels; never communicate state by color alone. Verify contrast against WCAG 2.2 AA in implementation.

### Type
- Display: 28sp / 34sp line height, medium.
- Title: 20sp / 26sp, semibold.
- Body: 16sp / 24sp, regular.
- Supporting: 14sp / 20sp, regular.
- Label: 12sp / 16sp, medium.
- Numeric/measurement values use tabular figures where available.
- Avoid all-caps tracking as a default; use sentence case.

### Spacing and shape
- Base spacing: 4dp; scale: 4, 8, 12, 16, 24, 32, 40, 48dp.
- Corner radii: 8dp control, 12dp compact surface, 16dp card/sheet, 24dp large modal; pill only for compact tags.
- Minimum interactive target: 48×48dp.
- Content horizontal inset: 20dp phone, responsive max content width 720dp on larger layouts.
- Elevation: 0dp canvas, 1dp surface separation, 3dp transient menu/sheet, 6dp modal overlay. Prefer tonal separation over shadow stacks.
- Motion: 120ms feedback, 180ms component transition, 260ms screen transition. Respect system reduced-motion settings.
- Z-order: base content, sticky controls, menus/sheets, modal confirmation, system permission surfaces.

### Layout breakpoints
- Compact: <600dp; one content column, bottom navigation.
- Medium: 600–839dp; navigation rail and wider detail panes where useful.
- Expanded: ≥840dp; rail plus master/detail layout, max readable text width.
- Never simply stretch phone cards across a tablet canvas.

## 6. Component inventory and contracts

| Component | Purpose | Required states/behavior |
|---|---|---|
| AppScaffold | Global shell and navigation | selected destination, nested route, back stack, compact/expanded |
| PrimaryNavigation | Four primary destinations | selected, unselected, badges only for actionable counts |
| WorkSectionNavigation | Work sub-areas | selected, scrollable/rail, deep-link restore |
| PageHeader | Title, context, one primary action | normal, scrolled, action unavailable |
| CaptureComposer | Manual and shared intake | empty, typing, validation, source preview |
| CaptureReviewSheet | Inspect original and edit proposed destination | unclassified, suggested, duplicate candidate, invalid, saving, saved, dismissed |
| SourceChip | Source and capture method | known, unknown, unavailable; always accessible label |
| ReviewStateLabel | UNCLASSIFIED/UNREVIEWED/REVIEWED/NEEDS_REVIEW | text + icon + semantic color |
| EvidenceRow | Source excerpt and provenance | unreviewed, reviewed, stale, contradicted, unavailable |
| EntityReference | Link related records | resolved, ambiguous, missing, archived |
| CaseSummary | Situation/outcome/next step | no outcome, no next step, archived |
| PlanStepRow | One plan step | pending, running, approval, blocked, failed, verified |
| RunTimeline | Workflow events and progress | queued, active, paused, needs review, failed, verified |
| ApprovalPanel | Exact target/payload and approval | pending, changed/invalidated, approved, expired |
| EmptyState | Explain absence and next meaningful action | contextual, no fake data |
| ErrorState | Actionable recovery explanation | retryable, blocked, terminal, uncertain |
| ConfirmDialog | Destructive/irreversible action | explicit consequence and safe cancel |
| FormField | Validated structured input | focus, error, disabled, helper, required |
| FilterBar | Search and narrow records | applied, empty results, clear filters |
| Snackbar/InlineNotice | Short result feedback | success, warning, failure; no hidden critical errors |

Avoid generic “CRM card” components reused across unrelated entities. A buyer requirement, supplier offer, research capture and workflow run have different semantic content and action hierarchy.

## 7. Visual and interaction quality bar

- One dominant action per screen; secondary actions are visually quieter.
- Information density is intentional: source, status, identity and next action are scannable without nested card stacks.
- No decorative KPI panels, fake activity, seeded examples or meaningless badges.
- No empty Opportunity panel on generic cases.
- Every capture card visibly identifies source kind, timestamp and review state.
- Every claim exposes its evidence and uncertainty.
- Forms ask only for fields required by the selected entity; optional advanced fields remain collapsed.
- Loading and error states preserve context and user input.
- Touch, keyboard, TalkBack, font scaling, contrast, RTL-safe layout and localization are part of acceptance, not later polish.

## 8. Delivery sequence and gates

1. **Foundation documentation** — this contract and the existing UX audit reviewed against Product Lock, Product Experience, Data Model and backup implementation.
2. **Capture integrity** — intake envelope, ordinary Android share review, destination validation, dismissal/recovery, migration and backup compatibility tests.
3. **Navigation and hierarchy** — four destinations and nested Work routes, deep-link/back-stack tests, optional Opportunity disclosure.
4. **Visual system** — Compose tokens, primitives and components; light/dark screenshots and accessibility checks.
5. **Screen rebuild** — Discover, Work, Live and Studio journeys, one end-to-end vertical slice at a time.
6. **Verification** — full JVM/Robolectric tests, Room migration tests, backup round-trip/legacy tests, lint, release build, signed APK, install/update on target Android 14 device and real capture tests.

### Hard acceptance gates

**Gate B — semantics/data**
- No generic capture creates an offer, requirement, organization, opportunity or task without explicit destination confirmation.
- Original content/hash/source/time survive review, edit, backup and restore.
- Every resolved capture points to a valid typed destination.
- Ambiguous identity remains unresolved; no silent entity merge.
- Legacy migrations and backup formats remain readable; restore is atomic.

**Gate A — visual/interaction**
- Four clear primary destinations; no seven-tab capability shelf.
- Generic case detail is not CRM-first.
- Empty/loading/error/permission/recovery states are complete.
- WCAG 2.2 AA contrast, 48dp targets, TalkBack labels, font scaling and responsive layouts verified.
- Screenshots are visually reviewed at phone and expanded widths in light and dark themes.

A passing CI build is necessary but does not prove device acceptance. Do not claim either gate passed until evidence is attached.
