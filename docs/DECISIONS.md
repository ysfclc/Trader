# Trader — Architecture Decision Records

Decision log. New entries are append-only; do not silently rewrite an earlier decision. A reversal requires a new decision with rationale and migration impact.

## D-001 — Trader is a fresh, independent repository
**Date:** 2026-11-17  
**Status:** Accepted

The sole source of truth is `ysfclc/Trader`. The prior temporary documentation branch in Outbound Sourcer remains historical reference only. Do not continue implementing Trader there.

**Reason:** The product deserves a clean project boundary, clean Android identity and a canonical ledger. The repository was confirmed empty before initialization.

## D-002 — Android-first and local-first
**Date:** 2026-11-17  
**Status:** Accepted

Native Android is the primary client. Local database, evidence, matching, tasks and drafts work without a hosted backend or paid API.

**Reason:** The user's working environment and product intent are mobile-centered. Local-first operation reduces cost and makes data ownership explicit.

## D-003 — Memo is not a runtime dependency
**Date:** 2026-11-17  
**Status:** Accepted

Trader has its own app shell, workflow engine, persistence, browser surface, automation service, AI adapter and approval system. Reuse only small verified concepts or independently reviewed utilities.

**Reason:** Memo's path has become unreliable for the user. The current repository audits also show material automation gaps; Trader cannot inherit unverified capability claims.

## D-004 — No required Unipile replacement
**Date:** 2026-11-17  
**Status:** Accepted

No single provider is required for inbox sync. Channel capability is implemented individually: email APIs where authorized, Telegram Bot API, WhatsApp share/deep-link handoff, LinkedIn visible browser/app handoff and other supported Android intents.

**Reason:** There is no assumed free, safe drop-in replacement for every personal inbox operation. Channel operations are distinct capabilities.

## D-005 — Pluggable, evidence-preserving discovery
**Date:** 2026-11-17  
**Status:** Accepted

Public website/API/file/browser/manual sources implement a Trader-owned adapter contract. Raw evidence is stored before normalization or AI enrichment.

**Reason:** Broad discovery requires many source types, variable access policies and transparent failures. A universal scraper would be fragile and non-compliant.

## D-006 — Demand and supply are different domain objects
**Date:** 2026-11-17  
**Status:** Accepted

BuyerRequirement, SupplierOffer, Product, Match, Quote and Deal are separate records. Services and jobs have their own records while sharing organizations, people, source evidence and tasks.

**Reason:** Buyer requests and supplier claims have different fields, validation rules and lifecycles.

## D-007 — Human-approved external actions
**Date:** 2026-11-17  
**Status:** Accepted

Any consequential external communication or commitment requires approval bound to the exact recipient, channel and payload.

**Reason:** Prevent accidental sends, false representation, unsafe promises and irreversible actions.

## D-008 — AI is optional, bounded and untrusted
**Date:** 2026-11-17  
**Status:** Accepted

Local rules work without AI. Optional models help extract, translate, classify and draft, but every result is schema-checked and source-grounded.

**Reason:** No hard dependence on credits, and no model-generated content should become a commercial fact by default.

## D-009 — First vertical is industrial tooling and machining, not a hard-coded market
**Date:** 2026-11-17  
**Status:** Accepted

The first pilot tests industrial cutting tools and machining-related products between Türkiye and Poland/EU. Domain logic remains category- and geography-neutral.

**Reason:** Public demand/supply signals and the user's manufacturing background make this a grounded first validation target.

## D-010 — One complete vertical slice before broad automation
**Date:** 2026-11-17  
**Status:** Accepted

Build capture → evidence → normalization → transparent match → review → draft → user-controlled handoff before expanding to large-scale crawling, inbox sync or autonomous app operation.

**Reason:** A small end-to-end commercial outcome is more valuable than many partial integrations.

## D-011 — Reimplement patterns; do not fork existing products
**Date:** 2026-11-17  
**Status:** Accepted

Trader owns its own Android app, domain, storage, source adapters, browser/app automation and workflow code. Existing repositories are reference implementations only. No required module, database, service or runtime from Memo, EBO, VaultOS, BusyBee or Outbound Sourcer is imported.

