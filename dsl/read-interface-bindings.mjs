// The shared projection omits IFACE. Read it from the same validated compiler bindings.
import { dirname, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';

const [cli, core, ...files] = process.argv.slice(2);
const { readSurfaceSource } = await import(pathToFileURL(resolve(dirname(cli), 'support/render-surface.mjs')));
const entries = [];
for (const file of files) {
    for (const use of readSurfaceSource(file, { dir: core, constructDirs: ['constructs'] })) {
        const index = use.itemKinds.indexOf('IFACE');
        if (index >= 0) entries.push([use.head.get('name').raw, use.items[index].get('iface').raw]);
    }
}
process.stdout.write(JSON.stringify(Object.fromEntries(entries)));
