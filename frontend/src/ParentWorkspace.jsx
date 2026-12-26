import React, { useEffect, useState } from 'react'
import { Icon } from './Icons'
import { Heading, Stats, Status, useData } from './WorkspaceCommon'
import { summarize, tutorSummary } from './parentData'
import './parent.css'

const percent = n => n == null ? '—' : n + '%'
const numberOf = (n, noun) => n + ' ' + noun + (n === 1 ? '' : 's')
const date = value => value ? new Date(value).toLocaleDateString(undefined, { month: 'short', day: 'numeric', year: 'numeric' }) : 'No submissions yet'
const rooms = child => child.classrooms.map(r => r.name).join(' · ') || 'No current classroom'

function Identity({ child }) {
  const initials = child.fullName.trim().split(/\s+/).slice(0, 2).map(s => s[0]).join('').toUpperCase()
  return <div className="family-id">
    <span className="family-avatar" aria-hidden="true">{initials}</span>
    <div><h2>{child.fullName}</h2><small>@{child.username}</small></div>
  </div>
}

function Family({ user, children, directory, navigate }) {
  const active = children.filter(c => c.lastAttemptAt).sort((a,b) => b.lastAttemptAt.localeCompare(a.lastAttemptAt))
  return <>
    {directory ? <Heading caption="FAMILY DIRECTORY" title="My children"/> :
      <section className="th-hero family-hero">
        <div><div className="section-kicker"><span/> FAMILY OVERVIEW</div>
          <h1 className="th-title">Welcome, {user.fullName.split(' ')[0]}.</h1>
          <p>{active.length ? 'See recent practice and find a question to talk through together.' :
            'Follow each child’s progress as they complete practice sets.'}</p>
          <button className="tw-primary-button" onClick={() => navigate('children')}>My children <Icon name="arrow" size={16}/></button>
        </div>
        <svg viewBox="0 0 280 200" className="th-orbit" aria-hidden="true">
          <defs>
            <linearGradient id="moonlight" x2=".6" y2="1"><stop stopColor="#e1fff9"/><stop offset=".45" stopColor="#72ddd0"/><stop offset="1" stopColor="#5778cb"/></linearGradient>
            <linearGradient id="sunset" x2=".3" y2="1"><stop stopColor="#ffe2b8"/><stop offset="1" stopColor="#e57ca6"/></linearGradient>
          </defs>
          <g transform="rotate(-30 140 100)" fill="none" stroke="#cadcff" opacity=".55">
            <ellipse cx="140" cy="100" rx="133" ry="49"/><ellipse cx="140" cy="100" rx="109" ry="76" strokeDasharray="2 7"/>
          </g>
          <path fill="url(#moonlight)" d="M157 25a73 73 0 1 0 56 108A67 67 0 0 1 157 25Z"/>
          <circle cx="199" cy="76" r="25" fill="url(#sunset)"/>
          <circle cx="43" cy="137" r="9" fill="#d1b1ff"/>
          <path d="m60 26 4 12 12 4-12 4-4 12-4-12-12-4 12-4zM234 120l3 9 9 3-9 3-3 9-3-9-9-3 9-3z" fill="#fff2cb"/>
        </svg>
      </section>}
    {!directory && <div className="th-between"><h2>Learning at a glance</h2><small>{children.length} linked {children.length === 1 ? 'child' : 'children'}</small></div>}
    <div className="family-grid">{children.map(child => <article className="tw-panel family-card" key={child.id}>
      <Identity child={child}/>
      {directory ? <div className="family-rooms">
        {!child.classrooms.length && <p>No current classroom. Completed work stays in Progress.</p>}
        {child.classrooms.map(r => <div className="family-line" key={r.id}><Icon name="school" size={18}/>
          <div><b>{r.name}</b><small>{r.subjects.join(' · ') || 'No subjects assigned'}</small></div></div>)}
      </div> : <>
        <small>{rooms(child)}</small>
        <div className="family-metrics">
          <div><small>Accuracy</small><strong>{percent(child.accuracyPercent)}</strong></div>
          <div><small>Attempts</small><strong>{child.attempts}</strong></div>
        </div>
        <small>{child.lastTaskTitle && <b>{child.lastTaskTitle} · </b>}{date(child.lastAttemptAt)}</small>
      </>}
      <div className="th-flex">
        <button className="tw-secondary-button" onClick={() => navigate('progress', { child: child.id })}>View progress</button>
        <button className="th-link" onClick={() => navigate('insights', { child: child.id })}>Insights →</button>
      </div>
    </article>)}</div>
    {directory && <p>Teachers manage family links. If a child is missing, ask their teacher to check the registered contact.</p>}
  </>
}