**Reason:** Those projects solve different domains and carry different maturity gaps. A fresh, testable boundary prevents inherited bugs and architecture coupling. Exact reuse boundaries are recorded in `docs/REUSE_AUDIT.md`.

## D-012 — Evidence-first source ingestion
**Date:** 2026-11-17  
**Status:** Accepted

Every capture stores the original source/evidence before normalization, AI enrichment or matching. Derived claims retain source IDs and verification state. Unknown, contradicted, expired and human-verified facts remain distinct.

**Reason:** A trade decision depends on technical and commercial facts; normalized data without traceable evidence is not sufficient.

## D-013 — CI signing is separate from source
**Date:** 2026-11-17  
**Status:** Accepted

Trader will use a new application ID and CI-only signing secrets. Never copy a keystore, signing identity or private build material from VaultOS, BusyBee, Memo or another project into Trader.

**Reason:** Application identity and release-update continuity must be isolated. Signing material must not be committed to source control.


## D-014 — Trader is a general problem-solving system with specialized opportunity workflows
**Date:** 2026-11-17  
**Status:** Accepted

Trader's primary purpose is to help the operator move problems and goals from fragmented context to evidence-backed options, a workable plan, authorized execution and verified outcomes. Trade, services and careers are initial specialized workflows, not the exhaustive product scope. A universal ProblemCase and capability/plan model must exist independently of those commercial lanes.

**Reason:** The user's stated need is broader than trading or lead generation. The recurring difficulty is converting scattered information, skills, contacts, tools and opportunities into reliable progress and income. A trading-only architecture would repeat the mistake of narrowing the product around one monetization path.

## D-015 — No promise of universal autonomous problem resolution
**Date:** 2026-11-17  
**Status:** Accepted

Trader must accept problems from outside its current specialized workflows, but it must clearly state whether it can solve, partially assist, or only organize/research a case. It cannot promise to resolve every problem or replace qualified professional judgment, external authority, money, consent or real-world action. Every automated capability must declare its permissions, limits, side effects and verifiable postconditions.

**Reason:** Broad usefulness requires extensible intake and orchestration, not pretending the app has universal access or authority.


## Decision — QRKey reuse boundaries

**Date:** 2026-11-17  
**Status:** Accepted

Trader will reuse engineering principles from QRKey's product and automation repositories, not its code or runtime. Adopt idempotent side-effect keys, append-only event history, deterministic workflow routing, bounded context loading, pre-flight state checks, approval gates, cancellation, timeouts and explicit recovery states. Do not import the Node/Claude development-agent pipeline, web product stack or treat web QA automation as Android app automation.

**Reason:** QRKey's most useful automation system is designed to orchestrate software-development agents and repository tasks. It is not a consumer mobile automation engine. Trader needs an independent Android runtime with explicit capability contracts and user-visible execution.


## D-016 — Portable encrypted workspace backup with explicit replacement semantics
**Date:** 2026-11-19  
**Status:** Accepted

Trader's local workspace backup is a user-triggered, portable `.traderbackup` file. The snapshot contains all seven current Room record groups and is encrypted with AES-256-GCM. A PBKDF2-HMAC-SHA256 key is derived from a user passphrase using a random salt; the random IV and versioned header are authenticated as GCM additional authenticated data. The passphrase is not persisted by the backup manager.

Restore validates the authenticated payload, supported file/database schema, identifiers, relationships and ordered-step uniqueness before replacing all workspace rows in one Room transaction. Restore is intentionally **replacement, not merge**, and the UI requires explicit destructive-restore acknowledgement. A lost passphrase cannot be recovered. Android preferences and files outside the current Room workspace are not included.

**Reason:** A local-first product needs a user-owned recovery path without a cloud account or paid service. Atomic replacement and authenticated encryption reduce corruption and tampering risk, while the explicit replace semantics prevent a misleading merge promise.

