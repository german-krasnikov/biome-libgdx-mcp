// Specialize the compiled, closed-domain Biome decision for a JVM runtime without a JS engine.
import {allowTool} from './generated/access.mjs';
import {dirname, resolve} from 'node:path';
import {fileURLToPath, pathToFileURL} from 'node:url';
const {loadContract} = await import(pathToFileURL(resolve(dirname(process.argv[2]), 'host.mjs')));
const {contract} = await loadContract(fileURLToPath(new URL('./access.contract', import.meta.url)));
const inputs = contract.facts;
const allow = [];
function visit(index, args, tuple) {
    if (index === inputs.length) {
        if (allowTool(args)) allow.push(tuple.join('|'));
        return;
    }
    const fact = inputs[index];
    for (const value of fact.enumValues ?? [false, true]) {
        visit(index + 1, {...args, [fact.binding.member]: () => value}, [...tuple, value]);
    }
}
visit(0, {}, []);
console.log(JSON.stringify({facts: inputs.map(fact => fact.id), allow}, null, 2));
