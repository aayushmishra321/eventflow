import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiError, api, roleFromToken, socketUrl } from './api';
import type { BrokerMessage, Delivery, Priority, Snapshot, Subscriber, Topic } from './api';
import Overview from './Overview';

const field = (data: FormData, name: string) => String(data.get(name) ?? '').trim();
const numeric = (data: FormData, name: string) => field(data, name) ? Number(field(data, name)) : undefined;
type Session = { accessToken: string; refreshToken: string; email: string };
type Mode = 'checking' | 'demo' | 'secure';

export default function App() {
  const [mode, setMode] = useState<Mode>('checking');
  const [session, setSession] = useState<Session>();
  const [role, setRole] = useState<ReturnType<typeof roleFromToken>>();
  const [topics, setTopics] = useState<Topic[]>([]);
  const [topicId, setTopicId] = useState('');
  const [subscribers, setSubscribers] = useState<Subscriber[]>([]);
  const [subscriberId, setSubscriberId] = useState('');
  const [history, setHistory] = useState<Delivery[]>([]);
  const [dead, setDead] = useState<Delivery[]>([]);
  const [snapshot, setSnapshot] = useState<Snapshot | null>(null);
  const [readings, setReadings] = useState<Snapshot[]>([]);
  const [health, setHealth] = useState('Checking');
  const [socketState, setSocketState] = useState('Disconnected');
  const [stream, setStream] = useState<BrokerMessage[]>([]);
  const [seen, setSeen] = useState<Set<string>>(new Set());
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');
  const socket = useRef<WebSocket | null>(null);
  const access = session?.accessToken;
  const admin = mode === 'demo' || role === 'ADMIN';
  const publishAllowed = admin || role === 'PUBLISHER';
  const subscribeAllowed = admin || role === 'SUBSCRIBER';
  const canUse = mode === 'demo' || !!access;
  const activeTopic = topics.find(topic => topic.id === topicId);

  useEffect(() => {
    let mounted = true;
    api<Topic[]>('/api/topics').then(result => {
      if (mounted) { setMode('demo'); setTopics(result); }
    }).catch((failure: unknown) => {
      if (!mounted) return;
      setMode('secure');
      if (!(failure instanceof ApiError) || failure.status !== 401) setError(String(failure));
    });
    return () => { mounted = false; socket.current?.close(); };
  }, []);

  useEffect(() => {
    let mounted = true;
    async function refresh() {
      try {
        const state = await api<{ status: string }>('/actuator/health');
        if (mounted) setHealth(state.status === 'UP' ? 'Healthy' : 'Unavailable');
      } catch {
        if (mounted) setHealth('Unavailable');
      }
      if (!canUse) return;
      try {
        const items = await api<Topic[]>('/api/topics', access);
        if (mounted) setTopics(items);
        if (admin) {
          const [live, people, records, failed] = await Promise.all([
            api<Snapshot>('/api/system', access), api<Subscriber[]>('/api/subscribers?limit=50', access),
            api<Delivery[]>('/api/deliveries/history?limit=25', access),
            api<Delivery[]>('/api/deliveries/dead-letter?limit=25', access),
          ]);
          if (mounted) {
            setSnapshot(live);
            setReadings(previous => [...previous.slice(-19), live]);
            setSubscribers(people);
            setHistory(records);
            setDead(failed);
          }
        }
      } catch (failure) {
        if (mounted && failure instanceof ApiError && failure.status === 401) {
          socket.current?.close();
          socket.current = null;
          setSocketState('Disconnected');
          setSession(undefined);
          setRole(undefined);
          setError('Your session expired. Sign in again.');
        }
      }
    }
    void refresh();
    const timer = window.setInterval(() => { void refresh(); }, 3000);
    return () => { mounted = false; window.clearInterval(timer); };
  }, [canUse, admin, access]);

  function action(event: FormEvent<HTMLFormElement>, run: (data: FormData) => Promise<void>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    void perform(() => run(data));
  }

  async function perform(run: () => Promise<void>) {
    setError('');
    setNotice('');
    try { await run(); }
    catch (failure) { setError(failure instanceof Error ? failure.message : String(failure)); }
  }

  async function signIn(data: FormData) {
    const email = field(data, 'email');
    const password = String(data.get('password') ?? '');
    const newRole = field(data, 'newRole');
    if (newRole) await api('/api/auth/register', undefined, 'POST', { email, password, role: newRole });
    const tokens = await api<Omit<Session, 'email'>>('/api/auth/login', undefined, 'POST', { email, password });
    setSession({ ...tokens, email });
    setRole(roleFromToken(tokens.accessToken));
  }

  function signOut() {
    const token = session?.refreshToken;
    socket.current?.close();
    socket.current = null;
    setSession(undefined);
    setRole(undefined);
    setStream([]);
    setSeen(new Set());
    setSubscriberId('');
    setTopicId('');
    setReadings([]);
    setSocketState('Disconnected');
    if (token) void api('/api/auth/logout', undefined, 'POST', { refreshToken: token }).catch(() => undefined);
  }

  async function connect() {
    if (!subscriberId) throw new Error('Register or choose a subscriber first.');
    const endpoint = mode === 'demo' ? socketUrl('subscriberId', subscriberId)
      : socketUrl('ticket', (await api<{ ticket: string }>('/api/auth/socket-ticket', access, 'POST')).ticket);
    socket.current?.close();
    setSocketState('Connecting');
    const connection = new WebSocket(endpoint);
    socket.current = connection;
    connection.onopen = () => { if (socket.current === connection) setSocketState('Connected'); };
    connection.onerror = () => { if (socket.current === connection) setSocketState('Connection error'); };
    connection.onclose = () => { if (socket.current === connection) setSocketState('Disconnected'); };
    connection.onmessage = event => {
      if (socket.current !== connection) return;
      const message = JSON.parse(String(event.data)) as BrokerMessage;
      setStream(previous => [message, ...previous.filter(item => item.id !== message.id)].slice(0, 50));
    };
  }

  return <div className="shell">
    <header className="topbar">
      <div><div className="brand">EventFlow</div><div className="muted">Broker console</div></div>
      <div className="top-actions">
        <span className={'health ' + (health === 'Healthy' ? 'up' : '')}>{health}</span>
        {session && <><span className="muted">{role ?? 'Account'}</span><button className="secondary" onClick={signOut}>Sign out</button></>}
      </div>
    </header>

    <main>
      {error && <div className="feedback error" role="alert">{error}</div>}
      {notice && <div className="feedback" role="status">{notice}</div>}
      {mode === 'checking' && <p role="status">Connecting to EventFlow…</p>}
      {mode === 'secure' && !session && <section className="panel login">
        <h1>Sign in to EventFlow</h1>
        <form onSubmit={event => action(event, signIn)}>
          <label>Email<input name="email" type="email" autoComplete="email" required /></label>
          <label>Password<input name="password" type="password" autoComplete="current-password" required /></label>
          <label>Account action<select name="newRole"><option value="">Sign in</option><option value="PUBLISHER">Register as publisher</option><option value="SUBSCRIBER">Register as subscriber</option></select></label>
          <button>Continue</button>
        </form>
      </section>}

      {canUse && <>
        {admin && <Overview data={snapshot} readings={readings} />}
        <div className="workspace">
          <section className="panel">
            <header className="section-head"><h2>Topics</h2><span className="muted">{topics.length} shown</span></header>
            {publishAllowed && <form className="inline" onSubmit={event => action(event, async data => {
              const topic = await api<Topic>('/api/topics', access, 'POST', { name: field(data, 'name'), retentionSeconds: numeric(data, 'retention') });
              setTopics(previous => [...previous, topic]);
              setTopicId(topic.id);
              setNotice('Topic created.');
            })}>
              <label>Name<input name="name" placeholder="Build notifications" required maxLength={120} /></label>
              <label>Retention (s)<input name="retention" type="number" min={1} max={31536000} placeholder="Optional" /></label>
              <button>Create</button>
            </form>}
            <label>Active workspace topic<select value={topicId} onChange={event => setTopicId(event.target.value)}>
              <option value="">Select a topic</option>
              {topics.map(topic => <option key={topic.id} value={topic.id}>{topic.name}{topic.active ? '' : ' (inactive)'}</option>)}
            </select></label>
            {activeTopic && publishAllowed && <button className="secondary" disabled={!activeTopic.active} onClick={() => void perform(async () => {
              await api('/api/topics/' + topicId, access, 'DELETE');
              setTopics(previous => previous.map(topic => topic.id === topicId ? { ...topic, active: false } : topic));
              setNotice('Topic deactivated.');
            })}>Deactivate topic</button>}
          </section>

          {publishAllowed && <section className="panel">
            <header className="section-head"><h2>Publish message</h2><span className="muted">{activeTopic?.name ?? 'Select a topic'}</span></header>
            <form onSubmit={event => action(event, async data => {
              const published = await api<BrokerMessage>('/api/topics/' + topicId + '/messages', access, 'POST',
                { content: field(data, 'content'), priority: field(data, 'priority'), ttlSeconds: numeric(data, 'ttl') });
              setNotice('Published ' + published.id);
            })}>
              <label>Message<textarea name="content" rows={3} placeholder="Build #42 passed" required maxLength={10000} /></label>
              <div className="inline">
                <label>Priority<select name="priority" defaultValue={'MEDIUM' satisfies Priority}>
                  <option>LOW</option><option>MEDIUM</option><option>HIGH</option><option>URGENT</option>
                </select></label>
                <label>TTL (s)<input name="ttl" type="number" min={1} max={31536000} placeholder="Optional" /></label>
                <button disabled={!activeTopic?.active}>Publish</button>
              </div>
            </form>
          </section>}
        </div>

        {subscribeAllowed && <div className="workspace">
          <section className="panel">
            <header className="section-head"><h2>Subscriber</h2><span className="muted">{socketState}</span></header>
            <form className="inline" onSubmit={event => action(event, async data => {
              const subscriber = await api<Subscriber>('/api/subscribers', access, 'POST', { email: field(data, 'email') });
              if (subscriber.id !== subscriberId) {
                socket.current?.close();
                socket.current = null;
                setSocketState('Disconnected');
                setStream([]);
                setSeen(new Set());
              }
              setSubscriberId(subscriber.id);
              setNotice('Subscriber registered.');
            })}>
              <label>Email<input name="email" type="email" defaultValue={session?.email} required /></label><button>Register</button>
            </form>
            {mode === 'demo' && <label>Existing subscriber<select value={subscriberId}
              onChange={event => { socket.current?.close(); setSubscriberId(event.target.value); setStream([]); setSeen(new Set()); }}>
              <option value="">Select a subscriber</option>
              {subscribers.map(subscriber => <option key={subscriber.id} value={subscriber.id}>{subscriber.email}</option>)}
            </select></label>}
            <form className="subscribe" onSubmit={event => action(event, async data => {
              await api('/api/topics/' + topicId + '/subscriptions', access, 'POST', {
                subscriberId, consumerGroup: field(data, 'group') || undefined,
                filterContains: field(data, 'filter') || undefined, webhook: data.has('webhook'),
              });
              setNotice('Subscription saved.');
            })}>
              <div className="inline">
                <label>Group<input name="group" placeholder="Broadcast if empty" maxLength={80} /></label>
                <label>Content filter<input name="filter" placeholder="Optional text" maxLength={120} /></label>
              </div>
              <label className="check"><input name="webhook" type="checkbox" /> Include configured webhook</label>
              <div className="actions">
                <button disabled={!topicId || !subscriberId || !activeTopic?.active}>Subscribe</button>
                <button type="button" className="secondary" disabled={!topicId || !subscriberId} onClick={() => void perform(async () => {
                  await api('/api/topics/' + topicId + '/subscriptions/' + subscriberId, access, 'DELETE');
                  setNotice('Subscription removed.');
                })}>Unsubscribe</button>
              </div>
            </form>
          </section>
          <section className="panel">
            <header className="section-head"><h2>Incoming messages</h2><div className="actions">
              <button className="secondary" disabled={!subscriberId} onClick={() => void perform(connect)}>Connect</button>
              <button className="secondary" disabled={socketState !== 'Connected'} onClick={() => socket.current?.close()}>Disconnect</button>
            </div></header>
            {stream.length === 0 ? <p className="empty">Connect a subscriber to see messages and offline replay.</p>
              : <ul className="stream">{stream.map(item => <li key={item.id}>
                <div><strong>{item.content}</strong><small>{item.priority} · {new Date(item.timestamp).toLocaleTimeString()}</small><small>{item.id}</small></div>
                <button className="secondary" disabled={seen.has(item.id)} onClick={() => void perform(async () => {
                  await api('/api/messages/' + item.id + '/acknowledgements/' + subscriberId, access, 'PUT');
                  setSeen(previous => new Set(previous).add(item.id));
                })}>{seen.has(item.id) ? 'Acknowledged' : 'Acknowledge'}</button>
              </li>)}</ul>}
          </section>
        </div>}

        {admin && <>
          <section className="panel"><header className="section-head"><h2>Subscriber presence</h2></header>
            {subscribers.length ? <ul className="presence">{subscribers.map(person => <li key={person.id}>
              <span>{person.email}</span><span className={'presence-pill ' + (person.online ? 'online' : '')}>{person.online ? 'Online' : 'Offline'}</span>
            </li>)}</ul> : <p className="empty">No registered subscribers.</p>}
          </section>
          <section className="panel">
            <header className="section-head"><h2>Dead-letter queue</h2><span className="muted">{dead.length} shown</span></header>
            <DeliveryTable values={dead} retry={id => void perform(async () => {
              await api('/api/deliveries/dead-letter/' + id + '/retry', access, 'POST');
              setDead(previous => previous.filter(item => item.id !== id));
              setNotice('Delivery returned to the queue.');
            })} />
          </section>
          <section className="panel"><header className="section-head"><h2>Recent delivery history</h2></header>
            <DeliveryTable values={history} /></section>
        </>}
      </>}
    </main>
  </div>;
}

function DeliveryTable({ values, retry }: { values: Delivery[]; retry?: (id: string) => void }) {
  if (!values.length) return <p className="empty">{retry ? 'No dead-letter deliveries.' : 'No delivery activity yet.'}</p>;
  return <div className="table-wrap"><table><thead><tr>
    <th>Message</th><th>Channel</th><th>Status</th><th>Attempts</th><th>Failure</th>{retry && <th>Action</th>}
  </tr></thead><tbody>{values.map(value => <tr key={value.id}>
    <td className="mono" title={value.messageId}>{value.messageId.slice(0, 8)}</td><td>{value.channel}</td>
    <td>{value.status ?? 'DEAD_LETTER'}</td><td>{value.attempts}</td><td>{value.failureReason ?? '—'}</td>
    {retry && <td><button className="secondary" onClick={() => retry(value.id)}>Retry</button></td>}
  </tr>)}</tbody></table></div>;
}
