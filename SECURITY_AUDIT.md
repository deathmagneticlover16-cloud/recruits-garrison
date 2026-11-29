# Security audit — Recruits: Garrison 0.3.0

Date: 2026-11-29

## Scope and threat model

This audit covered every tracked source, resource, build script and network entry point
in this repository. The threat model treats every connected client as hostile and able
to send arbitrary, malformed, replayed and out-of-order packets. The authenticated
`ServerPlayer`, the server's native Recruits group manager and server world state are
the only gameplay authorities.

The mod has no custom inventory, currency, rewards, recruitment costs, entity spawning,
commands, database, custom file I/O or administrative actions. Consequently there is no
mod-owned purchase, reward or item-transfer transaction in which a duplication or
double-spend fix can be applied. Assignment changes are the only compound gameplay
transaction and are covered below.

## Findings and implemented fixes

No critical vulnerability was found.

| Severity | Vulnerability and affected path | Impact | Implemented fix |
|---|---|---|---|
| High | Request amplification in `GarrisonNetwork.Request.handle` and `GarrisonController.request`: the old 32-per-tick limit allowed about 640 requests/second, each containing 32 groups and triggering validation, saves, pathfinding and synchronization. | A group owner could consume server CPU, dirty persistent data continuously and generate large outbound traffic. | Added thread-safe per-player/per-action budgets (2 sync, 8 light and 4 expensive requests per 20 ticks, 12 total), five-second per-player/group sync replay suppression, disconnect cleanup, and no-op dirty-write suppression. |
| High | Destructive fallback in `GarrisonController.validate`: a temporarily unavailable native group manager produced an empty member set and cleared every saved assignment. | Transient startup/order/concurrency issues could permanently erase a persistent defensive plan. | Validation now defers without mutation when the native group is unavailable, removed, being concurrently changed or no longer matches the stored owner. |
| High | Build wrapper provenance: the tracked wrapper JAR SHA-256 was `ed2c26eba7cfb93cc2b7785d05e534f07b5b48b5e7fc941921cd098628abca58`, not Gradle's published 8.8 wrapper checksum. The launchers used an older template that re-expanded environment option fragments, and the distribution itself was unpinned. | A modified wrapper executes during every build and could run arbitrary code with the builder's permissions; shell-fragment expansion increases local build injection risk; an unpinned distribution permits substitution after transport compromise. | Replaced the JAR and launchers with the Gradle 8.8 tag artifacts. The JAR now has published SHA-256 `cb0da6751c2b753a16ac168bb354870ebb1e162e9083f116729cec9c781156b8`, and the published Gradle 8.8 binary distribution SHA-256 `a4b4158601f8636cdeeab09bd76afb640030bb5b144aafe261a5e8af027dc612` is pinned. |
| Medium | Partial and non-canonical packet handling in `Request.decode`, `Request.validShape` and `GarrisonController.requestLocked`: duplicate IDs, ignored values and invalid multi-group use of single-group actions were accepted; unauthorized entries were skipped instead of rejecting the whole request. The obsolete UI-hidden `MAN` action remained remotely callable. | Unexpected request sequences could cause avoidable work, invoke retired behavior and partially apply a selection. | Bounded enum decoding, exact list bounds, duplicate rejection, trailing-byte rejection and canonical unused fields were added. Every referenced group is now authorized before any mutation, the entire request is rejected if one target is invalid, and the obsolete action was removed from protocol 4. |
| Medium | Ownership disclosure in `GarrisonController.login`: saved owner identity alone caused plan synchronization, even if native group ownership had changed. | A former owner could receive post locations, recruit UUIDs and garrison settings after losing the native group. | Login and request synchronization now revalidate current native group ownership and removal state. Synchronization remains owner-only. |
| Medium | Unsafe persistent decoding in `GarrisonData.load`, `Post.load` and `GarrisonStore.load`: malformed UUIDs, resource locations and enum names could throw; wrong list types could become empty data; duplicate IDs and assignments were not fully normalized. | Corrupt data could abort loading or, worse, load as empty and later overwrite recoverable plans. Non-finite facing values could destabilize rendering/rotation. | Added strict root/list type and identity checks, per-entry isolation with warnings, duplicate post/position handling, finite normalized facing, safe type/state recovery, assignment normalization, 256-post and 4096-group load bounds, and preservation of all valid entries. |
| Medium | Unknown future data schemas were accepted as current data. | Downgrading or running an older mod could silently discard fields and overwrite newer data. | A schema newer than the supported schema now fails loading loudly, preventing an empty/default rewrite. Existing schema 0–2 data remains readable. |
| Medium | Shared `LinkedHashMap`, `HashMap`, lists and compound operations were unsynchronized across requests, ticks, entity events and mixin reads. `GarrisonStore.get` could repeatedly access `DataStorage` from parallel entity ticks. | TickWeave-style parallelism could produce concurrent modification exceptions, lost updates, stale authorization or duplicate assignment decisions. | Added a server-scoped cached store, serialized all compound server state mutations on the store lock, synchronized request-limit/log state, snapshots of external membership collections, server-thread handoff for requests, and cache cleanup on shutdown. The compatibility rule registry now updates atomically. |
| Medium | `fill` committed assignments before calls into Recruits deployment code, with no compensation if an integration call threw. Registered compatibility predicates could also propagate an integration exception into validation. | A cross-mod failure could leave a post assigned and active while the recruit only received part of the required order state, or repeatedly abort controller ticks. | Deployment now reports success, releases partially managed entity state on failure, rolls the assignment back to `VACANT`, and logs the integration failure. Release cleanup removes ownership markers in a `finally` block. Compatibility failures reject that recruit and log once per rule. |
| Low | Every valid request unconditionally called `setDirty` and synchronized full group NBT, even when it changed nothing. | Replayed toggles and stale requests amplified disk writes, serialization and network traffic. | Persistent snapshots are compared around validation/action execution; the store is marked dirty only on an actual persistent change. Explicit sync requests are separately replay-limited. |
| Low | `PostMovement.startPath` accepted saved destinations in unloaded chunks or outside the current world border/build height. | Corrupt data or extreme world changes could provoke repeated useless path requests and potentially interact badly with other mods' chunk-loading navigation. | Path creation now requires an already loaded, in-bounds destination and never loads a chunk to satisfy a garrison path. |
| Low | Security-sensitive server helpers and the store map were publicly mutable, and rejected operations had no useful audit trail. | Another mod could accidentally bypass invariants; operators had little evidence for packet abuse. | Narrowed mutation/sync entry-point visibility, centralized authorization, added rate-limited rejection logs with authenticated name/UUID/action/reason, capped corrupt-data/integration warnings per server run, and audit logs for designation and destructive plan removal. |

