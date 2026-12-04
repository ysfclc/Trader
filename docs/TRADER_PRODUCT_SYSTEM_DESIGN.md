# Trader — product system design
**Revision:** 2026-12-04  
**Status:** design contract for the next implementation increments  
**Principle:** capture preserves; classification describes; promotion creates a domain record.

## 1. Goals, users and primary jobs

Trader is a personal industrial research and sourcing workspace. It must help an operator:

1. Find relevant companies, people, products, requirements and supplier capabilities.
2. Capture material from notes, Android shares, browser pages and discovery without losing its source.
3. Understand what the material actually represents, including uncertainty.
4. Connect confirmed facts to the correct company/person/requirement/offer/product record.
5. Compare buyer demand with supplier capability using evidence, not guesses.
6. Continue work across research, active workflows and deliverables without navigating a CRM module maze.

A capture is not automatically a lead, offer, requirement, product or task.

## 2. Canonical capture schema

### 2.1 Capture envelope — stored before any classification

The current CaptureEntity is the neutral envelope. Its fields have these contracts:

| Field | Type | Required | Validation / meaning |
|---|---|---:|---|
| id | UUID string | yes | Stable immutable identity |
| captureMethod | enum string | yes | MANUAL_NOTE, SHARED_TEXT, SHARED_URL, BROWSER_PAGE, MEMO_BROWSER_SHARE, PUBLIC_DISCOVERY; reject unknown values |
| title | string | yes | Trimmed, 1–180 characters |
| content | string | yes | Original captured text, 1–20,000 characters; do not normalize or rewrite |
| sourceUri | nullable URL | no | HTTP(S) only; host required; reject embedded credentials; strip query/fragment secrets |
| sourceLabel | nullable string | no | 0–120 characters |
| capturedAt | epoch milliseconds | yes | Non-negative local capture time |
| sourceTimestamp | nullable epoch milliseconds | no | Non-negative original source time |
| contentHash | SHA-256 hex | yes | Hash of exact stored content |
| dedupeKey | SHA-256 hex | yes | Stable hash of normalized source/method + title + exact content |
| triageStatus | enum | yes | UNREVIEWED, REVIEWED, DISMISSED |
| suggestedType | nullable discriminator | no | Machine suggestion only; never a confirmed type |
| suggestionReason | nullable string | no | Explain the source evidence for the suggestion |
| suggestionConfidence | nullable float | no | Inclusive range 0.0–1.0; absent means unknown |
| confirmedType | nullable discriminator | no | Only set by explicit operator confirmation |
| promotedEntityType | nullable discriminator | no | Set only after successful domain creation/link |
| promotedEntityId | nullable string | no | Must be paired with promotedEntityType |
| reviewedAt | nullable epoch milliseconds | no | Set when an operator reviews/classifies |
| updatedAt | epoch milliseconds | yes | Non-negative; never earlier than capture time |

Unclassified is a state, not an entity type: confirmedType == null and triageStatus == UNREVIEWED. A suggestion does not change this. There is no OTHER, MISC, generic lead or generic offer fallback.

### 2.2 Capture discriminators and domain destinations

A discriminator is a specific semantic assertion, not a convenient storage bucket.

| Discriminator | What it means | Destination / rule |
|---|---|---|
| RESEARCH | Source material worth investigating | Remains a capture or becomes source evidence linked to a confirmed record; never implies a company or opportunity |
| PROBLEM_OR_GOAL | Operator's own desired outcome or constraint | ProblemEntity; keep source text distinct from operator-authored description/outcome |
| ORGANIZATION | A real company or institution | OrganizationEntity; canonical name required; domain/website optional and verified separately |
| PERSON | An identifiable person | OrganizationPersonEntity; requires a confirmed organization relationship; do not infer identity from a name alone |
| BUYER_REQUIREMENT | A buyer-side request or need | BuyerRequirementEntity plus one or more BuyerRequirementLineItemEntity; requires a buyer organization and source evidence |
| SUPPLIER_CAPABILITY | A supplier's demonstrated or claimed process/equipment/material capability | Separate SupplierCapabilityEntity; requires a supplier organization; evidence-backed capability claims remain unverified until reviewed |
| SUPPLIER_OFFER | A supplier's explicit willingness to supply a specified item under commercial terms | SupplierOfferEntity plus one or more SupplierOfferLineItemEntity; requires a supplier organization and source evidence; price/quantity/lead time are optional and never inferred |
| PRODUCT | A product master/catalogue identity | ProductEntity; requires owning organization and product name; stock, availability, price and buyer fit are not implied |
| JOB_OR_ROLE | A hiring vacancy or role | Separate JobPostingEntity schema required before promotion; never map to supplier offer or buyer requirement |
| SERVICE_NEED | An organization's need for a service | Separate ServiceNeedEntity schema required before promotion; never map to a generic opportunity |
| COMMUNICATION | A message, email or conversation artifact | Separate CommunicationEntity schema required before promotion; preserve participants, channel and timestamps |
| TASK_OR_FOLLOW_UP | An intentional action with an owner | Separate TaskEntity schema required before promotion; do not infer task completion |

