export type Role = 'ADMIN' | 'PUBLISHER' | 'SUBSCRIBER';
export type Priority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';

export interface Topic {
  id: string;
  name: string;
  active: boolean;
  retentionSeconds: number | null;
}

export interface Subscriber {
  id: string;
  email: string;
  online: boolean;
}

export interface BrokerMessage {
  id: string;
  topicId: string;
  content: string;
  priority: Priority;
  correlationId: string | null;
  timestamp: number;
}

export interface Delivery {
  id: string;
  messageId: string;
  subscriberId: string;
  channel: string;
  status: string;
  attempts: number;
  failureReason: string | null;
}

export interface Snapshot {
  published: number;
  delivered: number;
  pending: number;
  acknowledged: number;
  retryAttempts: number;
  deadLetters: number;
  activeSockets: number;
  queueDepth: number;
  queueCapacity: number;
  deliveriesPerSecond: number;
  averageLatencyMs: number;
  p95LatencyMs: number;
  workerReady: boolean;
}

export class ApiError extends Error {
  constructor(public readonly status: number, message: string) {
    super(message);
  }
}

export async function api<T>(path: string, token?: string, method = 'GET', body?: unknown): Promise<T> {
  const headers = new Headers();
  if (token) headers.set('Authorization', 'Bearer ' + token);
  if (body !== undefined) headers.set('Content-Type', 'application/json');
  const response = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  if (!response.ok) {
    const error = await response.json().catch(() => ({})) as { detail?: string };
    const fallback = response.status === 401 ? 'Sign in to continue.' : 'Request failed (' + response.status + ').';
    throw new ApiError(response.status, error.detail || fallback);
  }
  return (response.status === 204 || response.status === 202 ? undefined : await response.json()) as T;
}

export function roleFromToken(token: string): Role | undefined {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    const role = (JSON.parse(atob(payload)) as { roles?: string[] }).roles?.[0];
    if (role === 'ADMIN' || role === 'PUBLISHER' || role === 'SUBSCRIBER') return role;
  } catch {
    return undefined;
  }
}

export function socketUrl(parameter: 'subscriberId' | 'ticket', value: string, origin = window.location.origin) {
  const endpoint = new URL('/ws/messages', origin);
  endpoint.protocol = endpoint.protocol === 'https:' ? 'wss:' : 'ws:';
  endpoint.searchParams.set(parameter, value);
  return endpoint.href;
}
