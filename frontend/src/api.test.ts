import { describe, expect, it } from 'vitest';
import { roleFromToken, socketUrl } from './api';

describe('console identity helpers', () => {
  it('uses a secure WebSocket and encodes a ticket as one parameter', () => {
    const result = new URL(socketUrl('ticket', 'example&value', 'https://console.example.com'));
    expect(result.protocol).toBe('wss:');
    expect(result.pathname).toBe('/ws/messages');
    expect(result.searchParams.get('ticket')).toBe('example&value');
    expect(result.searchParams.has('subscriberId')).toBe(false);
  });

  it('uses token role only when it is a known console role', () => {
    const token = (roles: string[]) => 'header.' + btoa(JSON.stringify({ roles })) + '.signature';
    expect(roleFromToken(token(['PUBLISHER']))).toBe('PUBLISHER');
    expect(roleFromToken(token(['OWNER']))).toBeUndefined();
    expect(roleFromToken('malformed')).toBeUndefined();
  });
});
