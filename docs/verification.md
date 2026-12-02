# Verification

The runtime pins libGDX 1.14.2, corresponding to upstream commit `6b164672625ff2f009d3628e592e032b9269f112`. The packaged runtime embeds a build ID derived from its main sources, resources, and Gradle build inputs. The desktop harness checks the running project's path and build ID before exercising tools. [Upstream release](https://github.com/libgdx/libgdx/releases/tag/1.14.2) · [Upstream commit](https://github.com/libgdx/libgdx/commit/6b164672625ff2f009d3628e592e032b9269f112)

## Reproduce the checks

Set up the sibling checkouts and Python environment as shown in the [README](../README.md). Run from the repository root. Set `JAVA_HOME` to a native JDK 21 and use a graphical macOS desktop session for the live lanes.

```sh
uv run --project server --locked pytest server/tests -q
./gradlew :runtime:test :test-project:installDist
uv run --project server --locked python tests/run_live.py --lane all
```

To run an individual live check, pass `--lane wire`, `--lane stdio`, or `--lane isolation`.

For generated-output drift checks, also place the `biome-dsl` checkout alongside this repository and install Node.js 22 or later. The compiler and shared DSL constructs are pinned in [dsl/biome.project](../dsl/biome.project). Use those revisions when reproducing generation.

```sh
python3 dsl/generate.py --check
```

## Verified results

The macOS desktop run reported libGDX 1.14.2 and runtime build ID prefix `8e37a7d35652a78e`.

| Check | Result |
| --- | --- |
| Python suite | 20 tests passed |
| JVM runtime suite | 12 tests passed (6 host, 3 media, 1 scene, and 2 catalog) |
| Generated-output drift | Pinned DSL generation check passed |
| Native loopback protocol | 135 of 135 catalog tools called successfully in a real LWJGL3 application |
| MCP stdio protocol | 135 of 135 catalog tools called successfully through the installed `libgdx-mcp serve` command and an MCP SDK client |
| Project isolation and reconnect | Two simultaneous desktop games use distinct project identities, generations and endpoints. Cross-project port and incompatible build selections are rejected. The same client reconnects after one game restarts and the other game retains its state. |
| Shared engine core | 25 abstract base classes and 104 abstract members covered. DSL tool contracts cover 80 domain members, and concrete Python bridge/plugin implementations cover 24 infrastructure members. |

The wire and stdio lanes each launch a separate temporary project using the Gradle-installed fixture. Their scenarios exercise real scene mutations and readback, managed serialization, selection and undo, materials, animation, particles, host files, logs, compilation diagnostics, and framebuffer capture. The stdio lane checks exact catalog enumeration, structured responses, and PNG image content. Isolation is a separate test.

These live results apply to the native macOS LWJGL3 desktop fixture. Android, iOS, web, and other desktop operating systems were outside this verification run.
