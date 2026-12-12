# Trader local agent runtime

Status: first working milestone on branch `feature/local-agent-runtime`, built
2026-12-12 under Yusuf's explicit direction. Not device-accepted. Not pushed.

Trader remains the SUZEK intermediary and matching business: someone looks
for something, someone offers something, SUZEK finds both across trade,
recruitment, services, assets and partnerships. The agent exists to find,
structure, match, prepare negotiation and move transactions, operating the
phone and browser for those outcomes. It is not a generic personal agent,
and it shares no database, persona or roadmap with Memo.

## Research source and honesty

Architecture lessons come from the Memo research branch
`research/agentic-environment-synthesis-2026-12-11` at `f344a5f`, file
`docs/research/2026-12-11-agentic-environment-comparative-synthesis.md`, plus
`docs/checkpoints/2026-12-11-agentic-environment-research.md` and
`docs/product/PRODUCT_IDENTITY_BOUNDARIES.md` in the same branch. That
synthesis was a proposal and inspiration; Yusuf authorized applying it to
Trader on 2026-12-12. No competitor code was copied, and no Memo product
code was imported. The Memo clone's mainline at `4a3b3dc` (2026-12-07) had
no file explicitly named as new research; the research lives on the branch
above.

## Four planes

Intelligence is not execution, and neither owns security policy.

- Intelligence plane: `LocalModelWorker` over the existing verified
  LiteRT-LM model (`TraderLocalInference`, model catalog, store and hub).
  The model is a stateless bounded worker. Each call is a fresh conversation
  with one compiled packet and one required JSON action. The Model Manager
  profile (`ModelProfile`) reports truthful capability: installed or not,
  packet budget by model class, output cap, structured-output attempts and
  validity measured from real calls, last latency and last failure.
  Routing is capability and resource based, never keyword based. The model
  used is recorded on every journal step. No silent remote fallback: with
  no model installed, model steps block truthfully while deterministic
  tools and the manual queue keep working.
- Orchestration plane: `AgentRuntime`, the one shared loop. Understand,
  decide one action, validate schema and policy, invoke the real adapter,
  observe, verify the postcondition, journal, then continue, replan, ask
  Yusuf or finish. Bounded steps (default 24, hard cap 60), time budget,
  one bounded repair attempt for malformed output, read-only retry once,
  pause, takeover and cancel. Journal writes happen before side effects.
- Execution plane: Runtime Supervisor adapters behind `AgentToolAdapter`,
  one contract for search, Trader browser, Android apps, SUZEK graph and
  frontier browser. Each declares runtime id, effect class and live
  readiness. A missing capability fails closed with a named owner; it never
  silently falls back to a less safe runtime. Human takeover relinquishes
  model control first.
- Trust and policy plane: `AgentPolicy`. Deterministic code owns
  authorization. Egress destination policy (public https only, no private
  network, no credential-bearing URLs), package safety for app control,
  sensitive-screen stops, secret redaction, silent anonymity, outreach
  timing gate, exact approval envelopes with audit hashes, and evidence
  cards with provenance. Credential handles, never raw secrets, belong in
  model context; this milestone puts no secrets in context at all. An
  independent reviewer or frontier model can advise but cannot grant
  permission.

## Small-context design

Local means small context, so the context compiler is the centre.

- Hard budget per model call: 6,000 chars total for the small model class
  (about 1,700 approximate tokens at a conservative 3.5 chars per token),
  scaling to 9,000 and 12,000 for larger output classes. The packet can
  never exceed the budget; oversized observations and history are truncated
  by priority and the truncation is flagged.
- Each packet contains only: the goal slice (600 chars), run state summary,
  at most 5 evidence or memory cards by id (340 chars each), a compressed
  current observation (at most 24 elements with stable refs plus a bounded
  text excerpt), at most 6 currently allowed tools with compact schemas,
  the last 4 step outcomes, and one required JSON action output.
- Raw pages, accessibility trees, chat history and the SUZEK graph stay
  outside the model in local storage (journal cards keep raw capture capped
  at 20,000 chars) and are paged through search and read tools.
- Memory is separated by purpose: task state, episodic run history,
  confirmed facts and evidence cards, procedural skills (method notes, not
  permission grants), the SUZEK world graph, and feedback (approvals and
  rejections in the journal). Retrieval returns a small inspectable context
  manifest listing exactly which card ids, tools and observation generation
  were included. Never a transcript dump.