function Scores({ summary }) {
  return <section className="tw-panel">
    <h2>Subject accuracy</h2><p>Correct answers across all submitted attempts</p>
    {!summary.scores.length && <small>Scores appear after the first submission.</small>}
    {summary.scores.map(s => <div key={s.id} className="th-score">
      <div className="th-between"><b>{s.name}</b><b>{percent(s.percent)}</b></div>
      <div className="th-bar"><i style={{ width: (s.percent || 0) + '%' }}/></div>
      <small>{numberOf(s.attempts, 'attempt')} · {s.missed} missed</small>
    </div>)}
  </section>
}

function Progress({ child, report, summary, navigate }) {
  const [view, setView] = useState('Assignments')
  const [limit, show] = useState(6)
  const history = view === 'History'
  const rows = history ? report.history : view === 'To do' ? summary.pending : report.assignments
  return <>
    <Stats items={[['Completed', summary.completed + '/' + report.assignments.length, 'check', 'Current sets'],
      ['Accuracy', percent(summary.percent), 'chart', 'All answers'], ['Attempts', report.history.length, 'book', 'Includes retakes'],
      ['To do', summary.pending.length, 'school', 'Awaiting submission']]}/>
    <div className="th-split family-panels">
      <section className="tw-panel"><h2>Recent scores</h2><p>Last eight submissions, oldest first</p>
        {!summary.recent.length ? <small>No scores yet. Current assignments appear below.</small> :
          <div className="family-chart" aria-label="Recent scores">
            {summary.recent.map((a,i) => <div key={a.id} title={a.taskTitle + ' · ' + date(a.completedAt) + ' · ' + percent(a.percent)}
              aria-label={a.taskTitle + ' ' + date(a.completedAt) + ' ' + percent(a.percent)}>
              <b>{percent(a.percent)}</b><i style={{ height: Math.max(2, a.percent) + 'px' }}/><small>{i + 1}</small>
            </div>)}
          </div>}
        <button className="th-link" onClick={() => navigate('insights', { child: child.id })}>Explore learning insights →</button>
      </section>
      <Scores summary={summary}/>
    </div>
    <section className="tw-panel th-fields">
      <div className="th-between"><h2>Practice</h2><div className="th-flex">
        {['Assignments','To do','History'].map(label => <button key={label} className="th-tab"
          aria-pressed={view === label} onClick={() => { setView(label); show(6) }}>{label}</button>)}
      </div></div>
      {!rows.length && <small>{history ? 'No attempts recorded yet.' : report.assignments.length ? 'All current sets have been submitted.' : 'No assignments are unlocked right now.'}</small>}
      <div>{rows.slice(0, limit).map(a => <div className="th-row" key={a.id}>
        <span><b>{history ? a.taskTitle : a.title}</b><small>{a.subjectName} · {history
          ? 'Attempt ' + a.attemptNumber + ' · ' + date(a.completedAt) + ' · ' + a.correctCount + '/' + a.totalQuestions + ' correct'
          : numberOf(a.questionCount, 'question') + (a.attemptCount ? ' · Best ' + percent(a.bestPercent) : '')}</small></span>
        <span className={history || a.attemptCount ? 'th-value' : 'th-warn'}>{history ? percent(a.percent) : a.attemptCount ? 'Latest ' + percent(a.lastPercent) : 'To do'}</span>
      </div>)}</div>
      {rows.length > limit && <button className="th-link" onClick={() => show(limit + 6)}>Show more</button>}
    </section>
  </>
}

function TutorActivity({ report, child }) {
  const load = useData('students/' + encodeURIComponent(child.id) + '/progress')
  if (load.error) return <div className="th-error" role="alert">Tutor activity is unavailable right now. <button onClick={load.retry}>Retry</button></div>
  if (!load.data) return <Status load={load}/>
  const usage = tutorSummary(load.data[0], report)
  return <section className="tw-panel th-fields"><h2>Guided practice</h2>
    <small>Recorded since analytics was enabled. Practice checks are separate from submitted scores.</small>
    {usage ? <>
      <Stats items={[['Answer checks', usage.checks, 'check'], ['Incorrect checks', usage.incorrect, 'help'],
        ['Initial hints', usage.hints, 'book'], ['Chat replies', usage.chats, 'teacher']]}/>
      <div>{usage.subjects.map(s => <div key={s.subjectId} className="th-row">
        <span><b>{s.name}</b><small>{s.incorrectChecks} incorrect checks out of {s.checks}</small></span>
        <span className="th-value">{s.tutorReplies} tutor replies</span>
      </div>)}</div>
    </> : <small>No guided practice recorded yet.</small>}
  </section>
}

