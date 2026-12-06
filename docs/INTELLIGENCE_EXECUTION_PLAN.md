# Trader Intelligence Execution Plan

_Status: architecture plan only. Implementation is gated on the final capture/profile data merge, migration matrix, and encrypted backup/restore verification._

## Product contract

Trader intelligence is not a chat screen and not a collection of hardcoded demo workflows. A person describes an outcome in their own words. Trader understands the intent and constraints, gathers relevant local and source-backed context, proposes a plan, asks for permission at the correct boundaries, executes only registered capabilities, verifies the result, and retains an auditable outcome.

The loop is:

`Understand → Ground → Plan → Validate → Approve → Execute → Verify → Learn`

Trade, sourcing, services, careers, personal problem-solving, and future workflows are specialist contexts, not product boundaries.

## Existing foundations to reuse

- Typed capability registry and action contracts.
- Workflow state, approval, cancellation, retry, and interrupted-work recovery rules.
- Discovery coordinator, source-run history, saved evidence, and browser handoff.
- Company/person evidence context packets with same-owner checks, supported-only facts, grounded excerpts, provenance, bounded rendering, and explicit Sharesheet handoff.
- Deterministic fit assessment and append-only reviewer decisions.
- Local model catalogue, source metadata validation, immutable candidate downloads, size/hash verification, and explicit model selection.

These are foundations, not proof of a complete autonomous planner or executor.

## Missing contracts

### 1. Intent and constraints

Introduce a typed `UserIntent` that preserves the user's original request and separates:
- desired outcome and success conditions;
- constraints, preferences, budget, deadline, geography, and exclusions;
- urgency and reversibility;
- available input files, captures, and explicit user-provided context;
- unresolved assumptions and the one clarification that would materially change the plan.

Do not force an intent into a lead, company, or sourcing record. The intent may remain a general problem or task.

### 2. Context assembly

Build a bounded `ContextPacket` from:
- current user request and confirmed constraints;
- relevant local records and prior outcomes;
- source-backed discoveries, company/person facts, and evidence;
- capability descriptions and availability;
- timestamps, freshness, ownership, permissions, and provenance.

Every factual item must retain its source reference and confidence/review state. Unsupported assertions stay explicitly unknown. Context truncation must be deterministic and atomic: never emit a fact without its provenance.

### 3. Plan document

The planner returns structured data, not free-form instructions. Each `PlanStep` declares:
- stable step ID and objective;
- capability ID and version;
- typed inputs and expected outputs;
- dependencies and ordering;
- required context/evidence references;
- risk, reversibility, external side effects, and permission requirements;
- timeout, retry policy, idempotency key, cancellation behavior, and compensation/rollback where available;
- measurable completion criteria and verification method.

The plan also carries assumptions, alternatives, estimated cost/time where known, and a concise explanation of why each step is present. The original user request remains attached.

### 4. Deterministic validation and policy

A model may draft or revise a plan, but it never authorizes execution. A deterministic validator must reject:
- unknown or unavailable capabilities;
- invalid input/output schemas;
- missing required evidence or permissions;
- unbounded loops, fan-out, spend, or execution time;
- duplicate non-idempotent actions;
- unsupported factual claims;
- actions outside the user's stated constraints;
- external side effects without an explicit approval checkpoint.

Risk policy distinguishes read-only, reversible local writes, consequential local writes, and external actions. Approval binds to the exact step, payload, destination, and consequence shown to the user. Any material change invalidates that approval.

### 5. Durable execution

Use a durable Android execution coordinator (WorkManager where appropriate) backed by persisted run/step state. It must support:
- queued, running, waiting-for-approval, paused, succeeded, failed, cancelled, and needs-recovery states;
- idempotent resume after process death or device restart;
- bounded retries and timeout isolation;
- explicit cancellation and uncertainty handling;
- append-only action/event history;
- visible progress, current step, and evidence of each result.

No model response may directly call an Android capability. The executor consumes only a validated, approved plan.

### 6. Verification and learning

A step is not successful because a tool returned without throwing. Verify its declared outcome using a result, state comparison, or source-backed evidence. Persist:
- requested outcome and acceptance criteria;
- approved plan revision;
- executed capability/version and sanitized inputs;
- actual outputs and verification evidence;
- user correction, acceptance, or rejection;
- unresolved work and recovery instructions.

Learning is initially explicit and local: reuse confirmed preferences and outcomes, retain provenance, and allow correction. Do not silently train on private data or turn an unverified model guess into memory.

## Model strategy

- Local-first for classification, extraction, summarization, and plan drafting when the selected local model can meet the task's requirements.
- Deterministic code remains authoritative for validation, permissions, policy, persistence, execution state, and verification.
- Cloud inference is optional, disclosed, and subject to explicit data-sharing controls; no hidden cloud fallback.
- Model catalogue metadata and downloaded model artifacts remain source-verified, immutable, size/hash-checked, and user-selected.
- The model must be replaceable behind a stable typed interface. Product behavior must not depend on one provider's prompt format.

## Delivery sequence

| Milestone | Scope | Exit gate |
|---|---|---|
| M0 — Data continuity | Consolidate captures, company/person facts, sourcing, Room migrations, and backup formats | Both schema-19 histories migrate without data loss; legacy snapshots decode; encrypted export/restore round-trip passes |
| M1 — Intent and context | Typed intent, clarification state, bounded provenance-aware context assembly | Arbitrary user wording produces a validated intent/context packet without hardcoded use-case routing |
| M2 — Planner | Versioned plan/step schemas, planner adapter, deterministic plan validator | Planner produces schema-valid plans; unsupported capabilities and assumptions fail closed |
| M3 — Approval | Risk tiers, exact-payload approval, approval invalidation on plan changes | No consequential action runs without matching approval; read-only actions remain bounded |
| M4 — Executor | Durable step state, idempotency, cancellation, retries, process-death recovery | A multi-step approved plan resumes safely and exposes truthful progress |
| M5 — Verification | Step-level completion criteria, evidence capture, outcome comparison | No step or run is marked successful without its declared verification evidence |
| M6 — Learning | Explicit outcome feedback, local preference reuse, correction and audit | User can inspect, correct, and export learned context; no unsupported fact becomes trusted |

## First implementation slice after M0

Build the vertical contract, not a showcase workflow:
1. Accept an arbitrary natural-language request.
2. Produce a typed intent and identify only material missing constraints.
3. Assemble a provenance-bearing context packet from available local data.
4. Draft a plan using only registered capabilities.
5. Validate the plan deterministically and show assumptions, side effects, and approval boundaries.
6. Execute one approved, bounded step through the durable coordinator.
7. Verify and persist its result; let the user correct the outcome.

The slice is complete only when it works with user-authored tasks that were not embedded in code or prompts as demo scenarios.

## Non-goals and safety boundaries

- No autonomous external outreach, purchases, submissions, or messages without explicit per-action approval.
- No silent cloud inference or data upload.
- No forced conversion of general problems into sales leads.
- No fabricated source, confidence, or completion status.
- No direct model-to-tool execution.
- No automatic merge of conflicting identities or unsupported claims.
- No secrets or browser credentials in ordinary database rows or encrypted workspace exports.
- No intelligence rollout before M0 data migration and restore gates pass.
