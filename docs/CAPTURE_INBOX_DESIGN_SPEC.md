# Trader — Capture and Work experience specification

**Status:** approved implementation contract for the next product increments  
**Date:** 2026-12-04  
**Baseline:** PR #29, branch product/universal-capture-redesign  
**Scope of this increment:** explicit capture classification discriminator, Room migration and encrypted-backup compatibility. This document defines the user experience that follows; it does not claim the inbox UI is already implemented.

## 1. Goals, user jobs and entity model

### User goal

Bring any useful piece of context into Trader without having to know its business meaning first. Preserve the original material and its provenance. Later decide whether it is research, a problem, an organization, a person, buyer demand, supplier capability, a supplier offer, a product, a job, a service need, a communication or a task.

Primary jobs:
1. Capture from Android share, Trader browser, public discovery or a deliberate manual note.
2. Find the original item and understand where it came from.
3. Review what is known, inferred and still unknown.
4. Confirm a specific type before creating or linking a domain record.
5. Find the resulting record in its natural workspace without losing the source.

### Entity contract

A Capture is a durable source/intake record, not a CRM lead and not a domain record. It is not a catch-all entity: its discriminator explicitly says UNCLASSIFIED until the operator or a future reviewed classifier has enough evidence to suggest or confirm a type. No downstream business entity is created by capture.

| Entity type | Required identity / meaning | Core fields and constraints | Relationships |
|---|---|---|---|
| Capture | One intake event and its preserved source material | ID; capture method; title (1–180 chars); original content (1–20,000 chars); canonical source URI (optional HTTP(S), no user-info/query/fragment); source label; capture time; content hash; dedupe key; triage status; classification state; suggested/confirmed type; confidence/reason; promotion link; review/update times | Can be explicitly promoted/linked to one domain record. It does not own or replace that record. |
| ProblemCase | User-owned problem, question, objective or situation | ID; title; description/context; desired outcome; constraints; category; lifecycle status; input kind; original content; optional source URI; timestamps; archive state | May connect to evidence, plans, tasks, workflow and optional opportunity profile. |
| EvidenceRecord | A source-linked item attached to a ProblemCase | ID; problem ID; title; content; optional source URI; source kind; captured time; verification state | Belongs to a ProblemCase. Verification is a user review decision, not an external truth guarantee. |
| Organization | A real company or institution | ID; canonical name; optional website/domain, country, city, industry, notes; timestamps | Has source snapshots, claims, people, requirements, offers, products and activity. Buyer/supplier/employer/service-provider are roles, not duplicate organization types. |
| Person | A person connected to an organization | ID; organization ID; name; role; public contact routes; source/provenance; identity-resolution and contact-permission state | Belongs to an organization; aliases and identity decisions remain separately auditable. |
| BuyerRequirement | A need expressed by a buyer/procurement source | ID; buyer organization; requested product/application; specification/material/grade/dimensions/tolerances; standards; quantity/unit; target price/currency only when stated; destination; due date; source/evidence; status | Has line items and evidence; compared against supplier offer line items. |
| SupplierOffer | A supplier's stated ability or willingness to supply | ID; supplier organization; product/service; specification/material; stated quantity/capacity and timestamp; MOQ; price/currency and validity; lead time; origin; terms; source/evidence; status | Has line items and supplier-side evidence; may be compared against buyer requirements. |
| Product / SKU | A product identity, not proof of stock or availability | ID; owning organization; name; optional SKU/model; description; specification/material/unit; source evidence; status | May be referenced by requirements and offers, but is not either one. |
| OpportunityRecord | An explicitly tracked opportunity | ID; linked ProblemCase; lane; organization/need/role labels; user-authored fit notes; stage; next action; optional follow-up date | One optional profile per ProblemCase in the current mobile model. |
| JobOpening | A real employer vacancy | Employer; role; location/work model; published compensation if present; requirements; deadline; source; last checked | Links to employer organization and evidence; not a supplier offer. |
| ServiceNeed | A specific organization problem that may match a service capability | Organization; observed problem; source/evidence; capability link; qualification state | Links to organization, evidence and a justified service opportunity. |
| Communication | A message, call note or handoff | Participants; channel; direction; exact content or secure reference; timestamps; approval/handoff/send/receipt state; source and legal basis | Links to people/organizations and relevant work records. Draft, approved, handed-off and confirmed-sent are distinct states. |
| Task | An intentional human/system action | Title/action; owner; due date; priority; status; source event | Links to the relevant case, goal, organization, requirement, offer, match, communication or deal. |
| Match / Quote / Deal | Separate commercial decision/transaction records | Match stores supported/contradicted/unknown constraints and evidence; Quote preserves exact terms, line items and currency; Deal records authorized commercial progression and outcomes | Match connects one buyer requirement to one supplier offer. Quote and Deal are never inferred from a captured page. |

