import { apiFetch, apiJson } from './api.js'

// A lost connection can hide a successful commit. Only read here, never re-post.
export async function recoverTurn(id, message, signal, read = apiJson) {
  const path = '/api/v1/tutor-sessions/' + encodeURIComponent(id)
  for (const delay of [0, 400, 1000]) {
    if (delay) await new Promise(resolve => setTimeout(resolve, delay))
    if (signal.aborted) return null
    const session = await read(path, { signal })
    const saved = session.turns.find(t => t.kind === 'CHAT' && t.sessionId === id &&
      t.requestId === message.clientTurnId && t.studentText === message.text && t.id && t.tutorText)
    if (saved) return saved
  }
  return null
}

export async function streamTurn(id, message, signal, onDelta) {
  const response = await apiFetch('/api/v1/tutor-sessions/' + encodeURIComponent(id) + '/turns/stream', {
    method: 'POST', signal, body: JSON.stringify(message),
    headers: { 'Content-Type': 'application/json', Accept: 'text/event-stream, application/problem+json' },
  })
  if (!response.ok) {
    const problem = await response.json().catch(() => null)
    throw new Error(problem?.detail || (response.status === 409
      ? 'A reply is already in progress. Try again shortly.' : 'Tutor unavailable. Please retry.'))
  }
  return readEvents(response.body, onDelta)
}

// Network chunks may split UTF-8 characters or contain several events.
export async function readEvents(body, onDelta) {
  const reader = body.pipeThrough(new TextDecoderStream()).getReader()
  let buffer = ''
  try {
    while (true) {
      const { value, done } = await reader.read()
      if (done) throw new Error('Reply interrupted. Please retry.')
      buffer += value
      const frames = buffer.split(/\r?\n\r?\n/)
      buffer = frames.pop()
      for (const frame of frames) {
        const lines = frame.split(/\r?\n/)
        const type = lines.find(line => line.startsWith('event:'))?.slice(6).trim()
        if (!type) continue
        const data = JSON.parse(lines.filter(line => line.startsWith('data:'))
          .map(line => line.slice(5)).join('\n'))
        if (type === 'error') throw new Error(data.detail || 'Reply interrupted. Please retry.')
        if (type === 'delta') onDelta(data.text)
        if (type === 'done' && data.id) return data
      }
    }
  } finally {
    await reader.cancel().catch(() => {})
    reader.releaseLock()
  }
}
