# Testing

[Developer guide](README.md) · [Architecture](architecture.md)

## Gates

Run from the repository root after the [setup](README.md#set-up-and-check).

| Check | Command | Runs in CI |
| --- | --- | --- |
| Python tests | `uv run --project server --locked pytest server/tests -q` | `verify.yml` |
| JVM tests and fixture builds | `./gradlew :runtime:test :test-project:installDist :test-project-3d:installDist` | `verify.yml` |
| Compact tool list budget | see below | `verify.yml` |
| Docs site | [build the public docs](README.md#build-the-public-docs) | `pages.yml` |
| Generated files | `python3 dsl/generate.py --check` | no |
| Live lanes | `tests/run_live.py`, `tests/run_3d.py` | no |

CI runs no linter: `ruff` is a development dependency, not a gate. The `live` pytest marker is declared, but no test uses it.

The budget check needs a `biome-mcp` checkout next to this repository, at the revision in `server/uv.lock`. It fails if the compact tool list exceeds 5% of the full list's tokens. It opens no window.

```sh
uv run --project server --locked --with tiktoken==0.14.0 \
  python ../biome-mcp/tests/live_engine_efficiency.py libgdx --catalog-only
```

## What each test guards

| Test | Guards |
| --- | --- |
| `server/tests/test_bridge.py` | Handshake, discovery records, framing, lost replies, cancel and timeout, against a fake TCP peer |
| `server/tests/test_core_coverage.py` | Every shared core member has one owner; no required public name is missing or retired |
| `server/tests/test_plugins.py` | Plugin settings, reload, registration rollback |
| `server/tests/test_skills.py` | The batch skill in both profiles. It runs the examples in `batch-guide.md`: keep exactly two `json` blocks (read, then edit) and one `sh` block, all valid |
| `server/tests/test_stdio.py` | The installed server: full tool list, annotations, strict arguments, `Down` without a game |
| `ToolCatalogTest` | Access rules, presets, overrides, argument validation |
| `HostRuntimeTest` | Queue, deadline, oversized results, file scope, `javac` |
| `SceneRuntimeTest` | Refused removals, tree limits |
| `WorldRuntimeTest` | Transforms, documents, tree paging, cameras, lights |
| `MediaRuntimeTest` | Asset links and size limits, foreign Stage |

`server/tests/conftest.py` removes `LIBGDX_MCP_*` variables for tests without the `live` marker. The JVM tests are in `runtime/src/test/java/dev/biome/gdx/` and use a stub application.

## Live lanes

The lanes open real game windows. Use a graphical macOS session, set `JAVA_HOME` to a JDK 21, and build the fixtures first.

```sh
uv run --project server --locked python tests/run_live.py --lane all
uv run --project server --locked python tests/run_3d.py --lane both
```

- `run_live.py` takes `--lane wire`, `stdio`, `isolation`, `both` (wire and stdio, the default) or `all`. `run_3d.py` takes `wire`, `stdio` or `both`.
- Each lane copies the fixture's `assets/` and `src/` into a temporary project, starts the game from `build/install`, requires the build ID from `runtime/build`, and stops the process it started.
- `run_live.py` must call every tool without the `world_ready` tag, and `run_3d.py` every tool with it. A new tool without a live call fails its lane.
- `tests/live_3d.py` requires identical frames from an idle scene. Do not add an animation that starts by itself to the 3D fixture. It binds the rotor's `spin` clip, and nothing plays it until `play_animation`.
- While a fixture started with `./gradlew` runs, `test-project/temp/biome-mcp/` or `test-project-3d/temp/biome-mcp/` holds a token file that Git does not ignore. Do not run `git add -A` then.

## Generation

The sources are `dsl/*-tools.biome`, `dsl/*-expectations.core-data`, `dsl/access.logic` and `dsl/access.contract`. `dsl/generate.py` needs:

- `../biome-dsl` at the `TOOLCHAIN` revision in `dsl/biome.project`, or `BIOME_DSL_ROOT`. This compiler is not publicly available.
- `../biome-game-engine-core-mcp` at the `CONSTRUCTS` revision in the same file.
- Node.js 22 or later.

```sh
python3 dsl/generate.py          # write
python3 dsl/generate.py --check  # fail on drift
```

Without the compiler, you can still detect hand edits. This prints the files whose hash differs from `dsl/content-lock.json`, so `[]` is expected. It does not prove that the outputs match their sources.

```sh
python3 -c "import json,hashlib,pathlib;L=json.load(open('dsl/content-lock.json'));print([p for s in ('sources','targets') for p,h in L[s].items() if h!='sha256:'+hashlib.sha256(pathlib.Path(p).read_bytes()).hexdigest()])"
```

## Move version pins together

| Pin | Change |
| --- | --- |
| Shared core | `server/pyproject.toml` and `dsl/biome.project`, then `uv lock --project server` and regenerate. CI reads the revision from `server/uv.lock` |
| Protocol version | `bridge.py`, `BiomeRuntime.java`, `server/tests/test_bridge.py`, `tests/live_host.py` |
| libGDX | `build.gradle`, `tests/live_host.py`, the text in `README.md` and `docs/` |
| Java | `build.gradle`, `HostCompiler.java`, `.github/workflows/verify.yml` |

A change under `runtime/src/main`, to `runtime/build.gradle` or to the root `build.gradle` changes the build ID. Rebuild the fixtures before a live lane.
