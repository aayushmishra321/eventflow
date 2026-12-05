import { setTimeout as pause } from 'node:timers/promises';

const base = new URL(process.env.EVENTFLOW_URL ?? 'http://127.0.0.1:8080');
if (base.protocol !== 'http:' || !['127.0.0.1', 'localhost'].includes(base.hostname)) {
  throw new Error('Run this load generator only against your own localhost EventFlow instance.');
}

const levels = process.argv.slice(2).map(Number);
const cohorts = levels.length ? levels : [100, 500, 1000];
const seconds = Number(process.env.EVENTFLOW_LOAD_SECONDS ?? 6);
const groupSize = 10;

async function post(path, value) {
  const response = await fetch(new URL(path, base), {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(value), signal: AbortSignal.timeout(10000),
  });
  if (!response.ok) {
    await response.body?.cancel();
    throw new Error(String(response.status));
  }
  return response.json();
}

async function batch(items, width, action) {
  const output = [];
  for (let index = 0; index < items.length; index += width) {
    output.push(...await Promise.all(items.slice(index, index + width).map(action)));
  }
  return output;
}

function connect(id, onMessage) {
  const endpoint = new URL('/ws/messages', base);
  endpoint.protocol = 'ws:';
  endpoint.searchParams.set('subscriberId', id);
  const socket = new WebSocket(endpoint);
  socket.addEventListener('message', () => onMessage());
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      socket.close();
      reject(new Error('WebSocket timeout'));
    }, 12000);
    socket.addEventListener('open', () => { clearTimeout(timer); resolve(socket); }, { once: true });
    socket.addEventListener('error', () => { clearTimeout(timer); reject(new Error('WebSocket connection failed')); }, { once: true });
  });
}

async function metrics() {
  try {
    const response = await fetch(new URL('/actuator/prometheus', base), { signal: AbortSignal.timeout(4000) });
    const values = (await response.text()).split('\n');
    const read = match => values.filter(line => match.test(line))
      .map(line => Number(line.trim().split(/\s+/).at(-1))).filter(Number.isFinite);
    const heap = read(/^jvm_memory_used_bytes\{[^}]*area="heap"/);
    return {
      cpu: read(/^process_cpu_usage /)[0] ?? null,
      heapMiB: heap.length ? heap.reduce((a, b) => a + b, 0) / 1048576 : null,
      depth: read(/^eventflow_dispatch_queue_depth /)[0] ?? null,
    };
  } catch {
    return { cpu: null, heapMiB: null, depth: null };
  }
}

function percentile(values, p) {
  if (!values.length) return null;
  const sorted = [...values].sort((a, b) => a - b);
  return sorted[Math.max(0, Math.ceil(sorted.length * p) - 1)];
}

async function scenario(clients) {
  const topics = await batch(Array.from({ length: Math.ceil(clients / groupSize) }, (_, i) => i), 16,
    index => post('/api/topics', { name: 'Load ' + clients + ' / ' + index }));
  const subscriberIds = await batch(Array.from({ length: clients }, (_, i) => i), 24, async index => {
    const subscriber = await post('/api/subscribers', { email: 'load-' + clients + '-' + index + '@example.invalid' });
    const topic = topics[Math.floor(index / groupSize)];
    await post('/api/topics/' + topic.id + '/subscriptions', { subscriberId: subscriber.id });
    return subscriber.id;
  });

  let delivered = 0;
  let replayed = 0;
  const connections = await batch(subscriberIds, 80, id => connect(id, () => { delivered++; }));
  const liveCount = connections.length;
  const latencies = [];
  const samples = [];
  const pending = [];
  let accepted = 0;
  const errors = {};
  const targetRate = Number(process.env.EVENTFLOW_LOAD_RATE ?? Math.max(25, Math.min(clients / 5, 200)));
  const windowStart = performance.now();
  const deadline = windowStart + seconds * 1000;
  let submitted = 0;
  let nextMetrics = windowStart;
  try {
    while (performance.now() < deadline) {
      const now = performance.now();
      const target = Math.floor((now - windowStart) * targetRate / 1000);
      if (now >= nextMetrics) {
        pending.push(metrics().then(sample => samples.push(sample)));
        nextMetrics += 1000;
      }
      while (submitted <= target) {
        const topic = topics[submitted % topics.length];
        const started = performance.now();
        const priority = submitted % 4 === 0 ? 'HIGH' : 'LOW';
        submitted++;
        pending.push(post('/api/topics/' + topic.id + '/messages', { content: 'Load event', priority })
          .then(() => { accepted++; })
          .catch(error => { errors[error.message] = (errors[error.message] ?? 0) + 1; })
          .finally(() => latencies.push(performance.now() - started)));
      }
      await pause(10);
    }
    await Promise.all(pending);
    await pause(1500);
    const liveDelivered = delivered;
    const observationSeconds = (performance.now() - windowStart) / 1000;
    for (const socket of connections.splice(0, 5)) socket.close();
    const replacement = await batch(subscriberIds.slice(0, 5), 5, id => connect(id, () => { replayed++; }));
    connections.push(...replacement);
    await pause(1000);
    const available = name => samples.map(sample => sample[name]).filter(value => value !== null);
    const peak = name => available(name).length ? Math.max(...available(name)) : null;
    return {
      clients: liveCount, seconds, targetPublishesPerSecond: targetRate, submitted, accepted, errors,
      errorPercent: (submitted - accepted) * 100 / submitted,
      acceptedPerSecond: accepted / seconds,
      websocketMessagesWithinDrain: liveDelivered, websocketMessagesPerSecond: liveDelivered / observationSeconds,
      replaysOnFiveReconnects: replayed,
      httpLatencyMs: { mean: latencies.reduce((left, right) => left + right, 0) / latencies.length,
        p95: percentile(latencies, .95), p99: percentile(latencies, .99) },
      sampledPeakCpuRatio: peak('cpu'), sampledPeakHeapMiB: peak('heapMiB'), sampledPeakQueueDepth: peak('depth'),
    };
  } finally {
    for (const socket of connections) socket.close();
  }
}

for (const clients of cohorts) {
  if (!Number.isInteger(clients) || clients < 1 || clients > 1000) throw new Error('Use 1 to 1000 clients.');
  console.log(JSON.stringify(await scenario(clients)));
}
