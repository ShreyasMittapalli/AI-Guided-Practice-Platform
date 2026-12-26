import React, { useState, useEffect } from 'react'
import { Heading, Stats, Status, useData } from './WorkspaceCommon'
import { dashboardRows } from './teacherData'
import { Icon } from './Icons'

const percent = value => value == null ? '—' : Math.round(value) + '%'
const count = value => Number(value || 0).toLocaleString()

function Roster({ rows, open }) {
  const [search, setSearch] = useState('')
  const [filter, setFilter] = useState('All')
  const visible = rows.filter(r => (r.fullName + ' ' + r.username).toLowerCase().includes(search.toLowerCase().trim())
    && (filter === 'All' || (filter === 'Below 70%' ? r.answers > 0 && r.accuracyPercent < 70 : !r.answers)))
  return <section className="tw-panel th-fields">
    <div className="th-between"><h2>Student progress</h2>
      <input type="search" placeholder="Find a student" aria-label="Find a student" value={search} onChange={e => setSearch(e.target.value)}/></div>
    <div className="th-flex">{['All', 'Below 70%', 'No submissions'].map(label =>
      <button className="th-tab" key={label} aria-pressed={filter === label} onClick={() => setFilter(label)}>{label}</button>)}</div>
    <div>{!visible.length && <p>No students match this view.</p>}
      {visible.map(s => <button className="th-row" key={s.id} onClick={() => open(s.id)}>
        <span><b>{s.fullName}</b><small>{count(s.attempts)} attempts · {count(s.incorrectChecks)} incorrect checks · {count(s.tutorReplies)} replies</small></span>
        <span className={s.answers && s.accuracyPercent < 70 ? 'th-warn' : 'th-value'}>{s.answers ? percent(s.accuracyPercent) : 'No submissions'}</span>
        <Icon name="arrow" size={16}/>
      </button>)}
    </div>
  </section>
}

function Report({ data, room, student, subjects, open }) {
  const [expanded, expand] = useState(false)
  const { total: t, roster, questions, subjects: scores } = dashboardRows(data.rows, room.students)
  const tasks = new Map(data.tasks.map(task => [task.id, task]))
  const label = id => subjects.find(s => s.id === id)?.name || 'Previous subject'
  const difficult = questions.filter(q => q.misses || q.incorrectChecks)
  const hints = (t.tutorReplies || 0) - (t.chats || 0)
  const active = roster.filter(s => s.activeStudents).length
  return <>
    <Stats items={[[ 'Accuracy', percent(t.accuracyPercent), 'chart', count(t.correctAnswers) + ' of ' + count(t.answers) + ' answers'],
      ['Attempts', count(t.attempts), 'book', count(t.completedStudentTasks) + ' completions'],
      student ? ['Incorrect checks', count(t.incorrectChecks), 'help', count(t.checks) + ' answer checks'] :
        ['Active students', active + '/' + roster.length, 'student', 'Current roster'],
      ['Tutor replies', count(t.tutorReplies), 'teacher', count(t.chats) + ' chat replies']]}/>
    {!t.activeStudents && <div className="tw-panel"><h2>No recorded activity yet</h2>
      <p>Reports include practice recorded since analytics was enabled. New activity may take a few seconds to appear.</p></div>}
    <div className="th-split">
      <section className="tw-panel"><h2>Accuracy by subject</h2><p>Graded submissions, including retakes</p>
        {!scores.length && <small>Waiting for subject data.</small>}
        {scores.map(s => <div key={s.subjectId} className="th-score">
          <div className="th-between"><b>{label(s.subjectId)}</b><b>{percent(s.accuracyPercent)}</b></div>
          <div className="th-bar"><i style={{ width: (s.accuracyPercent || 0) + '%' }}/></div>
          <small>{count(s.answers)} answers · {count(s.incorrectChecks)} incorrect checks</small>
        </div>)}
        <div className="th-review"><h3>Practice checks</h3>
          <dl className="th-list">
            <div><dt>Answers checked</dt><dd>{count(t.checks)}</dd></div>
            <div><dt>Incorrect checks</dt><dd>{count(t.incorrectChecks)}</dd></div>
            <div><dt>Questions to revisit</dt><dd>{difficult.length}</dd></div>
          </dl>
        </div>
      </section>
      <section className="tw-panel"><h2>Tutor usage</h2><p>Hints and follow-up conversations</p>
        <div className="th-usage"><div className="th-ring" style={{ '--part': (t.tutorReplies ? 100 * hints / t.tutorReplies : 0) + '%', '--track': t.tutorReplies ? '#5fd9c4' : '#323852' }}>
          <strong>{count(t.tutorReplies)}<small>replies</small></strong></div>
          <div><b><i/>{count(hints)} hints</b><b><i/>{count(t.chats)} chats</b></div></div>
        <dl className="th-list">{[['Math solver calls', count(t.solverCalls)], ['Tokens used', count((t.inputTokens || 0) + (t.outputTokens || 0))],
          ['Avg. reply time', t.averageReplyMs == null ? '—' : (t.averageReplyMs / 1000).toFixed(2) + ' s']].map(([metric, value]) =>
            <div key={metric}><dt>{metric}</dt><dd>{value}</dd></div>)}</dl>
      </section>
    </div>
    {!student && <Roster rows={roster} open={open}/>}
    <section className="tw-panel">
      <div className="th-between"><h2>Questions to revisit</h2>
        {difficult.length > 5 && <button className="th-link" onClick={() => expand(!expanded)}>{expanded ? 'Show fewer' : 'Show all ' + difficult.length}</button>}</div>
      <p>Ranked by incorrect submissions, then incorrect practice checks.</p>
      {!difficult.length && <small>No missed questions recorded.</small>}
      {difficult.slice(0, expanded ? difficult.length : 5).map(q => {
        const task = tasks.get(q.taskId)
        const item = task?.questions.find(item => item.id === q.questionId)
        return <div className="th-row" key={JSON.stringify([q.taskId, q.questionId])}>
          <span><small>{label(q.subjectId)} · {task?.title || 'Previous assignment'}</small>
          <b>{item?.prompt || 'Previous question · ' + q.questionId.slice(-6)}</b>
          <small>{q.incorrectChecks} incorrect checks · {q.tutorReplies} tutor replies</small></span>
          <span className="th-warn">{q.answers ? q.misses + '/' + q.answers + ' missed' : 'Checks only'}</span>
        </div>
      })}
    </section>
  </>
}

