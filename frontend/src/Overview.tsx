import type { Snapshot } from './api';

function LineChart({ readings, label, suffix }: { readings: number[]; label: string; suffix: string }) {
  const max = Math.max(1, ...readings);
  const points = readings.map((reading, index) => {
    const x = index * 300 / Math.max(1, readings.length - 1);
    return x + ',' + (72 - reading * 64 / max);
  }).join(' ');
  return <div className="chart">
    <div className="chart-label"><span>{label}</span><strong>{(readings.at(-1) ?? 0).toFixed(1)} {suffix}</strong></div>
    <svg viewBox="0 0 300 76" role="img" aria-label={label + ' over the last minute'} preserveAspectRatio="none">
      <path d="M0 8H300 M0 40H300 M0 72H300" className="chart-grid" />
      {readings.length > 1 && <polyline points={points} className="chart-line" vectorEffect="non-scaling-stroke" />}
    </svg>
  </div>;
}

export default function Overview({ data, readings }: { data: Snapshot | null; readings: Snapshot[] }) {
  const metrics = [
    ['Published', data?.published], ['Delivered', data?.delivered], ['Pending', data?.pending],
    ['Acknowledged', data?.acknowledged], ['Retries', data?.retryAttempts], ['Dead letters', data?.deadLetters],
  ];
  return <section className="panel" aria-label="System overview">
    <header className="section-head"><h2>Broker overview</h2><span className="muted">{data?.activeSockets ?? 0} connected</span></header>
    <div className="numbers">{metrics.map(([label, value]) => <div key={label}>
      <span>{label}</span><strong>{value ?? '—'}</strong>
    </div>)}</div>
    <div className="queue-line">
      <span>Dispatch queue</span><progress max={data?.queueCapacity || 1} value={data?.queueDepth ?? 0} />
      <strong>{data?.queueDepth ?? 0} / {data?.queueCapacity ?? '—'}</strong>
    </div>
    <div className="charts">
      <LineChart readings={readings.map(point => point.deliveriesPerSecond)} label="Delivery throughput" suffix="/s" />
      <LineChart readings={readings.map(point => point.p95LatencyMs)} label="P95 delivery latency" suffix="ms" />
    </div>
  </section>;
}
