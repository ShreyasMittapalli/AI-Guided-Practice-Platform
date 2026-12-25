import test from 'node:test'
import assert from 'node:assert/strict'
import { readEvents, recoverTurn } from './src/tutorStream.js'

const delta = 'event: delta\r\ndata: {"text":"Think ✦"}\r\n\r\n'
const done = 'event: done\ndata: {"id":"t1","tutorText":"Think ✦"}\n\n'
for (const split of [true, false]) {
  test(split ? 'split UTF-8 and CRLF frames' : 'coalesced frames', async () => {
    const bytes = new TextEncoder().encode(delta + done)
    const body = new ReadableStream({ start(c) {
      if (split) for (const byte of bytes) c.enqueue(Uint8Array.of(byte))
      else c.enqueue(bytes)
      c.close()
    } })
    let preview = ''
    const turn = await readEvents(body, part => { preview += part })
    assert.equal(preview, 'Think ✦')
    assert.equal(turn.tutorText, preview)
  })
}
test('partial replies cannot become saved turns', async () => {
  await assert.rejects(readEvents(new Response(delta).body, () => {}), /interrupted/)
  const error = 'event: error\ndata: {"detail":"Try again"}\n\n'
  await assert.rejects(readEvents(new Response(delta + error).body, () => {}), /Try again/)
})

test('interrupted stream recovers only the matching saved turn without resending', async () => {
  const message = { clientTurnId: 'req', text: 'help' }
  const saved = { id: 'turn', sessionId: 'session', kind: 'CHAT', requestId: 'req',
    studentText: 'help', tutorText: 'Try this.' }
  let reads = 0
  const result = await recoverTurn('session', message, new AbortController().signal, async (path, options) => {
    assert.equal(path, '/api/v1/tutor-sessions/session')
    assert.equal(options.method, undefined)
    reads++
    return { turns: reads === 1 ? [{ ...saved, requestId: 'other' }, { ...saved, studentText: 'other' }] : [saved] }
  })
  assert.equal(result.id, 'turn')
  assert.equal(reads, 2)
})

test('cancelled recovery never reads another conversation', async () => {
  const controller = new AbortController()
  controller.abort()
  assert.equal(await recoverTurn('session', {}, controller.signal, () => assert.fail()), null)
})
