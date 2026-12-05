# libGDX contributor guide

Use `server/.venv/bin/lbiome` after setup. It runs the same CLI as `libgdx-mcp`.

The [Java runtime](../runtime/src/main) serves loopback commands inside the game. The [Python CLI and MCP server](../server/src/libgdx_mcp) handle project discovery and the client protocol. Runtime editor calls run on the render thread. Keep tests for Scene2D and the native world separate because they use different registries and fixture projects.

Start tool changes in the [DSL definitions](../dsl), then review the matching Java operation and Python binding. Use the pinned compiler and constructs in the [DSL manifest](../dsl/biome.project) and run the generation check. Do not hand-edit the generated catalog.

Follow the [verification guide](../docs/verification.md) for unit tests and the live wire, stdio, and project-isolation lanes. Use a graphical macOS session and native JDK 21 for desktop verification. For wiring a bridge into a new game's lifecycle, start with the [integration guide](../docs/integration.md).


## Build the public docs

From the repository root, install the docs requirements in an isolated Python environment and run the same build as CI.

```sh
python3 -m venv .venv-docs
. .venv-docs/bin/activate
python -m pip install -r requirements-docs.txt
bash .github/scripts/build-pages.sh /tmp/biome-engine-docs
```

The build stages the README as Get started, publishes this page as the developer guide, and verifies the generated links under the GitHub Pages project prefix.
