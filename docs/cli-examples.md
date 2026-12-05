# LWJGL3 desktop CLI examples

The terminal replay uses the installed `lbiome` launcher. Captured transcripts retain the original `libgdx-mcp` spelling. Both names invoke the same CLI.

Launch the [bundled 3D fixture](../README.md#quickstart) and export `LIBGDX_MCP_PROJECT_PATH` from a second shell at the repository root. Leave its window open. The capture used the default 900×620 viewport on native macOS LWJGL3. Window dimensions affect projection and picking results.

## Claude Code via Bash

![Claude Code-style workflow replay](assets/claude-code-terminal.svg)

Illustrated from an actual Claude Code session. The prompts are verbatim and the replies summarize verified CLI results.

## Claude Desktop-style replay

![Illustrative Claude Desktop-style replay](assets/cli-claude.svg)

Illustrated Claude Desktop-style conversation showing the same CLI-verified workflow. This is not a recording of an MCP session.

## System-shell walkthrough

![Verified system-shell walkthrough](assets/cli-terminal.svg)

A system-shell walkthrough. The installed CLI has no built-in interactive prompt.

## Recorded workflow

The five requests below were sent in English to one Claude Code 2.1.337
print-mode session per project. The display is illustrated, not a screen
recording. Each collapsed turn includes the actual Bash calls and their
tool results, with trailing whitespace trimmed. No MCP servers were loaded
for this capture.

<details>
<summary>Prepare this workflow fixture</summary>

Follow the [libGDX setup](../README.md#quickstart) to start the bundled 3D
fixture and select its live world. Run from the isolated workspace described
below. Managed object IDs are generated at runtime and must be replaced with
the IDs from your own create results. The changes are in memory. Restart the
fixture to discard them.

</details>

<details>
<summary>1. Create a sphere named Checkpoint.</summary>

```sh
./libgdx-mcp call create_world_primitive '{"name":"Checkpoint","primitive":"sphere"}' --json
```

```text
{"id":"world-e6dc1ed9-117a-4edf-bfdd-310de2cd8feb","name":"Checkpoint","parent_id":null,"primitive":"sphere","managed":true,"children_count":0}
```

```sh
./libgdx-mcp tree --world --no-ids
```

```text
3D world [7 objects]
"Floor"
"Tower"
  "Rotor"
  "Beacon"
"Boulder"
"Pylon"
"Checkpoint"
```

</details>

<details>
<summary>2. Move Checkpoint to (2, 1, -3).</summary>

```sh
./libgdx-mcp call set_world_transform '{"id":"world-e6dc1ed9-117a-4edf-bfdd-310de2cd8feb","position":[2,1,-3]}' --json
```

```text
{"position":[2.0,1.0,-3.0],"rotation":[0.0,-0.0,0.0],"scale":[1.0,1.0,1.0],"sheared":false,"matrix":[1.0,0.0,0.0,0.0,0.0,1.0,0.0,0.0,0.0,0.0,1.0,0.0,2.0,1.0,-3.0,1.0],"space":"local"}
```

```sh
./libgdx-mcp call get_world_transform '{"id":"world-e6dc1ed9-117a-4edf-bfdd-310de2cd8feb"}' --json
```

```text
{"position":[2.0,1.0,-3.0],"rotation":[0.0,-0.0,0.0],"scale":[1.0,1.0,1.0],"sheared":false,"matrix":[1.0,0.0,0.0,0.0,0.0,1.0,0.0,0.0,0.0,0.0,1.0,0.0,2.0,1.0,-3.0,1.0],"space":"local"}
```

</details>

<details>
<summary>3. Make Checkpoint teal.</summary>

```sh
./libgdx-mcp call set_world_material '{"id":"world-e6dc1ed9-117a-4edf-bfdd-310de2cd8feb","color":[0,0.5,0.5,1]}' --json
```

```text
{"id":"world-e6dc1ed9-117a-4edf-bfdd-310de2cd8feb","materials":[{"slot":0,"id":"diffuse","color":[0.0,0.5,0.5,1.0]}]}
```

```sh
./libgdx-mcp call get_world_material '{"id":"world-e6dc1ed9-117a-4edf-bfdd-310de2cd8feb"}' --json
```

```text
{"id":"world-e6dc1ed9-117a-4edf-bfdd-310de2cd8feb","materials":[{"slot":0,"id":"diffuse","color":[0.0,0.5,0.5,1.0]}]}
```

</details>

<details>
<summary>4. Add a cone named Pointer under Checkpoint.</summary>

```sh
./libgdx-mcp call create_world_primitive '{"name":"Pointer","primitive":"cone","parent_id":"world-e6dc1ed9-117a-4edf-bfdd-310de2cd8feb"}' --json
```

```text
{"id":"world-971b2717-485a-48eb-9181-2d235053f3f4","name":"Pointer","parent_id":"world-e6dc1ed9-117a-4edf-bfdd-310de2cd8feb","primitive":"cone","managed":true,"children_count":0}
```

```sh
./libgdx-mcp tree --world --no-ids
```

```text
3D world [8 objects]
"Floor"
"Tower"
  "Rotor"
  "Beacon"
"Boulder"
"Pylon"
"Checkpoint"
  "Pointer"
```

</details>

<details>
<summary>5. Verify the position, color, and child.</summary>

```sh
./libgdx-mcp call get_world_transform '{"id":"world-e6dc1ed9-117a-4edf-bfdd-310de2cd8feb"}' --json
```

```text
{"position":[2.0,1.0,-3.0],"rotation":[0.0,-0.0,0.0],"scale":[1.0,1.0,1.0],"sheared":false,"matrix":[1.0,0.0,0.0,0.0,0.0,1.0,0.0,0.0,0.0,0.0,1.0,0.0,2.0,1.0,-3.0,1.0],"space":"local"}
```

```sh
./libgdx-mcp call get_world_material '{"id":"world-e6dc1ed9-117a-4edf-bfdd-310de2cd8feb"}' --json
```

```text
{"id":"world-e6dc1ed9-117a-4edf-bfdd-310de2cd8feb","materials":[{"slot":0,"id":"diffuse","color":[0.0,0.5,0.5,1.0]}]}
```

```sh
./libgdx-mcp tree --world --no-ids
```

```text
3D world [8 objects]
"Floor"
"Tower"
  "Rotor"
  "Beacon"
"Boulder"
"Pylon"
"Checkpoint"
  "Pointer"
```

</details>

## Captured Claude Code Bash calls

These five calls came from one Claude Code 2.1.337 print-mode session with
Bash enabled and no MCP servers. The transcript shows the actual commands and
tool results, not a simulated assistant response.

<details>
<summary>Prepare a disposable capture workspace</summary>

Follow the quickstart and open only the disposable fixture described above.
For these captures the installed CLI was linked into an otherwise empty
directory. From the repository root:

```sh
DEMO_DIR="$(mktemp -d)"
ln -s "$PWD/server/.venv/bin/libgdx-mcp" "$DEMO_DIR/libgdx-mcp"
cd "$DEMO_DIR"
```

Keep `LIBGDX_MCP_PROJECT_PATH` pointing to the bundled 3D fixture. The new box is added only to the running game. Close the game after the demo, or restart the fixture before repeating it.

</details>

<details>
<summary>1. Read the registered scene objects</summary>

```sh
./libgdx-mcp tree --world --no-ids
```

```text
3D world [6 objects]
"Floor"
"Tower"
  "Rotor"
  "Beacon"
"Boulder"
"Pylon"
```

</details>

<details>
<summary>2. Measure Tower bounds</summary>

```sh
./libgdx-mcp call get_world_bounds '{"id":"tower"}' --json --fields min,max
```

```text
{"min":[-1.3,0.0,-1.3],"max":[1.3,4.12,1.3]}
```

</details>

<details>
<summary>3. Read Rotor local position</summary>

```sh
./libgdx-mcp call get_world_transform '{"id":"rotor"}' --json --fields position,space
```

```text
{"position":[0.0,1.76,0.0],"space":"local"}
```

</details>

<details>
<summary>4. Create a temporary MarkerBox in the running fixture</summary>

```sh
./libgdx-mcp call create_world_primitive '{"name":"MarkerBox","primitive":"box"}'
```

```text
id: world-30656f4d-861a-4a6e-835a-44c18f7bcab6
name: MarkerBox
parent_id: null
primitive: box
managed: true
children_count: 0
```

</details>

<details>
<summary>5. Verify MarkerBox appears in the live hierarchy</summary>

```sh
./libgdx-mcp tree --world
```

```text
3D world [7 objects]
"Floor" [floor]
"Tower" [tower]
  "Rotor" [rotor]
  "Beacon" [beacon]
"Boulder" [boulder]
"Pylon" [pylon]
"MarkerBox" [world-30656f4d-861a-4a6e-835a-44c18f7bcab6]
```

</details>

<details>
<summary>1. Read registered objects and their parents</summary>

```sh
server/.venv/bin/libgdx-mcp tree --world --no-ids
```

```text
3D world [6 objects]
"Floor"
"Tower"
  "Rotor"
  "Beacon"
"Boulder"
"Pylon"
```

</details>


<details>
<summary>2. Read the Rotor position in local space</summary>

```sh
server/.venv/bin/libgdx-mcp call get_world_transform '{"id":"rotor"}'   --json --fields position,space
```

```text
{"position":[0.0,1.76,0.0],"space":"local"}
```

</details>


<details>
<summary>3. Measure the Tower world bounds</summary>

```sh
server/.venv/bin/libgdx-mcp call get_world_bounds '{"id":"tower"}'   --json --fields min,max
```

```text
{"min":[-1.3,0.0,-1.3],"max":[1.3,4.12,1.3]}
```

</details>


<details>
<summary>4. Project the world origin through the main camera</summary>

```sh
server/.venv/bin/libgdx-mcp call project_world_point   '{"point":[0,0,0],"camera_id":"main"}' --json
```

```text
{"camera_id":"main","screen":[450.0,350.28503,0.9952451],"visible":true}
```

</details>


<details>
<summary>5. Identify the model under the center pixel</summary>

```sh
server/.venv/bin/libgdx-mcp call pick_world_object   '{"x":450,"y":310,"camera_id":"main"}' --json
```

```text
{"camera_id":"main","id":"tower","point":[0.56664944,1.3541899,0.85],"distance":14.183114}
```

</details>

## Captured MCP responses

The CLI can add presentation labels or format a result differently. These are
the actual text responses behind the illustrative chat replay.

<details>
<summary>Read registered objects and their parents</summary>

```text
3D world [6 objects]
"Floor"
"Tower"
  "Rotor"
  "Beacon"
"Boulder"
"Pylon"
```

</details>

<details>
<summary>Read the Rotor position in local space</summary>

```text
{"position":[0.0,1.76,0.0],"space":"local"}
```

</details>

<details>
<summary>Measure the Tower world bounds</summary>

```text
{"min":[-1.3,0.0,-1.3],"max":[1.3,4.12,1.3]}
```

</details>

<details>
<summary>Project the world origin through the main camera</summary>

```text
{"camera_id":"main","screen":[450.0,350.28503,0.9952451],"visible":true}
```

</details>

<details>
<summary>Identify the model under the center pixel</summary>

```text
{"camera_id":"main","id":"tower","point":[0.56664944,1.3541899,0.85],"distance":14.183114}
```

</details>