function ClassroomReport({ id, studentId, subjects, navigate }) {
  useEffect(() => { window.scrollTo(0, 0) }, [id, studentId])
  const path = 'classrooms/' + encodeURIComponent(id)
  const detail = useData(path)
  const load = useData(path + '/dashboard' + (studentId ? '?studentId=' + encodeURIComponent(studentId) : ''))
  if (!detail.data) return <Status load={detail}/>
  const [room] = detail.data
  const student = room.students.find(s => s.id === studentId)
  function open(s) { navigate('analytics', s ? { room: id, student: s } : { room: id }) }
  return <>
    <div className="th-between">
      <div><h2>{student?.fullName || room.name}</h2><small>{studentId ? room.name + ' · Individual progress' : 'All recorded activity · Current question labels'}</small></div>
      <div className="th-flex">
        {studentId && <button className="th-link" onClick={() => open()}>← Class report</button>}
        <button className="tw-secondary-button" onClick={() => { detail.retry(); load.retry() }}>Refresh</button>
      </div>
    </div>
    {load.data ? <Report key={studentId || 'class'} room={room} student={studentId} data={load.data[0]} subjects={subjects} open={open}/> : <Status load={load}/>}
  </>
}

export default function TeacherAnalytics({ params, navigate }) {
  const load = useData('classrooms', 'subjects')
  if (!load.data) return <Status load={load}/>
  const [rooms, subjects] = load.data
  const room = rooms.find(r => r.id === params.get('room')) || rooms[0]
  return <div className="th">
    <Heading title="Analytics" caption="CLASSROOM INSIGHTS">
      {room && <select aria-label="Classroom" value={room.id} onChange={e => navigate('analytics', { room: e.target.value })}>
        {rooms.map(r => <option value={r.id} key={r.id}>{r.name}</option>)}</select>}
    </Heading>
    {room ? <ClassroomReport key={room.id} id={room.id} studentId={params.get('student')} subjects={subjects} navigate={navigate}/>
      : <section className="tw-panel"><h2>No classrooms yet</h2><p>Create a classroom to start tracking progress.</p>
        <button className="tw-primary-button" onClick={() => navigate('classrooms')}>Go to classrooms</button></section>}
  </div>
}
