# Batch scene commands in libGDX

Use `execute_batch` with a `commands` array of up to 64 objects. Each object has a tool name in `cmd` and an optional `args` object. Use literal arguments. Results follow command order. This workflow targets the Scene2D Stage.

## Read the Stage

In the full MCP profile call `execute_batch` with these arguments.

```json
{"commands":[{"cmd":"get_scene_tree","args":{"depth":1,"format":"json","max_nodes":20}},{"cmd":"get_scene_statistics"}]}
```

In the compact profile pass those arguments as `args` to `edit_game_tool` with `tool: "execute_batch"` and `output: "json"`. The dispatcher classifies the batch tool as a write even when all commands are reads.

```sh
libgdx-mcp call execute_batch '{"commands":[{"cmd":"get_scene_tree","args":{"depth":1,"format":"json","max_nodes":20}},{"cmd":"get_scene_statistics"}]}' --json
```

## Edit and undo on a disposable Stage

Choose a movable actor ID from the tree. Record its position with `get_local_transform` using the actor ID as `path`.

```json
{"commands":[{"cmd":"set_transform","args":{"path":"ACTOR_ID","transform":{"position":[4,5]}}},{"cmd":"get_local_transform","args":{"path":"ACTOR_ID"}}]}
```

Replace both occurrences of `ACTOR_ID` and send the batch as above. libGDX supports mixing Scene2D reads and supported property edits. Verify that `results[1].position` is `[4,5]`, call `undo` once, then read the transform again to check that the original position returned. In compact MCP use `edit_game_tool` for undo and `read_game_tool` for inspection. If the batch reports `batch_rollback_failed`, inspect the Stage before deciding whether to retry.
