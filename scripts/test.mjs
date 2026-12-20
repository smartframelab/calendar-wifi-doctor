import { readFileSync } from 'node:fs';
import assert from 'node:assert/strict';
const catalog = JSON.parse(readFileSync(new URL('../shared/catalog.json', import.meta.url)));
const { devices, stages, outcomes, routers, results } = catalog;
assert.equal(catalog.version, 2);
assert.ok(Number.isFinite(Date.parse(catalog.checked)));
assert.equal(new Set(devices.map(d => d.name)).size, devices.length);
assert.equal(stages.length, 3);
assert.deepEqual(outcomes, ['Not checked', 'Worked', 'Failed', 'Intermittent']);
assert.equal(Object.keys(results).length, 64);
for (const a of outcomes.keys()) for (const b of outcomes.keys()) for (const c of outcomes.keys()) {
  const result = results[[a,b,c].join('')];
  assert.ok(result?.length);
  assert.doesNotMatch(result, /browser/i);
}
assert.match(results['212'], /hotspot worked.*home retry failed/i);
assert.match(results['211'], /home delivery recovered/i);
for (const item of devices) {
  assert.deepEqual(Object.keys(item).sort(), ['band','name']);
  assert.ok(item.name && item.name.length <= 80);
  assert.ok(['dual', 'single', 'unknown', 'listed24'].includes(item.band));

  const url = new URL('https://smartframelab.com/tools/wifi-compatibility/');
  url.searchParams.set('q', item.name);
  assert.equal(new URL(url.href).searchParams.get('q'), item.name);
}
for (const item of routers) {
  assert.deepEqual(Object.keys(item), ['name']);
  assert.ok(item.name);
}
assert.deepEqual(Object.keys(catalog).sort(), ['checked','devices','outcomes','results','routers','stages','version']);
assert.doesNotMatch(JSON.stringify(catalog), /https?:/i);
console.log(devices.length, 'devices,', routers.length-1, 'router/provider profiles plus fallback, 64 outcomes OK');
