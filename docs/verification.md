# Verification

The runtime pins libGDX 1.14.2, corresponding to upstream commit `6b164672625ff2f009d3628e592e032b9269f112`. The packaged runtime embeds a build ID derived from its main sources, resources, and Gradle build inputs. The desktop harness checks the running project's path and build ID before exercising tools. [Upstream release](https://github.com/libgdx/libgdx/releases/tag/1.14.2) · [Upstream commit](https://github.com/libgdx/libgdx/commit/6b164672625ff2f009d3628e592e032b9269f112)

## Reproduce the checks

Install the locked Python environment as shown in the [quickstart](../README.md#quickstart). The live harness launches its own fixture, so close any fixture started for the quickstart before running it. Run from the repository root. Set `JAVA_HOME` to a native JDK 21 and use a graphical macOS desktop session for the live lanes. The locked install fetches the shared Python dependencies at their pinned Git revisions.

```sh
uv run --project server --locked pytest server/tests -q -n 3 --dist load
./gradlew :runtime:test :test-project:installDist :test-project-3d:installDist
uv run --project server --locked python tests/run_live.py --lane all
uv run --project server --locked python tests/run_3d.py --lane both
```

`run_live.py` accepts `--lane wire`, `--lane stdio`, and `--lane isolation` for the original fixture. `run_3d.py` accepts `--lane wire` and `--lane stdio` for the separate 3D fixture.

For generated-output drift checks, place `biome-dsl` and `biome-game-engine-core-mcp` checkouts alongside this repository and install Node.js 22 or later. The compiler and shared DSL constructs are pinned in [dsl/biome.project](../dsl/biome.project). Use those revisions when reproducing generation.

```sh
python3 dsl/generate.py --check
```

## Verified results

| Check | Result |
| --- | --- |
| Python suite | 26 tests passed on December 5, 2026 |
| JVM runtime suite | 21 tests passed on December 5, 2026 |
| Generated-output drift | Pinned DSL generation check passed |
| Original desktop fixture | 135 original tools exercised over native loopback and full-profile MCP stdio |
| 3D desktop fixture | 21 world tools exercised over native loopback and full-profile MCP stdio on December 5, 2026 |
| Project isolation and reconnect | Two simultaneous desktop games use distinct project identities, generations and endpoints. Cross-project port and incompatible build selections are rejected. The same client reconnects after one game restarts and the other game retains its state. |
| Shared engine core | 25 abstract base classes and 104 abstract members covered. DSL tool contracts cover 80 domain members, and concrete Python bridge/plugin implementations cover 24 infrastructure members. |

Each lane launches a separate temporary project using the corresponding Gradle-installed fixture. The original fixture checks Stage edits, selection and undo, media and host tools, framebuffer capture, and isolation across projects. The 3D fixture checks registered models, camera and light edits, picking, managed save and reopen, native animation, and framebuffer changes. The 3D stdio lane also checks bounded trees, opt-in IDs, summary counts, and conditional reads on the compact profile.

These live results apply to the native macOS LWJGL3 desktop fixture. Android, iOS, web, and other desktop operating systems were outside this verification run.

## Compact output audit

For the audit, check out `biome-mcp` alongside this repository at the revision in [server/uv.lock](../server/uv.lock). The audit measures UTF-8 bytes and `o200k_base` tokens from live MCP JSON-RPC response lines and CLI stdout.

| Output | Full profile or JSON | Compact default |
| --- | ---: | ---: |
| MCP `tools/list` | 17,465 tokens | 556 tokens |
| MCP tree | 434 tokens | 121 tokens |
| CLI tree | 181 tokens | 49 tokens |

From this repository root, run the audit after setting up the Gradle-installed 3D fixture.

```sh
AUDIT_DEPS="$(mktemp -d)"
uv pip install --target "$AUDIT_DEPS" tiktoken
(cd ../biome-mcp && PYTHONPATH="$AUDIT_DEPS" ../biome-libgdx-mcp/server/.venv/bin/python \
  -m tests.live_engine_efficiency libgdx \
  --cli "$PWD/../biome-libgdx-mcp/server/.venv/bin/libgdx-mcp")
```
