import React, { useEffect, useRef, useState } from 'react'
import { apiJson } from './api'
import { streamTurn, recoverTurn } from './tutorStream'
import './tutor.css'

export default function TutorPanel({ taskId, questionId, attemptNumber, turns, solved, busy, setSending, onTurn }) {
  const [draft, setDraft] = useState('')
  const [error, setError] = useState('')
  const [open, setOpen] = useState(true)
  const [recovering, setRecovering] = useState(false)
  const [live, setLive] = useState(null)
  const controller = useRef(null)
  useEffect(() => () => {
    controller.current?.abort()
    controller.current = null
  }, [])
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

  useEffect(() => {
    if (live && log.current) log.current.scrollTop = log.current.scrollHeight
  }, [live])

  async function send(text) {
    text = text.trim()
    if (busy || solved || !text || controller.current) return
    const request = new AbortController()
    controller.current = request
    const timeout = setTimeout(() => request.abort(), 30000)
    setLive({ text, reply: '' })
    setDraft('')
    setSending(true)
    setError('')
    if (pending.current?.text !== text) {
      pending.current = { clientTurnId: crypto.randomUUID(), text }
    }
    let sessionId = last.sessionId
    try {
      // Older unfinished conversations predate tutorSessions. Resume them on first send.
      if (!sessionId) {
        const path = '/api/v1/student/tasks/' + encodeURIComponent(taskId)
          + '/questions/' + encodeURIComponent(questionId) + '/tutor-session'
        const { session } = await apiJson(path, { method: 'POST', body: { attemptNumber } })
        sessionId = session.id
      }
      const reply = await streamTurn(sessionId, pending.current, request.signal, part => {
        setLive(prev => prev && { ...prev, reply: prev.reply + part })
      })
      pending.current = null
      onTurn(reply)
      setDraft('')
    } catch (err) {
      clearTimeout(timeout)
      if (controller.current !== request) return
      if (sessionId && pending.current) {
        setRecovering(true)
        setLive(prev => prev && { ...prev, reply: '' })
        const recovery = new AbortController()
        controller.current = recovery
        const deadline = setTimeout(() => recovery.abort(), 5000)
        const saved = await recoverTurn(sessionId, pending.current, recovery.signal).catch(() => null)
        clearTimeout(deadline)
        if (controller.current !== recovery) return
        if (saved) {
          pending.current = null
          onTurn(saved)
          return
        }
      }
      setDraft(text)
      setError(request.signal.aborted ? 'Reply timed out. Please retry.' : err.message || 'Message failed. Try sending again.')
    } finally {
      clearTimeout(timeout)
      controller.current = null
      setRecovering(false)
      setLive(null)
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
        {live && <>
          <p className="tutor-mine"><b>You</b>{live.text}</p>
          <p aria-live="off"><b>Tutor</b>{live.reply}
            <span className="tutor-typing" aria-hidden="true"><i/><i/><i/></span>
          </p>
        </>}
      </div>
      {live && <span className="tutor-status" role="status">{recovering ? 'Checking for a saved reply…' : 'Tutor is typing…'}</span>}
      {solved ? <p className="tutor-done">✓ Solved • Your conversation is saved.</p> : <>
        <div className="tutor-tools">
          {['Repeat hint', "I'm ready"].map(label => <button type="button" key={label}
            disabled={busy || !!draft} onClick={() => send(label)}>{label}</button>)}
        </div>
        <form onSubmit={event => { event.preventDefault(); send(draft) }}>
          <input aria-label="Message tutor" placeholder="Share your thinking…" maxLength={1000}
            value={draft} onChange={event => setDraft(event.target.value)} disabled={busy}/>
          <button className="tw-primary-button" disabled={busy || !draft.trim()}>{recovering ? 'Checking…' : live ? 'Typing…' : error && draft.trim() === pending.current?.text ? 'Retry' : 'Send'}</button>
        </form>
        {error && <p role="alert">{error}</p>}
        <small>Guided prompts · Chat saved with this attempt</small>
      </>}
    </>}
  </aside>
}