### Capture classification state machine

The persisted discriminator is independent from triage status:

- UNCLASSIFIED: no type is asserted. suggestedType, confirmedType and promotion link are null.
- SUGGESTED: a candidate type, reason and confidence are available. Nothing is promoted.
- CONFIRMED: the operator has selected a member of the explicit type registry.
- PROMOTED: a confirmed type has an explicit destination entity type and ID.

Allowed types: RESEARCH, PROBLEM_OR_GOAL, ORGANIZATION, PERSON, BUYER_REQUIREMENT, SUPPLIER_CAPABILITY, SUPPLIER_OFFER, PRODUCT, JOB_OR_ROLE, SERVICE_NEED, COMMUNICATION, TASK_OR_FOLLOW_UP.

There is no OTHER, LEAD, OFFER or generic commercial fallback. A supplier offer requires supplier-side evidence. Buyer demand is a different entity. A product mention is not an offer. A company mention is not an organization identity. A vacancy is not a supplier record. Ambiguity stays UNCLASSIFIED.

Triage is a separate lifecycle: UNREVIEWED, REVIEWED, DISMISSED. A user can review and deliberately keep an item unclassified. Dismissal does not erase the raw capture.

### Validation and provenance

- Validate method, bounds, timestamps, HTTP(S) URL shape and credential-bearing URLs before insert.
- Canonicalize source URI by removing query and fragment; never persist access tokens embedded in a shared URL.
- Hash original content and use a deterministic source/title/content dedupe key. A duplicate returns the existing record without silently overwriting its original provenance.
- Preserve original text and language; normalized values are additional fields, never replacements.
- AI may suggest candidate fields only with source excerpts, reason and bounded confidence. Deterministic code validates schema and state transitions.
- Only explicit operator confirmation can confirm a type or promote a capture.
- Source statements, deterministic normalization, AI suggestions, human-confirmed facts and verification remain distinct.
- Encrypted backup round-trips the complete capture and classification state. Older v14/schema-18 captures decode as explicitly UNCLASSIFIED.

## 2. Design tokens

The current repository already contains an app-level token layer in TraderDesignTokens.kt, light/dark resource palettes and a shared TraderTheme. New screens must consume those tokens; no component-local hex values or one-off dimensions.

### Semantic color roles

| Role | Light resource | Dark resource |
|---|---|---|
| Surface / background | trader_surface / trader_background | trader_surface / trader_background |
| Raised surface | trader_surface_raised | trader_surface_raised |
| Primary / accent | trader_primary | trader_primary |
| Secondary | trader_secondary | trader_secondary |
| Border / outline | trader_border, trader_outline | trader_border, trader_outline |
| Primary text | trader_text_primary | trader_text_primary |
| Secondary text | trader_text_secondary | trader_text_secondary |
| Disabled text | trader_text_disabled | trader_text_disabled |
| Success / warning / danger / info | trader_success, trader_warning, trader_danger, trader_info | Same semantic resource names in values-night |

### Geometry, type and motion

