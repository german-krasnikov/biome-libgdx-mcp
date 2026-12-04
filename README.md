# Biome libGDX MCP

Biome connects a local MCP client to a running libGDX game. The Python server speaks MCP over stdio. The Java runtime runs inside the game and dispatches tool calls on the render thread over a project-authenticated loopback connection.

The desktop runtime uses libGDX **1.14.2** and was verified with the native LWJGL3 backend on macOS and JDK 21. See the [tool catalog](docs/tools.md) and [verification guide](docs/verification.md) for the supported operations and test commands. [libGDX 1.14.2 release](https://github.com/libgdx/libgdx/releases/tag/1.14.2)

[Play the browser demos](https://german-krasnikov.github.io/biome-libgdx-mcp/html/) · [Standalone HTML files](html/)

For the shared engine core, use revision `f29fdb1` from [biome-game-engine-core-mcp](https://github.com/german-krasnikov/biome-game-engine-core-mcp/tree/f29fdb1f11b754695e6c1a9683ed8e71379258af). CI checks out biome-mcp 0.2.0 at `51fc3ccaf403` and the shared engine core at the revision above.

## Install from source

Use Git, Python 3.11 or later, [uv](https://docs.astral.sh/uv/), and a native JDK 21. You also need a graphical desktop session for the LWJGL3 fixture. The repository includes the Gradle wrapper.

Place the checkouts beside one another so that uv can resolve the local Python packages from `server/pyproject.toml`.

```text
workspace/
  biome-libgdx-mcp/
  biome-mcp/
  biome-game-engine-core-mcp/
```

From the directory containing this checkout, obtain the sibling repositories using your Git credentials.

```sh
git clone https://github.com/german-krasnikov/biome-mcp.git
git clone https://github.com/german-krasnikov/biome-game-engine-core-mcp.git
cd biome-libgdx-mcp
uv sync --project server --locked --reinstall-package biome-mcp
server/.venv/bin/libgdx-mcp list
```

Use the sibling `biome-mcp` checkout for version 0.2.0, which uses FastMCP 4.2.6. Reinstall that local package when updating an existing environment.

To install a launcher on your user PATH instead, run this from the repository root:

```sh
uv tool install --editable ./server --with ../biome-mcp --with ../biome-game-engine-core-mcp
libgdx-mcp list
```

With the user-level installation, use the absolute path reported by `command -v libgdx-mcp` in your MCP client.

`libgdx-mcp list` prints the installed tool names. `libgdx-mcp doctor` probes the configured project, prints JSON status, and exits with code 0 when the runtime is up or 1 when it is down. `libgdx-mcp serve` starts the stdio server. Running the command without arguments also starts the server.

## Run a desktop fixture

From the repository root on macOS, select a JDK 21 that matches the machine architecture. The fixture launcher adds `-XstartOnFirstThread` on macOS.

```sh
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
./gradlew :test-project-3d:run
```

Leave the fixture window open. From a second terminal at the repository root, run:

```sh
export LIBGDX_MCP_PROJECT_PATH="$(pwd -P)/test-project-3d"
server/.venv/bin/libgdx-mcp doctor
```

Look for `"state": "Up"`, engine version `1.14.2`, and the selected project path. The 3D fixture opens a real window and reports `world_ready: true`. For the Scene2D fixture, use `./gradlew :test-project:run` and set `LIBGDX_MCP_PROJECT_PATH` to that fixture directory. In the Scene2D fixture, **F8** toggles bridge status and **F9** restarts the bridge.

## Configure an MCP client

Use the installed executable as a local stdio server. Replace both path placeholders with absolute paths for your machine. Set the project path to the exact directory passed to the Java runtime. Use the directory for the fixture you launched, either `test-project-3d` or `test-project`.

```json
{
  "mcpServers": {
    "libgdx": {
      "command": "/path/to/biome-libgdx-mcp/server/.venv/bin/libgdx-mcp",
      "args": ["serve"],
      "env": {
        "LIBGDX_MCP_PROJECT_PATH": "/path/to/libgdx-project"
      }
    }
  }
}
```

The runtime publishes a discovery record in the project's `temp/biome-mcp/` directory and listens on `127.0.0.1`. The default port is chosen automatically. If you have configured a fixed port, `LIBGDX_MCP_PORT` can select an existing discovery record on that port. `set_mcp_port` takes effect at the next bridge restart.

## CLI and MCP profiles

The [generated catalog](docs/tools.md) describes 156 engine tools, including 21 for the 3D world. By default, `libgdx-mcp serve` advertises four MCP tools. Search the catalog with `discover_tools`, inspect a signature with `tool_help`, and dispatch by effect with `read_game_tool` or `edit_game_tool`. Set the client's arguments to `["serve", "--profile", "full"]` to advertise the individual typed engine tools used by existing clients.

Run `libgdx-mcp skills` to list installed skills and `libgdx-mcp skills libgdx-batch` to read the batch guide offline. Both MCP profiles publish the guide as the native skill `skill://libgdx-batch/SKILL.md`, the `batch_guide` prompt, and the `biome://skills/libgdx-batch` resource.

```sh
libgdx-mcp list world
libgdx-mcp describe get_world_tree
libgdx-mcp tree --world --depth 2 --limit 20 --ids
libgdx-mcp call get_editor_status '{}' --fields state --etag
libgdx-mcp call screenshot_game '{}' --image ./capture.png
```

`list` and `describe` work offline. `tree` and `call` use the configured live project. Use `tree --world` for the native 3D hierarchy and `tree` for Scene2D. Tree output defaults to bounded text with native IDs. For labels only, use `--no-ids` or `include_ids: false`. Use `--root`, `--depth`, and `--limit` to narrow the tree, `--summary` for counts, or `--json` for structured output.

Use `tree --children --root ID --limit 50 --json` to page a wide branch. Pass the returned `next_cursor` to `--cursor` with the same root. If sibling membership or order changes, start again with an empty cursor. With `--world`, omit `--root` to page the world roots. For Scene2D, omit `--root` to page Stage root actors.

Read calls can select top-level result keys with `--fields` or MCP's `fields`. Text row limits default to 50. To check for changes, repeat the same read and options with the returned ETag as `--if-none-match` or MCP's `if_none_match`. The bridge performs the read and returns a short `not_modified` result when the selected output matches. For transactional Stage edits, pass `execute_batch` a list of supported Stage queries and Actor property edits. Supported writes are `rename_node`, `set_node_z_index`, `set_node_visible`, `set_node_property`, `set_transform`, and `reset_node_transform`. Screenshots arrive as MCP image content. With the CLI, `--image` writes to a new file and stdout reports image metadata.

## Integrate with an existing desktop game

Use a Gradle composite build to consume the runtime from the local checkout. In your game's `settings.gradle`, point to the checkout relative to the game's root.

```groovy
includeBuild('../biome-libgdx-mcp') {
    dependencySubstitution {
        substitute(module('dev.biome.gdx:runtime')).using(project(':runtime'))
    }
}
```

In the Gradle module that contains the integration code, add the runtime dependency. Keep the desktop application's LWJGL3 backend and desktop natives aligned with libGDX 1.14.2.

```groovy
dependencies {
    implementation 'dev.biome.gdx:runtime:0.1.0'
}
```

The standalone build command `./gradlew :runtime:jar` produces `runtime/build/libs/runtime-0.1.0.jar`. The composite build resolves the runtime's transitive dependencies through Gradle. The runtime builds with a JDK 21 toolchain and emits Java 17 bytecode.

Add the following wiring to your desktop game's `ApplicationListener` or `ApplicationAdapter`. Here `projectRoot` is a `Path` for the local project directory with an `assets/` subdirectory, and `stage` is your already-created Scene2D `Stage`. Keep your existing viewport, input processor, and rendering setup. The [desktop fixture](test-project/src/main/java/dev/biome/gdx/fixture/DesktopFixture.java) has a complete example. [Application lifecycle](https://libgdx.com/wiki/app/the-life-cycle) · [Scene2D Stage source](https://github.com/libgdx/libgdx/blob/1.14.2/gdx/src/com/badlogic/gdx/scenes/scene2d/Stage.java) · [LWJGL3 application source](https://github.com/libgdx/libgdx/blob/1.14.2/backends/gdx-backend-lwjgl3/src/com/badlogic/gdx/backends/lwjgl3/Lwjgl3Application.java)

```java
import dev.biome.gdx.BiomeRuntime;
import dev.biome.gdx.HostServices;
import dev.biome.gdx.MediaDomain;
import dev.biome.gdx.Operation;
import dev.biome.gdx.SceneDomain;
import dev.biome.gdx.ToolCatalog;

import java.io.IOException;
import java.util.LinkedHashMap;

// Fields on the application listener
private BiomeRuntime bridge;
private HostServices host;
private MediaDomain media;

// Call from create(), after creating and populating the Stage.
private void startBiome() {
    try {
        var catalog = new ToolCatalog(projectRoot);
        var operations = new LinkedHashMap<String, Operation>();
        host = new HostServices(projectRoot);
        var scene = new SceneDomain(stage, projectRoot, catalog);
        media = new MediaDomain(scene, projectRoot.resolve("assets"));
        host.register(operations);
        scene.register(operations);
        media.register(operations);
        scene.setCompilationSupplier(host::compilationStatus);
        scene.setReferenceSupplier(media::assetReferences);
        bridge = BiomeRuntime.start(projectRoot, operations, catalog);
    } catch (IOException | RuntimeException error) {
        closeBiome();
        throw new IllegalStateException("Could not start Biome", error);
    }
}

// Call in dispose(), before disposing the game's Stage and graphics assets.
private void closeBiome() {
    if (bridge != null) {
        bridge.close();
        bridge = null;
    }
    if (media != null) {
        media.close();
        media = null;
    }
    if (host != null) {
        host.close();
        host = null;
    }
}
```

In `render()`, call `bridge.beforeRender()` before updating the game. Gate the simulation you want the play tools to control with `host.isPlaying()`. Call `media.tick(delta)` once per frame to advance bridge-controlled media. Call `bridge.afterRender()` after the final draw while the framebuffer is still available. Keep all these hooks on the application render thread.

For media tools, use `media.bindModel(actor, modelInstance)` and `media.bindParticles(actor, particleEffect)` with actors attached to the Stage. The game continues to draw and dispose its own resources. Let the media domain advance bound animations and particle effects once per frame. Use `media.bindAssetReferences(actor, paths)` to expose project-relative asset references. Use `media.declareSignal(source, signal)` and `media.bindSignalCallback(target, method, callback)` to expose game-specific signals and callbacks. The [media fixture](test-project/src/main/java/dev/biome/gdx/fixture/MediaFixture.java) demonstrates these bindings.

## Integrate a native 3D world

Create a `WorldDomain(projectRoot, mainCamera, environment)` on the render thread. Register native `ModelInstance` objects with `registerModel(id, name, instance, parentId)`, add perspective cameras with `registerCamera`, and register the directional, point, or spot lights you want to expose with `registerLight`. Add `world.operations()` to the operation map before starting the bridge. Call `world.render(modelBatch)` between the framebuffer clear and `bridge.afterRender()`. The world uses the registered active camera for this draw. Close the world on the render thread. Your game owns the registered resources and the `ModelBatch`. The [3D desktop fixture](test-project-3d/src/main/java/dev/biome/gdx/fixture3d/DesktopWorldFixture.java) uses these hooks and binds a native model animation through the existing media API.

## Supported scope

- **Scene2D** supports hierarchy queries, allowlisted properties and queries, transforms, focus and hit tests, selection, managed edits, undo/redo, and transactional property batches. Saved `.scene2d.json` documents cover bridge-managed plain Actor and Group content. Creating a new scene document requires a filesystem that supports hard links. Updates to existing scene documents check the last known revision optimistically. An external writer can race that check, so coordinate writers to the same scene file. The game owns its existing actors, widgets, custom resources, and application state.
- **3D world** supports registered models, managed primitives, a live hierarchy, transforms, diffuse material color, registered cameras and lights, and project-relative `.scene3d.json` documents. Projection and picking use top-left-origin viewport pixels. Picking intersects world bounding boxes. Save and reopen preserve managed primitives and their hierarchy, including their links to registered host objects. Host models, cameras, and lights remain part of the game.
- **Media** supports bound `ModelInstance` animations, DefaultShader material recipes and slots, bound 2D `ParticleEffect` controls, live keyframe tracks, and Scene2D signals with explicitly registered callbacks.
- **Host** supports the current framebuffer as PNG, libGDX application logs, scene assertions, project-local file operations, a bridge-owned texture AssetManager for PNG and JPEG, preview play state, and supported graphics settings. Text writes are limited to `.txt`, `.json`, `.md`, and `.csv` under `assets/`. Java diagnostics use a compile-only javac pass over `src/main/java`. Use the game's normal build and restart workflow to load code changes.
- **Bridge settings** cover tool access, presets, and discovery. Keep the bridge in your local development build and point the client at a project you intend to inspect or edit.

Live verification covers macOS LWJGL3 desktop. Android, iOS, web, and desktop on other operating systems are outside the verified scope.