Schema gap: the current Room model has no dedicated JobPosting, ServiceNeed, Communication or Task entity. Their capture discriminators may be confirmed and retained as captures, but promotion must be disabled until their dedicated schemas, repositories, relationships, backup support and tests exist. Do not silently route them into ProblemEntity.

### 2.3 Existing domain record contracts

The following are grounded in the existing Kotlin data classes/repositories:

- Organization: id, canonicalName required; websiteUrl, domain, country, city, industry, notes optional; createdAt, updatedAt required. OrganizationSourceEntity stores organizationId, sourceKind, title, url, excerpt, capturedAt. Claims link to both organization and source.
- Person: id, organizationId, fullName required; role, email, phone, profileUrl, notes optional; timestamps required. Person must belong to a confirmed organization.
- Buyer requirement: id, organizationId, title, status, timestamps required; description, destination country/city, required-by text, currency, budget in minor units and notes optional. Each line item has productName required and optional specification, quantity, unit and target price in minor units.
- Supplier offer: id, organizationId, title, status, timestamps required; description, currency, origin country/city and notes optional. Each line item has product name required and optional specification, material, available quantity/unit, MOQ, unit price in minor units/currency and lead time days.
- Supplier capability (proposed, not yet implemented): id, organizationId and capabilityName required; process, material set, equipment description, specification text, tolerance text, capacity description, location, limitations and notes optional; status and timestamps required. Evidence is linked through a dedicated capability-evidence relation. This is not a supplier offer and contains no implied price, available stock or commitment.
- Product: id, organizationId, name, status, timestamps required; SKU code/key, description, specification, material and unit optional. Product is distinct from a supplier offer and buyer requirement line item.
- Opportunity profile: id and problemId required with a one-to-one relationship to ProblemEntity; lane, organization label, opportunity name, contact name/route, fit notes, stage, next action, timestamps required; follow-up time optional. It is an explicitly user-created tracking profile, not a capture type, company identity, buyer requirement or supplier offer.
- Problem/goal: id, title, category, status, input kind, original content and timestamps required; description, desired outcome, constraints, source URI, outcome note and archived timestamp optional.
- Evidence/source: must retain source URL, exact excerpt/content, source kind and capture time; verification is an explicit separate decision. A captured claim is not automatically verified.

Field-level validators must live in repositories/domain rules, not only in Compose form validation. Monetary values use integer minor units plus ISO currency; dates retain source text if parsing is uncertain; phone numbers and URLs are normalized without discarding the original evidence.

### 2.4 Proposed schemas for currently unsupported entity types

These are product contracts, not claims that the tables already exist. Promotion remains disabled until each table, DAO, repository, migration, backup codec, validation and tests ship together.

| Entity | Required fields | Optional fields / validation | Relationships |
|---|---|---|---|
| SupplierCapabilityEntity | id: UUID; organizationId: FK; capabilityName: String; status: enum; createdAt/updatedAt: epoch ms | process, capabilityCategory, materials, equipmentDescription, specificationText, toleranceText, capacityDescription, locationText, limitations, notes: nullable strings; status DRAFT/REVIEWED/ACTIVE/ARCHIVED | belongs to one supplier Organization; CapabilityEvidence links it to OrganizationSource records; reviewed/active capability requires at least one source |
| JobPostingEntity | id: UUID; organizationId: FK; title: String; status: enum; createdAt/updatedAt: epoch ms | description, employmentType, locationText, remotePolicy, compensationMinMinorUnits, compensationMaxMinorUnits, currency, publishedAt, closesAt: nullable; currency ISO-4217; amounts non-negative and min ≤ max; status DRAFT/OPEN/CLOSED/ARCHIVED | belongs to one employer Organization; source evidence relation; never becomes a supplier offer |
| ServiceNeedEntity | id: UUID; organizationId: FK; title: String; status: enum; createdAt/updatedAt: epoch ms | description, category, scopeText, locationText, requiredByText, budgetMinorUnits, currency, notes: nullable; amount non-negative; currency ISO-4217; status DRAFT/OPEN/ON_HOLD/CLOSED | belongs to one requesting Organization; source evidence relation; distinct from operator ProblemEntity |
| CommunicationEntity | id: UUID; channel: enum; direction: enum; happenedAt: epoch ms; createdAt/updatedAt: epoch ms | subject, body, externalReference: nullable; direction INBOUND/OUTBOUND/INTERNAL; channel EMAIL/PHONE/MEETING/CHAT/LETTER/NOTE | participants are normalized CommunicationParticipant rows; optional Organization/Person links; originating Capture retained; never send automatically |
| TaskEntity | id: UUID; title: String; status: enum; createdAt/updatedAt: epoch ms | description, dueAt, completedAt, priority: nullable; status OPEN/IN_PROGRESS/WAITING/DONE/CANCELLED; due/completed times epoch ms | owner is a local user/profile; optional relatedEntityType + relatedEntityId must be paired; source capture retained |

