import { useCallback, useEffect, useMemo, useState } from 'react';

const API_BASE = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '');

const pages = [
  { id: 'overview', label: 'Dashboard', icon: 'grid' },
  { id: 'pricing', label: 'Option Pricing', icon: 'sliders' },
  { id: 'benchmarks', label: 'Performance Benchmark', icon: 'chart' },
  { id: 'memory', label: 'Memory Analysis', icon: 'memory' },
  { id: 'about', label: 'About Project', icon: 'info' },
];

const sizeOptions = [1000, 10000, 100000, 1000000];
const implementationOrder = [
  'Heap + Scalar',
  'Heap + SIMD',
  'Off-Heap + Scalar',
  'Off-Heap + SIMD',
  'Native C',
];
const memoryOrder = [
  'Heap memory copy',
  'Heap array copy (reuse)',
  'Off-heap memory copy',
  'Off-heap bulk copy (reuse)',
];
const colors = {
  'Heap + Scalar': '#91a3b8',
  'Heap + SIMD': '#b3a1ff',
  'Off-Heap + Scalar': '#49d6b2',
  'Off-Heap + SIMD': '#59a8ff',
  'Native C': '#f4b860',
  'Heap memory copy': '#91a3b8',
  'Heap array copy (reuse)': '#b3a1ff',
  'Off-heap memory copy': '#49d6b2',
  'Off-heap bulk copy (reuse)': '#59a8ff',
};

function Icon({ name, size = 18 }) {
  const shared = {
    width: size,
    height: size,
    viewBox: '0 0 24 24',
    fill: 'none',
    stroke: 'currentColor',
    strokeWidth: 1.7,
    strokeLinecap: 'round',
    strokeLinejoin: 'round',
    'aria-hidden': true,
  };
  const paths = {
    grid: <><rect x="3.5" y="3.5" width="7" height="7" rx="1.5" /><rect x="13.5" y="3.5" width="7" height="7" rx="1.5" /><rect x="3.5" y="13.5" width="7" height="7" rx="1.5" /><rect x="13.5" y="13.5" width="7" height="7" rx="1.5" /></>,
    sliders: <><path d="M4 7h9m4 0h3M4 17h3m4 0h9" /><circle cx="15" cy="7" r="2" /><circle cx="9" cy="17" r="2" /></>,
    chart: <><path d="M4 19V5m0 14h17" /><path d="m7 15 4-4 3 2 6-7" /><path d="M17 6h3v3" /></>,
    arrow: <><path d="M5 12h14m-6-6 6 6-6 6" /></>,
    refresh: <><path d="M20 7v5h-5" /><path d="M4.8 9A7.5 7.5 0 0 1 18 6l2 2M4 17v-5h5" /><path d="M19.2 15A7.5 7.5 0 0 1 6 18l-2-2" /></>,
    check: <path d="m5 12 4 4L19 6" />,
    clock: <><circle cx="12" cy="12" r="8.5" /><path d="M12 7v5l3.5 2" /></>,
    bolt: <path d="m13 2-9 12h7l-1 8 10-13h-7l1-7Z" />,
    memory: <><rect x="5" y="5" width="14" height="14" rx="2" /><path d="M9 9h6v6H9zM9 2v3m6-3v3M9 19v3m6-3v3M2 9h3m-3 6h3m14-6h3m-3 6h3" /></>,
    info: <><circle cx="12" cy="12" r="9" /><path d="M12 11v5m0-8h.01" /></>,
  };
  return <svg {...shared}>{paths[name] ?? paths.grid}</svg>;
}

