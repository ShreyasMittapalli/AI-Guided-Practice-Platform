import React, { useEffect, useState } from 'react'
import { Icon } from './Icons'
import { TeacherClassrooms, TeacherStudents } from './TeacherWorkspace'
import { TeacherHome } from './TeacherHub'
import Assignments from './Assignments'
import TeacherAnalytics from './TeacherAnalytics'
import './teacher.css'
import ParentWorkspace from './ParentWorkspace'
import StudentPractice from './StudentPractice'
import StudentProgress from './StudentProgress'

const ROLE_CONFIG = {
  STUDENT: {
    roleKey: 'student',
    label: 'Student',
    eyebrow: 'STUDENT WORKSPACE',
    greeting: 'Pick up where you left off and keep building your skills.',
    sections: [
      { key: 'overview', label: 'Overview', icon: 'home', title: 'Overview', summary: 'A quick view of your learning space.' },
      { key: 'practice', label: 'Practice', icon: 'book', title: 'Practice', summary: 'Answer the plain Q&A sets your teacher has unlocked for your classroom.' },
      { key: 'progress', label: 'Progress', icon: 'chart', title: 'My progress', summary: 'Review every completed practice attempt and your scores.' },
    ],
  },
  TEACHER: {
    roleKey: 'teacher',
    label: 'Teacher',
    eyebrow: 'TEACHER WORKSPACE',
    greeting: 'Your classroom workspace is ready for the next step.',
    sections: [
      { key: 'overview', label: 'Overview', icon: 'home', title: 'Overview', summary: 'A quick view of your teaching workspace.' },
      { key: 'classrooms', label: 'Classrooms', icon: 'school', title: 'Classrooms', summary: 'Create classrooms, manage rosters, assign subjects and unlock task sets.' },
      { key: 'assignments', label: 'Assignments', icon: 'book', title: 'Assignments' },
      { key: 'analytics', label: 'Analytics', icon: 'chart', title: 'Analytics' },
      { key: 'students', label: 'Students', icon: 'student', title: 'Students', summary: 'Find students, review parent links and follow progress.' },
    ],
  },
  PARENT: {
    roleKey: 'parent',
    label: 'Parent',
    eyebrow: 'PARENT WORKSPACE',
    greeting: "Follow your children's learning in one place.",
    sections: [
      { key: 'overview', label: 'Overview', icon: 'home', title: 'Overview', summary: 'A quick view of your family learning space.' },
      { key: 'children', label: 'My children', icon: 'student', title: 'My children', summary: 'View linked children and classrooms.' },
      { key: 'progress', label: 'Progress', icon: 'chart', title: 'Progress' },
      { key: 'insights', label: 'Learning insights', icon: 'book', title: 'Learning insights' },
    ],
  },
}

function routeFor(roleKey, page) {
  return `#/${roleKey}/${page}`
}

