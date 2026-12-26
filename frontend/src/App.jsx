import { useCallback, useEffect, useMemo, useState } from 'react';
import axios from 'axios';

const pages = [
  { id: 'overview', label: 'Overview', icon: 'grid' },
  { id: 'pricing', label: 'Option pricing', icon: 'sliders' },
  { id: 'benchmarks', label: 'Performance', icon: 'chart' },
];

const sizeOptions = [1000, 10000, 100000, 1000000];
const implementationOrder = [
  'Heap + Scalar',
  'Heap + SIMD',
  'Off-Heap + Scalar',
  'Off-Heap + SIMD',
  'Native C',
];
const colors = {
  'Heap + Scalar': '#91a3b8',
  'Heap + SIMD': '#b3a1ff',
  'Off-Heap + Scalar': '#49d6b2',
  'Off-Heap + SIMD': '#59a8ff',
  'Native C': '#f4b860',
  'Heap memory copy': '#91a3b8',
  'Off-heap memory copy': '#49d6b2',
};

const pricingApiUrl = import.meta.env.VITE_PRICING_API_URL?.trim() ?? '';
const pricingEndpoint = import.meta.env.VITE_PRICING_ENDPOINT?.trim() ?? '';
const pricingConfigured = Boolean(pricingApiUrl && pricingEndpoint);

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
  };
  return <svg {...shared}>{paths[name] ?? paths.grid}</svg>;
}