These schemas intentionally do not use a generic “other” type. New entity categories require an explicit discriminator, their own validation contract and a migration/repository/test slice before promotion becomes available.

### 2.5 Supporting record contracts

- OrganizationSource is a source snapshot attached to exactly one Organization; source URL, title, excerpt, kind and capture time are required.
- OrganizationClaim belongs to one Organization and one OrganizationSource; field, statement and review state are required. Claim review states remain explicit and source-backed.
- BuyerRequirementLineItem belongs to one BuyerRequirement; product name is required; specification, quantity, unit and target unit price are optional.
- SupplierOfferLineItem belongs to one SupplierOffer; product name is required; specification, material, available quantity/unit, MOQ, unit price/currency and lead time are optional.
- ProductEvidence links one Product to one OrganizationSource; it does not assert stock, price or buyer fit.
- SourcingReview links one BuyerRequirement to one SupplierOffer; status and rationale are review data, not proof of equivalence.
- OpportunityEntity is an optional one-to-one profile on ProblemEntity, explicitly created by the operator. It is not a capture type or canonical company record.

### 2.4 Relationships and invariants

- Capture has no foreign key to a domain record: it must survive rejected suggestions and deleted/merged targets.
- Capture promotion is a separate transaction: validate the target schema, create/link the domain record, attach provenance, then mark the capture promoted.
- promotedEntityType and promotedEntityId are either both null or both present.
- A supplier offer belongs to one supplier organization; its evidence sources must belong to that same organization.
- A buyer requirement belongs to one buyer organization; its evidence sources must belong to that same organization.
- Sourcing review joins one buyer requirement and one supplier offer. It does not create either record and does not prove equivalence.
- A product belongs to one organization. Linking a product to a requirement or offer does not imply availability, price or technical equivalence.
- Identity merges, claim verification and promotion are auditable decisions. No silent overwrite.

## 3. Design tokens

The system is intentionally quiet, editorial and tool-like: warm mineral light surfaces, deep forest-charcoal dark surfaces, restrained acid-lime primary action, muted teal secondary emphasis. Avoid dense dashboard grids, glossy gradients, arbitrary card stacks and decoration without information value.

### Color roles

| Role | Light | Dark | Use |
|---|---|---|---|
| Surface | #F6F7F2 | #101713 | App canvas |
| Surface raised | #FFFFFF | #1D2721 | Dialogs, sheets, focused panels |
| Border | #D0D8CE | #3E4A41 | Dividers, outlines |
| Text primary | #17201B | #E8EFE9 | Main content |
| Text secondary | #46524A | #B6C2B8 | Supporting content |
| Text disabled | #68736A | #87938A | Disabled content |
| Accent | #45651E | #C4EF78 | Primary action, selected state |
| Success | #237A4B | #8FD5A8 | Confirmed/success |
| Warning | #8A5A00 | #F4C36D | Uncertain/attention |
| Danger | #BA1A1A | #FFB4AB | Destructive/error |
| Info | #245F9A | #A6C8F0 | Neutral information |

All component colors resolve through semantic theme roles. Components must not define raw color literals.

### Typography — five sizes, three weights

| Token | Size / line height | Weight | Use |
|---|---:|---|---|
| display / headline | 28 / 36 sp | Semibold | One page-level statement only |
| title | 20 / 28 sp | Semibold | Section and record title |
| body-emphasis | 16 / 24 sp | Medium | Important row/detail |
| body | 14 / 20 sp | Regular | Default reading |
| label | 12 / 16 sp | Medium | Metadata, helper, chips |

