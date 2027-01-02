export function parseCsv(text) {
  const normalizedText = text.replace(/^\uFEFF/, '').trim();
  if (!normalizedText) {
    throw new Error('The benchmark CSV is empty.');
  }

  const [headerLine, ...lines] = normalizedText.split(/\r?\n/);
  const headers = parseCsvLine(headerLine);
  const requiredHeaders = [
    'Implementation', 'Elements', 'Average_ns', 'Minimum_ns', 'Maximum_ns',
    'Throughput_ops_s', 'Speedup', 'Heap_used_bytes', 'GC_count_delta',
    'GC_time_ms_delta', 'Results_match',
  ];
  const missingHeaders = requiredHeaders.filter((header) => !headers.includes(header));
  if (missingHeaders.length) {
    throw new Error(`The benchmark CSV is missing required columns: ${missingHeaders.join(', ')}.`);
  }

  return lines.filter((line) => line.trim()).map((line, index) => {
    const values = parseCsvLine(line);
    const rowNumber = index + 2;
    if (values.length !== headers.length) {
      throw new Error(`Benchmark CSV row ${rowNumber} has ${values.length} fields; expected ${headers.length}.`);
    }
    const row = Object.fromEntries(headers.map((key, valueIndex) => [key, values[valueIndex]]));
    const readNumber = (key, fallback) => {
      if ((row[key] === undefined || row[key].trim() === '') && fallback !== undefined) {
        return fallback;
      }
      if (row[key] === undefined || row[key].trim() === '') {
        throw new Error(`Benchmark CSV row ${rowNumber} is missing "${key}".`);
      }
      const value = Number(row[key]);
      if (!Number.isFinite(value)) {
        throw new Error(`Benchmark CSV row ${rowNumber} has an invalid "${key}" value.`);
      }
      return value;
    };
    const implementation = row.Implementation?.trim();
    if (!implementation) {
      throw new Error(`Benchmark CSV row ${rowNumber} is missing an implementation name.`);
    }
    if (!['true', 'false'].includes(row.Results_match?.toLowerCase())) {
      throw new Error(`Benchmark CSV row ${rowNumber} has an invalid "Results_match" value.`);
    }

    const averageNs = readNumber('Average_ns');
    const minimumNs = readNumber('Minimum_ns');
    const maximumNs = readNumber('Maximum_ns');
    const elements = readNumber('Elements');
    const medianNs = readNumber('Median_ns', averageNs);
    const p95Ns = readNumber('P95_ns', maximumNs);
    const stdDevNs = readNumber('StdDev_ns', 0);
    const throughput = readNumber('Throughput_ops_s');
    const bandwidthMBps = readNumber('Bandwidth_MB_s', 0);
    const speedup = readNumber('Speedup');
    const heapBytes = readNumber('Heap_used_bytes');
    const gcCount = readNumber('GC_count_delta');
    const gcTimeMs = readNumber('GC_time_ms_delta');
    if (!Number.isInteger(elements) || elements < 0 || minimumNs <= 0 || averageNs <= 0
      || maximumNs < averageNs || averageNs < minimumNs || medianNs <= 0
      || p95Ns < medianNs || stdDevNs < 0 || throughput < 0 || bandwidthMBps < 0
      || speedup <= 0 || heapBytes < 0 || gcCount < 0 || gcTimeMs < 0) {
      throw new Error(`Benchmark CSV row ${rowNumber} contains an out-of-range measurement.`);
    }
    return {
      implementation,
      elements,
      averageNs,
      minimumNs,
      maximumNs,
      medianNs,
      p95Ns,
      stdDevNs,
      throughput,
      bandwidthMBps,
      speedup,
      heapBytes,
      gcCount,
      gcTimeMs,
      resultsMatch: row.Results_match.toLowerCase() === 'true',
    };
  });
}

function parseCsvLine(line) {
  const fields = [];
  let value = '';
  let quoted = false;
  for (let index = 0; index < line.length; index += 1) {
    const character = line[index];
    if (character === '"' && line[index + 1] === '"' && quoted) {
      value += '"';
      index += 1;
    } else if (character === '"') {
      quoted = !quoted;
    } else if (character === ',' && !quoted) {
      fields.push(value);
      value = '';
    } else {
      value += character;
    }
  }
  if (quoted) {
    throw new Error('The benchmark CSV contains an unterminated quoted field.');
  }
  fields.push(value);
  return fields;
}