## Network and authorization invariants

- The request packet is registered only as `PLAY_TO_SERVER`; synchronization is
  registered only as `PLAY_TO_CLIENT`, and both handlers check their direction.
- Serverbound packets contain no strings, floating-point values, NBT or client-provided
  player identity. Enum ordinals and group counts are bounded before allocation.
- The server derives the sender from `NetworkEvent.Context`, verifies that exact player
  is still connected, and never accepts a client UUID as an actor identity.
- All target native groups must exist, not be removed, belong to the authenticated sender,
  and agree with the saved owner before any action runs.
- Placement/removal uses a fresh 64-block server ray trace. Placement additionally
  requires a loaded chunk, world-border/build-height validity, sturdy support and
  collision-free standing space. The client coordinate must match the server hit.
- Add/remove/designate/color/destructive actions require exactly one group. Batch
  actions remain capped at 32 groups to preserve the existing multi-selection feature.
- Add replay is naturally idempotent by dimension/position uniqueness; remove,
  designation, toggles and fill are also idempotent. Fill considers only vacancies and
  unassigned members, so replay cannot duplicate a defender assignment.
- Synchronization is sent only to the current owner. It contains the owner's own group
  plan, including assigned recruit UUIDs; it is not broadcast to other players.

## Persistence and compatibility