| Token family | Existing values / rule |
|---|---|
| Spacing | 4, 8, 12, 16, 24, 32, 40, 48 dp; compact row 52 dp; comfortable row 64 dp |
| Radius | 8, 12, 16, 24, 28 dp |
| Elevation | 0, 1, 3, 6 dp |
| Typography | Shared Sans Serif; 12 / 14 / 16 / 20 / 28 sp with defined line heights and weights in TraderTypography |
| Motion | 120 ms pressed; 180 ms control; 240 ms content; 320 ms navigation; shared enter/exit/standard easing |
| Layers | base 0; sticky chrome 10; menu 20; scrim 30; modal 40; system overlay 50 |
| Breakpoints | compact max 600 dp; medium max 840 dp; reading width 680 dp; content max 960 dp |
| Gutters | 16 / 24 / 32 dp for compact / medium / expanded |

Density modes are COMFORTABLE and COMPACT. Default to comfortable; expose compact only where repeated rows or data tables demonstrably benefit.

## 3. Component inventory

| Component | Purpose | Required states |
|---|---|---|
| Primary action | One dominant action per view | default, pressed, focused, disabled, loading |
| Secondary action | Non-dominant navigation/action | default, pressed, focused, disabled |
| Search field | Search capture titles, source and content | empty, focused, query, clear, no results |
| Capture card | Show source, title, time, type-state and excerpt | collapsed, expanded, selected, dismissed |
| State chip | Communicate UNCLASSIFIED, SUGGESTED, CONFIRMED, PROMOTED and triage | default, selected, disabled |
| Review sheet | Inspect original material and provenance | viewing, editing, validating, saving, saved, error |
| Type selector | Select one explicit entity type | unselected, selected, invalid, disabled |
| Provenance row | Show source, capture time, source timestamp and method | complete, partial, source unavailable |
| Empty state | Explain what belongs here and the next action | first run, filtered empty |
| Banner / toast | Explain persistent or transient outcomes | info, success, warning, error |
| Skeleton | Preserve layout while records load | loading |
| Confirmation dialog | Confirm destructive or externally consequential action | open, confirming, cancelled, error |

Interactive targets are at least 48 dp. Compose Material components supply baseline semantics; custom interactive surfaces must provide a content description, focus behavior and state announcement where needed.

## 4. Screen-by-screen information architecture

### Work → Needs review (first capture surface)

**Goal:** answer “What did I capture, and what needs my attention?”

- Entry: Work workspace or global Capture action.
- Hierarchy: page title and review count → search/filter → capture cards → one primary Capture action.
- Card: title, source/method, captured time, UNCLASSIFIED state, short original excerpt.
- Tap: open full review detail; original source and raw content remain visible.
- Empty: “Nothing waiting for review” with a concise explanation of supported capture entry points.
- Loading: card skeletons with stable dimensions.
- Error: persistent local-data error with retry; never replace the queue with a misleading empty state.
- Offline: all saved captures remain readable; online source-opening is clearly unavailable.
- Success: saved capture appears in the queue and the count updates.
- Recovery: draft content remains if validation or persistence fails.

### Capture review

**Goal:** decide what the source is without losing what it originally said.

- Entry: select a capture card.
- Hierarchy: source identity/time → original content → known/inferred/unknown fields → duplicate/related record hints → classification action.
- Initial state: UNCLASSIFIED; no preselected entity type.
- Suggested state: candidate type with reason, confidence and supporting excerpt; accept, correct or keep unclassified.
- Confirmed state: explicit destination preview before promotion.
- Error: field-level validation with a fix hint; preserve edits.
- Success: append review history and show the linked destination.
- Recovery: promotion failure leaves the capture and its confirmed type intact; retry is safe and idempotent.

### Work → Existing records

**Goal:** manage records after a deliberate promotion.

- Views: Problem cases; Organizations and people; Buyer requirements; Supplier offers; Products; Jobs and service needs; Tasks and follow-ups.
- Each view filters the same normalized records; no duplicate record is created for a different tab.
- Buyer requirements and supplier offers remain separate views and schemas.
- Existing records remain accessible during the migration.

### Discover

**Goal:** find new public signals from approved sources.

