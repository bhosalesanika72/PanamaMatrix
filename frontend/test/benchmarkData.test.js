import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';
import { parseCsv } from '../src/benchmarkData.js';

const headers = [
  'Implementation', 'Elements', 'Average_ns', 'Minimum_ns', 'Maximum_ns',
  'Throughput_ops_s', 'Speedup', 'Heap_used_bytes', 'GC_count_delta',
  'GC_time_ms_delta', 'Results_match', 'Median_ns', 'P95_ns', 'StdDev_ns',
  'Bandwidth_MB_s',
];
const row = [
  'Heap + Scalar', '1000', '200', '100', '300', '5000000', '1', '0',
  '0', '0', 'true', '150', '300', '25', '12',
];

test('parses the checked-in benchmark measurements', async () => {
  const csv = await readFile(new URL('../public/data/module4-results.csv', import.meta.url), 'utf8');
  const results = parseCsv(csv);

  assert.ok(results.length > 0);
  assert.ok(results.every((result) => Number.isFinite(result.averageNs)));
  assert.ok(results.every((result) => Number.isFinite(result.throughput)));
});

test('reports malformed and non-finite benchmark rows instead of displaying them', () => {
  const malformed = `${headers.join(',')}\n${row.slice(0, -1).join(',')}`;
  const nonFinite = [...row];
  nonFinite[2] = 'Infinity';

  assert.throws(() => parseCsv(''), /CSV is empty/);
  assert.throws(() => parseCsv('Implementation,Elements'), /missing required columns/);
  assert.throws(() => parseCsv(malformed), /row 2 has 14 fields; expected 15/);
  assert.throws(() => parseCsv(`${headers.join(',')}\n${nonFinite.join(',')}`),
    /invalid "Average_ns" value/);
});

test('supports older report files without optional distribution columns', () => {
  const legacyHeaders = headers.slice(0, 11);
  const legacyRow = row.slice(0, 11);
  const results = parseCsv(`${legacyHeaders.join(',')}\n${legacyRow.join(',')}`);

  assert.equal(results[0].medianNs, results[0].averageNs);
  assert.equal(results[0].p95Ns, results[0].maximumNs);
  assert.equal(results[0].stdDevNs, 0);
  assert.equal(results[0].bandwidthMBps, 0);
});
