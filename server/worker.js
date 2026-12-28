// Сервер общей косметики: Cloudflare Worker + база D1 (binding DB)
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const ALIVE = 90; // секунд без сигнала, после чего игрок считается вышедшим

async function sha(text) {
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(d)].map(b => b.toString(16).padStart(2, "0")).join("");
}

export default {
  async fetch(request, env) {
    if (request.method !== "POST" || new URL(request.url).pathname !== "/sync")
      return new Response("not found", { status: 404 });
    let body;
    try {
      const text = await request.text();
      if (text.length > 12000) return new Response("too big", { status: 413 });
      body = JSON.parse(text);
    } catch { return new Response("bad json", { status: 400 }); }

    const { uuid, secret, look, want } = body || {};
    if (!UUID.test(uuid) || typeof secret !== "string" || secret.length < 32 ||
        typeof look !== "object" || !look || !Array.isArray(want))
      return new Response("bad request", { status: 400 });
    const lookText = JSON.stringify(look);
    if (lookText.length > 1000) return new Response("too big", { status: 413 });

    const now = Math.floor(Date.now() / 1000);
    // первый ключ запоминается: потом менять эту запись можно только с ним
    const saved = await env.DB.prepare(
      `INSERT INTO players (uuid, hash, look, seen) VALUES (?1, ?2, ?3, ?4)
       ON CONFLICT(uuid) DO UPDATE SET look = ?3, seen = ?4 WHERE hash = ?2`
    ).bind(uuid, await sha(secret), lookText, now).run();
    if (!saved.meta.changes) return new Response("wrong key", { status: 403 });

    const ids = want.slice(0, 200).filter(id => UUID.test(id));
    const players = {};
    for (let i = 0; i < ids.length; i += 90) {
      const part = ids.slice(i, i + 90);
      const marks = part.map(() => "?").join(",");
      const { results } = await env.DB.prepare(
        `SELECT uuid, look FROM players WHERE seen > ? AND uuid IN (${marks})`
      ).bind(now - ALIVE, ...part).all();
      for (const row of results) players[row.uuid] = JSON.parse(row.look);
    }
    return Response.json(players);
  }
};