**Consequences:** Keep the format version and database schema version explicit. Every Room schema change must include backup compatibility/migration tests before release. Device acceptance remains a separate release gate; CI passing does not prove document-picker or real-device restore behavior.

## D-017 — Conservative recovery for interrupted workflow steps
**Date:** 2026-11-19  
**Status:** Accepted

On app startup, persisted workflows left in RUNNING are reconciled transactionally. If any step was RUNNING, those steps and the run move to NEEDS_REVIEW, the previous step approval is cleared, and an append-only event records that the side effect may have happened. If no step was RUNNING, the run moves to PAUSED. The operation is idempotent.

**Reason:** Process death can occur after an action starts but before its outcome is persisted. Automatically replaying that step could duplicate an external or otherwise consequential action. Pausing between steps preserves safe resumability; an ambiguous in-flight step requires human review.

**Consequences:** This is recovery bookkeeping only, not a WorkManager executor or automatic resume mechanism. Any future worker must use the same conservative ambiguity rule, persist checkpoints and verify postconditions before recording completion.


## D-018 — Every registered capability must carry a typed execution contract
**Date:** 2026-11-19  
**Status:** Accepted

Each registered capability declares typed input and output fields, required/optional and sensitive attributes, availability, permission/consent requirements, effect and side effects, retry/approval rules, cost disclosure, limit mode and a required postcondition with a verification method. Registry-level validation rejects missing required values, wrong primitive/container types and undeclared fields.

**Reason:** An executor must not infer its input shape, cost, operational limits or definition of success from a free-form workflow title. A contract makes the boundary inspectable before an adapter is implemented.

**Consequences:** The generic validator does not replace adapter-specific semantic or policy checks. Adapter-backed capabilities remain NOT_IMPLEMENTED until the selected adapter declares concrete applicable byte/time/rate/concurrency ceilings, enforces its source/permission/consent policy and verifies postconditions. Unknown provider cost must be shown and explicitly consented to; remote model context transmission is a separate data-disclosure effect.


## D-019 — Keep initial opportunity tracking as an optional one-to-one ProblemCase profile
**Date:** 2026-11-19  
**Status:** Accepted

The initial mobile opportunity workflow uses one optional OpportunityRecord per ProblemCase. It supports the trade, service, career and other lanes with a manually entered organization label, opportunity name, contact label/route, user-authored fit note, stage, next action and local follow-up date. It is not a canonical Organization/Person graph, buyer requirement, supplier offer, deal or consent record.

**Reason:** The first practical use case needs one compact place to move a captured real-world lead from discovery to qualification, contact and follow-up while preserving its source context. Forcing every ProblemCase to become an opportunity would violate the universal problem model; building the complete commercial graph before validating the workflow would overbuild the first slice.

**Consequences:** User explicitly opts into opportunity tracking. Create/update/stage changes are recorded in ProblemCase activity. Contact route opens only a browser, email composer or dialer after explicit user action; Trader does not send/place calls. Follow-up dates are displayed but do not trigger notifications. Room v3→v4 adds the optional profile, and schema-v3 encrypted backups remain restorable with no opportunity records. Normalize organizations/people and move to multiple opportunities per case only when a validated use case justifies the schema change.


## D-020 — Discovery-first experience and Trader-owned browser
**Date:** 2026-11-20  
**Status:** Accepted

Trader's next product phase prioritizes an automated, evidence-backed company discovery and outreach-preparation experience. Discovery starts from a user-selected real ProofAsset (product, working project, service capability, domain skill or documented result), derives editable problem signatures, and searches permitted public sources for companies showing relevant intent or need. Results become source-linked company dossiers with explainable fit, unknowns and an individualized outreach path. Generic industry lists, ungrounded AI scoring and bulk outreach are not acceptable substitutes.

Trader will provide its own visible in-app browser. It is a runtime surface that can be opened from discovery, a company dossier or a workflow; it is not a link-out masquerading as a browser and not a Memo dependency. Browser interaction must be observable, interruptible, origin-aware and capable of preserving evidence. Consequential external submissions remain separate, exact-payload-approved actions with observable postconditions.