function pageFromHash(rawHash, roleKey, config) {
  const parts = String(rawHash || '').split('?')[0].replace(/^#\/?/, '').split('/').filter(Boolean)
  const [hashRole, hashPage] = parts
  const validPage = config.sections.some(section => section.key === hashPage)
  return hashRole === roleKey && validPage ? hashPage : 'overview'
}

function initialsOf(name) {
  return String(name || '')
    .trim()
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map(part => part[0].toUpperCase())
    .join('') || '?'
}

function Overview({ user, config, onNavigate }) {
  const firstName = String(user.fullName || '').trim().split(/\s+/)[0] || user.fullName
  const sections = config.sections.filter(section => section.key !== 'overview')

  return <>
    <section className="shell-hero">
      <div>
        <div className="section-kicker"><span/> {config.eyebrow}</div>
        <h1 className="shell-title">Welcome, {firstName}.</h1>
        <p className="shell-lead">{config.greeting}</p>
      </div>
      <div className={`shell-hero-art ${config.roleKey}`} aria-hidden="true">
        <Icon name={config.roleKey} size={42}/>
      </div>
    </section>

    <section aria-labelledby="shell-sections-title">
      <div className="shell-section-head">
        <div>
          <div className="section-kicker"><span/> YOUR WORKSPACE</div>
          <h2 className="shell-heading" id="shell-sections-title">Start here</h2>
        </div>
        <p>Choose a section to open it.</p>
      </div>
      <div className="shell-card-grid">
        {sections.map(section => <button key={section.key} type="button" className="shell-card"
          onClick={() => onNavigate(section.key)}>
          <span className="shell-card-icon"><Icon name={section.icon} size={22}/></span>
          <strong>{section.title}</strong>
          <p>{section.summary}</p>
          <span className="shell-card-action">Open {section.label.toLowerCase()} <Icon name="arrow" size={16}/></span>
        </button>)}
      </div>
    </section>

    <section className="shell-account-panel">
      <div>
        <div className="section-kicker"><span/> SIGNED-IN ACCOUNT</div>
        <h2 className="shell-heading">{user.fullName}</h2>
        <p className="shell-muted">You are signed in as a {config.label.toLowerCase()}.</p>
      </div>
      <dl className="shell-account-list">
        <div><dt>Username</dt><dd>@{user.username}</dd></div>
        <div><dt>Role</dt><dd>{config.label}</dd></div>
        <div><dt>Session</dt><dd>Active</dd></div>
      </dl>
    </section>
  </>
}

function PlaceholderSection({ section, config, onBack }) {
  return <div className="shell-placeholder-wrap">
    <div className="shell-section-head">
      <div>
        <div className="section-kicker"><span/> {config.eyebrow}</div>
        <h1 className="shell-title">{section.title}</h1>
      </div>
      <button type="button" className="shell-back-button" onClick={onBack}>
        <span aria-hidden="true">←</span> Overview
      </button>
    </div>
    <section className="shell-empty-state">
      <span className="shell-empty-icon"><Icon name={section.icon} size={30}/></span>
      <h2 className="shell-heading">{section.label} is ready for the next step</h2>
      <p>{section.summary}</p>
      <button type="button" className="shell-card-action as-button" onClick={onBack}>
        Back to overview <Icon name="arrow" size={16}/>
      </button>
    </section>
  </div>
}

export default function AppShell({ user, onSignOut, signingOut }) {
  const config = ROLE_CONFIG[user.role] || ROLE_CONFIG.STUDENT
  const roleKey = config.roleKey
  const [params, setParams] = useState(() => new URLSearchParams(window.location.hash.split('?')[1]))
  const [activePage, setActivePage] = useState(() => pageFromHash(window.location.hash, roleKey, config))

  useEffect(() => {
    function syncRoute() {
      const page = pageFromHash(window.location.hash, roleKey, config)
      const route = routeFor(roleKey, page)
      const query = window.location.hash.startsWith(route + '?') ? window.location.hash.slice(route.length) : ''
      const targetHash = route + query
      setParams(new URLSearchParams(query))
      if (window.location.hash !== targetHash) {
        window.history.replaceState(null, '', targetHash)
      }
      setActivePage(page)
    }
    syncRoute()
    window.addEventListener('hashchange', syncRoute)
    return () => window.removeEventListener('hashchange', syncRoute)
  }, [roleKey])

  function navigate(page, selection) {
    const child = roleKey === 'parent' && ['progress', 'insights'].includes(page) && params.get('child')
    const query = new URLSearchParams(selection ?? (child ? { child } : {})).toString()
    window.location.hash = routeFor(roleKey, page) + (query ? '?' + query : '')
  }

  const activeSection = config.sections.find(section => section.key === activePage) || config.sections[0]

  return <div className="app-shell shell-app">
    <header className="site-header shell-header">
      <div className="brand">
        <div className="brand-mark"><Icon name="book" size={27}/></div>
        <div><div className="brand-name">Guided Practice</div><div className="brand-caption">AI learning platform</div></div>
      </div>
      <div className="shell-account">
        <div className="account-chip">
          <span className="account-avatar" aria-hidden="true">{initialsOf(user.fullName)}</span>
          <span className="account-copy">
            <strong>{user.fullName}</strong>
            <small>{config.label} · @{user.username}</small>
          </span>
        </div>
        <button type="button" className="logout-button" onClick={onSignOut} disabled={signingOut}>
          <Icon name="logout" size={18}/><span>{signingOut ? 'Signing out…' : 'Sign out'}</span>
        </button>
      </div>
    </header>

    <main className="shell-main">
      <aside className="shell-sidebar" aria-label="Workspace navigation">
        <div className="shell-role-card">
          <span className={`shell-role-icon ${roleKey}`}><Icon name={roleKey} size={22}/></span>
          <div>
            <div className="shell-eyebrow">{config.eyebrow}</div>
            <div className="shell-role-name">{config.label} space</div>
          </div>
        </div>
        <nav className="shell-nav">
          {config.sections.map(section => <button key={section.key} type="button"
            className={activePage === section.key ? 'shell-nav-item active' : 'shell-nav-item'}
            aria-current={activePage === section.key ? 'page' : undefined}
            onClick={() => navigate(section.key)}>
            <Icon name={section.icon} size={19}/><span>{section.label}</span>
          </button>)}
        </nav>
        <div className="shell-sidebar-foot">
          <Icon name="lock" size={16}/>
          <p>Signed in securely as <strong>@{user.username}</strong>.</p>
        </div>
      </aside>

      <section className="shell-content" aria-live="polite">
        {user.role === 'PARENT' ? <ParentWorkspace key={user.id + activePage} user={user} page={activePage} params={params} navigate={navigate}/>
          : user.role === 'TEACHER' && activePage === 'overview' ? <TeacherHome user={user} navigate={navigate}/>
          : user.role === 'TEACHER' && activePage === 'assignments' ? <Assignments params={params} navigate={navigate}/>
          : user.role === 'TEACHER' && activePage === 'analytics' ? <TeacherAnalytics params={params} navigate={navigate}/>
          : activePage === 'overview'
          ? <Overview user={user} config={config} onNavigate={navigate}/>
          : activePage === 'classrooms' && user.role === 'TEACHER'
            ? <TeacherClassrooms onNavigate={navigate}/>
            : activePage === 'students' && user.role === 'TEACHER'
              ? <TeacherStudents onNavigate={navigate}/>
              : activePage === 'practice' && user.role === 'STUDENT'
                ? <StudentPractice/>
                : activePage === 'progress' && user.role === 'STUDENT'
                  ? <StudentProgress onNavigate={navigate}/>
                  : <PlaceholderSection section={activeSection} config={config} onBack={() => navigate('overview')}/>}
      </section>
    </main>

    <footer className="site-footer"><span>Guided Practice</span><span className="footer-divider"/> <span>{config.label} workspace</span></footer>
  </div>
}