Use system sans-serif; do not shrink body copy to fit. Support font scaling.

### Spacing and layout

Base unit 4 dp. Scale: 4, 8, 12, 16, 24, 32, 40, 48 dp. Comfortable density is default; compact density changes list row/panel spacing, never touch target size. Content max width 960 dp; comfortable reading width 680 dp; compact gutter 16 dp, medium 24 dp, expanded 32 dp.

### Shapes, elevation, motion, z-index, breakpoints

- Radius: 8 / 12 / 16 / 24 / 28 dp; cards default 16 dp; sheets 24 dp.
- Elevation: 0 / 1 / 3 / 6 dp; prefer tonal surface hierarchy over shadows.
- Motion: 120 ms pressed/focus; 180 ms control state; 240 ms content transition; 320 ms navigation transition. Enter ease-out, exit ease-in. Respect system animator/reduced-motion setting.
- Layer order: base 0, sticky chrome 10, menus 20, scrim 30, modal 40, critical system overlay 50.
- Width classes: compact <600 dp, medium 600–839 dp, expanded ≥840 dp; wide content max 960 dp, ultra-wide centered.
- No horizontal scrolling for core tasks; adapt compact bottom navigation to rail on larger windows.

## 4. Component inventory and state contract

The first reusable library is intentionally small. Do not build every possible component before a real flow needs it.

| Component | Purpose | Required states |
|---|---|---|
| PrimaryActionButton | One dominant action per view | idle, pressed, focused, disabled, loading, success/error feedback |
| SecondaryActionButton | Safe secondary action | idle, pressed, focused, disabled |
| TextField | Labeled user input | empty, filled, focused, invalid, disabled, read-only |
| SearchField | Search/filter current collection | idle, query, clear, no results, error |
| TypePicker | Choose exact capture discriminator | unselected, selected, needs disambiguation, disabled |
| StatusChip | Communicate persisted state | neutral, info, success, warning, danger |
| SourceCard | Show source and excerpt | loading skeleton, ready, stale, unavailable, error |
| CaptureRow | Show captured material in triage | unreviewed, suggested, confirmed, promoted, dismissed |
| EvidencePanel | Show claims and provenance | unverified, verified, disputed, missing source |
| EmptyState | Explain why a view is empty and next action | first-run, filtered-empty, permission-required |
| ErrorBanner | Persistent/recoverable problem | retryable, blocking, offline |
| ConfirmSheet | Confirm promotion or destructive action | preview, submitting, success, error |
| Toast | Transient completion | success, warning, error |
| SkeletonRow | Stable loading layout | loading only |
| AdaptiveNavigation | Four primary workspaces | compact bottom bar, medium rail, expanded rail |

Every interactive target is at least 48 dp. Focus order follows visual order. Dynamic result changes announce through Compose accessibility semantics. Errors remain attached to their field/action. Destructive operations include impact and recovery path.

## 5. Information architecture and flows

### Primary navigation

Four workspaces only:

- Discover: search strategies, source health, run history, candidate signals.
- Work: review queue and connected records (organizations, people, buyer requirements, supplier offers, products, problems, follow-ups).
- Live: browser session, active runs, approvals, checkpoints, interruptions and takeover.
- Studio: research briefs, company dossiers, comparisons and exports.

Capture is a persistent primary action, not a fifth workspace. Sourcing and Pipeline become filtered views inside Work. Browser and AI are contextual tools in Live/Discover/Work. Activity becomes record history and run timeline, not a destination.

### Screen contracts

| Screen | User goal / entry | Loading | Empty | Error/offline | Success/recovery |
|---|---|---|---|---|---|
| Work home | Resume work; app launch | Stable skeleton rows | First-run guide with one capture CTA | Offline banner; local records remain usable | Open item; restore last filter |
| Capture sheet | Preserve note/text/URL/share | Saving indicator on submit | Prompt with supported capture methods | Validation inline; retry preserves input | Saved confirmation; opens triage or returns |
| Capture review | Decide what source represents | Source skeleton | No capture message with return path | Source unavailable but original text retained | Confirm type, link existing, promote, dismiss, undo/reopen |
| Type disambiguation | Resolve uncertain classification | No blocking network required | Not applicable | Explain why insufficient evidence | Choose exact type or keep unclassified |
| Organization detail | Review one company's identity and claims | Header/claim skeleton | Add first source prompt | Partial dossier with retry | Source attached; claims remain reviewable |
| Requirement detail | Capture buyer demand accurately | Item/source skeleton | Add requirement item prompt | Preserve draft and field values | Requirement saved; source linked |
| Supplier offer detail | Capture supplier capability accurately | Item/source skeleton | Add first offer item prompt | Preserve draft; no availability implied | Offer saved; evidence linked |
| Discover | Find new signals | Strategy/result skeleton | Explain no sources/results and setup | Per-source error; retry failed source | Save as neutral capture |
| Live | Monitor active work | Session/run skeleton | No active run, show recent | Interrupted state with resume/retry/takeover | Checkpoint persisted |
| Studio | Produce/review deliverables | Document skeleton | Choose a source-backed deliverable | Export failure with original retained | Saved/exported artifact with provenance |

