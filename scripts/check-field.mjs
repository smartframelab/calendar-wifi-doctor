import { readFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';
import assert from 'node:assert/strict';

const cases = ['activation','event','hotspot','cleanup'];
const checks = ['browserImport','androidAgent','routeChange','guestAndPortal','vpn',
  'permissionRecovery','talkBack','voiceOver','redaction'];
const present = value => typeof value === 'string' && value.trim().length > 0;
function dated(day) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) return false;
  const time = Date.parse(day);
  return Number.isFinite(time) && time <= Date.now() &&
    new Date(time).toISOString().slice(0,10) === day;
}
export function missingEvidence(record) {
  const rows = Array.isArray(record?.displays) ? record.displays : [];
  const missing = checks.filter(key => record?.checks?.[key] !== true);
  const brands = new Set();
  const evidence = new Set();
  for (const [i, row] of rows.entries()) {
    const valid = ['brand','model','firmware','evidence'].every(k => present(row?.[k])) &&
      dated(row.date) && cases.every(k => row[k] === true);
    if (!valid || evidence.has(row.evidence.trim())) {
      missing.push('display ' + (i+1));
      continue;
    }
    brands.add(row.brand.trim().toLowerCase());
    evidence.add(row.evidence.trim());
  }
  if (brands.size < 2) missing.push('two distinct calendar brands');
  return missing;
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  if (process.argv[2] === '--self-test') {
    const row = {brand:'A', model:'Test', firmware:'fixture', date:'2025-01-01', evidence:'one',
      ...Object.fromEntries(cases.map(k => [k,true]))};
    const fixture = {displays:[row,{...row,brand:'B',evidence:'two'}],
      checks:Object.fromEntries(checks.map(k => [k,true]))};
    assert.deepEqual(missingEvidence(fixture),[]);
    assert.ok(missingEvidence({}).length);
    for (const change of [{brand:' a '},{evidence:'one'},{cleanup:false},{date:'2025-02-29'},null]) {
      assert.ok(missingEvidence({...fixture,displays:[row,change && {...fixture.displays[1],...change}]}).length);
    }
    assert.deepEqual(missingEvidence({...fixture,checks:{...fixture.checks,voiceOver:false}}),['voiceOver']);
    console.log('Field evidence validator self-test passed using fixtures.');
  } else {
    try {
      const record = process.argv[2] ? JSON.parse(readFileSync(process.argv[2],'utf8')) : {};
      const missing = missingEvidence(record);
      if (missing.length) {
        console.error('Field validation pending · ' + missing.join(', '));
        process.exitCode = 1;
      } else console.log('Required fields present. Review the original evidence separately.');
    } catch {
      console.error('Could not read a valid private evidence file.');
      process.exitCode = 1;
    }
  }
}
