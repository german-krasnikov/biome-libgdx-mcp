# Biome libGDX MCP

**Change objects in your running libGDX game, then read the new values back.**

libGDX MCP server and CLI: inspect and edit Scene2D UI and 3D from Claude Code, other MCP clients or a terminal. You add a Java library to your game. It sees your Scene2D stage and registered 3D models, not sprites you draw yourself.

libGDX 1.14.2 desktop games · tested live on macOS · runs on your computer · free, MIT license

[![Stop restarting the game to move one object. A libGDX game window with a tower, a boulder and a cone. A dotted path leads from a dashed circle inside the tower, marked "started here", to a teal ball with a white collar. A card lists what the game returned for the ball: position 2, 1, -3, color 0, 0.5, 0.5, 1 and a child named Pointer.](docs/assets/film.svg)](docs/cli-examples.md#recorded-workflow)

Illustration of a recorded Claude Code run that used Biome's command line. The new sphere started hidden inside the tower. Camera and colors differ from the real window. [See the requests, commands and replies](docs/cli-examples.md#recorded-workflow).

[Quickstart](#quickstart) · [Use it in your game](docs/integration.md) · [Docs](https://german-krasnikov.github.io/biome-libgdx-mcp/) · [Play libGDX browser games](https://german-krasnikov.github.io/biome-html/libgdx/)

## Quickstart

Try the bundled 3D game, not your own project. You need a Mac, Git, JDK 21 and [uv](https://docs.astral.sh/uv/) (it installs Python).

**1. Start the game.** In a terminal:

```sh
git clone https://github.com/german-krasnikov/biome-libgdx-mcp.git
cd biome-libgdx-mcp
uv sync --project server --locked
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
./gradlew :test-project-3d:run
```

A window opens with a tower, a red-orange boulder and a purple cone. The first run downloads Python packages, Gradle and libGDX, so give it a few minutes. Leave the window open. This terminal stays busy while the game runs.

**If Gradle stops** with a message about `languageVersion=21`, install a JDK 21 and run the last two lines again.

**2. Recolor the boulder.** Open a second terminal in the folder where you ran `git clone`:

```sh
cd biome-libgdx-mcp
export LIBGDX_MCP_PROJECT_PATH="$(pwd -P)/test-project-3d"
server/.venv/bin/lbiome call set_world_material '{"id":"boulder","color":[0,0.5,0.5,1]}' --json
```

The boulder turns teal while the game keeps running. 3D edits have no undo, so restart the game to get the old color back. The reply ends with the new color:

```text
{"id":"boulder","materials":[{"slot":0,"id":"mtl6","color":[0.0,0.5,0.5,1.0]}]}
```

**If you see `No live libGDX runtime discovery record`**, the game is not running or `LIBGDX_MCP_PROJECT_PATH` points to the wrong folder. For other errors, run `server/.venv/bin/lbiome doctor` and read `last_error`.

### Connect your AI client

Keep the game running. From the `biome-libgdx-mcp` folder, add the server to Claude Code:

```sh
claude mcp add libgdx \
  --env LIBGDX_MCP_PROJECT_PATH="$(pwd -P)/test-project-3d" \
  -- "$(pwd -P)/server/.venv/bin/lbiome" serve
```

Start Claude Code in the same folder and ask: "Turn the boulder blue, then read its color back."

<details>
<summary>Other MCP clients, or Claude Code without MCP</summary>

The recorded run used no MCP server. To work that way, start Claude Code in the terminal from step 2 and paste:

```text
Use server/.venv/bin/lbiome to turn the boulder blue, then read its color back.
```

For another MCP client, add this local stdio server to your client's configuration. Replace both paths with absolute paths on your computer. The project path is the folder of the game you started.

```json
{
  "mcpServers": {
    "libgdx": {
      "command": "/path/to/biome-libgdx-mcp/server/.venv/bin/lbiome",
      "args": ["serve"],
      "env": {
        "LIBGDX_MCP_PROJECT_PATH": "/path/to/biome-libgdx-mcp/test-project-3d"
      }
    }
  }
}
```

</details>

## What you can ask for

Paste these into your client while the bundled 3D game runs. The [tool catalog](docs/tools.md) lists the rest.

- **Tune the camera.** "Set the main camera's field of view to 61." It starts at 50.
- **Find what is under a pixel.** "Which object is at pixel 450, 310?" In the default window the answer is `"id":"tower"`. Picking uses bounding boxes, not exact shapes.
- **Try a shape in the world.** "Create a box named Crate, move it to (2, 1, 0) and make it orange."
- **See what the player sees.** "Take a screenshot of the game."
- **Play an animation.** "Play the rotor's spin animation."

**Scene2D UI, with undo.** "Move the marker 40 units right, then undo it." This needs the 2D sample: run `./gradlew :test-project:run` instead of the 3D game. In Claude Code, run `claude mcp remove libgdx`, then add it again with `test-project` as the folder.

## Tune it live, then keep the values

Try values while the game runs. When one looks right, copy what the game returned into your Java code:

```java
// "position":[2.0,1.0,-3.0]
checkpoint.transform.setToTranslation(2, 1, -3);
// "color":[0.0,0.5,0.5,1.0]
checkpoint.materials.get(0).set(
    ColorAttribute.createDiffuse(0, 0.5f, 0.5f, 1));
```

The comments are replies from the recorded run. You or your coding agent writes the Java. Until then, a 3D edit lasts only while the game runs. Only 3D shapes that Biome created can be saved (`save_world_scene`) and reopened (`open_world_scene`).

## Use it in your own game

1. Copy the Gradle and Java code from the [integration guide](docs/integration.md). It adds the runtime from your clone and calls it in `create()`, `render()` and `dispose()`.
2. Choose what Biome can see: the Scene2D `Stage` you pass in, and the 3D models, cameras and lights you register. Objects drawn only with a `SpriteBatch` are not listed.

## How it works

[![You ask for a teal Checkpoint. Biome changes it between two frames of your running game, reads the color back and returns 0, 0.5, 0.5.](docs/assets/how-it-works.svg)](docs/integration.md)

1. You ask in an MCP client, or type an `lbiome` command yourself.
2. Biome finds the running game through a small file in the project folder and connects to it on your computer.
3. A Java library inside your game applies the change on the render thread, between two frames.
4. The game replies with the new values. If the reply to a change is lost, Biome reports the result as unknown and tells the client to read the state before it tries again.

## Limits and safety

- **Your code stays as it is.** Biome edits objects in memory. To hot reload Java, use [HotswapAgent](https://github.com/HotswapProjects/HotswapAgent).
- **Undo.** Scene2D node edits: up to 64 steps. 3D edits, timelines and actor actions: none.
- **What can be edited.** Shapes Biome creates, registered 3D models (transform, diffuse color), cameras and lights, plain Scene2D actors and groups, some `Image` and `Label` properties. Timelines can change any `Stage` actor.
- **3D objects your code moves.** Biome does not notice these moves. It reports the position from registration or its own last edit. If your code keeps setting the transform, the edit is lost.
- **Deleting.** Five delete tools are off by default. A client can turn them on, so this is not a sandbox.
- **Network.** The game listens only on `127.0.0.1` and needs a random token, new for each run. Use it only in development builds.
- **Files.** The text-file tool writes only `.txt`, `.json`, `.md` and `.csv` files under `assets/`. Scene and settings files can go elsewhere in the project.
- **Tested** live on macOS with LWJGL3 and JDK 21, the 3D tools on December 5, 2026 ([record](docs/verification.md)). The [3D test](tests/live_3d.py) recolors the boulder and checks that the rendered frame changed. Windows, Linux, mobile and web are not verified.

## Command and MCP options

By default your MCP client loads four tools that reach all 156 engine tools: search, help, read and edit.

<details>
<summary>Commands for finding tools, large scenes, repeated reads and batches</summary>

```sh
# Work without a running game
server/.venv/bin/lbiome list world                      # find tools by name
server/.venv/bin/lbiome describe set_world_transform    # arguments of one tool
server/.venv/bin/lbiome skills libgdx-batch             # guide: several Scene2D edits in one transaction

# Read the scene (leave out --world for Scene2D)
server/.venv/bin/lbiome tree --world --depth 2 --limit 20 --ids
server/.venv/bin/lbiome tree --world --summary          # counts only
server/.venv/bin/lbiome tree --world --children --root tower --limit 50 --json
# For the next page, add --cursor with the returned next_cursor.
# If objects were added, removed or reordered, start again without it.

# Return only some fields, and skip results that did not change
server/.venv/bin/lbiome call get_world_transform '{"id":"tower"}' --fields position --etag
# Repeat the same command with --if-none-match and the returned etag.

# Save a screenshot to a new file
server/.venv/bin/lbiome call screenshot_game '{}' --image ./capture.png

# MCP server that lists all 156 tools one by one
server/.venv/bin/lbiome serve --profile full
```

Set LIBGDX_MCP_PORT only if you gave the game a fixed port. By default the port is chosen automatically. The older command name libgdx-mcp still works in place of lbiome.

</details>

## Documentation

| Goal | Page |
|---|---|
| Read recorded runs with every command and reply | [CLI examples](docs/cli-examples.md) |
| Look up one of the 156 tools, 21 of them for the 3D world | [Tool catalog](docs/tools.md) |
| See what was tested, where and when | [Verification](docs/verification.md) |

## Contributing

Start with the [developer guide](AI/README.md). It lists the setup and the checks that open no game window.

## More from Biome

| Repository | What it does |
|---|---|
| [unity-biome-mcp](https://github.com/german-krasnikov/unity-biome-mcp) | Edit and playtest an open Unity project from an AI client, a terminal or a chat in the editor |
| [biome-godot-mcp](https://github.com/german-krasnikov/biome-godot-mcp) | Read and edit an open Godot .NET scene from an AI client or a terminal |
| [biome-cocos-mcp](https://github.com/german-krasnikov/biome-cocos-mcp) | Edit Cocos Creator scenes and assets from an MCP client or a terminal |
| [biome-html](https://github.com/german-krasnikov/biome-html) | Play the browser games built with these engines (they do not connect to Biome) |

## License

[MIT](LICENSE). The Gradle Wrapper stays under the [Apache License 2.0](gradle/wrapper/LICENSE).