function parseCsv(text) {
  const [headerLine, ...lines] = text.trim().split(/\r?\n/);
  const headers = parseCsvLine(headerLine);
  return lines.filter(Boolean).map((line) => {
    const values = parseCsvLine(line);
    return Object.fromEntries(headers.map((key, index) => [key, values[index]]));
  }).map((row) => ({
    implementation: row.Implementation,
    elements: Number(row.Elements),
    averageNs: Number(row.Average_ns),
    minimumNs: Number(row.Minimum_ns),
    maximumNs: Number(row.Maximum_ns),
    throughput: Number(row.Throughput_ops_s),
    speedup: Number(row.Speedup),
    heapBytes: Number(row.Heap_used_bytes),
    gcCount: Number(row.GC_count_delta),
    gcTimeMs: Number(row.GC_time_ms_delta),
    resultsMatch: row.Results_match === 'true',
  }));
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

function useBenchmarkData() {
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [refreshKey, setRefreshKey] = useState(0);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    axios.get(`/data/module4-results.csv?v=${refreshKey}`)
      .then(({ data }) => {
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
  const results = rows
    .filter((row) => row.elements === selectedSize && implementationOrder.includes(row.implementation))
    .sort((a, b) => implementationOrder.indexOf(a.implementation) - implementationOrder.indexOf(b.implementation));
  const valueFor = (row) => metric === 'throughput' ? row.throughput / 1000000 : row.averageNs / 1000000;
  const maximum = Math.max(...results.map(valueFor), 1);
  const labels = results.map((row) => row.implementation);
  const chartWidth = 600;
  const chartHeight = 250;
  const left = 190;
  const right = 52;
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
                fill={colors[row.implementation]} opacity=".9" />
              <text x={Math.min(left + width + 8, chartWidth - 47)} y={y + 13} className="bar-value">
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
  const minY = metric === 'throughput' ? 0 : 0;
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
    </div>
  );
}

function MiniBars({ rows, size }) {
  const memoryRows = rows.filter((row) => row.elements === size
    && ['Heap memory copy', 'Off-heap memory copy'].includes(row.implementation));
  const max = Math.max(...memoryRows.map((row) => row.heapBytes), 1);
  return (
    <div className="memory-comparison">
      {memoryRows.map((row) => (
        <div className="memory-row" key={row.implementation}>
          <div className="memory-row-heading">
            <span><i style={{ backgroundColor: colors[row.implementation] }} />{row.implementation}</span>
            <strong>{formatNumber(row.heapBytes / 1048576, 2)} MB</strong>
          </div>
          <div className="memory-track"><span style={{
            width: `${row.heapBytes === 0 ? 1.5 : (row.heapBytes / max) * 100}%`,
            backgroundColor: colors[row.implementation],
          }} /></div>
          <small>Observed JVM heap snapshot: {formatNumber(row.heapBytes, 0)} bytes</small>
          <div className="memory-run-stats">
            <span>Avg. copy time <strong>{formatDuration(row.averageNs)}</strong></span>
            <span>Throughput <strong>{formatNumber(row.throughput / 1000000, 2)}M/s</strong></span>
          </div>
        </div>
      ))}
      <p className="muted-note">Off-heap allocation is outside the JVM heap; a zero heap delta does not mean zero native memory use.</p>
    </div>
  );
}

function PricingPage() {
  const [option, setOption] = useState('CALL');
  const [inputs, setInputs] = useState({
    underlyingPrice: '100',
    strikePrice: '105',
    volatilityPercent: '24',
    ratePercent: '4.5',
    timeToExpiryYears: '0.75',
  });
  const [results, setResults] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const updateInput = (event) => {
    setInputs((current) => ({ ...current, [event.target.name]: event.target.value }));
    setResults(null);
    setError('');
  };

  const calculate = async (event) => {
    event.preventDefault();
    setError('');
    setResults(null);
    if (!pricingConfigured) return;
    const values = {
      underlyingPrice: Number(inputs.underlyingPrice),
      strikePrice: Number(inputs.strikePrice),
      volatility: Number(inputs.volatilityPercent) / 100,
      riskFreeRate: Number(inputs.ratePercent) / 100,
      timeToExpiryYears: Number(inputs.timeToExpiryYears),
    };
    if (Object.values(values).some((value) => !Number.isFinite(value))
      || values.underlyingPrice <= 0 || values.strikePrice <= 0
      || values.volatility < 0 || values.timeToExpiryYears < 0) {
      setError('Enter finite values. Prices must be positive; volatility and expiry cannot be negative.');
      return;
    }
    setLoading(true);
    try {
      const requestUrl = new URL(pricingEndpoint, pricingApiUrl).toString();
      const optionTypes = option === 'BOTH' ? ['CALL', 'PUT'] : [option];
      const responses = await Promise.all(optionTypes.map((optionType) =>
        axios.post(requestUrl, { ...values, optionType })));
      const mapped = responses.map(({ data }, index) => {
        if (!data || !Number.isFinite(Number(data.price))) {
          throw new Error('The pricing API response must include a numeric "price".');
        }
        return {
          optionType: optionTypes[index],
          price: Number(data.price),
          modelName: typeof data.modelName === 'string' ? data.modelName : 'Pricing model',
        };
      });
      setResults(mapped);
    } catch (requestError) {
      const serverMessage = requestError.response?.data?.message;
      setError(serverMessage || requestError.message || 'Pricing request failed.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="page-content">
      <SectionTitle eyebrow="PRICING WORKSPACE" title="Option pricing"
        description="Black–Scholes valuation through the configured pricing service." />
      <div className="pricing-layout">
        <form className="panel pricing-form" onSubmit={calculate}>
          <div className="panel-heading">
            <div><span className="panel-kicker">CONTRACT & MARKET</span><h3>Pricing inputs</h3></div>
            <span className="form-step">01 / 02</span>
          </div>
          <label className="field-label">Option type</label>
          <div className="option-toggle" role="group" aria-label="Option type">
            {[['CALL', 'Call'], ['PUT', 'Put'], ['BOTH', 'Call + Put']].map(([value, label]) => (
              <button className={option === value ? 'active' : ''} key={value} type="button"
                onClick={() => { setOption(value); setResults(null); }}>
                {label}
              </button>
            ))}
          </div>
          <div className="form-grid">
            <label className="form-field">
              <span>Underlying price <em>USD</em></span>
              <div className="input-wrap"><span>$</span><input name="underlyingPrice" type="number" min="0.0001" step="any" value={inputs.underlyingPrice} onChange={updateInput} required /></div>
            </label>
            <label className="form-field">
              <span>Strike price <em>USD</em></span>
              <div className="input-wrap"><span>$</span><input name="strikePrice" type="number" min="0.0001" step="any" value={inputs.strikePrice} onChange={updateInput} required /></div>
            </label>
            <label className="form-field">
              <span>Volatility <em>annualized</em></span>
              <div className="input-wrap"><input name="volatilityPercent" type="number" min="0" step="any" value={inputs.volatilityPercent} onChange={updateInput} required /><span>%</span></div>
            </label>
            <label className="form-field">
              <span>Risk-free rate <em>annualized</em></span>
              <div className="input-wrap"><input name="ratePercent" type="number" step="any" value={inputs.ratePercent} onChange={updateInput} required /><span>%</span></div>
            </label>
            <label className="form-field full-width">
              <span>Time to expiry <em>in years</em></span>
              <div className="input-wrap"><Icon name="clock" size={16} /><input name="timeToExpiryYears" type="number" min="0" step="any" value={inputs.timeToExpiryYears} onChange={updateInput} required /><span>years</span></div>
            </label>
          </div>
          <div className="input-summary">
            <span>Model</span><strong>Black–Scholes</strong>
            <span>Output</span><strong>Option value · USD</strong>
          </div>
          <button className="primary-button calculate-button" type="submit" disabled={!pricingConfigured || loading}>
            {loading ? <><span className="spinner" />Calculating…</> : <>Calculate price <Icon name="arrow" size={17} /></>}
          </button>
          {!pricingConfigured && (
            <div className="notice notice-warning" role="status">
              <strong>Pricing API not configured</strong>
              <span>The Java project currently has no HTTP server or pricing endpoint. Configure the endpoint after implementing it; this calculator will not display simulated values.</span>
            </div>
          )}
          {error && <div className="notice notice-error" role="alert">{error}</div>}
        </form>

        <div className="panel result-panel">
          <div className="panel-heading">
            <div><span className="panel-kicker">LIVE VALUATION</span><h3>Pricing results</h3></div>
            <span className={`status-pill ${results ? 'status-live' : ''}`}><i />{results ? 'Calculated' : 'Awaiting request'}</span>
          </div>
          {results ? (
            <div className="result-cards">
              {results.map((result) => (
                <div className="result-card" key={result.optionType}>
                  <div className="result-card-top"><span>{result.optionType === 'CALL' ? 'Call option' : 'Put option'}</span><span className={`option-badge ${result.optionType.toLowerCase()}`}>{result.optionType}</span></div>
                  <strong>${result.price.toFixed(4)}</strong>
                  <span className="result-model">{result.modelName}</span>
                </div>
              ))}
            </div>
          ) : (
            <div className="result-empty">
              <div className="result-orbit"><span>∑</span></div>
              <strong>Your valuation will appear here</strong>
              <p>Submit an option calculation when a pricing API is available. No sample or placeholder price is shown.</p>
              <div className="result-checklist"><span><Icon name="check" size={15} />Validated market inputs</span><span><Icon name="check" size={15} />Java pricing engine integration</span></div>
            </div>
          )}
          <div className="greeks-unavailable"><span className="greek-symbol">Δ</span><div><strong>Option Greeks</strong><p>Not returned by the current Java PricingResult model.</p></div><span className="unavailable-tag">Not available</span></div>
          <div className="result-footer"><Icon name="bolt" size={15} /><span>Pricing backend status is not exposed over HTTP by the current project.</span></div>
        </div>
      </div>
      <div className="integration-note panel">
        <div className="note-icon"><Icon name="sliders" /></div>
        <div><strong>Backend integration requirements</strong><p>Add an HTTP endpoint that accepts the Java <code>PricingInput</code> fields plus <code>optionType</code> and returns <code>{'{ price, modelName }'}</code>. Greeks require extending the pricing result. See the frontend integration notes in README.</p></div>
      </div>
    </div>
  );
}

function OverviewPage({ rows, loading, error, refresh, setPage }) {
  const maxSizeRows = rows.filter((row) => row.elements === 1000000
    && implementationOrder.includes(row.implementation));
  const bestThroughput = maxSizeRows.reduce((best, row) => row.throughput > (best?.throughput ?? 0) ? row : best, null);
  const memoryRows = rows.filter((row) => row.elements === 1000000
    && row.implementation.includes('memory copy'));
  const gcPeak = maxSizeRows.reduce((best, row) => row.gcCount > (best?.gcCount ?? -1) ? row : best, null);
  const native = maxSizeRows.find((row) => row.implementation === 'Native C');
  const heapScalar = maxSizeRows.find((row) => row.implementation === 'Heap + Scalar');
  const nativeSpeed = native && heapScalar ? heapScalar.averageNs / native.averageNs : null;
  const selectedRows = rows.filter((row) => row.elements === 1000000 && implementationOrder.includes(row.implementation));

  return (
    <div className="page-content">
      <SectionTitle eyebrow="ENGINE OVERVIEW" title="Quant engine overview"
        description="A live view of your quantitative engine and its latest recorded performance."
        action={<button className="secondary-button" onClick={refresh} disabled={loading}><Icon name="refresh" size={16} />{loading ? 'Refreshing…' : 'Refresh snapshot'}</button>} />
      {error && <div className="notice notice-error" role="alert">{error}</div>}
      <div className="metric-grid">
        <MetricCard label="Peak throughput" value={bestThroughput ? `${formatNumber(bestThroughput.throughput / 1000000, 1)}M` : '—'} detail="operations / second · 1M elements" icon="bolt" tone="green" />
        <MetricCard label="Best implementation" value={bestThroughput?.implementation ?? '—'} detail="highest throughput in recorded run" icon="chart" tone="blue" />
        <MetricCard label="Native C vs heap scalar" value={nativeSpeed ? `${formatNumber(nativeSpeed, 2)}×` : '—'} detail="relative speed · 1M elements" icon="arrow" tone="amber" />
        <MetricCard label="Peak GC activity" value={gcPeak ? `${gcPeak.gcCount} events` : '—'} detail={gcPeak ? `${gcPeak.gcTimeMs} ms · ${gcPeak.implementation}` : 'not recorded'} icon="refresh" tone="purple" />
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
            <div><span className="panel-kicker">MEMORY PROFILE</span><h3>Heap observations</h3></div>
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
          <div className="capability"><span className="capability-indicator missing" /><div><strong>HTTP pricing API</strong><small>No web server or REST endpoints</small></div><span className="capability-tag warning-tag">Not exposed</span></div>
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
  const computationRows = rowsForSize.filter((row) => implementationOrder.includes(row.implementation));
  const memoryRows = rowsForSize.filter((row) => row.implementation.includes('memory copy'));
  const heapGc = computationRows.reduce((sum, row) => sum + row.gcCount, 0);
  const gcTime = computationRows.reduce((sum, row) => sum + row.gcTimeMs, 0);

  return (
    <div className="page-content">
      <SectionTitle eyebrow="MODULE 4 · PERFORMANCE" title="Benchmark laboratory"
        description="Measured execution time, throughput, memory, and GC across the engine’s existing implementations."
        action={<button className="secondary-button" onClick={refresh} disabled={loading}><Icon name="refresh" size={16} />Refresh data</button>} />
      {error && <div className="notice notice-error" role="alert">{error}</div>}
      <div className="benchmark-controls panel">
        <div><span className="panel-kicker">DATASET SIZE</span><div className="size-selector" role="group" aria-label="Benchmark dataset size">
          {sizeOptions.map((size) => <button key={size} className={selectedSize === size ? 'active' : ''}
            onClick={() => setSelectedSize(size)}>{formatSize(size)}</button>)}
        </div></div>
        <div className="snapshot-status"><span className="status-pill status-live"><i />Recorded output</span><span>Actual CSV · {rows.length} measurements</span></div>
      </div>
      <div className="metric-grid benchmark-metrics">
        <MetricCard label="Heap + Scalar" value={computationRows.find((row) => row.implementation === 'Heap + Scalar') ? formatDuration(computationRows.find((row) => row.implementation === 'Heap + Scalar').averageNs) : '—'} detail="average execution time" icon="clock" tone="blue" />
        <MetricCard label="Off-Heap + Scalar" value={computationRows.find((row) => row.implementation === 'Off-Heap + Scalar') ? formatDuration(computationRows.find((row) => row.implementation === 'Off-Heap + Scalar').averageNs) : '—'} detail="average execution time" icon="bolt" tone="green" />
        <MetricCard label="Native C" value={computationRows.find((row) => row.implementation === 'Native C') ? formatDuration(computationRows.find((row) => row.implementation === 'Native C').averageNs) : '—'} detail="batched native calculation" icon="chart" tone="amber" />
        <MetricCard label="Observed GC" value={`${heapGc} events`} detail={`${gcTime} ms summed across computation rows`} icon="refresh" tone="purple" />
      </div>

      <div className="benchmark-grid">
        <section className="panel large-chart-panel">
          <div className="panel-heading">
            <div><span className="panel-kicker">COMPUTATION COMPARISON</span><h3>{metric === 'duration' ? 'Execution time' : 'Throughput'} by implementation</h3></div>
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
            <div><span className="panel-kicker">MEMORY BENCHMARK</span><h3>Heap usage snapshot</h3></div>
          </div>
          {loading ? <div className="chart-placeholder"><span className="spinner" />Loading…</div>
            : memoryRows.length ? <MiniBars rows={rows} size={selectedSize} />
              : <div className="empty-state">Memory benchmark rows are not available.</div>}
        </section>
      </div>

      <section className="panel benchmark-table-panel">
        <div className="panel-heading">
          <div><span className="panel-kicker">SOURCE MEASUREMENTS</span><h3>Benchmark results</h3></div>
          <span className="subtle-tag">{formatNumber(selectedSize, 0)} elements</span>
        </div>
        <div className="table-scroll"><table>
          <thead><tr><th>Implementation</th><th>Avg time</th><th>Min / max</th><th>Throughput</th><th>Speedup</th><th>Heap delta</th><th>GC count / ms</th><th>Match</th></tr></thead>
          <tbody>
            {rowsForSize.map((row) => (
              <tr key={row.implementation}>
                <td><span className="implementation-name"><i style={{ backgroundColor: colors[row.implementation] ?? '#91a3b8' }} />{row.implementation}</span></td>
                <td className="numeric-cell">{formatDuration(row.averageNs)}</td>
                <td className="numeric-cell">{formatDuration(row.minimumNs)} / {formatDuration(row.maximumNs)}</td>
                <td className="numeric-cell">{formatNumber(row.throughput / 1000000, 2)}M/s</td>
                <td className="numeric-cell">{formatNumber(row.speedup, 2)}×</td>
                <td className="numeric-cell">{formatNumber(row.heapBytes / 1048576, 2)} MB</td>
                <td className="numeric-cell">{row.gcCount} / {row.gcTimeMs}</td>
                <td><span className={`match-indicator ${row.resultsMatch ? '' : 'mismatch'}`}><i />{row.resultsMatch ? 'Match' : 'Mismatch'}</span></td>
              </tr>
            ))}
            {!loading && rowsForSize.length === 0 && <tr><td colSpan="8" className="table-empty">No results for this dataset size.</td></tr>}
          </tbody>
        </table></div>
        <p className="table-footnote">Heap delta is sampled JVM heap usage from the CSV. Off-heap native memory is not included in this figure. Speedup baselines are generated by the Java benchmark report.</p>
      </section>
      <div className="snapshot-caption"><span><i />Data from <code>target/module4-results.csv</code></span><span>Refresh the CSV after running a new benchmark to update this snapshot.</span></div>
    </div>
  );
}

export default function App() {
  const [page, setPage] = useState('overview');
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const { rows, loading, error, refresh } = useBenchmarkData();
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
          <span><i className="status-dot" />Java modules available</span>
          <small>HTTP service not configured</small>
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
          ? <PricingPage />
          : page === 'benchmarks'
            ? <BenchmarksPage rows={rows} loading={loading} error={error} refresh={refresh} />
            : <OverviewPage rows={rows} loading={loading} error={error} refresh={refresh} setPage={navigate} />}
        <footer className="app-footer"><span>PanamaMatrix <span className="footer-dot">·</span> Off-Heap Quantitative Pricing Engine</span><span>Java 25 <span className="footer-dot">·</span> Foreign Memory API <span className="footer-dot">·</span> Vector API</span></footer>
      </main>
    </div>
  );
}