function Insights({ report, summary, child }) {
  const { improvement, revisit, pending } = summary
  const best = summary.scores[0]
  return <>
    <div className="th-split family-panels">
      <section className="tw-panel"><h2>What to try together</h2>
        {improvement && <div className="family-line"><Icon name="chart"/><div><b>Progress on {improvement.taskTitle}</b>
          <p>The latest score rose from {percent(improvement.previous)} to {percent(improvement.percent)}. Ask which strategy made the difference.</p></div></div>}
        {revisit && <div className="family-line"><Icon name="book"/><div><b>Revisit {revisit.name}</b>
          <p>{revisit.missed} missed across {numberOf(revisit.attempts, 'attempt')}. Pick one tricky question and ask your child to explain the first step.</p></div></div>}
        {best && !improvement && best.percent >= 80 && <div className="family-line"><Icon name="check"/><div><b>Build on {best.name}</b>
          <p>With {percent(best.percent)} accuracy, try having your child teach you one of the methods they used.</p></div></div>}
        {pending.length > 0 && <div className="family-line"><Icon name="school"/><div><b>Plan a practice session</b>
          <p>Try “{pending[0].title}” next. It is available in {pending[0].subjectName} and has no submission yet.</p></div></div>}
        {!best && !pending.length && <p>There are no assignments or scores to review yet. Check back after the teacher unlocks a set.</p>}
      </section>
      <Scores summary={summary}/>
    </div>
    <TutorActivity child={child} report={report}/>
  </>
}

function ChildReport({ child, page, navigate, refresh }) {
  const load = useData('me/children/' + encodeURIComponent(child.id) + '/progress')
  if (load.status === 404) return <div className="th-error">This child is no longer available. <button onClick={() => navigate('children')}>My children</button></div>
  if (!load.data) return <Status load={load}/>
  const [report] = load.data
  const summary = summarize(report)
  const props = { report, summary, child, navigate }
  return <>
    <div className="th-between"><div><h2>{child.fullName}</h2><small>{rooms(child)}</small></div>
      <button className="tw-secondary-button" onClick={refresh}>Refresh</button></div>
    {page === 'progress' ? <Progress {...props}/> : <Insights {...props}/>}
  </>
}

export default function ParentWorkspace({ user, page, params, navigate }) {
  const load = useData('me/children')
  const selected = params.get('child')
  useEffect(() => { window.scrollTo(0, 0) }, [page, selected])
  if (!load.data) return <Status load={load}/>
  const [children] = load.data
  if (!children.length) return <div className="th"><section className="shell-empty-state">
    <span className="shell-empty-icon"><Icon name="parent" size={30}/></span>
    <h1 className="th-title">No linked children yet</h1>
    <p>Ask your child’s teacher to check the phone number or email registered for you. Your children will appear here automatically.</p>
    <button className="tw-secondary-button" onClick={load.retry}>Refresh</button>
  </section></div>
  if (page === 'overview' || page === 'children') return <div className="th">
    <Family user={user} children={children} directory={page === 'children'} navigate={navigate}/>
    <button className="th-link" onClick={load.retry}>Refresh family details</button>
  </div>
  const child = selected ? children.find(c => c.id === selected) : children[0]
  return <div className="th">
    <Heading caption="FAMILY WORKSPACE" title={page === 'progress' ? 'Progress' : 'Learning insights'}>
      <select aria-label="Select child" value={child?.id || ''} onChange={e => navigate(page, { child: e.target.value })}>
        {!child && <option disabled value="">Choose a child</option>}
        {children.map(c => <option key={c.id} value={c.id}>{c.fullName} · @{c.username}</option>)}
      </select>
    </Heading>
    {child ? <ChildReport key={child.id} refresh={load.retry} child={child} page={page} navigate={navigate}/>
      : <div className="th-error" role="alert">This child is unavailable. Choose a linked child above.</div>}
  </div>
}