The primary experience is organized around Discover, Work, Live and Studio. Inbox, Pipeline and Activity become useful views within that workspace rather than defining the whole product. Browser and app sessions appear contextually in Live and may expand to a full-screen runtime. Existing local records, package identity, database and backup compatibility must be preserved through navigation and schema changes.

**Reason:** The current Inbox/Pipeline/Activity experience makes Trader look like a manual tracker and does not expose the user's priority workflow: find companies that already have relevant problems, understand the evidence, approach them through the right channel and verify the outcome. Memo's persistent context, visible execution and takeover patterns are useful references, but Trader owns its own product architecture, runtime and data.

**Consequences:** The first genuinely useful release must complete ProofAsset → DiscoveryStrategy → real permitted source results → deduplicated candidate dossier → evidence-backed fit → Trader browser research → individualized outreach draft → approved handoff/verified outcome. Do not ship seeded results, fake connected channels or browser link-outs as completion.


## D-021 — Local AI is Trader's intelligence backbone
**Date:** 2026-11-20  
**Status:** Accepted

Trader adopts Memo-2's verified architectural patterns—model roles/lifecycle, local inference, bounded context packets, structured planning, routing, persistent context and checkpointed execution—but implements and owns them independently. Local inference is the default intelligence path for discovery strategy, query planning, evidence extraction, qualification, research and outreach preparation. Models are task-routed; one model may serve multiple roles. Model installation is optional and never forced at first launch. The first runtime targets LiteRT-LM .litertlm models with CPU correctness before accelerator investigation. External AI is explicit escalation only, with preview/redaction of the context packet and no silent fallback. Model output is untrusted and cannot grant capabilities or bypass exact approval gates.

**Reason:** Trader needs to automate the actual opportunity-finding and research loop. A chatbot or AI decoration would not solve this. Local-first inference keeps private workspace context on-device and avoids mandatory cloud credits.

**Consequences:** model catalog/runtime, Context Engine, memory, structured orchestrator and AI-backed discovery become ordered implementation milestones with real inference and device acceptance. See `docs/LOCAL_AI_ARCHITECTURE.md`. Memo remains a reference, not a dependency.


## D-022 — Account sessions are a first-class browser capability
**Date:** 2026-11-20  
**Status:** Accepted

Trader's embedded browser must support ordinary website login for providers that permit embedded browsing. It owns an app-local WebView session with accepted cookies, explicitly configured per-WebView third-party cookie behavior for SSO, persistent DOM storage, cookie flush at page/lifecycle boundaries, user-gesture popup windows, Android autofill and file-upload selection. Main and authentication popup WebViews use the same Trader app-local cookie store.

Google OAuth is not attempted inside Trader's embedded WebView because Google prohibits embedded WebView sign-in. When the Google identity endpoint is detected, Trader must reopen the original relying-party URL in the default system browser so the whole OAuth flow begins in a supported browser. System-browser cookies are a separate profile and must never be extracted, copied or injected into Trader. Other provider restrictions, passkeys, MFA, CAPTCHA and device-permission prompts must remain visible and user-controlled.

**Reason:** A browser that cannot retain authenticated sessions or handle normal identity-provider redirects cannot support the intended research and outreach workflows. Login must work where providers allow it, while respecting provider security policy where they do not.

**Consequences:** CI regression tests cover URL routing and cookie configuration; real-device acceptance must test password login, supported SSO, app process restart and Google fallback on the Redmi. A screen existing or a green CI build is not proof that all providers authenticate successfully.


## D-023 — Authenticated browser capture is explicit, source-linked and credential-free
**Date:** 2026-11-20  
**Status:** Accepted

Trader may capture rendered visible page text or the user's selected text from its authenticated WebView, but only after an explicit user action and review/edit step. The capture is stored as UNREVIEWED source-linked Evidence on an active case or in a new Research case. It preserves page title, capture time and a sanitized source URL. The browser runtime must never read cookies, WebView storage, password fields, hidden form values or authentication tokens for this feature.

