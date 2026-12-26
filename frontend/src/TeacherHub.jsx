import React from 'react'
import { quantity } from './teacherData'
import { Icon } from './Icons'
import { useData, Status, Stats } from './WorkspaceCommon'

export function TeacherHome({ user, navigate }) {
  const load = useData('classrooms', 'students', 'tasks')
  if (!load.data) return <Status load={load}/>
  const [rooms, students, tasks] = load.data
  const drafts = tasks.filter(t => !t.published)
  const recent = [...tasks].sort((a,b) => String(b.createdAt || '').localeCompare(a.createdAt || '')).slice(0, 5)
  return <div className="th">
    <section className="th-hero">
      <div><div className="section-kicker"><span/> TEACHER WORKSPACE</div>
        <h1 className="th-title">Welcome, {user.fullName.split(' ')[0]}.</h1>
        <p>{drafts.length ? drafts.length + (drafts.length === 1 ? ' draft is' : ' drafts are') + ' waiting for review.' : 'Create a practice set or check how your classes are doing.'}</p>
        <button className="tw-primary-button" onClick={() => navigate('assignments', { edit: 'new' })}>+ New assignment</button>
      </div>
      <svg viewBox="0 0 300 200" className="th-orbit" aria-hidden="true">
        <defs><linearGradient id="planet" x2=".75" y2="1"><stop stopColor="#ffcfb3"/><stop offset=".32" stopColor="#c09aff"/><stop offset=".72" stopColor="#7651da"/><stop offset="1" stopColor="#382584"/></linearGradient>
        <clipPath id="orb"><circle cx="150" cy="100" r="67"/></clipPath></defs>
        <g transform="rotate(-21 150 100)">
          <ellipse cx="150" cy="100" rx="135" ry="37" stroke="#c4baff" fill="none" opacity=".44"/>
          <circle cx="150" cy="100" r="67" fill="url(#planet)"/>
          <g clipPath="url(#orb)" stroke="#f4d6ff" fill="none" opacity=".22">
            <path d="M65 40 Q140 86 240 49 M75 58 Q140 97 240 68 M58 105 Q135 145 233 111" strokeWidth="8"/>
            <path d="M68 67 Q140 110 238 74 M60 121 Q120 165 246 116" strokeWidth="3"/>
          </g>
          <path d="M39 100a111 25 0 1 0 222 0" fill="none" stroke="#efdfff" strokeWidth="6"/>
          <circle cx="32" cy="82" r="8" fill="#84e9f4"/><circle cx="274" cy="115" r="5" fill="#ffcb93"/>
        </g>
        <path d="m63 20 3 11 11 3-11 3-3 11-3-11-11-3 11-3zM249 143l2 8 8 2-8 2-2 8-2-8-8-2 8-2z" fill="#fff5e1"/>
      </svg>
    </section>
    <Stats items={[[ 'Classrooms', rooms.length, 'school'], ['Students', students.length, 'student'],
      ['Published', tasks.length - drafts.length, 'book'], ['Drafts', drafts.length, 'teacher']]}/>
    <div className="th-split">
      <section className="tw-panel"><div className="th-between"><h2>Classrooms</h2><button className="th-link" onClick={() => navigate('classrooms')}>Manage</button></div>
        {!rooms.length && <p>Create a classroom to enroll students and assign practice.</p>}
        {rooms.map(room => <button className="th-row" key={room.id} onClick={() => navigate('analytics', { room: room.id })}>
          <span className="th-mark"><Icon name="chart" size={19}/></span><span><b>{room.name}</b><small>{quantity(room.studentCount, 'student')} · {quantity(room.subjects.length, 'subject')}</small></span><Icon name="arrow" size={16}/>
        </button>)}
      </section>
      <section className="tw-panel"><div className="th-between"><h2>Recent assignments</h2><button className="th-link" onClick={() => navigate('assignments')}>View all</button></div>
        {!recent.length && <p>Your new assignments will appear here.</p>}
        {recent.map(t => <button className="th-row" key={t.id} onClick={() => navigate('assignments', { edit: t.id })}>
          <span><b>{t.title}</b><small>{quantity(t.questions.length, 'question')}</small></span>
          <span className={'tw-tag ' + (t.published ? 'published' : 'draft')}>{t.published ? 'Published' : 'Draft'}</span>
        </button>)}
      </section>
    </div>
  </div>
}
