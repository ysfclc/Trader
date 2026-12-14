# Trader true rebuild

Date: 14 December 2026. Branch rebuild/trader-local-ai, from main.
Plan approved by Yusuf 2026-12-14 with recommendations.

## Correction

Yusuf asked on 12 December 2026 to rebuild Trader as a mobile app with all
SUZEK learnings and capabilities, local AI and mobile apps as hands and eyes,
frontier browser chat for bigger tasks, small local context by design,
browse/control/search like Zara, Memo research as inspiration, better design
and experience. What was built instead patched SUZEK into old Trader
(feature/suzek-foundation) and layered a local agent runtime on top
(feature/local-agent-runtime). This rebuild does not continue those branches
and does not inherit their navigation, screens or table shapes. They are
reference and component source only.

## Design centre: Zara vs local AI

In SUZEK we have Zara, a frontier agent with big context and memory of Yusuf.
In Trader we will have local AI only: small model, small context, weaker
reasoning, no memory unless Trader gives the right slice. Everything Zara
carries implicitly becomes explicit structure: typed records, small context
manifests with hard budgets, deterministic kernel gates, scoring and copy
gate as code, durable run journal and responsibilities, distilled
observations, designed frontier escalation with exact packet approval,
trust gateway outside the model, read-only proactivity separate from action
routines. Trader is narrower and more structured than SUZEK with Zara, by
design. Never pretend the local model is Zara.

## Memo research applied

Source: Memo research/agentic-environment-synthesis-2026-12-11, read in full
2026-12-14, plus product identity boundaries. Learn, do not copy code.
Trader identity: intermediary/matching business, unstructured signals into
matches and transactions. Not Memo, not generic agent, not CRM.

Adopted: intelligence is not execution and neither owns security policy;
one canonical intent-to-outcome path, one engine/journal/approval ledger;
Model Manager supervision with empirical self tests, residency and serialised
inference; memory separated by purpose; capability registry readiness
fail-closed; independent postcondition verification; credential/egress
gateway; durable responsibilities; read-only proactivity vs routines;
activity grouped by run with steer/approve/pause/takeover/stop, takeover
relinquishes model control first; corruption quarantine; mini-tool sandbox
seam only. Adapted: scoped workspaces, specialist stages not personas,
review model never grants permission, frontier browser chat as permitted
remote class with exact packet approval. Rejected: competitor code copying,
prompt-as-security, raw secrets to model, silent cloud fallback, giant
transcript memory, fake capability labels, unbounded background polling.

## Architecture, four planes

Intelligence: Model Manager contract and catalogue in rebuild/kernel.
Profiles state runtime location, quantization, memory, latency class,
context, structured-output/tool reliability, readiness, resource pressure.
Routing by capability/resource. Per-stage model recording. Serialised
inference gate. No silent cloud fallback.

Orchestration: deterministic kernel in rebuild/kernel. Typed taxonomy,
matcher scoring with breakdown and confidence separate, first-source bonus,
personal-category consent fail-closed, silent anonymity gate, copy gate,
exact approval envelope with hash and change-resets-approval, outreach
timing only for direct person contact Mon-Fri 09:00-17:00 recipient local
with send-now/schedule/exception, duplicate guard, needs-you queue law,
context compiler, run lease recovery, postcondition verifier.

Execution: adapters fail closed in CapabilityRegistry. Real now: graph read,
durable run creation, export rows, browser view. Blocked with reason:
local model inference (no verified model file yet), web search (milestone 2),
app control (sideload build has no accessibility declaration by design;
operator build by ADB at milestone 5), external send (outbound pause until
Yusuf lifts it, exact approval also required).

Trust: approvals bound to exact payload, anonymity never explained, copy
gate, timing gate, duplicate guard, capability blockers shown in app.
Credentials never enter model context; no credential broker yet, so no
capability needing one is registered ready.

## Data

New Room database trader_rebuild.db, version 1. Entities: Entity, Looking,
Offering, Claim (stated/inferred/unknown with provenance), Evidence, Match,
Conversation, Deal, Run, Approval, Responsibility. Old trader.db is left
completely untouched by milestone 0; rebuild shell never opens it. Import with review report landed milestone 1, see below. Trader local first, explicit
versioned import/export, no silent two-way sync. No fake records seeded.
Nedim plastic is first proof workflow: typed template (polymer, form,
quantity, location, price basis, photo/video of actual stock required)
shown as template, not data.

## Shell