Memo can hand a user-reviewed page to Trader through Android Sharesheet using the versioned MEMO_BROWSER_CAPTURE_V1 text contract. The payload contains title, summary, visible page text and an HTTP(S) base URL. Query strings and fragments are stripped before sharing and independently stripped again by Trader before storage. The handoff transfers research material, not the browser session.

**Reason:** The user researches through authenticated websites in Memo but needs the resulting evidence in Trader's durable discovery and qualification workspace. Sharing content keeps the account session with its owning browser and avoids a cookie/token export mechanism.

**Consequences:** Keep this operation user-triggered and reviewable; treat page content as untrusted until the user verifies it. Support redaction before save/share. A green CI build verifies parsing and persistence contracts, not the actual Android Sharesheet flow or completeness of dynamically rendered pages. Memo sender PR #15 and installed-build acceptance remain separate gates.


## D-022 — Experimental bounded public-search adapter
**Date:** 2026-11-21  
**Status:** Accepted for prototype only  

Trader may prototype a user-triggered DuckDuckGo HTML search adapter as a single public source. It performs one bounded request and returns source-linked search-result metadata only. It must not crawl result pages, bypass access controls, solve challenges, authenticate or imply that snippets are verified evidence. Adapter remains experimental until source policy, health, device and failure behavior are reviewed.


## D-024 — Extensible source ecosystem, not a hardcoded source list
**Date:** 2026-11-21  
**Status:** Accepted

Trader separates adapter implementations, configured source instances and watch rules. Source IDs and provider access methods are code; source instances are user-owned data. A single adapter supports many feed URLs, websites, subreddits or instance hosts. New source instances do not require code changes or schema migrations; a genuinely new protocol may require an explicit built-in adapter and tests. Arbitrary third-party scripts/JARs are never downloaded and executed as plugins.

**Reason:** Opportunities and real-world information appear across an open-ended and changing set of websites, registries, marketplaces, communities and apps. Hardcoding every target makes Trader brittle and turns every source addition into a product release.

**Consequences:** A common source-document/evidence contract and source health model are mandatory. Each adapter declares access mode, permissions, origin scope, terms, quotas, time/byte/rate limits, retention/deletion, freshness, operations and failure semantics. See docs/SOURCE_ECOSYSTEM.md.

## D-025 — Feed-first working discovery, manual before scheduled monitoring
**Date:** 2026-11-21  
**Status:** Accepted

The first configurable collection source is public HTTPS RSS/Atom. Discover supports user-added feed URLs, explicit manual refresh, source status and save-to-workspace. Public web search is a separate one-shot query source. The initial slice does not schedule polling, stream, crawl arbitrary pages or monitor private groups in the background.

**Reason:** Feeds are a widely supported cross-site protocol with no per-instance provider API credentials, and manual refresh allows a real source-to-evidence outcome without pretending the durable background executor is ready.

**Consequences:** Source configurations initially contain only public feed endpoints and no credentials. They are stored locally but are not yet part of encrypted workspace backup; backup integration is a tracked follow-up. Add scheduled polling only after durable bounded jobs, cancellation, cursor/backoff and recovery are verified.


## D-026 — Persistent app identity, stable development signing and non-destructive updates
**Date:** 2026-11-21  
**Status:** Accepted

Trader's Android application ID is a durable data identity and must not change between development updates. The debug package remains `com.yusufculcu.trader.debug`; every subsequent installable APK must have a monotonically increasing versionCode and be signed by the same dedicated Trader development certificate. CI may still build an ephemeral debug APK for tests when the key is unavailable, but it must label that artifact CI-only and must not present it as an installable update. The adaptive launcher icon is part of the minimum app identity, not optional polish.

**Reason:** Android preserves app-private Room data, preferences and WebView storage during a valid in-place package update. Uninstalling or clearing storage destroys that continuity; a different signing certificate prevents an in-place update even when the package ID matches.

