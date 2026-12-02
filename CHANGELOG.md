# Changelog

## [Unreleased]

### Added

- Embedded libGDX 1.14.2 desktop runtime and Python MCP stdio server with project-scoped discovery, restart recovery, and a `libgdx-mcp` CLI.
- A 135-tool catalog for live Scene2D editing and verification, bound media, project host services, framebuffer capture, and bridge settings.
- A native LWJGL3 fixture and live suites that exercise all 135 original tools over loopback and MCP stdio and verify isolation across simultaneous projects.
- Added 21 native 3D world tools and a separate LWJGL3 fixture for registered models, transforms, materials, cameras, lights, bounds, picking, and managed scene documents.
- Made the four-tool compact MCP profile the default. Use `libgdx-mcp serve --profile full` for the individual typed tools. The CLI adds filtered discovery, single-tool help, bounded scene trees, and JSON tool calls.
