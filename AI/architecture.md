# Architecture

[Developer guide](README.md) · [Testing](testing.md)

Java sources are in `runtime/src/main/java/dev/biome/gdx/`. Python sources are in `server/src/libgdx_mcp/`.

## Processes

```text
MCP client  --stdio-->  libgdx-mcp serve  --TCP 127.0.0.1-->  BiomeRuntime, inside the game JVM
shell       ------->    lbiome call|tree|doctor  --TCP 127.0.0.1-->  the same
```

- `cli.py` hands the server, bridge and catalog to `engine_cli` from the pinned `biome_mcp` package.
- `call` and `tree` build the full-profile server in-process. `doctor` only probes the bridge. `list`, `describe` and `skills` work offline.
- `lbiome` without a subcommand starts the MCP server.
- `serve` advertises four tools by default: `discover_tools`, `tool_help`, `read_game_tool`, `edit_game_tool`. `serve --profile full` advertises the typed catalog tools instead.
- Both profiles publish the `libgdx-batch` skill (`skills.py`, text in `batch-guide.md`).

## One request

1. The typed function in `tools/_generated_server.py` checks argument types and rejects unknown arguments. In the compact profile `read_game_tool` or `edit_game_tool` dispatches to the same tool. `call_editor` (`tools/runtime.py`) sends it on.
2. `LibGdxBridge.send` (`bridge.py`) rejects names outside the catalog, holds a lock so that one request is in flight, and connects if needed. `get_editor_status` uses `probe_status` instead, which reports `Down` rather than raising.
3. `discover` (`discovery.py`) reads `<project>/temp/biome-mcp/port-<generation>.json`, newest first. A record is a regular file of at most 16 KiB with exactly `project_path`, `port`, `pid`, `generation`, `token`, and it must name this project. Records of dead processes are deleted (no process check on Windows).
4. The client sends `hello` with the token, within 3 s. `_verify_hello` requires protocol version 2, the same project path and the record's generation. The engine version, build ID and stage status must be present. Only the build ID is compared, and only when `LIBGDX_MCP_EXPECTED_BUILD_ID` is set. No command list is exchanged.
5. A frame is a 4-byte big-endian length and UTF-8 JSON `{"id", "cmd", "args"}`. The reply is `{"id", "result"}` or `{"id", "error": {"code", "message"}}`. Frames are at most 10,000,000 bytes.
6. `BiomeRuntime.serve` runs on a `biome-client` thread. It finds the operation, queues it in `beforeDraw` (`afterDraw` for the `after_draw` tag), and wakes non-continuous rendering with `postRunnable`.
7. The game calls `beforeRender()` and `afterRender()`. Each runs up to 16 queued jobs on the render thread: `ToolCatalog.validate` (access, unknown arguments, types, defaults), then the `Operation`. An `async_wait` operation (`sync_compilation`) completes later.
8. `call_editor` turns the result into MCP content. A PNG becomes image content. `HostServices` scales screenshots down to at most 720,000 pixels.

## Environment

| Variable | Read by | Meaning |
| --- | --- | --- |
| `LIBGDX_MCP_PROJECT_PATH` | `bridge.py` | Required: the directory the game passed to the runtime |
| `LIBGDX_MCP_PORT` | `bridge.py` | Use only the discovery record with this port, 1024 to 65535 |
| `LIBGDX_MCP_EXPECTED_BUILD_ID` | `bridge.py` | Refuse any other runtime build |
| `LIBGDX_MCP_TEST_COMMAND` | `tests/run_live.py`, `tests/run_3d.py` | Launcher under test |
| `BIOME_DSL_ROOT`, `BIOME_NODE` | `dsl/generate.py` | Compiler checkout, Node binary |

The fixtures read the Java system property `biome.project`. It defaults to the working directory, which Gradle's `run` task sets to the fixture folder.

## Module map

| Java | Owns |
| --- | --- |
| `BiomeRuntime` | Socket, token, discovery record, threads, queues, frame limit, `get_editor_status` |
| `ToolCatalog` | Specs, argument validation, access decision, `.biome/settings.json`, bridge-setting tools |
| `Operation`, `ToolException` | Operation contract (`run`, `start`), coded errors |
| `SceneDomain` | Scene2D edits, undo and redo, batch, selection, actor actions, scene documents |
| `SceneInspection`, `SceneTree`, `ActorProperties`, `ChildPages` | Reads and checks, actor IDs and paths, editable properties, child cursors |
| `SceneDocuments` | Safe reading and writing of `.scene2d.json` and `.scene3d.json` |
| `WorldDomain`, `WorldTransforms`, `WorldOptics` | 3D registry, primitives, matrices, cameras, lights, picking |
| `MediaDomain` and the other `Media*` classes | Materials, animations, particles, timelines and signals on bound objects |
| `HostServices`, `HostFiles`, `HostCompiler`, `HostTexture` | Screenshot, logs, files, textures, play flag, settings, `javac` check |

