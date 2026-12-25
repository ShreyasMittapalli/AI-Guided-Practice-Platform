import React, { useEffect, useState } from 'react'
import { Icon } from './Icons'
import { apiJson } from './api'
import { formatAttemptWhen } from './StudentPractice'

export default function StudentProgress({ onNavigate }) {
  const [attempts, setAttempts] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [reloadKey, setReloadKey] = useState(0)

  useEffect(() => {
    let cancelled = false
    setLoading(true)
    setError('')
    apiJson('/api/v1/student/attempts')
      .then(data => {
        if (cancelled) return
        setAttempts(Array.isArray(data) ? data : [])
      })
      .catch(err => {
        if (!cancelled) setError(err.message || 'Could not load your practice record.')
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => { cancelled = true }
  }, [reloadKey])

  const totalAttempts = attempts.length
  const distinctSets = new Set(attempts.map(attempt => attempt.taskId)).size
  const bestPercent = totalAttempts ? Math.max(...attempts.map(attempt => attempt.percent)) : 0
  const averagePercent = totalAttempts
    ? Math.round(attempts.reduce((sum, attempt) => sum + attempt.percent, 0) / totalAttempts)
    : 0

  return <div className="tw-page">
    <div className="shell-section-head tw-head">
      <div>
        <div className="section-kicker"><span/> MY PROGRESS</div>
        <h1 className="shell-title tw-title">Practice record</h1>
        <p className="shell-muted">Every completed attempt on your unlocked sets is saved here. Retake any set as many times as you like — each attempt is recorded.</p>
      </div>
      <div className="tw-actions">
        <button type="button" className="tw-secondary-button" onClick={() => setReloadKey(value => value + 1)}>
          Refresh
        </button>
        <button type="button" className="tw-primary-button" onClick={() => onNavigate?.('practice')}>
          Practice sets <Icon name="arrow" size={16}/>
        </button>
      </div>
    </div>

    {error && <p className="notice error tw-notice" role="alert">{error}</p>}

    {loading
      ? <section className="tw-loading" role="status">
          <span className="loading-spinner" aria-hidden="true"/>
          <span>Loading your practice record…</span>
        </section>
      : totalAttempts === 0
        ? <section className="shell-empty-state">
            <span className="shell-empty-icon"><Icon name="chart" size={30}/></span>
            <h2 className="shell-heading">No attempts recorded yet</h2>
            <p>Open an unlocked practice set and finish it to see your score and attempt history here.</p>
            <button type="button" className="tw-primary-button" onClick={() => onNavigate?.('practice')}>
              Go to practice
            </button>
          </section>
        : <>
            <section className="sp-stat-grid" aria-label="Attempt summary">
              <article className="sp-stat-card">
                <span>Total attempts</span>
                <strong>{totalAttempts}</strong>
              </article>
              <article className="sp-stat-card">
                <span>Sets practiced</span>
                <strong>{distinctSets}</strong>
              </article>
              <article className="sp-stat-card">
                <span>Average score</span>
                <strong>{averagePercent}%</strong>
              </article>
              <article className="sp-stat-card">
                <span>Best score</span>
                <strong>{bestPercent}%</strong>
              </article>
            </section>

            <section className="tw-panel">
              <div className="tw-panel-head">
                <div>
                  <div className="section-kicker"><span/> ATTEMPT HISTORY</div>
                  <h2 className="shell-heading">All attempts</h2>
                  <p className="tw-hint">Newest attempts appear first.</p>
                </div>
                <span className="tw-count-badge">{totalAttempts} {totalAttempts === 1 ? 'attempt' : 'attempts'} recorded</span>
              </div>
              <div className="sp-attempt-list">
                {attempts.map(attempt => <article key={attempt.id} className="sp-attempt-row progress-row">
                  <span className="sp-attempt-number">#{attempt.attemptNumber}</span>
                  <div className="sp-attempt-main">
                    <div className="sp-attempt-tags">
                      <span className="tw-tag subject">{attempt.subjectName}</span>
                    </div>
                    <h3 className="tw-taskset-title">{attempt.taskTitle}</h3>
                    <span className="sp-attempt-when">{formatAttemptWhen(attempt.completedAt)}</span>
                  </div>
                  <div className="sp-attempt-score">
                    <strong>{attempt.percent}%</strong>
                    <span>{attempt.correctCount} / {attempt.totalQuestions} correct</span>
                  </div>
                </article>)}
              </div>
            </section>
          </>}
  </div>
}