### Capture review sequence

1. Show exact captured title, content excerpt and source.
2. Distinguish source facts, extracted candidates and AI suggestions.
3. Show duplicate/existing links before creating anything.
4. Ask what it is only when it cannot be reliably determined.
5. Allow Keep unclassified without penalty.
6. Show the exact destination and required fields before promotion.
7. Commit domain creation + evidence link + capture promotion atomically.
8. Offer undo/reopen where reversible; never overwrite existing claims silently.

## 6. Implementation order and acceptance

1. Design/token foundation: this contract plus semantic light/dark tokens, typography, spacing, shape, motion, z-index and breakpoints. No screen redesign in this increment.
2. Semantic schema hardening: remove OTHER; type allowlists; explicit unclassified state; capture repository lifecycle, suggestion provenance, confirmation, promotion validation and audit events. Define separate JobPosting/ServiceNeed/Communication/Task schemas before enabling their promotion.
3. Component primitives: build and preview reusable components from tokens; test all states and accessibility.
4. Capture flow: integrate all entry points into one queue and explicit review.
5. Workspace shell: migrate to Discover / Work / Live / Studio with state/deep-link preservation.
6. Task-first screen rebuild: redesign one workspace at a time; remove old entry points only after parity and regression tests.
7. Device validation: 320, 360, 600, 840, 1024, 1440, 1920 dp; light/dark; font scale; TalkBack; offline; process death; Android share; Redmi Note 12 Pro 5G.

## 7. Implementation increment and self-audit

### Implemented in this branch

- Neutral CaptureEntity, DAO, Room 17→18 migration and encrypted backup schema 14 were added in the preceding persistence increment.
- CaptureRepository stores original content, provenance, source-safe URL, hashes and deduplicated neutral records. A capture starts UNREVIEWED with no suggested or confirmed type and creates no commercial domain records.
- Removed OTHER from CaptureType.ALL and split the former combined supplier-capability-or-offer discriminator into SUPPLIER_CAPABILITY and SUPPLIER_OFFER. Added a registry test that asserts the exact supported discriminator set and absence of catch-all classification.
- Added a token foundation in TraderDesignTokens.kt: 4dp spacing scale, density modes, radii, elevation, motion curves/durations, z-order and width breakpoints.
- Added semantic light/dark Android color resources and connected TraderTheme to Material 3 color schemes, five typography sizes and the shared shape scale. Checked key foreground/background pairs mathematically; the light disabled-text token was darkened to #68736A (4.59:1 on the app canvas).
- Replaced native system-bar hex literals with semantic resources and added night-qualified system-bar styles.
- Documented capture schema, type destinations, field requirements, relationship invariants, component states, workspace IA and per-screen states in this file.

### Remaining gaps — both gates remain closed

- CaptureRepository still does not expose a complete suggestion → operator confirmation → typed promotion lifecycle, audit trail or reversible linking.
- The capture envelope's type allowlist exists, but type-specific schemas for JobPosting, ServiceNeed, Communication and Task are not implemented. Their promotion remains disabled by product contract.
- The current screens still contain raw color values and ad-hoc spacing/layout. The new tokens are not yet migrated through the full component tree.
- The four-workspace shell, capture queue, review screen and reusable component library are not implemented.
- No visual snapshots, accessibility instrumentation, TalkBack audit, light/dark device review or target-device acceptance has been run.
- Build/test verification for the current branch head is pending; a previous CI attempt exposed a missing MIGRATION_17_18 registration in one legacy-upgrade test, which has been corrected in the latest commit but is not yet verified.
- No new APK is authorized by this design increment.

**Gate A — FAIL:** the existing interface has not yet been rebuilt or device-reviewed.  
**Gate B — PARTIAL / NOT PASSED:** neutral storage and catch-all removal are implemented; end-to-end typed promotion and full provenance lifecycle remain incomplete.  
This is a foundation increment, not a finished product or release candidate.
