# Biome libGDX MCP: developer guide

Biome libGDX MCP is a Java library you compile into a libGDX desktop game, plus a Python MCP server and CLI (`lbiome`, also installed as `libgdx-mcp`). It reads and edits the running game: the Scene2D `Stage` the game passes in, and the 3D models, cameras and lights it registers. The documented live verification covers macOS with LWJGL3 ([verification](../docs/verification.md)).

## Set up and check

You need Git, [uv](https://docs.astral.sh/uv/) and a JDK 21. uv downloads Python 3.11 or later if needed. Run from the repository root.

```sh
uv sync --project server --locked
uv run --project server --locked pytest server/tests -q
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"   # macOS
./gradlew :runtime:test :test-project:installDist :test-project-3d:installDist
```

These open no game window. The [live lanes](testing.md#live-lanes) do.

To try a change by hand, start the 3D fixture (it opens a window):

```sh
./gradlew :test-project-3d:run
```

In a second terminal at the repository root, check that the CLI finds it:

```sh
LIBGDX_MCP_PROJECT_PATH="$PWD/test-project-3d" uv run --project server --locked lbiome doctor
```

## Where things live

| Path | Content |
| --- | --- |
| `runtime/` | Java bridge and tool implementations, package `dev.biome.gdx` |
| `server/` | Python server and CLI in `src/libgdx_mcp/`, tests in `tests/` |
| `dsl/` | Tool and access definitions, generator |
| `test-project/`, `test-project-3d/` | Scene2D and 3D fixture games, the reference wiring |
| `tests/` | Live lanes that drive the fixtures |
| `docs/`, `.github/` | Published guides, CI and site build |

## Which file owns which fact

| Fact | Owner | Also repeated in |
| --- | --- | --- |
| Tool name, arguments, defaults, effect, category, tags, summary | `dsl/*-tools.biome` | `dsl/*-expectations.core-data` (effect, argument names, types, defaults) |
| Required public tool names, retired names | `dsl/public-names.core-data` in `biome-game-engine-core-mcp` | `retired-tool-names.json` |
| CLI commands, compact profile, discovery tools | `biome-mcp`, pinned by the shared core | `server/uv.lock` |
| Who may call a tool | `dsl/access.logic`, `dsl/access.contract` | |
| Wire protocol version 2 | `PROTOCOL_VERSION` in `server/src/libgdx_mcp/bridge.py` | `status()` in `BiomeRuntime.java`, `server/tests/test_bridge.py`, `tests/live_host.py` |
| libGDX 1.14.2 | `gdxVersion` in `build.gradle` | `tests/live_host.py`, `README.md`, `docs/` |
| JDK 21 toolchain, Java 17 bytecode | `build.gradle` | `HostCompiler.java`, `.github/workflows/verify.yml` |
| Version 0.1.0 | `build.gradle`, `server/pyproject.toml` | `server/uv.lock`, `docs/integration.md` |
| Shared core revision | `server/pyproject.toml`, `dsl/biome.project` | `server/uv.lock` |
| DSL toolchain revision | `dsl/biome.project` | |
| Runtime build ID | `runtimeIdentity` in `runtime/build.gradle` | |
| 3D fixture object IDs (`tower`, `boulder` and others) | `DesktopWorldFixture.java` | `tests/live_3d.py`, `tests/run_3d.py`, `README.md` |

## Generated: do not edit by hand

- `docs/tools.md`, the tool catalog
- `runtime/src/main/resources/dev/biome/gdx/tool-specs.json`, `access-allow.json`, `retired-tool-names.json`
- `server/src/libgdx_mcp/tools/_generated_catalog.py`, `_generated_server.py`, `catalog_params.py`
- `server/src/libgdx_mcp/generated/access_policy.py`
- `dsl/generated/access.mjs`, `access.d.mts`, `access.inputs.json`
- `dsl/content-lock.json`, `dsl/project.lock`

Nothing imports `catalog_params.py` or `access_policy.py`, and the content lock does not hash them. Java enforces access from `access-allow.json`. To regenerate, see [generation](testing.md#generation).

## Known limits

- Regeneration needs the `biome-dsl` compiler, which is not publicly available.
- Tools change live objects. There is no hot reload and no source editing.
- Undo covers Scene2D hierarchy and property edits, 64 steps. Actor actions and 3D, material, animation, particle and timeline edits are not recorded, and `open_scene` clears the history.
- The five delete tools are disabled by default.
- Live use on Windows, Linux, Android, iOS and web is not verified. CI runs unit tests and builds on Linux.

## Other pages

- [Architecture](architecture.md): processes, the path of a request, invariants, failures, extension points.
- [Testing](testing.md): gates, what each test guards, live lanes, generation, version pins.
- [Integration guide](../docs/integration.md), [tool catalog](../docs/tools.md), [verification record](../docs/verification.md).

## Build the public docs

From the repository root:

```sh
python3 -m venv .venv/docs
. .venv/docs/bin/activate
python -m pip install -r requirements-docs.txt
bash .github/scripts/build-pages.sh /tmp/biome-engine-docs
```

CI runs the same script on Python 3.12 (`.github/workflows/pages.yml`), and a push to `main` deploys the site. The build publishes `README.md` as Get started, this page as the developer guide and the Markdown files under `docs/`, and copies the SVG files under `docs/assets/`.

- Link local files only with inline Markdown links. The builder does not rewrite HTML tags or reference-style links, and it rejects root-relative paths.
- Keep the Quickstart heading in `README.md` spelled that way: guides link to its anchor.