**Consequences:** Keep the keystore outside Git and configure `TRADER_KEYSTORE_BASE64` and `TRADER_KEYSTORE_PASSWORD` as protected repository Actions secrets. Never silently change package ID, signing key or app data location. Before any unavoidable one-time signing migration, export a verified encrypted workspace backup. Snapshot v2 now includes non-secret discovery source configurations and restore; provider credentials, cookies and signing material remain excluded. Verify the actual certificate and in-place update on the Redmi. Production release signing is a separate future identity and gate.


## D-027 — SUZEK direction supersedes expansion sequencing, device gate stays open
**Date:** 2026-12-10
**Status:** Accepted by user instruction

Yusuf supplied the SUZEK Product and Engineering Specification v1.0 and directed building it on this repository without starting from scratch. This supersedes the README sequencing rule that expansion waits for Industrial Sourcing Desk device acceptance. It does not close that gate. Physical device install, migration, backup restore and workflow acceptance remain open risks and must be recorded as such in every state update until they pass.

**Reason:** The product direction changed by explicit user decision, which is the only route the project lock allows for changing locked sequencing.

**Consequences:** SUZEK milestones proceed on a feature branch with additive migrations only. No SUZEK result may be described as device accepted. The device checklist grows by the Room 17 to 18 migration, backup snapshot 14 and the Field tab.

## D-028 — One additive Room v18 schema for the SUZEK graph, legacy records projected not replaced
**Date:** 2026-12-10
**Status:** Accepted

All SUZEK tables are created in one additive migration from Room 17 to 18, with backup snapshot 13 to 14 in the same step. Tables carry a suzek_ prefix. Existing organizations, people, sources, claims, requirements, offers, products, evidence and discovery documents remain the original records. Graph rows projected from them carry a legacy reference and a deterministic identifier, so projection is idempotent and nothing is duplicated or deleted. Behaviour for each table arrives in its milestone; an empty table is not a capability claim.

**Reason:** One device migration to verify is safer than one per milestone while device acceptance is open, and projection preserves user data and every existing workflow.

**Consequences:** The ledger must state per milestone which tables gained behaviour. Older backup snapshots decode SUZEK tables as empty. A snapshot 14 backup cannot be restored into the older app, which is the intended fail closed behaviour.

## D-029 — Agent bridge is a durable contract, not an invented Muse integration
**Date:** 2026-12-10
**Status:** Accepted

SUZEK records agent work through a versioned message contract with durable inbox and outbox rows, operation and run identifiers, idempotency keys and exact approval binding. No direct Muse API is available to this Android app, so none is claimed. Capability declarations state plainly what is available in the app, what needs a user handoff and what is not implemented. Introductions use share, mailto, tel and browser handoffs and are never simulated as sent.

**Reason:** The specification requires a documented adapter boundary and honest capability reporting. Inventing a connector would break the evidence and approval laws this repository already enforces.

**Consequences:** An external executor can attach later against the same contract. Until then, agent messages are the durable record of proposed, approved and completed work, and ambiguous external outcomes enter review instead of being retried.


## D-030 — The repository is the vision; Muse with Zara is the operating surface
**Date:** 2026-12-10
**Status:** Accepted by user instruction

Yusuf stated that the repository is his vision and that he wants to use SUZEK in Muse with Zara as operator, with the ODDO Facebook Page renamed to Suzek as the public brand channel. The hierarchy is fixed. The Trader repository, its project lock, documents, data model and laws, together with the SUZEK specification, govern the product. The Muse Space with Zara is the primary operating surface for using it together. The renamed Page is the public channel. The Android app is the durable local foundation and companion, holding the graph, backup and install identity. The MuseBridge contract is the seam between the operating surface and the foundation. Both sides use the same universal model, identifiers and lineage semantics. There is no second data silo.

No surface may dilute or reinterpret the repository vision into a generic CRM, dashboard or marketplace. Where Muse Space convenience conflicts with repository laws, the laws win: evidence before claims, unknown is not a pass, one graph, exact approval gates and no fake capability.

The operating loop is explicit. Zara creates tasks, observations, claims, matches and introduction drafts in SUZEK. Yusuf approves in Muse. Zara executes through her real connectors and browser. Receipts and replies write back as events. Approval binding, idempotency and ambiguous state rules are unchanged by the surface.