- Observation distillation caps nodes at every level, mints stable refs
  from surface, tree path and label with an ordinal for duplicates, and
  expires refs when a newer observation replaces them. Click and fill
  re-resolve the ref against the live DOM or accessibility tree and verify
  the label before acting. Password values are never read.
- Tool exposure is deterministic by current surface (none, browser, app,
  SUZEK, frontier), at most six at a time. Read-only responsibilities never
  see device or commit-capable tools.

Tests prove the packet stays under budget with a huge page, 200 elements,
50 cards and 100 history steps, and that a search result enters the next
packet by card id and summary only.

## SUZEK learnings encoded

- Multi-angle company intelligence: the kernel instruction names outputs,
  inputs, packaging, machinery, services, capacity, distribution, hiring,
  assets, partnerships, logistics, testing, recycling and byproducts as
  angles to explore. Stated evidence, inferred structural hypotheses and
  unknown are labelled separately on every card; inference is never
  presented as intent.
- First source first, middlemen only with a recorded reason: SUZEK search
  cards carry source position and score from the graph; proposals cannot
  invent facts, scores, commission or identity reveals.
- Provenance and evidence are first class: cards carry source URL or
  provenance, claim class and capture time. Finish must cite existing card
  ids or the run goes to review.
- Transparent seller-pays commission agreed before introduction stays in
  the existing SUZEK deals and fee agreements; the agent cannot create or
  alter commission, and proposals are hypotheses until Yusuf reviews them.
- Exact approval before sending or publishing: see safety below.
- Silent anonymity is global: withheld counterparty names are replaced by
  role labels in payloads and frontier packets, with no explanation of the
  absence anywhere externally. Yusuf speaks as the source.
- Continuous queue and control room: durable runs grouped by run and
  responsibility in the Field operator panel, with inspect, approve, pause,
  takeover and stop. Conversation is not the task queue. Background
  execution Android cannot guarantee is not faked.

## Capabilities: truth table

| Capability | State | Notes |
| --- | --- | --- |
| Web search to evidence cards | Implemented | Existing DuckDuckGo adapter, compact cards with source URLs. Snippets are source claims, not verified facts. |
| Browser open, observe, capture | Implemented | Visible Trader WebView, distilled DOM with stable refs, capture to evidence card. Blocked truthfully when the Browser tab is not open. |
| Browser click and fill by ref | Implemented | Live re-resolution, label check, exact composer equality read-back. Commit-labelled clicks require approval. Device verification still open. |
| Android app observe, open, click, set text, scroll, back | Implemented in operator build only, device-only proof pending | Play Protect blocks internet-sideloaded apps declaring an accessibility service, proven on Yusuf's phone 2026-12-12, so sideload builds (debug, installable, release) remove the service declaration and report app control as not included. The operator variant declares the AccessibilityService Yusuf enables in Android settings, with foreground visible operation, kill switch, package safety and sensitive-screen stops, and must be installed over ADB or through Play distribution. Not yet proven on a physical phone. |
| SUZEK search, read, propose | Implemented | Over the Room v18 graph through repository validation. Proposals land as observations labelled hypothesis. |
| Frontier escalation packet | Implemented | Compact packet with provenance and unknowns, redaction and anonymity applied, exact preview and approval, paste with composer equality verification, reply captured as untrusted evidence and parsed into typed proposals only where JSON validates. Sending stays Yusuf's own action in the browser; auto-submit is deliberately not implemented. Provider login is not automated and not claimed. |
| Operator UI in Field | Implemented | Goal entry, readiness, run and step state, exact approval payload with approve and reject, pause, takeover, stop, evidence cards, final result, manual search, read-only watches. |
| Local model loop | Implemented, model-dependent | Uses the verified installed LiteRT model. No model means truthful blocked state plus deterministic tools. Structured output is strictly parsed; malformed, unknown-tool, oversized or policy-violating actions cannot execute. |
| Read-only responsibilities | Model and scheduler seam implemented | Durable responsibility with scope, interval trigger, step budget, quiet hours, cooldown and notification policy. Evaluated when Trader runs; due watches queue a traceable read-only run. No always-on background claim. |
| Action-taking routines | Not implemented | Deliberate. Routines that act need their own approval policy slice. |
| Sandboxed mini tools | Next slice, contract below | Not implemented in this milestone so the core agent proof is not jeopardized. |
| Background execution | Not claimed | Android cannot guarantee it for this workload; runs pause and recover instead. |