Five places only: Today, Matches, Work, Inbox, More. EN/PL/TR shell strings
in resources. Today: needs-you only, goal box creating a durable run record
(waiting honestly, no fake execution), running, money moves, blocked with
reasons. Matches/Work/Inbox wired to real repositories with honest empty
states; match pursue/reject/wrong-match actions are real when records exist.
More: model self test (device RAM, ABI, storage, model files, per-model
truth, routing result), real WebView browser, export rows readable on phone
plus share, backup/import state, device acceptance checklist persisted.
No visible refresh loops: Room flows only. Every control works or explains
blocker/owner.

## Build identity

Package com.yusufculcu.trader.debug (debug suffix), versionCode 22,
versionName 0.19.0-debug. Sideload variant is the debug build type set
non-debuggable, no AccessibilityService in manifest, so Play Protect does
not block it for accessibility. Persistent signing identity preserved via
existing CI keystore env contract; local APK may be debug-signed if env
absent, which is stated in the handoff, not hidden.

## Real vs candidate vs blocked

Real: shell, typed DB, kernel rules with unit tests, goal-to-run record,
export/share, browser view, self-test reporting, checklist persistence.
Candidate/unverified: every local model profile. None claimed runnable.
LiteRT dependency exists on main but rebuild does not claim inference works
until a model file passes self test on Yusuf Redmi.
Blocked: search adapter, app control, external send, frontier
packet execution. Each shows blocker and owner in app/docs.

## Device acceptance checklist (Yusuf phone, not yet done)

1. Export fresh backup in current Trader first. Do not uninstall.
2. Install 0.18.0 over existing app after signed CI build. Confirm Android lets it through.
2b. Import SUZEK package in More, read review report, confirm once, re-import adds no duplicates.
2c. Match cards pursue/reject/disqualify/restore/wrong match, trace blockers read true.
2d. Nedim record unknown terms shown, attach photo/video evidence on record.
3. Five places open, scroll smooth, no dead controls, no refresh flicker.
4. Goal box creates run, survives closing and reopening app.
5. More, run model self test, screenshot result for Zara.
6. Export rows readable, share sheet opens.
7. Browser loads a page Yusuf chooses.
Phone acceptance is open until Yusuf confirms. CI/local tests are not it.

## Milestone 1 matching core (2026-12-14)

Import in More, produce/import in app: file picker, review report BEFORE
commit (mapped, needs Yusuf review, left behind with reasons, duplicates,
quarantined corrupt or gate-violating rows), Yusuf confirms, transactional
commit, postcondition verification that every planned ID is present.
Re-import of same package deduped by stable IDs, idempotent. Identity
conflicts go to import review queue, never silently merged. DB v2 adds
rb_import_reviews and rb_import_batches, migration from v1.

Trader import JSON v1 format: format trader-import, version 1, packageId,
generatedAt, source {file, date, note}, entities[] with claims[]
(angle, kind STATED/INFERRED_STRUCTURAL/UNKNOWN, text, source),
looking[]/offering[] with typed fields, provenance, explicitIntent,
consentToIntroduce, claimKind, evidence[], matches[] with importedScore,
decision, blockers, nextAction, conversations[], drafts[] (copy gate on
import, violations quarantined as correction work, approval reset,
denied/blocked history never sendable), deals[], leftBehind[].
Personal categories import fail-closed. Counterparty names are internal
records only; kernel anonymity gate covers external drafts.

Old Trader backup: TRDBKUP! encrypted format decrypted in app with
passphrase entered on the exact import task, in memory only, never stored
or logged. Snapshot organizations, people, claims, sources, buyer
requirements, supplier offers, products and sourcing reviews map into
rebuild model. Every other snapshot section is reported left behind with
row count and owner, not silently dropped. Plain old snapshot JSON also
accepted. No old backup file was in workspace at milestone 1 build, so
old-data import is proven by fixture test, not by Yusuf real backup yet.
App states that plainly when no file is provided.

Real SUZEK package generated desktop-side from Dec 11 exports:
trader-import-suzek-2026-12-11.json, entities 94, looking 22, offering 77,
matches 131, drafts 150, deals 0, conversations 0, leftBehind 6.
Catalog-only 6 rows included with catalog provenance, stated in source
note. Source date 2026-12-11, may be stale vs live SUZEK Space. Nedim
and Krowd present; Fikret and Patrycja absent in Dec 11 export, not added
from memory. Nedim polymer, quantity and price basis unknown as exported.

Matches place: search and state filter, match cards with both sides,
score breakdown, confidence separate, blockers, owner, next action,
pursue/reject/disqualify/restore/wrong-match tombstone, run matcher on
demand (category alone never proposes), trace view evidence to
introduction readiness (consent, commission agreed before introduction,
anonymity gate). Catalog with entity claims labelled, angles present vs
unknown not inferred. Nedim plastic workflow section: his records,
required fields with unknown shown unknown, photo/video evidence blocker,
attach photo/video/file on exact record in app.