| Python | Owns |
| --- | --- |
| `server.py`, `plugins.py` | Server construction, registration of the generated domains |
| `bridge.py`, `discovery.py` | Transport, handshake, endpoint selection |
| `tools/runtime.py` | Errors and results as MCP content |

`dsl/` generates files into `runtime/` and `server/`. Java and Python share only the wire protocol and the generated catalog.

## Invariants

**Registration**

- The operation map must equal the catalog: `BiomeRuntime.start` throws on a missing or extra name (`ToolCatalog.verifyRoutes`). The runtime adds the world tools, the bridge settings and `get_editor_status`.
- So every game registers `HostServices`, `SceneDomain` and `MediaDomain`, including a 3D-only one. The 3D fixture creates a `Stage` it never draws.
- For 3D, pass `world` as the fourth argument of `BiomeRuntime.start`. Do not also put `world.operations()` into the map: that throws on a duplicate. With the map alone, `world_ready` stays `false`. The [integration guide](../docs/integration.md) and the 3D fixture show this wiring.

**Threads and connections**

- Each frame the game calls `beforeRender()`, then `media.tick(delta)`, draws (3D: `world.render(batch)`), then calls `afterRender()`. Without `tick`, animations, particles and timelines do not advance.
- Construct the domains, call the render hooks and close on the render thread. Close the bridge first, then media, host and world, before the game disposes its assets.
- A second frame sent before the reply closes the connection.
- The listener binds to loopback and each run has a random 32-byte token. The record is written atomically, with mode 0600 on POSIX, and removed on close. Any process of the same user can read it.

**Access**

- Levels `Standard`, `Strict` (no writes) and `AllowAll`, presets `Full`, `Minimal` and `NoVisuals`, and per-tool overrides. The rule order is in `dsl/access.logic`. They persist in `<project>/.biome/settings.json`. Applying a preset removes all per-tool overrides.
- `Standard`, the default, blocks `delete_node`, `remove_world_object`, `remove_track`, `remove_keyframe` and `remove_material_property` unless a per-tool override allows them.
- These levels prevent accidents. They are not a security boundary: `set_mcp_security_level` and `set_mcp_tool_enabled` are always allowed, so a client can raise its own access.

**Scene2D**

- Property and transform edits work on plain `Actor` and `Group`, including the game's own. Outside batches they also work on `Image` and `Label`. The Stage root's properties are never edited.
- `delete_node` and `reparent_node` work only on actors the bridge created.
- Removing or moving an actor is refused when a custom `Stage` or a listener could run game code. Removing is also refused while it has focus or attached resources.
- `execute_batch` takes up to 64 commands and checks them all before the first runs. Its edits are limited to six property tools, a failure rolls back, and it is one undo entry.

**3D world**

- Models the game registered can be moved and recolored. They cannot be removed, saved, or placed under an object the bridge created.
- Transform read-back comes from the bridge's stored matrix, material read-back from the `ModelInstance`. A game that overwrites `instance.transform` every frame does not show in the read-back.

**Files and side effects**

- Scene documents take project-relative paths without `.`, `..` or links. A new file is published with a hard link. An overwrite requires the SHA-256 on disk to be unchanged, which an external writer can still race.
- Documents are limited to 1 MiB (2D) or 12 MiB (3D), 4096 objects and depth 64. A save covers only what the bridge created.
- File tools hide dot names and the `build` and `temp` folders. They write only `.txt`, `.json`, `.md` and `.csv` files under `assets/`, up to 128 KiB.
- `HostServices` keeps `window.title` and `graphics.continuous_rendering` in `<project>/biome-project-settings.json`.
- `sync_compilation` compiles `src/main/java` into a temporary folder. Nothing is loaded into the game.
- The play tools only set a flag. A game pauses only if it checks `host.isPlaying()`. The Scene2D fixture does, the 3D fixture does not.

## Failures

