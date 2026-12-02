// Generated from dsl/access.logic
// source-sha256=2fd3691cd15ee2b4bb15eedfff6a9600752e8b403f2f635292741d74225b432d
// Edit the source, then run biome generate.

function validateQueryValue(contract, value) {
  const type = contract.resultType;
  const valid = type === 'bool' ? typeof value === 'boolean'
    : type === 'number' ? typeof value === 'number' && Number.isFinite(value)
    : type === 'string' ? typeof value === 'string'
    : typeof value === 'string' && (contract.enumValues?.indexOf(value) ?? -1) >= 0;
  const bad = expected => Object.assign(new Error(`Fact ${contract.id}: expected ${expected}, received ${String(value)}`), { code: 'LOGIC_INPUT_CONTRACT', factId: contract.id, expected, actual: value });
  if (!valid) throw bad(type === 'number' ? 'finite number' : type);
  if (type === 'number' && contract.domain) {
    const { min, max, integer } = contract.domain;
    if ((min !== undefined && value < min) || (max !== undefined && value > max) || (integer && !Number.isSafeInteger(value))) throw bad(JSON.stringify(contract.domain));
  }
  return value;
}

function decision_allowTool(host) {
  // rule: recovery (priority 10)
  if (host.accessRecovery() === true) return true;
  // rule: strictWrites (priority 20)
  if ((host.accessSecurity() === "Strict") && (host.accessEffect() !== "RO")) return false;
  // rule: protectedDelete (priority 30)
  if ((host.accessSecurity() === "Standard") && (host.accessEffect() === "DEL") && (host.accessOverride() === "inherit")) return false;
  // rule: overrideAllow (priority 40)
  if (host.accessOverride() === "allow") return true;
  // rule: overrideDeny (priority 50)
  if (host.accessOverride() === "deny") return false;
  // rule: minimalWrites (priority 60)
  if ((host.accessPreset() === "Minimal") && (host.accessEffect() !== "RO")) return false;
  // rule: hideVisuals (priority 70)
  if ((host.accessPreset() !== "Full") && (host.accessVisual() === true)) return false;
  return true;
}

const __facts = Object.fromEntries([["access.recovery","bool","accessRecovery"],["access.security","enum","accessSecurity",["Standard","Strict","AllowAll"]],["access.effect","enum","accessEffect",["RO","RW","RW_IDEM","DEL"]],["access.override","enum","accessOverride",["inherit","allow","deny"]],["access.preset","enum","accessPreset",["Full","Minimal","NoVisuals"]],["access.visual","bool","accessVisual"]].map(([id, resultType, member, enumValues, domain]) => [id, { id, resultType, enumValues: enumValues ?? undefined, domain: domain ?? undefined, member }]));
function __capture(input, ids) {
  const host = Object.create(null);
  for (const id of ids) {
    const fact = __facts[id];
    if (typeof input?.[fact.member] !== 'function') throw Object.assign(new Error('Missing getter: ' + id), { code: 'LOGIC_INPUT_CONTRACT', factId: id });
    const value = validateQueryValue(fact, input[fact.member]());
    host[fact.member] = () => value;
  }
  return host;
}
export function allowTool(input) {
  const host = __capture(input, ["access.effect","access.override","access.preset","access.recovery","access.security","access.visual"]);
  return decision_allowTool(host);
}
const __values = values => Object.fromEntries(Object.entries(values ?? {}).map(([key, value]) => [key, () => value]));
export const policy = Object.freeze({ allowTool: input => allowTool(__values(input)) });