## Safety rules enforced in code

- External commit actions (send, submit, publish, post, pay, buy, delete,
  confirm and equivalents in English, Polish and Turkish labels) require
  an exact approval envelope: tool, target and exact payload bound by
  SHA-256 hash. Approval is one-use. Any change to payload or target
  produces a different hash and resets approval. The journaled envelope is
  authoritative on resume; it is never recomputed from lost memory.
- Outreach sends respect recipient-local Monday to Friday 09:00 to 17:00.
  Approval is not immediate-send permission outside the window; the run
  snoozes to the next window with the reason shown. Exceptions only: Yusuf
  explicit urgent override, or an already active conversation.
- Password, one-time code, payment, CAPTCHA and security-challenge screens
  stop the run and hand over to Yusuf. The agent never types secrets and
  never reads password or editable values into observation or journal.
- No blind retry after an uncertain side effect. Uncertain commits and
  writes without postcondition verification become NEEDS_REVIEW.
- Process death recovery: interrupted external commits become NEEDS_REVIEW
  and are never replayed; other interrupted runs pause for explicit resume.
  No approval grant survives process death.
- Egress fails closed: public https only. Blocked packages include Android
  settings and permission controllers. The kill switch stops app control
  immediately and relinquishes model control.

## Persistence

Room v19 adds `agent_runs`, `agent_steps`, `agent_cards` and
`agent_responsibilities` through `MIGRATION_18_19`, additive only, existing
data and backup compatibility preserved. Encrypted backup moves to
snapshot v15 and schema 19; older snapshots remain readable and decode with
empty agent arrays. Package identity `com.yusufculcu.trader.debug`, Room
migrations and backup format lineage are unchanged in kind.

## Mini tool seam: next slice contract

Build-missing-tools lesson, deliberately deferred: a versioned local HTML
mini tool artifact viewer. Exact contract for the next slice:

- Artifact: single HTML file with version, source snapshot, provenance and
  a permission manifest, stored as a journal-linked record.
- Runtime: isolated WebView with JavaScript on, network off by default
  (no http or https loads), no file or content access, no credentials, no
  privileged Trader data access. Any capability beyond rendering is a
  narrow typed bridge call granted per artifact through the same policy
  plane.
- Readiness: generated code alone never makes a mini tool ready. It needs
  a render check, a visible interactive preview Yusuf can test, and its
  manifest shown before first run.
- Lifecycle: create, version, run, revise and delete are journal events;
  publication or sharing is a separate approval-bound action.

## Device acceptance checklist (Yusuf, physical phone)

Nothing below is claimed until checked on the device.

1. Install over the existing app. Existing SUZEK data, model hub state and
   browser sessions survive. Room migrates 18 to 19 without data loss.
2. Field tab shows the SUZEK operator panel with truthful model,
   accessibility and browser readiness.
3. With no model installed, Start run blocks with the Model Hub route and
   Search only still returns evidence cards.
4. Install or select the verified local model, run a search goal, and watch
   steps journal with model id per step.
5. Open the Browser tab, run a goal that opens a public page, observes it
   and captures evidence. Confirm refs tap the right elements.
6. Operator build only, installed over ADB or through Play: enable the
   Trader accessibility service in Android settings. Run a goal that opens
   a harmless app, observes, scrolls and goes back. Confirm the kill
   switch stops control immediately. The sideload build must instead show
   app control as not included, with no accessibility settings button.
7. Draft a message in a chat app through the agent. Confirm the exact
   payload approval appears before Send, reject once and confirm nothing
   was sent, then approve inside the recipient window and confirm one send.
8. Open a login or payment screen during a run. Confirm the run stops and
   hands over instead of typing anything.
9. Escalate a question to a frontier chat. Confirm the packet preview shows
   provenance and unknowns with no withheld counterparty name, paste lands
   exactly, Yusuf sends, and Capture frontier reply stores untrusted
   evidence without auto-resending.
10. Kill the app mid-run. Reopen and confirm recovery pauses or asks for
    review, never replaying a send.
11. Export and restore an encrypted backup. Agent runs, steps, cards and
    watches survive; an older backup still restores.
