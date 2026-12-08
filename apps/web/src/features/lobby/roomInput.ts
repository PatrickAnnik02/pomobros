/**
 * The room code in what someone typed or pasted in "join": a code (spelled loosely, the server
 * normalizes it) or a shared link such as https://pomobros.app/r/K7M2QX.
 */
export function roomCodeFrom(input: string): string {
  const trimmed = input.trim();
  const fromLink = /\/r\/([^/?#\s]+)/.exec(trimmed);
  return fromLink?.[1] ?? trimmed;
}