| Symptom | Cause and next step |
| --- | --- |
| `Set LIBGDX_MCP_PROJECT_PATH` | Variable unset |
| `No live libGDX runtime discovery record` | Game not running, another directory, or a port filter |
| `protocol version`, `project mismatch`, `build_id mismatch` | Runtime and server disagree: rebuild both, or unset the expected build |
| `tool_disabled` | Access settings, see above |
| `busy` | A render queue already holds 32 jobs |
| `timeout`, "expired before execution" | No frame ran the job within 8 s and it never will: check that the game calls the render hooks |
| `UNKNOWN_MUTATION_RESULT` | A write got no reply: still running after 8 s, lost connection, or 30 s client limit. Read the state before retrying |
| `response_too_large`, `result_omitted` | Reply over the frame limit. `result_omitted` means the write happened |
| `world_unavailable` | The game passed no `WorldDomain` |
| `stale_cursor` | Child order changed: page again without a cursor |
| `scene_dirty`, `scene_exists`, `scene_file_changed` | Save first, or save to an unused path |
| `history_conflict`, `scene_callback_conflict` | The game changed the Stage, or its code would run |
| `batch_failed`, `batch_rollback_failed` | Rolled back, or rollback interrupted: inspect the Stage |
| `operation_failed` | Unexpected Java exception: read the game log |

`sync_compilation` returns `timeout` after its own `timeout` argument, while `javac` keeps running. The game closes a connection that is idle for 60 s and serves at most 8 at once. A restarted bridge has a new `generation`: the next call reconnects and calls `on_domain_reload` on the plugins. The built-in plugins do nothing there, and the tool list stays as built at server start. `lbiome doctor` exits 1 when the game is down, while `call get_editor_status` exits 0 and reports `Down`.

## Extension points

**Expose game objects (Java).** `WorldDomain.registerModel`, `registerCamera`, `registerLight`. `MediaDomain.bindModel`, `bindParticles`, `bindAssetReferences`, `declareSignal`, `bindSignalCallback`, `fireSignal`. `SceneDomain.setReferenceSupplier`, `setCompilationSupplier`. See the [integration guide](../docs/integration.md) and the two fixtures.

**Add a tool.**

1. Add the `TOOL` record to `dsl/<domain>-tools.biome`: `host`, `media`, `scene`, `world` or `settings`. It needs `FORWARD` and `LEVEL ALWAYS`. The effect is `RO`, `RW`, `RW_IDEM` or `DEL`.
2. Add the matching row to `dsl/<domain>-expectations.core-data`, or generation fails.
3. Use `IFACE` with `FUNC` only to claim a member of the shared core; `server/tests/test_core_coverage.py` checks the claims.
4. [Regenerate](testing.md#generation).
5. Register and implement the Java operation:
   - `HostServices.register`: one `routes.put`.
   - `SceneDomain`: the name in `EDITS` or `CONTROLS` and a `case` in `dispatch`. Add it to `BATCH_EDITS` only if reverting it cannot run game code.
   - `SceneInspection`: the name in `BATCH_QUERIES` (batchable) or in the extra list of the static block, and a `case` in `run`.
   - `MediaDomain.register` and the `switch` in the matching `Media*` class.
   - `WorldDomain`: the name list in `operations` and the `dispatch` switch.
   - Bridge settings: `ToolCatalog.register`.

   A Scene2D edit goes through `record(new Edit(apply, revert))`, or `undo` and batch rollback miss it. Throw `ToolException` or `IllegalArgumentException` for expected errors. Anything else becomes `operation_failed`.
6. Check the tags. `recovery`, `visual`, `after_draw` and `async_wait` change runtime behavior. `world_ready` decides which live lane must cover the tool.
7. Call the tool in a [live lane](testing.md#live-lanes), and update the tool counts written in `README.md` and `docs/`.

**Rename or remove a tool.** The shared core lists the required public names in its `dsl/public-names.core-data`, compiled to `public_names.json`. `test_public_catalog_uses_shared_names` fails if one is missing or retired. Change the core first, then move the pin. `retired-tool-names.json` is generated from the same list and carries stored overrides to the new name.

**Python-only tools.** `create_server(plugin_host=...)` in `server.py` accepts your own `PluginHost`. Such a tool can only send catalog commands, and `lbiome` loads no plugins.

**New 3D primitive or saved field.** Change `PRIMITIVES` and the model builder switch, or `OBJECT_FIELDS`, `currentDocument`, `decode` and the document version, all in `WorldDomain`. A new primitive also changes the `create_world_primitive` argument description in `dsl/world-tools.biome`, so regenerate. A new saved field makes version 1 documents unreadable unless `decode` accepts them.