The ODDO Page rename to SUZEK was submitted on 2026-12-10 through Page settings. Facebook said review may take up to 3 days. The Page and facebook-cli already display SUZEK, with 98 followers and the username still oddoturkey. Review approval is not claimed. Publishing on the Page stays approval gated through the existing Page tools.

**Reason:** Yusuf defined where SUZEK is used and what governs it. Recording the hierarchy prevents each surface from drifting into its own product.

**Consequences:** Android work continues as briefed. Bridge design names the Zara in Muse loop and the Page channel instance with truthful status. Any future Muse Space feature that cannot honour repository laws is out of scope until it can.


## D-031 — Plain language product line and structured pipeline
**Date:** 2026-12-10
**Status:** Accepted by user instruction

Yusuf described SUZEK in one line: someone looks for something, someone offers something, Suzek finds both. Job, trading opportunity, sales opportunity and so on. The plain language product line is: someone is looking for something, someone is offering something, SUZEK finds both. It sits alongside the tagline Turn noise into value and must be used instead of abstract platform language wherever a human first meets the product.

Yusuf also directed proper fields, entities, pipeline and stages. SUZEK records are structured, not free text notes. Entities are Person, Company, Need, Offer and Capability, Match, Opportunity, Introduction, Deal, FeeAgreement, CommissionEvent, Observation, Claim and Task or Action. Each carries typed fields where they apply: identity, contact route and permission, domain, category, geography, language, quantity, budget, salary or price only when stated, timing and deadline, required and preferred constraints, evidence references, verification state, owner, next action and dates. Unknown stays unknown and is never filled by guessing. Fields that matter for filtering are real columns, not buried in text.

The universal opportunity pipeline stages are: Signal captured, Qualified, Matched, Reviewable, Approved to approach, Introduced, In conversation, Terms, Deal agreed, Delivered or started, Commission due, Commission paid, plus Lost and Stale with a reason. Terms means quote, interview or proposal depending on domain. Need, Offer and Match keep their own substates from the specification. Every stage change is an append only event with actor, reason and evidence references. Stage is never silently edited.

**Reason:** The product must be explainable in one sentence and operable as structured records with a visible pipeline. Free text notes cannot be matched, filtered or traced to commission.

**Consequences:** Schema, matcher, Field workspace and Muse operating surface all expose the same entities, fields and stages. A record that cannot show its stage history and evidence is incomplete.


## D-032 — Hunt big value, source is wherever people talk
**Date:** 2026-12-10
**Status:** Accepted by user instruction

Yusuf directed that the money part must not be forgotten, that SUZEK hunts big always, and that the source is the whole internet wherever people talk about looking for something or offering something: Facebook groups and Pages, LinkedIn, Instagram, Threads, TikTok, X, Reddit, forums, job boards, marketplaces, company pages, procurement notices, directories and web search.

Every Need, Offer, Match and Opportunity carries value fields: deal value when stated, an estimated value range only when labelled as an estimate with its basis, fee basis and rate only when agreed, expected commission only when labelled and derived from an agreement or a labelled scenario, and a value score used for ranking. Ranking hunts big value first, always. Value never overrides evidence and qualification gates. A big unverified signal ranks for investigation, not for introduction, until its evidence and consent state support the next stage. No commission rate, deal value or probability is invented to make a record look valuable.

The source registry covers the whole internet as a strategy, with truthful status per source: available, browser assisted, auth required, user authorization required, rate limited, blocked by policy, temporarily unavailable or not implemented. A source family appearing in the registry is not a claim that a connector exists. Access respects platform terms, group anonymity for Yusuf personal name, consent and approval gates. There is no indiscriminate scraping, no spam and no invented connector claim. Private or semi private communities are used only with appropriate authorization, and group participation follows the anonymity rule already recorded for Yusuf.

**Reason:** Value decides where operator time goes, and demand and supply signals live where people talk, not only in feeds and search results.

