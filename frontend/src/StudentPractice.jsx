import React, { useEffect, useRef, useState } from 'react'
import TutorPanel from './TutorPanel'
import { Icon } from './Icons'
import { apiJson } from './api'

function letterFor(index) {
  return String.fromCharCode(65 + (index % 26))
}

function scoreMessage(percent) {
  if (percent === 100) return 'Perfect score!'
  if (percent >= 80) return 'Great work!'
  if (percent >= 50) return 'Good effort — keep practicing.'
  return 'Keep going — review and try again.'
}

export function formatAttemptWhen(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return date.toLocaleString(undefined, {
    month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit',
  })
}

function bestPercentOf(attempts) {
  if (!attempts.length) return null
  return Math.max(...attempts.map(attempt => attempt.percent))
}

export default function StudentPractice() {
  const [taskSets, setTaskSets] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [subjectFilter, setSubjectFilter] = useState('all')
  const [selectedTaskId, setSelectedTaskId] = useState(null)
  const [reloadKey, setReloadKey] = useState(0)

  useEffect(() => {
    let cancelled = false
    setLoading(true)
    setError('')
    apiJson('/api/v1/student/tasks')
      .then(data => {
        if (cancelled) return
        setTaskSets(data || [])
      })
      .catch(err => {
        if (!cancelled) setError(err.message || 'Could not load practice sets.')
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => { cancelled = true }
  }, [reloadKey])

  if (selectedTaskId) {
    return <StudentTaskRunner taskId={selectedTaskId} onBack={() => {
      setSelectedTaskId(null)
      setReloadKey(value => value + 1)
    }}/>
  }

  const subjects = [...new Map(taskSets.map(task => [task.subjectId, task.subjectName])).entries()]
  const visibleSets = subjectFilter === 'all'
    ? taskSets
    : taskSets.filter(task => task.subjectId === subjectFilter)

  return <div className="tw-page">
    <div className="shell-section-head tw-head">
      <div>
        <div className="section-kicker"><span/> GUIDED PRACTICE</div>
        <h1 className="shell-title tw-title">Practice</h1>
        <p className="shell-muted">Answer the question sets your teacher unlocked for your classroom. Retake any set as many times as you like.</p>
      </div>
      {!loading && taskSets.length > 0 && <div className="tw-actions">
        <button type="button" className="tw-secondary-button" onClick={() => setReloadKey(value => value + 1)}>
          Refresh sets
        </button>
      </div>}
    </div>

    {error && <p className="notice error tw-notice" role="alert">{error}</p>}

    {loading
      ? <section className="tw-loading" role="status">
          <span className="loading-spinner" aria-hidden="true"/>
          <span>Loading your practice sets…</span>
        </section>
      : taskSets.length === 0
        ? <section className="shell-empty-state">
            <span className="shell-empty-icon"><Icon name="lock" size={30}/></span>
            <h2 className="shell-heading">No practice sets unlocked yet</h2>
            <p>Your teacher has not unlocked a set for your classroom yet. When they do, it will appear here for you to answer.</p>
            <button type="button" className="tw-secondary-button" onClick={() => setReloadKey(value => value + 1)}>
              Check again
            </button>
          </section>
        : <>
            {subjects.length > 1 && <div className="tw-filter-group" role="group" aria-label="Filter practice sets by subject">
              <button type="button" className={subjectFilter === 'all' ? 'tw-filter-chip active' : 'tw-filter-chip'}
                onClick={() => setSubjectFilter('all')}>All subjects</button>
              {subjects.map(([id, name]) => <button type="button" key={id}
                className={subjectFilter === id ? 'tw-filter-chip active' : 'tw-filter-chip'}
                onClick={() => setSubjectFilter(id)}>{name}</button>)}
            </div>}

            {visibleSets.length === 0
              ? <section className="shell-empty-state">
                  <span className="shell-empty-icon"><Icon name="book" size={30}/></span>
                  <h2 className="shell-heading">No sets for this subject</h2>
                  <p>Try another subject or view all unlocked sets.</p>
                  <button type="button" className="tw-secondary-button" onClick={() => setSubjectFilter('all')}>View all sets</button>
                </section>
              : <section className="sp-set-grid" aria-label="Unlocked practice sets">
                  {visibleSets.map(task => <article key={task.id} className="sp-set-card">
                    <div className="sp-set-top">
                      <span className="tw-chip">{task.subjectName}</span>
                      <span className="tw-count-badge">{task.questionCount} {task.questionCount === 1 ? 'question' : 'questions'}</span>
                    </div>
                    <h2 className="sp-card-title">{task.title}</h2>
                    <p className="sp-set-desc">{task.description || 'Plain multiple-choice and short-answer practice.'}</p>
                    <div className="sp-set-history" aria-label="Attempt history">
                      {task.attemptCount > 0
                        ? <>
                            <span className="sp-history-chip">
                              <strong>{task.attemptCount}</strong> {task.attemptCount === 1 ? 'attempt' : 'attempts'}
                            </span>
                            <span className="sp-history-chip best">Best <strong>{task.bestPercent}%</strong></span>
                            <span className="sp-history-chip">Last <strong>{task.lastPercent}%</strong></span>
                            {task.lastAttemptAt
                              && <span className="sp-history-when">{formatAttemptWhen(task.lastAttemptAt)}</span>}
                          </>
                        : <span className="sp-history-empty">No attempts yet</span>}
                    </div>
                    <div className="sp-set-foot">
                      <button type="button" className="tw-primary-button" onClick={() => setSelectedTaskId(task.id)}>
                        {task.attemptCount > 0 ? 'Practice again' : 'Start practice'} <Icon name="arrow" size={16}/>
                      </button>
                    </div>
                  </article>)}
                </section>}
          </>}
  </div>
}

function StudentTaskRunner({ taskId, onBack }) {
  const [task, setTask] = useState(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState('')
  const [reloadKey, setReloadKey] = useState(0)
  const [index, setIndex] = useState(0)
  const [selected, setSelected] = useState('')
  const [feedback, setFeedback] = useState(null)
  const [checking, setChecking] = useState(false)
  const [submitError, setSubmitError] = useState('')
  const [results, setResults] = useState([])
  const [finished, setFinished] = useState(false)
  const [attempts, setAttempts] = useState([])
  const [savingAttempt, setSavingAttempt] = useState(false)
  const pendingCheck = useRef(null)
  const [turns, setTurns] = useState([])
  const [sending, setSending] = useState(false)
  const [savedAttempt, setSavedAttempt] = useState(null)

  useEffect(() => {
    let cancelled = false
    setLoading(true)
    setLoadError('')
    Promise.all([
      apiJson(`/api/v1/student/tasks/${encodeURIComponent(taskId)}`),
      apiJson(`/api/v1/student/tasks/${encodeURIComponent(taskId)}/attempts`).catch(() => []),
    ])
      .then(([data, history]) => {
        if (cancelled) return
        setTask(data)
        setAttempts(Array.isArray(history) ? history : [])
        const historyTurns = data.turns || []
        setTurns(historyTurns)
        const checks = new Map(historyTurns.filter(t => t.kind === 'CHECK').map(t => [t.questionId, t]))
        const restored = data.questions.flatMap(q => {
          const check = checks.get(q.id)
          return check ? [{ questionId: q.id, answer: check.studentText, correct: check.correct,
            correctAnswer: check.correct ? check.studentText : null }] : []
        })
        const pending = data.questions.findIndex(q => !checks.get(q.id)?.correct)
        const position = pending < 0 ? Math.max(0, data.questions.length - 1) : pending
        const last = restored.find(r => r.questionId === data.questions[position]?.id)
        setIndex(position)
        setSelected(last?.answer || '')
        setFeedback(last || null)
        setSubmitError('')
        setResults(restored)
        setFinished(false)
        setSavingAttempt(false)
        setSavedAttempt(null)
      })
      .catch(err => {
        if (!cancelled) setLoadError(err.message || 'Could not load this practice set.')
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => { cancelled = true }
  }, [taskId, reloadKey])

  if (loading) {
    return <div className="sp-page">
      <section className="tw-loading" role="status">
        <span className="loading-spinner" aria-hidden="true"/>
        <span>Loading practice set…</span>
      </section>
    </div>
  }

  if (loadError || !task) {
    return <div className="sp-page">
      <button type="button" className="tw-back-link" onClick={onBack}>← All practice sets</button>
      <p className="notice error tw-notice" role="alert">{loadError || 'Practice set not available.'}</p>
      <div>
        <button type="button" className="tw-secondary-button" onClick={() => setReloadKey(value => value + 1)}>
          Try again
        </button>
      </div>
    </div>
  }

  const questions = task.questions || []
  const total = questions.length

  if (total === 0) {
    return <div className="sp-page">
      <button type="button" className="tw-back-link" onClick={onBack}>← All practice sets</button>
      <section className="shell-empty-state">
        <span className="shell-empty-icon"><Icon name="book" size={30}/></span>
        <h2 className="shell-heading">No questions yet</h2>
        <p>This practice set has no questions to answer right now.</p>
        <button type="button" className="tw-secondary-button" onClick={onBack}>Back to practice sets</button>
      </section>
    </div>
  }

  const correctCount = results.filter(result => result.correct).length
  const bestBefore = bestPercentOf(attempts)

  function restart() {
    setTurns([])
    setReloadKey(value => value + 1)
    setIndex(0)
    setSelected('')
    setFeedback(null)
    setSubmitError('')
    setResults([])
    setFinished(false)
    setSavedAttempt(null)
    setSavingAttempt(false)
  }

  async function finishAttempt() {
    if (savingAttempt) return
    setSavingAttempt(true)
    setSubmitError('')
    try {
      const saved = await apiJson(`/api/v1/student/tasks/${encodeURIComponent(task.id)}/attempts`, {
        method: 'POST',
        body: {
          answers: results.map(result => ({ questionId: result.questionId, answer: result.answer })),
        },
      })
      setSavedAttempt(saved)
      setAttempts(previous => [saved, ...previous])
      setFinished(true)
    } catch (err) {
      setSubmitError(err.message || 'Could not save this attempt. Please try again.')
    } finally {
      setSavingAttempt(false)
    }
  }

  if (finished) {
    const score = savedAttempt ? savedAttempt.correctCount : results.filter(result => result.correct).length
    const percent = savedAttempt ? savedAttempt.percent : Math.round((score / total) * 100)
    const bestPercent = bestPercentOf(attempts) ?? percent
    const reviewItems = savedAttempt?.answers?.length ? savedAttempt.answers : results
    return <div className="sp-page">
      <div className="shell-section-head tw-head">
        <div>
          <button type="button" className="tw-back-link" onClick={onBack}>← All practice sets</button>
          <div className="section-kicker"><span/> SET COMPLETE</div>
          <h1 className="shell-title tw-title">{task.title}</h1>
          <p className="shell-muted">{task.subjectName} · Unlimited attempts</p>
        </div>
      </div>

      <section className="sp-result-card">
        <div className="sp-score-ring" aria-label={`Score ${percent} percent`}>
          <strong>{percent}%</strong>
          <span>{score} / {total} correct</span>
        </div>
        <div className="sp-result-copy">
          <div className="sp-result-tags">
            <span className="sp-saved-badge">
              <Icon name="check" size={14}/>
              Attempt #{savedAttempt?.attemptNumber ?? attempts.length} saved
            </span>
            {bestPercent === percent && <span className="tw-tag unlocked">Best score</span>}
          </div>
          <h2 className="shell-heading">{scoreMessage(percent)}</h2>
          <p className="tw-empty-copy">
            You answered {score} of {total} correctly. Your best score for this set is {bestPercent}%.
            Review your answers below or try again — you can retake this set as many times as you like.
          </p>
          <div className="tw-form-actions">
            <button type="button" className="tw-primary-button" onClick={restart}>Try again</button>
            <button type="button" className="tw-secondary-button" onClick={onBack}>Back to practice sets</button>
          </div>
        </div>
      </section>

      <section className="tw-panel">
        <div className="tw-panel-head">
          <div>
            <div className="section-kicker"><span/> ATTEMPT HISTORY</div>
            <h2 className="shell-heading">Your attempts</h2>
            <p className="tw-hint">Every completed attempt on this set is saved to your record.</p>
          </div>
          <span className="tw-count-badge">{attempts.length} {attempts.length === 1 ? 'attempt' : 'attempts'}</span>
        </div>
        <div className="sp-attempt-list">
          {attempts.map(attempt => <article key={attempt.id}
            className={attempt.id === savedAttempt?.id ? 'sp-attempt-row current' : 'sp-attempt-row'}>
            <span className="sp-attempt-number">#{attempt.attemptNumber}</span>
            <div className="sp-attempt-main">
              <strong>{attempt.percent}%</strong>
              <span>{attempt.correctCount} / {attempt.totalQuestions} correct</span>
            </div>
            <span className="sp-attempt-when">{formatAttemptWhen(attempt.completedAt)}</span>
            {attempt.percent === bestPercent && <span className="tw-tag unlocked">Best</span>}
          </article>)}
        </div>
      </section>

      <section className="tw-panel">
        <div className="tw-panel-head">
          <div>
            <div className="section-kicker"><span/> REVIEW</div>
            <h2 className="shell-heading">Answer review</h2>
          </div>
        </div>
        <div className="sp-review">
          {reviewItems.map((item, itemIndex) => <article key={`${item.questionId}-${itemIndex}`}
            className={`sp-review-row ${item.correct ? 'correct' : 'wrong'}`}>
            <span className="sp-review-status">
              {itemIndex + 1}. {item.correct ? 'Correct' : 'Incorrect'}
            </span>
            <h3 className="sp-review-prompt">{item.prompt}</h3>
            <p>Your answer: <strong>{item.answer}</strong></p>
            {!item.correct && <p>Correct answer: <strong>{item.correctAnswer}</strong></p>}
            {item.explanation && <p>{item.explanation}</p>}
          </article>)}
        </div>
      </section>
    </div>
  }

  const current = questions[index]
  const isChoice = current.type === 'MULTIPLE_CHOICE'
  const conversation = turns.filter(t => t.questionId === current.id)
  const guided = conversation.some(t => t.tutorText)
  const busy = checking || sending || savingAttempt
  const canSubmit = Boolean(selected.trim()) && !busy && !feedback?.correct
    && feedback?.answer !== selected.trim()

  async function submitAnswer(event) {
    event.preventDefault()
    if (!canSubmit) return
    setChecking(true)
    setSubmitError('')
    try {
      if (pendingCheck.current?.answer !== selected || pendingCheck.current?.questionId !== current.id) {
        pendingCheck.current = { questionId: current.id, answer: selected, requestId: crypto.randomUUID(),
          attemptNumber: task.attemptNumber }
      }
      const response = await apiJson(`/api/v1/student/tasks/${encodeURIComponent(task.id)}/check`, {
        method: 'POST',
        body: pendingCheck.current,
      })
      pendingCheck.current = null
      const result = {
        questionId: current.id,
        prompt: current.prompt,
        type: current.type,
        answer: selected.trim(),
        correct: Boolean(response.correct),
        correctAnswer: response.correctAnswer,
        explanation: response.explanation || '',
      }
      setFeedback(result)
      setTurns(previous => [...previous, response.turn])
      setResults(previous => [...previous.filter(r => r.questionId !== current.id), result])
    } catch (err) {
      setSubmitError(err.message || 'Could not check your answer.')
    } finally {
      setChecking(false)
    }
  }

  function nextQuestion() {
    if (index + 1 >= total) {
      finishAttempt()
      return
    }
    setIndex(value => value + 1)
    setSelected('')
    setFeedback(null)
    setSubmitError('')
  }

  return <div className="sp-page">
    <div className="sp-runner-head">
      <div>
        <button type="button" className="tw-back-link" onClick={onBack}>← All practice sets</button>
        <div className="section-kicker"><span/> {String(task.subjectName || '').toUpperCase()} · GUIDED PRACTICE</div>
        <h1 className="shell-title tw-title">{task.title}</h1>
        <p className="sp-runner-meta">
          Attempt {attempts.length + 1}
          {bestBefore !== null && <> · Best {bestBefore}%</>}
          {' · Unlimited attempts'}
        </p>
      </div>
      <div className="sp-round-badge" aria-live="polite">
        Question {index + 1} of {total}<span>{correctCount} correct</span>
      </div>
    </div>

    <div className="sp-progress" role="progressbar" aria-valuemin={0} aria-valuemax={total}
      aria-valuenow={index + (feedback ? 1 : 0)} aria-label="Practice progress">
      <span style={{ width: `${((index + (feedback ? 1 : 0)) / total) * 100}%` }}/>
    </div>

    <div className={guided ? 'guided-layout' : ''}>
    <section className="sp-question-card">
      <div className="sp-question-index">Question {index + 1}</div>
      <h2 className="sp-question-prompt">{current.prompt}</h2>
      <form onSubmit={submitAnswer}>
        {isChoice
          ? <div className="sp-options" role="radiogroup" aria-label="Answer options">
              {(current.options || []).map((option, optionIndex) => {
                let className = 'sp-option'
                if (feedback && feedback.answer === selected) {
                  if (option === feedback.correctAnswer) className += ' correct'
                  else if (option === selected) className += ' wrong'
                } else if (option === selected) {
                  className += ' selected'
                }
                return <button key={`${current.id}-${optionIndex}`} type="button" className={className}
                  disabled={Boolean(feedback?.correct) || busy} aria-pressed={option === selected}
                  onClick={() => setSelected(option)}>
                  <span className="sp-option-key" aria-hidden="true">{letterFor(optionIndex)}</span>
                  <span>{option}</span>
                </button>
              })}
            </div>
          : <div className="sp-text-answer">
              <label htmlFor="student-answer-input">Your answer</label>
              <input id="student-answer-input" value={selected}
                onChange={event => setSelected(event.target.value)}
                placeholder="Type your answer" autoComplete="off"
                disabled={Boolean(feedback?.correct) || busy} autoFocus/>
            </div>}

        {submitError && <p className="notice error tw-notice" role="alert">{submitError}</p>}

        {feedback && <div className={`sp-feedback ${feedback.correct ? 'correct' : 'wrong'}`}
          role="status" aria-live="polite">
          <strong>{feedback.correct ? 'Correct!' : 'Not quite.'}</strong>
          {!feedback.correct && <p>Use the hint to try again, or keep your last answer and move on.</p>}
          {feedback.correct && !feedback.explanation && <p>Nice work.</p>}
          {feedback.explanation && <p>{feedback.explanation}</p>}
        </div>}

        <div className="sp-actions">
          {!feedback?.correct && <button type="submit" className="tw-primary-button" disabled={!canSubmit}>
                {checking ? 'Checking…' : feedback ? 'Check again' : 'Check answer'}
              </button>}
          {feedback && <button type="button" className={feedback.correct ? 'tw-primary-button' : 'tw-secondary-button'}
                onClick={nextQuestion} disabled={busy || feedback.answer !== selected.trim()}>
                {index + 1 >= total
                  ? (savingAttempt ? 'Saving attempt…' : 'See results')
                  : 'Next question'}
                {!savingAttempt && <Icon name="arrow" size={16}/>}
              </button>}
        </div>
      </form>
    </section>
    {guided && <TutorPanel key={current.id} turns={conversation} solved={feedback?.correct}
      taskId={taskId} attemptNumber={task.attemptNumber} questionId={current.id}
      busy={busy} setSending={setSending} onTurn={turn => setTurns(old => old.some(t => t.id === turn.id) ? old : [...old, turn])}/>}
    </div>
  </div>
}
