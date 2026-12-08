import { vi } from 'vitest';

/** A fetch that answers each call with the next response: [status, body]. */
export function fetchAnswering(...responses: [number, unknown][]) {
  const queue = [...responses];
  return vi.fn<typeof fetch>().mockImplementation(() => {
    const next = queue.shift();
    if (next === undefined) return Promise.reject(new Error('unexpected request'));
    const [status, body] = next;
    return Promise.resolve(
      new Response(JSON.stringify(body), {
        status,
        headers: {
          'Content-Type': status < 400 ? 'application/json' : 'application/problem+json',
        },
      }),
    );
  });
}

export function problem(status: number, code: string, errors?: { field: string; code: string }[]) {
  return { type: `https://pomobros.app/problems/${code}`, title: code, status, code, errors };
}