**Consequences:** Value fields and value based ranking are part of the schema, matcher output, Field workspace and Muse operating loop. Source instances for social and community surfaces are registered with honest status before any adapter work, and each adapter must prove its access basis before it can move from not implemented to available.


## D-033 — SUZEK is the brand, every channel is only a door
**Date:** 2026-12-10
**Status:** Accepted by user instruction

SUZEK is the brand above all channels. The Facebook Page is a channel: an intake, engagement and data gathering door where people who are looking for something or offering something can arrive and talk. The Page does not represent the app or the system, and it carries no app screenshots and no product machinery claims. The same rule applies to LinkedIn, Instagram, the web and any later channel. Channels feed the system and carry the brand. The system itself lives behind them in Muse with Zara as operator and in the Trader foundation.

**Reason:** Yusuf locked the brand hierarchy so a channel never becomes the product story and the system never gets reduced to a Page.

**Consequences:** Page content speaks in the plain product line, someone is looking for something, someone is offering something, SUZEK finds both. Signals gathered through any channel enter the same graph with source, consent and evidence state. No channel may claim capabilities the system does not have.

## D-034 — First source first, middlemen skipped, proper scoring
**Date:** 2026-12-10
**Status:** Accepted by user instruction

Yusuf directed: always prioritize first source, skip other middlemen unless really necessary, add proper scorings, and apply what was learned in the other spaces as adapted principles, not copy paste, in user interface, structure, copy and principle.

Every entity carries a source position classification. First source means the manufacturer, producer, recycler, actual buyer, employer, candidate or owner. Middleman means distributor, trader, broker, agent or marketplace standing between the real sides. Unknown stays unknown until evidence classifies it. Ranking puts first source at the top. Middlemen are skipped by default and only used when really necessary, with the reason recorded on the record. A middleman never silently replaces the first source in a match, introduction or commission lineage.

Qualification scoring is a proper breakdown from 0 to 100 with visible components: intent, first source position, value, ability to pay, footprint, reachability, fit, freshness and evidence quality. Each component states its basis or says unknown. The total ranks investigation and approach order. It never overrides evidence, consent or approval gates, and a high score with weak evidence ranks for verification, not for introduction.

Principles adapted from the CRM and Social OS work, restated in SUZEK terms rather than copied: approvals are shown one by one with the evidence first and the exact payload visible. Nothing is sent twice to the same entity, company, person or post. Replies are verified across comments, nested threads, messages and email before anyone reports that there are none. Qualification always shows its breakdown. The one next step that only Yusuf can take is prominent, not buried in queues. Approved execution is visible live with queued, running, blocked and done states. Anything shown to Yusuf that is not English or Turkish carries its English translation beside it. Group participation never uses Yusuf personal name. Copy is plain human sentences. The mobile home stays simple, with actions before analytics.

**Reason:** Commission and trust both come from connecting the real sides. Middlemen add cost, delay and attribution risk, and an unexplained score cannot be trusted or corrected.

**Consequences:** Source position and qualification breakdown are schema fields on entities, inputs to ranking in the matcher, Field workspace and Muse operating loop, and visible in the inspector. Using a middleman requires a recorded reason. The adapted principles bind every surface, including the Muse Space and the Page channel, without importing their layouts or copy wholesale.

## D-035 — Seller pays, transparent, agreed before introduction
**Date:** 2026-12-10
**Status:** Accepted by user instruction

The SUZEK money model is simple and stated plainly. The seller pays the commission. It is transparent, agreed before the introduction, and success only. It is earned from value created and from the first source margin that connecting the real sides frees. There is never a hidden markup, because nobody wants to overpay. The rate is negotiated per deal, never invented by the system, and repeat business protection is agreed in the fee agreement with its territory, exclusions and protection period.

**Reason:** Hidden margins destroy trust and attribution. A transparent success fee agreed before names move is defensible to both sides and traceable to the introduction that created the value.

**Consequences:** Fee agreements record payer, basis, rate, trigger, protection and acceptance evidence before an introduction is treated as commercial. Expected commission is labelled an estimate until the trigger evidence exists. The Field workspace drafts the fee on the supply side by default and says so.