- Entry: Discover workspace.
- States: no strategies, ready, running, partial, failed, cancelled, results empty, results available, source disabled.
- Save action: creates a neutral Capture, not a ProblemCase, Organization, BuyerRequirement or SupplierOffer.
- “Create company dossier” remains a separate explicit promotion path and must show the exact organization destination.

### Live

**Goal:** understand ongoing or interrupted work.

- States: idle, running, waiting for approval, paused, cancelled, failed, uncertain side effect, completed with evidence.
- Every action has visible scope, origin, progress, stop/takeover and observable postcondition.

### Studio

**Goal:** produce editable outputs from connected records.

- States: no source material, draft, validating, ready for review, export/handoff, failure.
- Every output keeps a source manifest and distinguishes generated text from verified facts.

## 5. Implementation order

1. **Schema contract:** explicit classification state in Room and encrypted backup. Completed by the code changes in this increment.
2. **Capture intake:** route manual notes, Android shares, Memo browser shares, Trader browser and Discover saves into the neutral capture repository. Do not silently create domain records.
3. **Needs-review UI:** build the capture queue and review surface using the token system above.
4. **Classification and promotion:** explicit type selection, field validation, source excerpts, duplicate review and reversible destination links.
5. **Workspace shell:** Discover / Work / Live / Studio with contextual secondary views; preserve existing ProblemCase, company and sourcing records.
6. **Screen redesign:** remove long CRUD dashboards only after replacement flows pass the same behavior and regression tests.

## 6. Self-audit and acceptance gates

### Gate A — visual and interaction quality

- Shared light/dark tokens are already present and are mandatory for all new UI.
- The intended capture surface has one focal action, readable source hierarchy and progressive disclosure.
- Compact and expanded layouts must be checked at 320, 768, 1024, 1440 and 1920 px-equivalent widths.
- TalkBack, keyboard/focus order, dynamic type and 48 dp touch targets are required.
- Loading, empty, error, offline, success and recovery states are specified above.
- **Not yet passed:** the redesigned capture screens are not implemented or device-reviewed in this increment.

### Gate B — semantic and data integrity

- Capture has a distinct persisted classificationState; it cannot silently become an offer.
- The allowed type registry has no OTHER fallback.
- BuyerRequirement, SupplierOffer, Product, Organization, ProblemCase and JobOpening remain distinct entities.
- Capture content, source, hashes, dedupe key and review/promotion state are preserved in encrypted backup.
- Room migration 18→19 defaults pre-existing captures to UNCLASSIFIED.
- **Not yet passed:** all intake entry points are not yet routed to the neutral repository; promotion/review workflows are not implemented in this increment.

### Self-critique

- **What looks 2004 here?** The existing seven-destination shell and long multi-purpose screens still do. This increment does not claim to fix them.
- **What data is being coerced?** The new capture schema does not coerce it. Existing browser/discovery/share entry points still need to be rerouted before the data-integrity gate can pass end-to-end.
- **What state is missing?** Review and promotion transitions are specified but not yet implemented. A visible UI must not imply they are available before they exist.

## 7. Research → findings → decision → rationale

- Android navigation guidance recommends three to five equal-level navigation destinations on compact devices; the current seven-tab shell is above that range. Decision: Discover / Work / Live / Studio, with secondary views inside Work. Source: https://developer.android.com/design/ui/mobile/guides/layout-and-content/layout-and-nav-patterns.
- Android Compose accessibility guidance requires at least 48 dp touch targets. Decision: use Material components where possible and test custom surfaces. Source: https://developer.android.com/codelabs/jetpack-compose-accessibility.
- Room migration test guidance recommends validating the migrated schema and preservation of existing rows. Decision: migration 18→19 gets an explicit migration test, and encrypted backup remains versioned/backward-readable. Source: https://developer.android.com/reference/androidx/room/testing/MigrationTestHelper.
- No dependency is added or upgraded in this increment. Dependency CVE review is therefore unchanged; the existing CI dependency/security gate remains the evidence source for the touched code.