Trace acceptance in tests: buyer-supplier fixture and employer-candidate
fixture (real Dec 11 export has no employer-candidate pair, said plainly)
from evidence through match to introduction readiness gate. Generated
SUZEK package validated against importer in unit test when present.

Real: importer, review report, match cards, catalog, Nedim workflow,
trace, kernel gates on import. Candidate/unverified: local models, as
before. Blocked: search (milestone 2), app control (operator milestone
5), external send (outbound pause and exact approval), frontier packet
execution (milestone 2). Phone acceptance OPEN, checklist in More
updated for import, dedupe, match actions, Nedim attach, trace.

## Next milestone

Milestone 2 operator core: goal box to durable run with search adapter,
Trader browser adapter, small context compiler in live runs, local model
manager by job after phone self test, frontier packet with exact
approval. Acceptance: Yusuf gives a real goal, watches steps, steers,
pauses, takes over, approves or rejects, result lands as typed records
with evidence.

## Milestone 2 operator core (2026-12-14, branch rebuild/milestone2-operator)

Goal in Today or Nedim preset in Work creates a durable run with typed step
journal in DB v3 (rb_run_steps, rb_proposals, run goal type, steer notes).
States queued, running, waiting approval, waiting Yusuf, paused, blocked,
done, failed, stopped. Yusuf runs one step at a time and watches: steer
recorded and applied at next checkpoint, pause, resume, stop, queue of
multiple runs, activity grouped by run in Work. Stale running runs recover
to paused on restart with attempt history; uncertain side effects never
blindly replay. State survives reload, Room flows only, no refresh loops.

Search adapter real: DuckDuckGo HTML, allowlist egress policy in kernel
(https, html/lite duckduckgo hosts only for search; result and browser URLs
public https only, private, loopback, link-local, CGNAT, reserved and
host-trick forms blocked; DNS rebinding remains network layer job, stated).
Compact evidence cards with title, URL, snippet, source, retrieval time,
provenance. Snippets are source claims, not verified facts. Cards land as
evidence plus pending proposals; nothing becomes looking or offering
without Yusuf approval on that exact proposal. Search failure is an honest
blocker, never fake results. Live search on Yusuf phone is not yet proven.

Trader browser adapter in Work: visible WebView, app-local session and
cookies, egress-checked open, observe distilled page with hard budget,
capture to run evidence, fill visible search box without submitting only
when takeover is off, takeover relinquishes model control first and is
recorded on capture. Password, one-time code, payment, card and CAPTCHA
screens stop automation; Yusuf manual only.

Small context in live runs: every step stores an inspectable context
manifest, goal slice, run state, pending steer, distilled evidence and
observations, only that step tool allowed, output schema, hard char budget
enforced in kernel tests. No transcript dumps.

Local model manager by job: classify, extract, summarise, draft, score
assist, plan next, event filter. Stage labelling honest: local model only
when verified on device, otherwise deterministic fallback named, drafting
blocked with frontier packet as separate approved route. Structured output
validate, one repair, then fail honestly. Serialised inference gate and
per-stage recording from milestone 0 remain. Model download blocked until
catalogue carries exact size and hash and Yusuf approves; no silent cloud
fallback. Local inference NOT proven.

Frontier packet: compact packet with provenance-labelled facts, unknowns,
exact question, required JSON schema, counterparty names redacted before
packet exists and never explained. Yusuf previews exact packet and
provider, approves exact hash, shares or opens browser chat and pastes
himself, no auto-submit. Any change resets approval. Reply pasted back on
the exact run, stored as untrusted evidence, schema validated, proposals
untrusted and pending Yusuf approval before records or actions.

Approval integration: external send, submit, publish, delete and
commitment steps stop at approval gate. Trader sends nothing in milestone
2. Copy, timing and anonymity gates from kernel apply; denied or blocked
drafts never executable.

Nedim plastic preset goal in Work with stated criteria and standing
unknowns; search steps, evidence cards, proposal flow. No invented lots,
prices or quantities.

Real: run journal, step execution, search adapter code and parser tests,
browser observe/capture/fill/takeover, context manifests, frontier packet
flow, proposals. Candidate/unverified: local models, live search and
browser on Yusuf Redmi. Blocked: model download, app control (operator
milestone 5), external send. Phone acceptance OPEN. versionCode 22,
0.19.0, sideload non-debuggable, no AccessibilityService.

Next milestone 3: inbox, approvals and deals. Reply checking, conversation
log, exact payload approval, introduction consent, commission before
introduction, deal and money tracking, form field spec and readback.
