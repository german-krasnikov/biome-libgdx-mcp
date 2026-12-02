// Generated from dsl/access.logic
// source-sha256=2fd3691cd15ee2b4bb15eedfff6a9600752e8b403f2f635292741d74225b432d
// Edit the source, then run biome generate.

export interface AllowToolInput { readonly accessEffect: "RO" | "RW" | "RW_IDEM" | "DEL"; readonly accessOverride: "inherit" | "allow" | "deny"; readonly accessPreset: "Full" | "Minimal" | "NoVisuals"; readonly accessRecovery: boolean; readonly accessSecurity: "Standard" | "Strict" | "AllowAll"; readonly accessVisual: boolean; }
export type AllowToolValue = boolean;
export function allowTool(input: { accessEffect(): "RO" | "RW" | "RW_IDEM" | "DEL"; accessOverride(): "inherit" | "allow" | "deny"; accessPreset(): "Full" | "Minimal" | "NoVisuals"; accessRecovery(): boolean; accessSecurity(): "Standard" | "Strict" | "AllowAll"; accessVisual(): boolean; }): AllowToolValue;
export interface Policy { allowTool(input: AllowToolInput): AllowToolValue; }
export declare const policy: Policy;
