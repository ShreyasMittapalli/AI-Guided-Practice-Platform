import React, { useEffect, useRef, useState } from 'react'
import { apiJson } from './api'
import './tutor.css'

export default function TutorPanel({ taskId, questionId, attemptNumber, turns, solved, busy, setSending, onTurn }) {
  const [draft, setDraft] = useState('')
  const [error, setError] = useState('')
  const [open, setOpen] = useState(true)
  const log = useRef(null)
  const pending = useRef(null)
  const last = turns.at(-1)

  useEffect(() => {
    if (last.kind === 'CHECK') setOpen(true)
  }, [last.id])
  useEffect(() => {
    if (!log.current) return
    log.current.scrollTop = log.current.scrollHeight
    if (last.correct === false && window.matchMedia('(max-width: 960px)').matches) {
      log.current.scrollIntoView({ block: 'nearest' })
    }
  }, [open, last.id])

  async function send(text) {
    text = text.trim()
    if (busy || solved || !text) return
    setSending(true)
    setError('')
    if (pending.current?.text !== text) {
      pending.current = { clientTurnId: crypto.randomUUID(), text }
    }
    try {
      let sessionId = last.sessionId
      // Older unfinished conversations predate tutorSessions. Resume them on first send.
      if (!sessionId) {
        const path = '/api/v1/student/tasks/' + encodeURIComponent(taskId)
          + '/questions/' + encodeURIComponent(questionId) + '/tutor-session'
        const { session } = await apiJson(path, { method: 'POST', body: { attemptNumber } })
        sessionId = session.id
      }
      const reply = await apiJson('/api/v1/tutor-sessions/' + encodeURIComponent(sessionId) + '/turns',
        { method: 'POST', body: pending.current })
      pending.current = null
      onTurn(reply)
      setDraft('')
    } catch (err) {
      setDraft(text)
      setError(err.message || 'Message failed. Try sending again.')
    } finally {
      setSending(false)
    }
  }

  return <aside className="tutor" aria-label="Practice tutor">
    <button type="button" className="tutor-head" onClick={() => setOpen(!open)} aria-expanded={open}>
      <strong>✦ Practice tutor</strong><span>{open ? 'Hide' : 'Show'}</span>
    </button>
    {open && <>
      <div className="tutor-log" ref={log} role="log" aria-label="Conversation">
        {turns.map(turn => <React.Fragment key={turn.id}>
          <p className="tutor-mine"><b>{turn.kind === 'CHECK' ? 'Your answer' : 'You'}</b>{turn.studentText}</p>
          {turn.tutorText && <p><b>Tutor</b>{turn.tutorText}</p>}
        </React.Fragment>)}
      </div>
      {solved ? <p className="tutor-done">✓ Solved • Your conversation is saved.</p> : <>
        <div className="tutor-tools">
          {['Repeat hint', "I'm ready"].map(label => <button type="button" key={label}
            disabled={busy || !!draft} onClick={() => send(label)}>{label}</button>)}
        </div>
        <form onSubmit={event => { event.preventDefault(); send(draft) }}>
          <input aria-label="Message tutor" placeholder="Share your thinking…" maxLength={1000}
            value={draft} onChange={event => setDraft(event.target.value)} disabled={busy}/>
          <button className="tw-primary-button" disabled={busy || !draft.trim()}>Send</button>
        </form>
        {error && <p role="alert">{error}</p>}
        <small>Guided prompts · Chat saved with this attempt</small>
      </>}
    </>}
  </aside>
}