- The mod uses Minecraft's overworld `SavedData` lifecycle and performs no custom file
  replacement or direct disk I/O; save-file atomicity remains Minecraft's responsibility.
- World data schema remains 2 and existing valid data needs no migration.
- Valid entries survive when another entry is malformed. Recoveries and skipped corrupt
  entries are logged instead of being silent.
- A missing/invalid post identifier is regenerated because post IDs have no external
  reference; geometry and assignments are retained. Invalid dimensions/positions cannot
  be recovered safely and that individual post is skipped with a warning.
- Unknown post types recover as `ANY`; unknown visible state is recalculated safely.
- Protocol version is now 4. Version 0.3.0 must be installed on both client and server.
- New request limits affect only implausibly rapid input. A player can still issue four
  expensive actions and eight toggle/color actions per second. Identical group sync is
  limited to once per five seconds; server-pushed state changes remain immediate.
- New designation is capped at 4,096 garrisons per server, while the existing limit of
  256 posts per garrison remains unchanged.

## Verification

Added regression coverage:

- `RequestLimiterTest`: per-kind and total limits, player isolation, time-window reset,
  synchronization replay, disconnect cleanup and atomic concurrent admission.
- `RequestValidationTest`: duplicate IDs, invalid batching, non-canonical unused fields,
  placement shape and negative color handling.
- `PersistenceTest`: isolation of malformed posts, safe recovery of unknown/non-finite
  fields, and refusal to overwrite a future schema.

Static verification performed:

- `git diff --check` reports no whitespace errors.
- Dependency-free Java execution passed 45 checks: 11 assignment, 10 arrival,
  7 palette and 17 request-limiter/concurrency checks.
- The replacement wrapper JAR matches Gradle's published SHA-256 and passes ZIP
  integrity testing; both launcher scripts byte-match the Gradle 8.8 tag.
- The Gradle distribution checksum was fetched from Gradle's HTTPS checksum endpoint.
- Every `sendToServer`, message registration, decoder, handler, store mutation, event
  callback, mixin hook and client synchronization consumer was traced manually.

The persistence and packet-shape suites and dependency-backed compilation were not
executed because the required production Recruits 1.15.2 JAR is intentionally absent.
The dependency-free checks were compiled through the JDK compiler module because this
environment does not expose a `javac` launcher. No Gradle build, mod JAR compilation,
Minecraft launch or in-game test was attempted.

## Remaining concerns and audit limits

- Villager Recruits 1.15.2, Forge, TickWeave and other mods are external dependencies
  and their source/binaries are not present here. Their packet authorization, entity
  ownership, collection synchronization and navigation implementations could not be
  audited. This mod revalidates their exposed authoritative state but cannot guarantee
  their internals.
- Runtime Mixin application and the production Recruits method descriptors require the
  administrator's dependency-backed build and runtime acceptance test.
- The local production Recruits JAR is supplied by the builder through `flatDir` and has
  no project-pinned checksum because the repository does not distribute that proprietary
  artifact. Operators should verify it independently before building.
- Maven/Forge dependencies remain protected by HTTPS and Gradle metadata rather than a
  repository-wide dependency lockfile. Adding dependency verification metadata is a
  recommended future supply-chain improvement once the exact production dependency set
  is available.
- Catching concurrent changes in Recruits' public membership collection safely defers a
  garrison pass, but cannot make the external collection itself thread-safe. TickWeave
  runtime stress testing is still required.
- Corrupt entries beyond the documented 256-post/4,096-group limits are logged and not
  loaded to prevent resource exhaustion. Administrators should preserve the original
  world backup when investigating such warnings.