function parseCsv(text) {
  const [headerLine, ...lines] = text.trim().split(/\r?\n/);
  const headers = parseCsvLine(headerLine);
  return lines.filter(Boolean).map((line) => {
    const values = parseCsvLine(line);
    return Object.fromEntries(headers.map((key, index) => [key, values[index]]));
  }).map((row) => {
    const averageNs = Number(row.Average_ns);
    const maximumNs = Number(row.Maximum_ns);
    return {
      implementation: row.Implementation,
      elements: Number(row.Elements),
      averageNs,
      minimumNs: Number(row.Minimum_ns),
      maximumNs,
      medianNs: row.Median_ns ? Number(row.Median_ns) : averageNs,
      p95Ns: row.P95_ns ? Number(row.P95_ns) : maximumNs,
      stdDevNs: row.StdDev_ns ? Number(row.StdDev_ns) : 0,
      throughput: Number(row.Throughput_ops_s),
      bandwidthMBps: row.Bandwidth_MB_s ? Number(row.Bandwidth_MB_s) : 0,
      speedup: Number(row.Speedup),
      heapBytes: Number(row.Heap_used_bytes),
      gcCount: Number(row.GC_count_delta),
      gcTimeMs: Number(row.GC_time_ms_delta),
      resultsMatch: row.Results_match === 'true',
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
  fields.push(value);
  return fields;
}

function formatNumber(value, maximumFractionDigits = 1) {
  return new Intl.NumberFormat('en-US', { maximumFractionDigits }).format(value);
}

function formatSize(value) {
  return value >= 1000000 ? `${value / 1000000}M` : `${value / 1000}K`;
}

function formatDuration(ns) {
  return ns / 1000000 < 1
    ? `${formatNumber(ns / 1000, 1)} μs`
    : `${formatNumber(ns / 1000000, 2)} ms`;
}

function formatBandwidth(mbps) {
  if (!mbps || Number.isNaN(mbps)) return '—';
  return `${formatNumber(mbps / 1024, 2)} GB/s`;
}

function isMemoryRow(row) {
  const name = row.implementation.toLowerCase();
  return name.includes('memory copy') || name.includes('array copy') || name.includes('bulk copy');
}

function sortByOrder(rows, order) {
  return [...rows].sort((a, b) => {
    const indexA = order.indexOf(a.implementation);
    const indexB = order.indexOf(b.implementation);
    return (indexA === -1 ? 999 : indexA) - (indexB === -1 ? 999 : indexB);
  });
}

function useBenchmarkData() {
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [refreshKey, setRefreshKey] = useState(0);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    fetch(`/data/module4-results.csv?v=${refreshKey}`)
      .then((response) => {
        if (!response.ok) throw new Error(`Request failed with status ${response.status}`);
        return response.text();
      })
      .then((data) => {
        if (active) setRows(parseCsv(data));
      })
      .catch((requestError) => {
        if (active) {
          setError(`Could not load the benchmark snapshot: ${requestError.message}`);
          setRows([]);
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => { active = false; };
  }, [refreshKey]);

  const refresh = useCallback(() => setRefreshKey((value) => value + 1), []);
  return { rows, loading, error, refresh };
}

function MetricCard({ label, value, detail, icon, tone = 'blue' }) {
  return (
    <article className="metric-card">
      <div className={`metric-icon ${tone}`}><Icon name={icon} /></div>
      <div className="metric-copy">
        <span className="metric-label">{label}</span>
        <strong>{value}</strong>
        <span className="metric-detail">{detail}</span>
      </div>
    </article>
  );
}

function SectionTitle({ eyebrow, title, description, action }) {
  return (
    <div className="section-title">
      <div>
        {eyebrow && <span className="eyebrow">{eyebrow}</span>}
        <h2>{title}</h2>
        {description && <p>{description}</p>}
      </div>
      {action}
    </div>
  );
}

function BenchmarkChart({ rows, metric, selectedSize }) {
  const results = sortByOrder(
    rows.filter((row) => row.elements === selectedSize && implementationOrder.includes(row.implementation)),
    implementationOrder
  );
  const valueFor = (row) => metric === 'throughput' ? row.throughput / 1000000 : row.averageNs / 1000000;
  const maximum = Math.max(...results.map(valueFor), 1);
  const labels = results.map((row) => row.implementation);
  const chartWidth = 600;
  const chartHeight = 250;
  const left = 190;
  const right = 58;
  const rowHeight = chartHeight / Math.max(results.length, 1);
  const barWidth = chartWidth - left - right;

  if (results.length === 0) {
    return <div className="empty-state">No benchmark rows are available for this size.</div>;
  }

  return (
    <div className="bar-chart-wrap">
      <svg className="bar-chart" viewBox={`0 0 ${chartWidth} ${chartHeight}`} role="img"
        aria-label={`${metric === 'throughput' ? 'Throughput' : 'Average execution time'} comparison by implementation`}>
        {[0, 0.25, 0.5, 0.75, 1].map((tick) => {
          const x = left + barWidth * tick;
          return (
            <g key={tick}>
              <line x1={x} x2={x} y1="8" y2={chartHeight - 5} className="chart-gridline" />
              <text x={x} y={chartHeight - 1} className="axis-label" textAnchor="middle">
                {formatNumber(maximum * tick, 1)}
              </text>
            </g>
          );
        })}
        {results.map((row, index) => {
          const y = index * rowHeight + 17;
          const value = valueFor(row);
          const width = Math.max((value / maximum) * barWidth, 2);
          return (
            <g key={row.implementation}>
              <text x={left - 12} y={y + 13} className="bar-label" textAnchor="end">
                {row.implementation}
              </text>
              <rect x={left} y={y} width={width} height="18" rx="5"
                fill={colors[row.implementation]} opacity=".92" />
              <text x={Math.min(left + width + 8, chartWidth - 52)} y={y + 13} className="bar-value">
                {formatNumber(value, 2)}{metric === 'throughput' ? 'M' : ''}
              </text>
            </g>
          );
        })}
      </svg>
      <div className="chart-unit">{metric === 'throughput' ? 'Million operations / second' : 'Average execution time · ms'}</div>
      <div className="chart-legend">
        {labels.map((label) => (
          <span key={label}><i style={{ backgroundColor: colors[label] }} />{label}</span>
        ))}
      </div>
    </div>
  );
}

function TrendChart({ rows, metric }) {
  const series = implementationOrder.map((name) => ({
    name,
    color: colors[name],
    values: sizeOptions.map((size) => {
      const row = rows.find((item) => item.elements === size && item.implementation === name);
      return row ? (metric === 'throughput' ? row.throughput / 1000000 : row.averageNs / 1000000) : null;
    }),
  })).filter((item) => item.values.some((value) => value !== null));
  const values = series.flatMap((item) => item.values.filter((value) => value !== null));
  const maximum = Math.max(...values, 1);
  const minY = 0;
  const width = 720;
  const height = 235;
  const inset = { top: 16, right: 18, bottom: 35, left: 48 };
  const plotWidth = width - inset.left - inset.right;
  const plotHeight = height - inset.top - inset.bottom;
  const points = (valuesForSeries) => valuesForSeries.map((value, index) => {
    if (value === null) return null;
    const x = inset.left + (plotWidth * index) / (sizeOptions.length - 1);
    const y = inset.top + plotHeight - ((value - minY) / (maximum - minY || 1)) * plotHeight;
    return `${x},${y}`;
  });

  if (!rows.length) return <div className="empty-state">Benchmark trend is unavailable.</div>;
  return (
    <div className="trend-chart-wrap">
      <svg className="trend-chart" viewBox={`0 0 ${width} ${height}`} role="img"
        aria-label={`Benchmark ${metric} over input sizes`}>
        {[0, 0.25, 0.5, 0.75, 1].map((tick) => {
          const y = inset.top + plotHeight * (1 - tick);
          return <g key={tick}>
            <line x1={inset.left} x2={width - inset.right} y1={y} y2={y} className="chart-gridline" />
            <text x={inset.left - 10} y={y + 4} className="axis-label" textAnchor="end">
              {formatNumber(maximum * tick, 1)}
            </text>
          </g>;
        })}
        {sizeOptions.map((size, index) => {
          const x = inset.left + (plotWidth * index) / (sizeOptions.length - 1);
          return <text key={size} x={x} y={height - 8} className="axis-label" textAnchor="middle">{formatSize(size)}</text>;
        })}
        {series.map((item) => {
          const path = points(item.values).filter(Boolean).join(' ');
          const circles = item.values.map((value, index) => {
            if (value === null) return null;
            const x = inset.left + (plotWidth * index) / (sizeOptions.length - 1);
            const y = inset.top + plotHeight - ((value - minY) / (maximum - minY || 1)) * plotHeight;
            return <circle key={sizeOptions[index]} cx={x} cy={y} r="3.5" fill={item.color} />;
          });
          return <g key={item.name}>
            <polyline points={path} fill="none" stroke={item.color} strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />
            {circles}
          </g>;
        })}
      </svg>
      <div className="chart-unit">{metric === 'throughput' ? 'Million operations / second' : 'Average execution time · ms'}</div>
      <div className="chart-legend">
        {series.map((item) => (
          <span key={item.name}><i style={{ backgroundColor: item.color }} />{item.name}</span>
        ))}
      </div>
    </div>
  );
}

function MiniBars({ rows, size }) {
  const memoryRows = sortByOrder(
    rows.filter((row) => row.elements === size && isMemoryRow(row)),
    memoryOrder
  );
  const maxHeap = Math.max(...memoryRows.map((row) => row.heapBytes), 1);
  const maxThroughput = Math.max(...memoryRows.map((row) => row.throughput), 1);
  return (
    <div className="memory-comparison">
      {memoryRows.map((row) => (
        <div className="memory-row" key={row.implementation}>
          <div className="memory-row-heading">
            <span><i style={{ backgroundColor: colors[row.implementation] ?? '#91a3b8' }} />{row.implementation}</span>
            <strong>{formatNumber(row.throughput / 1000000, 1)}M/s</strong>
          </div>
          <div className="memory-track"><span style={{
            width: `${Math.max((row.throughput / maxThroughput) * 100, 2)}%`,
            backgroundColor: colors[row.implementation] ?? '#91a3b8',
          }} /></div>
          <small>
            Avg {formatDuration(row.averageNs)} · Med {formatDuration(row.medianNs)} ·
            Heap delta {formatNumber(row.heapBytes / 1048576, 2)} MB ({maxHeap > 1 ? formatNumber((row.heapBytes / maxHeap) * 100, 0) : 0}% of peak)
          </small>
        </div>
      ))}
      <p className="muted-note">Off-heap allocation lives outside the JVM heap; a zero heap delta does not mean zero native memory use.</p>
    </div>
  );
}

function useBackendHealth() {
  const [health, setHealth] = useState({ status: 'CHECKING', nativeAvailable: false, backend: '' });

  const check = useCallback(() => {
    setHealth((prev) => ({ ...prev, status: 'CHECKING' }));
    fetch(`${API_BASE}/api/pricing/health`)
      .then((response) => {
        if (!response.ok) throw new Error(`HTTP ${response.status}`);
        return response.json();
      })
      .then((data) => {
        setHealth({
          status: data.status === 'UP' ? 'UP' : 'OFFLINE',
          nativeAvailable: Boolean(data.nativeAvailable),
          backend: data.backend ?? '',
        });
      })
      .catch(() => {
        setHealth({ status: 'OFFLINE', nativeAvailable: false, backend: '' });
      });
  }, []);

  useEffect(() => {
    check();
  }, [check]);

  return { health, checkHealth: check };
}

function PricingPage({ health, checkHealth }) {
  const [form, setForm] = useState({
    underlyingPrice: '100',
    strikePrice: '105',
    volatility: '0.24',
    riskFreeRate: '0.045',
    timeToExpiryYears: '0.75',
    optionType: 'CALL',
  });
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [result, setResult] = useState(null);

  const updateField = (name) => (event) => {
    setForm((prev) => ({ ...prev, [name]: event.target.value }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError('');
    setResult(null);

    const payload = {
      underlyingPrice: Number(form.underlyingPrice),
      strikePrice: Number(form.strikePrice),
      volatility: Number(form.volatility),
      riskFreeRate: Number(form.riskFreeRate),
      timeToExpiryYears: Number(form.timeToExpiryYears),
      optionType: form.optionType,
    };

    if (!Number.isFinite(payload.underlyingPrice) || payload.underlyingPrice <= 0
      || !Number.isFinite(payload.strikePrice) || payload.strikePrice <= 0) {
      setError('Underlying and strike prices must be finite positive numbers.');
      return;
    }
    if (!Number.isFinite(payload.volatility) || payload.volatility < 0
      || !Number.isFinite(payload.timeToExpiryYears) || payload.timeToExpiryYears < 0
      || !Number.isFinite(payload.riskFreeRate)) {
      setError('Volatility and time must be non-negative finite numbers; risk-free rate must be finite.');
      return;
    }

    setSubmitting(true);
    try {
      const response = await fetch(`${API_BASE}/api/pricing/black-scholes`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      });
      const data = await response.json().catch(() => ({}));
      if (!response.ok) {
        throw new Error(data.message || `Pricing request failed with status ${response.status}.`);
      }
      setResult({ ...data, input: payload });
    } catch (requestError) {
      setError(requestError.message === 'Failed to fetch'
        ? 'Could not reach the Spring Boot pricing API on port 8081. Start the backend and try again.'
        : requestError.message);
    } finally {
      setSubmitting(false);
    }
  };

  const isOnline = health.status === 'UP';

  return (
    <div className="page-content">
      <SectionTitle eyebrow="PRICING · LIVE BACKEND API" title="Option pricing"
        description="Calculate European Black–Scholes option prices using the Spring Boot API and Panama FFM backend."
        action={<button className="secondary-button" onClick={checkHealth} disabled={health.status === 'CHECKING'}><Icon name="refresh" size={16} />{health.status === 'CHECKING' ? 'Checking…' : 'Check backend'}</button>} />

      <div className={`api-status-bar panel ${isOnline ? 'online' : 'offline'}`}>
        <span className={`capability-indicator ${isOnline ? 'ready' : 'missing'}`} />
        <div>
          <strong>{isOnline ? 'Pricing API online' : health.status === 'CHECKING' ? 'Checking pricing API…' : 'Pricing API offline'}</strong>
          <small>{isOnline
            ? `Active backend: ${health.backend}`
            : 'Start it with: mvn spring-boot:run -Dspring-boot.run.jvmArguments="--enable-native-access=ALL-UNNAMED --add-modules jdk.incubator.vector"'}</small>
        </div>
        <span className="subtle-tag">POST /api/pricing/black-scholes</span>
      </div>

      <div className="pricing-grid">
        <form className="panel pricing-form" onSubmit={handleSubmit} noValidate>
          <div className="panel-heading">
            <div><span className="panel-kicker">MODEL INPUTS</span><h3>Black–Scholes parameters</h3></div>
            <div className="segmented-control" role="group" aria-label="Option type">
              <button type="button" className={form.optionType === 'CALL' ? 'active' : ''} onClick={() => setForm((p) => ({ ...p, optionType: 'CALL' }))}>CALL</button>
              <button type="button" className={form.optionType === 'PUT' ? 'active' : ''} onClick={() => setForm((p) => ({ ...p, optionType: 'PUT' }))}>PUT</button>
            </div>
          </div>

          <div className="form-grid">
            <label className="form-field"><span>Underlying price (S)</span><input type="number" step="any" min="0" value={form.underlyingPrice} onChange={updateField('underlyingPrice')} /></label>
            <label className="form-field"><span>Strike price (K)</span><input type="number" step="any" min="0" value={form.strikePrice} onChange={updateField('strikePrice')} /></label>
            <label className="form-field"><span>Volatility (σ, e.g. 0.24)</span><input type="number" step="any" min="0" value={form.volatility} onChange={updateField('volatility')} /></label>
            <label className="form-field"><span>Risk-free rate (r, e.g. 0.045)</span><input type="number" step="any" value={form.riskFreeRate} onChange={updateField('riskFreeRate')} /></label>
            <label className="form-field"><span>Time to expiry (years)</span><input type="number" step="any" min="0" value={form.timeToExpiryYears} onChange={updateField('timeToExpiryYears')} /></label>
          </div>

          {error && <div className="notice notice-error" role="alert">{error}</div>}
          <button type="submit" className="primary-button pricing-submit" disabled={submitting}>
            <Icon name="bolt" size={16} />{submitting ? 'Calculating…' : `Calculate ${form.optionType} price`}
          </button>
        </form>

        <section className="panel pricing-result-panel">
          <div className="panel-heading">
            <div><span className="panel-kicker">API RESPONSE</span><h3>Calculated option price</h3></div>
            <span className="subtle-tag">{result ? result.input.optionType : 'Awaiting request'}</span>
          </div>
          {result ? (
            <div className="price-result-body">
              <div className="price-display">
                <span>Theoretical price</span>
                <strong>{formatNumber(result.price, 6)}</strong>
              </div>
              <div className="result-meta">
                <div><span>Model &amp; backend</span><strong>{result.modelName}</strong></div>
                <div><span>Spot / Strike</span><strong>{result.input.underlyingPrice} / {result.input.strikePrice}</strong></div>
                <div><span>Volatility / Rate / Time</span><strong>{result.input.volatility} / {result.input.riskFreeRate} / {result.input.timeToExpiryYears}y</strong></div>
              </div>
            </div>
          ) : (
            <div className="empty-state price-empty">
              Submit parameters to request a live calculation from the Java pricing service. No placeholder prices are displayed.
            </div>
          )}
        </section>
      </div>
    </div>
  );
}

function OverviewPage({ rows, loading, error, refresh, setPage, health }) {
  const memoryRows = rows.filter((row) => row.elements === 1000000 && isMemoryRow(row));
  const selectedRows = rows.filter((row) => row.elements === 1000000 && implementationOrder.includes(row.implementation));

  return (
    <div className="page-content">
      <SectionTitle eyebrow="ENGINE OVERVIEW" title="PanamaMatrix dashboard"
        description="Explore the architecture and locally recorded measurements of the off-heap quantitative pricing engine."
        action={<button className="secondary-button" onClick={refresh} disabled={loading}><Icon name="refresh" size={16} />{loading ? 'Refreshing…' : 'Refresh snapshot'}</button>} />
      {error && <div className="notice notice-error" role="alert">{error}</div>}
      <section className="welcome-panel panel">
        <div className="welcome-copy">
          <span className="panel-kicker">WELCOME TO PANAMAMATRIX</span>
          <h3>Quantitative pricing, close to the metal.</h3>
          <p>PanamaMatrix explores Java's Foreign Function &amp; Memory API, SIMD vectorization, and native C integration for quantitative option pricing. This dashboard presents project capabilities and recorded benchmark data without generating financial or performance values.</p>
        </div>
        <div className="welcome-mark" aria-hidden="true"><Icon name="bolt" size={30} /></div>
      </section>
      <div className="metric-grid">
        <MetricCard label="Pricing Engine" value="Java module" detail="Black-Scholes model in project" icon="sliders" tone="green" />
        <MetricCard label="SIMD Engine" value="Vector API" detail="Java incubator vector module" icon="chart" tone="blue" />
        <MetricCard label="Off-Heap Memory" value="Foreign Memory API" detail="Scoped native memory management" icon="memory" tone="amber" />
        <MetricCard label="Native C Integration" value="Panama FFM" detail="Native pricing and math bindings" icon="bolt" tone="purple" />
      </div>

      <div className="overview-grid">
        <section className="panel overview-chart-panel">
          <div className="panel-heading">
            <div><span className="panel-kicker">MODULE 4 · COMPUTATION</span><h3>Execution profile</h3></div>
            <span className="subtle-tag">1M elements</span>
          </div>
          {loading ? <div className="chart-placeholder"><span className="spinner" />Loading recorded results…</div>
            : <BenchmarkChart rows={selectedRows} metric="duration" selectedSize={1000000} />}
        </section>
        <section className="panel memory-panel">
          <div className="panel-heading">
            <div><span className="panel-kicker">MEMORY PROFILE</span><h3>Copy throughput &amp; heap</h3></div>
            <span className="subtle-tag">1M elements</span>
          </div>
          {loading ? <div className="chart-placeholder"><span className="spinner" />Loading…</div>
            : memoryRows.length ? <MiniBars rows={rows} size={1000000} />
              : <div className="empty-state">No heap metrics are available in this snapshot.</div>}
        </section>
      </div>

      <div className="overview-bottom">
        <section className="panel trend-panel">
          <div className="panel-heading">
            <div><span className="panel-kicker">SCALING</span><h3>Throughput by input size</h3></div>
            <button className="text-button" onClick={() => setPage('benchmarks')}>View benchmarks <Icon name="arrow" size={15} /></button>
          </div>
          {loading ? <div className="chart-placeholder"><span className="spinner" />Loading…</div>
            : <TrendChart rows={rows} metric="throughput" />}
        </section>
        <section className="panel engine-status-panel">
          <span className="panel-kicker">ENGINE CAPABILITIES</span>
          <h3>What’s online</h3>
          <div className="capability"><span className="capability-indicator ready" /><div><strong>Java pricing model</strong><small>Black–Scholes · Java / native fallback</small></div><span className="capability-tag">In project</span></div>
          <div className="capability"><span className="capability-indicator ready" /><div><strong>Module 4 benchmarks</strong><small>{rows.length ? `${rows.length} recorded measurements` : 'Snapshot unavailable'}</small></div><span className="capability-tag">{rows.length ? 'Snapshot' : 'Offline'}</span></div>
          <div className="capability"><span className={`capability-indicator ${health.status === 'UP' ? 'ready' : 'missing'}`} /><div><strong>HTTP pricing API</strong><small>{health.status === 'UP' ? health.backend : 'Spring Boot · POST /api/pricing/black-scholes'}</small></div><span className={`capability-tag ${health.status === 'UP' ? '' : 'warning-tag'}`}>{health.status === 'UP' ? 'Online' : 'Offline'}</span></div>
          <div className="capability"><span className="capability-indicator missing" /><div><strong>Option Greeks</strong><small>Not returned by PricingResult</small></div><span className="capability-tag warning-tag">Unavailable</span></div>
        </section>
      </div>
      <div className="snapshot-caption"><span><i />Recorded benchmark snapshot · generated by Module 4</span><span>Measurements are workload- and machine-specific; not a performance guarantee.</span></div>
    </div>
  );
}

function BenchmarksPage({ rows, loading, error, refresh }) {
  const [selectedSize, setSelectedSize] = useState(1000000);
  const [metric, setMetric] = useState('duration');
  const rowsForSize = useMemo(() => rows.filter((row) => row.elements === selectedSize), [rows, selectedSize]);
  const computationRows = useMemo(
    () => sortByOrder(rowsForSize.filter((row) => implementationOrder.includes(row.implementation)), implementationOrder),
    [rowsForSize]
  );
  const memoryRows = useMemo(
    () => sortByOrder(rowsForSize.filter(isMemoryRow), memoryOrder),
    [rowsForSize]
  );
  const findRow = (name) => computationRows.find((row) => row.implementation === name);
  const heapScalar = findRow('Heap + Scalar');
  const heapSimd = findRow('Heap + SIMD');
  const offHeapSimd = findRow('Off-Heap + SIMD');
  const nativeC = findRow('Native C');
  const fastest = computationRows.length
    ? computationRows.reduce((best, row) => (row.averageNs < best.averageNs ? row : best))
    : null;

  return (
    <div className="page-content">
      <SectionTitle eyebrow="MODULE 4 · PERFORMANCE" title="Benchmark laboratory"
        description="Fused multiply-add-reduce computation and memory-copy benchmarks with timing distributions, throughput, and bandwidth."
        action={<button className="secondary-button" onClick={refresh} disabled={loading}><Icon name="refresh" size={16} />Refresh data</button>} />
      {error && <div className="notice notice-error" role="alert">{error}</div>}
      <div className="benchmark-controls panel">
        <div><span className="panel-kicker">DATASET SIZE</span><div className="size-selector" role="group" aria-label="Benchmark dataset size">
          {sizeOptions.map((size) => <button key={size} className={selectedSize === size ? 'active' : ''}
            onClick={() => setSelectedSize(size)}>{formatSize(size)}</button>)}
        </div></div>
        <div className="snapshot-status"><span className="status-pill status-live"><i />Recorded output</span><span>Actual CSV · {rows.length} measurements{fastest ? ` · Fastest: ${fastest.implementation}` : ''}</span></div>
      </div>
      <div className="metric-grid benchmark-metrics">
        <MetricCard label="Heap + Scalar" value={heapScalar ? formatDuration(heapScalar.averageNs) : '—'} detail={heapScalar ? `median ${formatDuration(heapScalar.medianNs)}` : 'baseline'} icon="clock" tone="blue" />
        <MetricCard label="Heap + SIMD" value={heapSimd ? formatDuration(heapSimd.averageNs) : '—'} detail={heapSimd ? `${formatNumber(heapSimd.speedup, 2)}× vs Heap + Scalar` : '256-bit Vector API'} icon="chart" tone="purple" />
        <MetricCard label="Off-Heap + SIMD" value={offHeapSimd ? formatDuration(offHeapSimd.averageNs) : '—'} detail={offHeapSimd ? `${formatNumber(offHeapSimd.speedup, 2)}× vs Heap + Scalar` : 'borrowed FFM segments'} icon="bolt" tone="green" />
        <MetricCard label="Native C" value={nativeC ? formatDuration(nativeC.averageNs) : '—'} detail={nativeC ? `${formatNumber(nativeC.speedup, 2)}× vs Heap + Scalar` : 'batched Panama downcall'} icon="memory" tone="amber" />
      </div>

      <div className="benchmark-grid">
        <section className="panel large-chart-panel">
          <div className="panel-heading">
            <div><span className="panel-kicker">COMPUTATION COMPARISON</span><h3>{metric === 'duration' ? 'Average execution time' : 'Throughput'} by implementation</h3></div>
            <div className="segmented-control">
              <button className={metric === 'duration' ? 'active' : ''} onClick={() => setMetric('duration')}>Time</button>
              <button className={metric === 'throughput' ? 'active' : ''} onClick={() => setMetric('throughput')}>Throughput</button>
            </div>
          </div>
          {loading ? <div className="chart-placeholder"><span className="spinner" />Loading recorded results…</div>
            : <BenchmarkChart rows={computationRows} metric={metric} selectedSize={selectedSize} />}
        </section>
        <section className="panel memory-panel">
          <div className="panel-heading">
            <div><span className="panel-kicker">MEMORY COPY THROUGHPUT</span><h3>Heap vs. Off-Heap</h3></div>
          </div>
          {loading ? <div className="chart-placeholder"><span className="spinner" />Loading…</div>
            : memoryRows.length ? <MiniBars rows={rows} size={selectedSize} />
              : <div className="empty-state">Memory benchmark rows are not available.</div>}
        </section>
      </div>

      <section className="panel benchmark-table-panel">
        <div className="panel-heading">
          <div><span className="panel-kicker">SECTION 1 · COMPUTATION (BASELINE: HEAP + SCALAR)</span><h3>Fused multiply-add-reduce results</h3></div>
          <span className="subtle-tag">{formatNumber(selectedSize, 0)} elements</span>
        </div>
        <div className="table-scroll"><table>
          <thead><tr><th>Implementation</th><th>Avg</th><th>Median</th><th>P95</th><th>StdDev</th><th>Throughput</th><th>Bandwidth</th><th>Speedup</th><th>GC #/ms</th><th>Match</th></tr></thead>
          <tbody>
            {computationRows.map((row) => (
              <tr key={row.implementation}>
                <td><span className="implementation-name"><i style={{ backgroundColor: colors[row.implementation] ?? '#91a3b8' }} />{row.implementation}</span></td>
                <td className="numeric-cell">{formatDuration(row.averageNs)}</td>
                <td className="numeric-cell">{formatDuration(row.medianNs)}</td>
                <td className="numeric-cell">{formatDuration(row.p95Ns)}</td>
                <td className="numeric-cell">{formatDuration(row.stdDevNs)}</td>
                <td className="numeric-cell">{formatNumber(row.throughput / 1000000, 2)}M/s</td>
                <td className="numeric-cell">{formatBandwidth(row.bandwidthMBps)}</td>
                <td className="numeric-cell">{formatNumber(row.speedup, 2)}×</td>
                <td className="numeric-cell">{row.gcCount} / {row.gcTimeMs}</td>
                <td><span className={`match-indicator ${row.resultsMatch ? '' : 'mismatch'}`}><i />{row.resultsMatch ? 'Match' : 'Mismatch'}</span></td>
              </tr>
            ))}
            {!loading && computationRows.length === 0 && <tr><td colSpan="10" className="table-empty">No computation results for this dataset size.</td></tr>}
          </tbody>
        </table></div>
      </section>

      <section className="panel benchmark-table-panel">
        <div className="panel-heading">
          <div><span className="panel-kicker">SECTION 2 · MEMORY COPY (BASELINE: HEAP MEMORY COPY)</span><h3>Heap vs. off-heap copy results</h3></div>
          <span className="subtle-tag">{formatNumber(selectedSize, 0)} elements</span>
        </div>
        <div className="table-scroll"><table>
          <thead><tr><th>Implementation</th><th>Avg</th><th>Median</th><th>P95</th><th>Throughput</th><th>Bandwidth</th><th>Speedup</th><th>Heap delta</th><th>GC #/ms</th><th>Match</th></tr></thead>
          <tbody>
            {memoryRows.map((row) => (
              <tr key={row.implementation}>
                <td><span className="implementation-name"><i style={{ backgroundColor: colors[row.implementation] ?? '#91a3b8' }} />{row.implementation}</span></td>
                <td className="numeric-cell">{formatDuration(row.averageNs)}</td>
                <td className="numeric-cell">{formatDuration(row.medianNs)}</td>
                <td className="numeric-cell">{formatDuration(row.p95Ns)}</td>
                <td className="numeric-cell">{formatNumber(row.throughput / 1000000, 2)}M/s</td>
                <td className="numeric-cell">{formatBandwidth(row.bandwidthMBps)}</td>
                <td className="numeric-cell">{formatNumber(row.speedup, 2)}×</td>
                <td className="numeric-cell">{formatNumber(row.heapBytes / 1048576, 2)} MB</td>
                <td className="numeric-cell">{row.gcCount} / {row.gcTimeMs}</td>
                <td><span className={`match-indicator ${row.resultsMatch ? '' : 'mismatch'}`}><i />{row.resultsMatch ? 'Match' : 'Mismatch'}</span></td>
              </tr>
            ))}
            {!loading && memoryRows.length === 0 && <tr><td colSpan="10" className="table-empty">No memory copy results for this dataset size.</td></tr>}
          </tbody>
        </table></div>
        <p className="table-footnote">Heap delta is sampled JVM heap usage from the CSV. Off-heap native memory is not included in this figure. Each table uses its own baseline shown in the heading.</p>
      </section>
      <div className="snapshot-caption"><span><i />Data from <code>target/module4-results.csv</code></span><span>Refresh the CSV after running a new benchmark to update this snapshot.</span></div>
    </div>
  );
}

function MemoryPage({ rows, loading, error, refresh }) {
  const [selectedSize, setSelectedSize] = useState(sizeOptions[sizeOptions.length - 1]);
  const memoryRows = sortByOrder(
    rows.filter((row) => row.elements === selectedSize && isMemoryRow(row)),
    memoryOrder
  );

  return (
    <div className="page-content">
      <SectionTitle eyebrow="MODULE 1 · MEMORY" title="Memory analysis"
        description="Inspect recorded heap observations and copy throughput from the Module 4 memory-copy benchmark."
        action={<button className="secondary-button" onClick={refresh} disabled={loading}><Icon name="refresh" size={16} />{loading ? 'Refreshing…' : 'Refresh snapshot'}</button>} />
      {error && <div className="notice notice-error" role="alert">{error}</div>}
      <div className="benchmark-controls panel">
        <div><span className="panel-kicker">DATASET SIZE</span><div className="size-selector" role="group" aria-label="Memory dataset size">
          {sizeOptions.map((size) => <button key={size} className={selectedSize === size ? 'active' : ''}
            onClick={() => setSelectedSize(size)}>{formatSize(size)}</button>)}
        </div></div>
        <span className="snapshot-status">Values are read from the checked-in Module 4 CSV snapshot.</span>
      </div>
      {loading ? <div className="panel chart-placeholder"><span className="spinner" />Loading recorded memory observations…</div>
        : memoryRows.length ? (
          <section className="panel memory-analysis-panel">
            <div className="panel-heading">
              <div><span className="panel-kicker">RECORDED MEMORY-COPY ROWS</span><h3>{formatNumber(selectedSize, 0)} elements</h3></div>
              <span className="subtle-tag">{memoryRows.length} observations</span>
            </div>
            <MiniBars rows={rows} size={selectedSize} />
            <div className="table-scroll"><table>
              <thead><tr><th>Implementation</th><th>Heap delta</th><th>Avg / Med time</th><th>Throughput</th><th>Bandwidth</th><th>GC #/ms</th></tr></thead>
              <tbody>{memoryRows.map((row) => (
                <tr key={row.implementation}>
                  <td><span className="implementation-name"><i style={{ backgroundColor: colors[row.implementation] ?? '#91a3b8' }} />{row.implementation}</span></td>
                  <td className="numeric-cell">{formatNumber(row.heapBytes, 0)} bytes</td>
                  <td className="numeric-cell">{formatDuration(row.averageNs)} / {formatDuration(row.medianNs)}</td>
                  <td className="numeric-cell">{formatNumber(row.throughput / 1000000, 2)}M/s</td>
                  <td className="numeric-cell">{formatBandwidth(row.bandwidthMBps)}</td>
                  <td className="numeric-cell">{row.gcCount} / {row.gcTimeMs}</td>
                </tr>
              ))}</tbody>
            </table></div>
            <p className="table-footnote">The CSV reports observed JVM heap deltas. Native/off-heap allocations are not represented by this heap measurement.</p>
          </section>
        ) : <section className="panel empty-state">No memory benchmark rows are recorded for this dataset size.</section>}
    </div>
  );
}

function AboutPage() {
  const modules = [
    { number: '01', title: 'Foreign Memory Manager', description: 'Confined Arena-backed float storage with checked access and deterministic native-memory cleanup.' },
    { number: '02', title: 'SIMD Math Engine', description: 'Java Vector API arithmetic and reductions, including scalar tails and off-heap processing.' },
    { number: '03', title: 'Native C Arithmetic & Pricing', description: 'Calls native C math, Black-Scholes, and Monte Carlo pricing functions through the Java FFM API.' },
    { number: '04', title: 'Performance & Benchmarking', description: 'Repeatable fused compute and memory-copy benchmark suite with median, P95, StdDev, throughput, bandwidth, and CSV reporting.' },
  ];

  return (
    <div className="page-content">
      <SectionTitle eyebrow="PROJECT NOTES" title="About PanamaMatrix"
        description="A Java 25 exploration of quantitative pricing, modern memory access, and native interoperability." />
      <section className="panel about-intro">
        <span className="panel-kicker">OFF-HEAP QUANTITATIVE PRICING ENGINE</span>
        <p>PanamaMatrix combines the Java Foreign Function &amp; Memory API and Vector API with native C routines. This React/Vite dashboard connects directly to the Spring Boot pricing API for live Black–Scholes calculations while presenting recorded Module 4 benchmark snapshots from CSV.</p>
      </section>
      <div className="module-grid">
        {modules.map((module) => (
          <article className="panel module-card" key={module.number}>
            <span className="module-number">{module.number}</span>
            <h3>{module.title}</h3>
            <p>{module.description}</p>
          </article>
        ))}
      </div>
    </div>
  );
}

export default function App() {
  const [page, setPage] = useState('overview');
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const { rows, loading, error, refresh } = useBenchmarkData();
  const { health, checkHealth } = useBackendHealth();
  const activePage = pages.find((item) => item.id === page);

  const navigate = (id) => {
    setPage(id);
    setMobileNavOpen(false);
  };

  return (
    <div className="app-shell">
      <aside className={`sidebar ${mobileNavOpen ? 'sidebar-open' : ''}`}>
        <a className="brand" href="#" onClick={(event) => { event.preventDefault(); navigate('overview'); }}>
          <span className="brand-mark"><span /><span /><span /><span /></span>
          <span className="brand-name">panama<span>matrix</span><small>QUANT ENGINE</small></span>
        </a>
        <div className="workspace-label">WORKSPACE</div>
        <nav className="main-nav" aria-label="Main navigation">
          {pages.map((item) => (
            <button key={item.id} className={page === item.id ? 'nav-item active' : 'nav-item'}
              onClick={() => navigate(item.id)}>
              <Icon name={item.icon} /><span>{item.label}</span>{page === item.id && <span className="nav-active-indicator" />}
            </button>
          ))}
        </nav>
        <div className="sidebar-spacer" />
        <div className="sidebar-card">
          <div className="sidebar-card-icon"><Icon name="bolt" size={17} /></div>
          <strong>Engine status</strong>
          <span><i className={`status-dot ${health.status === 'UP' ? '' : 'status-dot-offline'}`} />{health.status === 'UP' ? 'Pricing API online' : 'API offline · CSV mode'}</span>
          <small>{health.status === 'UP' ? (health.nativeAvailable ? 'Native C (Panama FFM)' : 'Java fallback') : 'Modules 01–04 ready'}</small>
        </div>
        <div className="sidebar-user">
          <div className="avatar">PM</div><div><strong>PanamaMatrix</strong><span>Quant workspace</span></div><span className="user-menu">···</span>
        </div>
      </aside>
      {mobileNavOpen && <button className="mobile-scrim" aria-label="Close menu" onClick={() => setMobileNavOpen(false)} />}
      <main className="main-area">
        <header className="topbar">
          <button className="mobile-menu" aria-label="Open menu" onClick={() => setMobileNavOpen(true)}><span /><span /><span /></button>
          <div className="breadcrumbs"><span>PanamaMatrix</span><span className="crumb-divider">/</span><strong>{activePage?.label}</strong></div>
          <div className="topbar-right"><span className="environment-pill"><i />LOCAL ENVIRONMENT</span><div className="topbar-divider" /><span className="date-label">MODULES 01—04</span></div>
        </header>
        {page === 'pricing'
          ? <PricingPage health={health} checkHealth={checkHealth} />
          : page === 'benchmarks'
            ? <BenchmarksPage rows={rows} loading={loading} error={error} refresh={refresh} />
            : page === 'memory'
              ? <MemoryPage rows={rows} loading={loading} error={error} refresh={refresh} />
              : page === 'about'
                ? <AboutPage />
                : <OverviewPage rows={rows} loading={loading} error={error} refresh={refresh} setPage={navigate} health={health} />}
        <footer className="app-footer"><span>PanamaMatrix <span className="footer-dot">·</span> Off-Heap Quantitative Pricing Engine</span><span>Java 25 <span className="footer-dot">·</span> Foreign Memory API <span className="footer-dot">·</span> Vector API</span></footer>
      </main>
    </div>
  );
}
