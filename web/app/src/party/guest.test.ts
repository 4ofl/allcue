// @vitest-environment happy-dom
import { afterEach, expect, test, vi } from 'vitest';
import { createParty, joinParty, savePartySettings } from './listenTogether';

vi.mock('@/extension/useYtAuth', () => ({ ytAuthSnapshot: () => ({ signedIn: false, active: null }) }));

afterEach(() => {
  localStorage.clear();
  vi.unstubAllGlobals();
});

test('a signed-out guest can start or join with the same installation identity', async () => {
  const payloads: { userId: string; displayName: string; avatarUrl: string | null }[] = [];
  const fetch = vi.fn(async (_url: string, request: RequestInit) => {
    payloads.push(JSON.parse(String(request.body)));
    return new Response(JSON.stringify({ error: 'test', message: 'Fixture response' }), { status: 400 });
  });
  vi.stubGlobal('fetch', fetch);
  savePartySettings({ customServer: 'https://party.example' });
  await expect(createParty({ autoplayEnabled: false })).rejects.toThrow('Enter a nickname');
  expect(fetch).not.toHaveBeenCalled();
  savePartySettings({ nickname: 'Listener' });
  await expect(createParty({ autoplayEnabled: false })).rejects.toThrow('Fixture response');
  savePartySettings({ nickname: 'New nickname' });
  await expect(joinParty('ABC123')).rejects.toThrow('Fixture response');
  expect(payloads).toHaveLength(2);
  expect(payloads[0]).toMatchObject({ displayName: 'Listener', avatarUrl: null });
  expect(payloads[1]).toMatchObject({ displayName: 'New nickname', avatarUrl: null, userId: payloads[0]?.userId });
});
