# LWJGL3 desktop CLI examples

Launch the [bundled 3D fixture](../README.md#quickstart) and export `LIBGDX_MCP_PROJECT_PATH` from a second shell at the repository root. Leave its window open. The capture used the default 900×620 viewport on native macOS LWJGL3. Window dimensions affect projection and picking results.

## Terminal replay

![Animated terminal replay of five verified tasks](assets/cli-terminal.svg)

## Claude Desktop-style replay

The chat replay is illustrative, not a screenshot or a recorded Claude conversation. The tool results were captured through the same adapter over MCP stdio. The example assistant text shows one way to summarize those results.

![Illustrative Claude Desktop-style replay](assets/cli-claude.svg)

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
