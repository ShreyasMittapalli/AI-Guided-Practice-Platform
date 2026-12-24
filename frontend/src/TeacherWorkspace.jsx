import React, { useEffect, useId, useState } from 'react'
import { Icon } from './Icons'
import { apiJson } from './api'

function initialsOf(name) {
  return String(name || '')
    .trim()
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map(part => part[0].toUpperCase())
    .join('') || '?'
}

function PageNotice({ notice, error }) {
  if (!notice && !error) return null
  return <div className="tw-messages">
    {notice && <p className="notice success tw-notice" role="status">{notice}</p>}
    {error && <p className="notice error tw-notice" role="alert">{error}</p>}
  </div>
}

function ParentContacts({ parents }) {
  if (!parents || parents.length === 0) {
    return <span className="tw-muted">No parent contact</span>
  }
  return <ul className="tw-parent-list">
    {parents.map(parent => <li key={parent.id}>
      <strong>{parent.fullName}</strong>
      <span>{parent.phone}{parent.email ? ` · ${parent.email}` : ''}</span>
    </li>)}
  </ul>
}

function StudentForm({ classrooms, fixedClassroomId, onCreated, onCancel }) {
  const formId = useId()
  const [classroomId, setClassroomId] = useState(fixedClassroomId || classrooms?.[0]?.id || '')
  const [username, setUsername] = useState('')
  const [fullName, setFullName] = useState('')
  const [temporaryPassword, setTemporaryPassword] = useState('')
  const [parentFullName, setParentFullName] = useState('')
  const [parentPhone, setParentPhone] = useState('')
  const [parentEmail, setParentEmail] = useState('')
  const [parentPassword, setParentPassword] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    if (!fixedClassroomId && !classroomId && classrooms?.length) {
      setClassroomId(classrooms[0].id)
    }
  }, [classrooms, fixedClassroomId, classroomId])

  async function submit(event) {
    event.preventDefault()
    if (!classroomId) {
      setError('Choose a classroom for this student.')
      return
    }
    setBusy(true)
    setError('')
    const parent = { fullName: parentFullName.trim(), phone: parentPhone.trim() }
    if (parentEmail.trim()) parent.email = parentEmail.trim()
    if (parentPassword.trim()) parent.password = parentPassword
    try {
      const student = await apiJson(`/api/v1/classrooms/${encodeURIComponent(classroomId)}/students`, {
        method: 'POST',
        body: {
          username: username.trim(),
          fullName: fullName.trim(),
          temporaryPassword,
          parents: [parent],
        },
      })
      setUsername('')
      setFullName('')
      setTemporaryPassword('')
      setParentFullName('')
      setParentPhone('')
      setParentEmail('')
      setParentPassword('')
      onCreated(student, { classroomId, username: username.trim() })
    } catch (err) {
      setError(err.message || 'Could not create the student.')
    } finally {
      setBusy(false)
    }
  }

  return <form className="tw-form tw-student-form" onSubmit={submit}>
    <div className="tw-form-grid">
      {!fixedClassroomId && <div className="tw-field wide">
        <label htmlFor={`${formId}-classroom`}>Classroom</label>
        <select id={`${formId}-classroom`} value={classroomId} onChange={e => setClassroomId(e.target.value)} required>
          {(!classrooms || classrooms.length === 0) && <option value="">No classrooms available</option>}
          {(classrooms || []).map(classroom => <option key={classroom.id} value={classroom.id}>{classroom.name}</option>)}
        </select>
      </div>}
      <div className="tw-field">
        <label htmlFor={`${formId}-username`}>Username</label>
        <input id={`${formId}-username`} value={username} onChange={e => setUsername(e.target.value)}
          placeholder="e.g. asha.rao" autoComplete="off" required/>
      </div>
      <div className="tw-field">
        <label htmlFor={`${formId}-fullname`}>Student name</label>
        <input id={`${formId}-fullname`} value={fullName} onChange={e => setFullName(e.target.value)}
          placeholder="Full name" autoComplete="off" required/>
      </div>
      <div className="tw-field wide">
        <label htmlFor={`${formId}-temp-password`}>Temporary password</label>
        <input id={`${formId}-temp-password`} type="password" value={temporaryPassword}
          onChange={e => setTemporaryPassword(e.target.value)} placeholder="Student changes this on first sign-in"
          autoComplete="new-password" required/>
      </div>
    </div>

    <div className="tw-form-subhead">
      <div>
        <div className="section-kicker"><span/> PARENT CONTACT</div>
        <p className="tw-hint">At least one parent or guardian contact is required.</p>
      </div>
    </div>
    <div className="tw-form-grid">
      <div className="tw-field">
        <label htmlFor={`${formId}-parent-name`}>Parent name</label>
        <input id={`${formId}-parent-name`} value={parentFullName} onChange={e => setParentFullName(e.target.value)}
          placeholder="Full name" autoComplete="off" required/>
      </div>
      <div className="tw-field">
        <label htmlFor={`${formId}-parent-phone`}>Parent phone</label>
        <input id={`${formId}-parent-phone`} type="tel" value={parentPhone}
          onChange={e => setParentPhone(e.target.value)} placeholder="Include country code" autoComplete="off" required/>
      </div>
      <div className="tw-field">
        <label htmlFor={`${formId}-parent-email`}>Parent email <span className="tw-optional">optional</span></label>
        <input id={`${formId}-parent-email`} type="email" value={parentEmail}
          onChange={e => setParentEmail(e.target.value)} placeholder="parent@example.com" autoComplete="off"/>
      </div>
      <div className="tw-field">
        <label htmlFor={`${formId}-parent-password`}>Parent password <span className="tw-optional">optional</span></label>
        <input id={`${formId}-parent-password`} type="password" value={parentPassword}
          onChange={e => setParentPassword(e.target.value)} placeholder="For a new parent account"
          autoComplete="new-password"/>
      </div>
    </div>
    {error && <p className="notice error tw-notice" role="alert">{error}</p>}
    <div className="tw-form-actions">
      <button type="submit" className="tw-primary-button" disabled={busy}>{busy ? 'Creating student…' : 'Create student'}</button>
      {onCancel && <button type="button" className="tw-secondary-button" onClick={onCancel} disabled={busy}>Cancel</button>}
    </div>
  </form>
}

export function TeacherClassrooms({ onNavigate }) {
  const [classrooms, setClassrooms] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [showCreate, setShowCreate] = useState(false)
  const [newName, setNewName] = useState('')
  const [creating, setCreating] = useState(false)

  const [selectedId, setSelectedId] = useState(null)
  const [detail, setDetail] = useState(null)
  const [detailLoading, setDetailLoading] = useState(false)
  const [detailError, setDetailError] = useState('')
  const [teacherStudents, setTeacherStudents] = useState([])
  const [showRename, setShowRename] = useState(false)
  const [renameValue, setRenameValue] = useState('')
  const [renaming, setRenaming] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const [showCreateStudent, setShowCreateStudent] = useState(false)
  const [enrollStudentId, setEnrollStudentId] = useState('')
  const [enrolling, setEnrolling] = useState(false)
  const [removingId, setRemovingId] = useState('')

  async function refreshClassrooms() {
    try {
      const data = await apiJson('/api/v1/classrooms')
      setClassrooms(data || [])
      return data || []
    } catch (err) {
      setError(err.message || 'Could not load classrooms.')
      return null
    }
  }

  useEffect(() => {
    let cancelled = false
    apiJson('/api/v1/classrooms')
      .then(data => { if (!cancelled) setClassrooms(data || []) })
      .catch(err => { if (!cancelled) setError(err.message || 'Could not load classrooms.') })
      .finally(() => { if (!cancelled) setLoading(false) })
    return () => { cancelled = true }
  }, [])

  async function refreshDetail(classroomId) {
    const [room, students] = await Promise.all([
      apiJson(`/api/v1/classrooms/${encodeURIComponent(classroomId)}`),
      apiJson('/api/v1/students'),
    ])
    setDetail(room)
    setTeacherStudents(students || [])
    setRenameValue(room.name)
  }

  async function openClassroom(id) {
    setSelectedId(id)
    setDetail(null)
    setDetailError('')
    setError('')
    setNotice('')
    setShowRename(false)
    setShowCreateStudent(false)
    setShowCreate(false)
    setEnrollStudentId('')
    setDetailLoading(true)
    try {
      await refreshDetail(id)
    } catch (err) {
      setDetailError(err.message || 'Could not load the classroom.')
    } finally {
      setDetailLoading(false)
    }
  }

  function backToList() {
    setSelectedId(null)
    setDetail(null)
    setDetailError('')
    setShowRename(false)
    setShowCreateStudent(false)
    setError('')
  }

  async function createClassroom(event) {
    event.preventDefault()
    if (!newName.trim()) return
    setCreating(true)
    setError('')
    setNotice('')
    try {
      const created = await apiJson('/api/v1/classrooms', { method: 'POST', body: { name: newName.trim() } })
      setNewName('')
      setShowCreate(false)
      await refreshClassrooms()
      setNotice(`Classroom "${created.name}" created.`)
    } catch (err) {
      setError(err.message || 'Could not create the classroom.')
    } finally {
      setCreating(false)
    }
  }

  async function renameClassroom(event) {
    event.preventDefault()
    if (!renameValue.trim() || !selectedId) return
    setRenaming(true)
    setError('')
    setNotice('')
    try {
      const updated = await apiJson(`/api/v1/classrooms/${encodeURIComponent(selectedId)}`, {
        method: 'PATCH',
        body: { name: renameValue.trim() },
      })
      setDetail(current => current ? { ...current, name: updated.name } : current)
      setRenameValue(updated.name)
      setShowRename(false)
      await refreshClassrooms()
      setNotice('Classroom renamed.')
    } catch (err) {
      setError(err.message || 'Could not rename the classroom.')
    } finally {
      setRenaming(false)
    }
  }

  async function deleteClassroom() {
    if (!detail) return
    if (!window.confirm(`Delete "${detail.name}"? Students will stay in your student list.`)) return
    setDeleting(true)
    setError('')
    setNotice('')
    try {
      await apiJson(`/api/v1/classrooms/${encodeURIComponent(detail.id)}`, { method: 'DELETE' })
      setSelectedId(null)
      setDetail(null)
      await refreshClassrooms()
      setNotice('Classroom deleted.')
    } catch (err) {
      setError(err.message || 'Could not delete the classroom.')
    } finally {
      setDeleting(false)
    }
  }

  async function enrollExisting(event) {
    event.preventDefault()
    if (!enrollStudentId || !selectedId) return
    setEnrolling(true)
    setError('')
    setNotice('')
    try {
      await apiJson(`/api/v1/classrooms/${encodeURIComponent(selectedId)}/enrollments`, {
        method: 'POST',
        body: { studentId: enrollStudentId },
      })
      setEnrollStudentId('')
      await Promise.all([refreshDetail(selectedId), refreshClassrooms()])
      setNotice('Student enrolled in the classroom.')
    } catch (err) {
      setError(err.message || 'Could not enroll the student.')
    } finally {
      setEnrolling(false)
    }
  }

  async function removeStudent(student) {
    if (!detail) return
    if (!window.confirm(`Remove ${student.fullName} from "${detail.name}"?`)) return
    setRemovingId(student.id)
    setError('')
    setNotice('')
    try {
      await apiJson(`/api/v1/classrooms/${encodeURIComponent(detail.id)}/students/${encodeURIComponent(student.id)}`, {
        method: 'DELETE',
      })
      await Promise.all([refreshDetail(detail.id), refreshClassrooms()])
      setNotice(`${student.fullName} was removed from the classroom.`)
    } catch (err) {
      setError(err.message || 'Could not remove the student.')
    } finally {
      setRemovingId('')
    }
  }

  async function studentCreated(student, meta) {
    setShowCreateStudent(false)
    try {
      await Promise.all([refreshDetail(selectedId), refreshClassrooms()])
    } catch (err) {
      setError(err.message || 'Student was created, but the roster could not be refreshed.')
    }
    setNotice(`Student ${student.fullName} created. Share @${student.username} and the temporary password securely.`)
  }

  if (selectedId) {
    if (detailLoading) {
      return <div className="tw-page">
        <section className="tw-loading" role="status"><span className="loading-spinner" aria-hidden="true"/><span>Loading classroom…</span></section>
      </div>
    }
    if (detailError || !detail) {
      return <div className="tw-page">
        <PageNotice error={detailError || 'Classroom not found.'}/>
        <button type="button" className="tw-secondary-button" onClick={backToList}>← Back to classrooms</button>
      </div>
    }
    const availableStudents = teacherStudents.filter(student =>
      !detail.students.some(rosterStudent => rosterStudent.id === student.id))
    return <div className="tw-page">
      <div className="shell-section-head tw-head">
        <div>
          <button type="button" className="tw-back-link" onClick={backToList}>← All classrooms</button>
          <div className="section-kicker"><span/> CLASSROOM DETAIL</div>
          <h1 className="shell-title tw-title">{detail.name}</h1>
          <p className="shell-muted">{detail.students.length} {detail.students.length === 1 ? 'student' : 'students'} enrolled</p>
        </div>
        <div className="tw-actions">
          <button type="button" className="tw-secondary-button" onClick={() => {
            setShowRename(value => !value)
            setRenameValue(detail.name)
            setError('')
            setNotice('')
          }}>{showRename ? 'Cancel rename' : 'Rename'}</button>
          <button type="button" className="tw-danger-button" onClick={deleteClassroom} disabled={deleting}>
            {deleting ? 'Deleting…' : 'Delete classroom'}
          </button>
        </div>
      </div>

      <PageNotice notice={notice} error={error}/>

      {showRename && <form className="tw-panel tw-create-form" onSubmit={renameClassroom}>
        <div className="tw-field wide">
          <label htmlFor="rename-classroom">Classroom name</label>
          <input id="rename-classroom" value={renameValue} onChange={e => setRenameValue(e.target.value)}
            placeholder="Classroom name" autoFocus required/>
        </div>
        <div className="tw-form-actions">
          <button type="submit" className="tw-primary-button" disabled={renaming}>{renaming ? 'Saving…' : 'Save name'}</button>
          <button type="button" className="tw-secondary-button" onClick={() => setShowRename(false)} disabled={renaming}>Cancel</button>
        </div>
      </form>}

      <section className="tw-panel">
        <div className="tw-panel-head">
          <div>
            <div className="section-kicker"><span/> ROSTER</div>
            <h2 className="shell-heading">Students</h2>
          </div>
          <button type="button" className="tw-primary-button" onClick={() => {
            setShowCreateStudent(value => !value)
            setError('')
            setNotice('')
          }}>{showCreateStudent ? 'Close form' : '+ Create student'}</button>
        </div>

        {showCreateStudent && <div className="tw-subpanel">
          <div className="tw-form-subhead">
            <div>
              <div className="section-kicker"><span/> NEW STUDENT</div>
              <p className="tw-hint">Creates the student and enrolls them in {detail.name}.</p>
            </div>
          </div>
          <StudentForm fixedClassroomId={detail.id} onCreated={studentCreated}
            onCancel={() => setShowCreateStudent(false)}/>
        </div>}

        {detail.students.length === 0
          ? <p className="tw-empty-copy">No students are enrolled in this classroom yet. Create a student or enroll an existing one below.</p>
          : <div className="tw-roster">
            {detail.students.map(student => <article key={student.id} className="tw-roster-row">
              <div className="tw-identity">
                <span className="tw-avatar" aria-hidden="true">{initialsOf(student.fullName)}</span>
                <div>
                  <strong>{student.fullName}</strong>
                  <small>@{student.username}</small>
                </div>
              </div>
              <div className="tw-contact-cell">
                <span className="tw-cell-label">Parent contact</span>
                <ParentContacts parents={student.parents}/>
              </div>
              <button type="button" className="tw-remove-button" disabled={removingId === student.id}
                onClick={() => removeStudent(student)}>
                {removingId === student.id ? 'Removing…' : 'Remove'}
              </button>
            </article>)}
          </div>}
      </section>

      <section className="tw-panel">
        <div className="tw-panel-head">
          <div>
            <div className="section-kicker"><span/> ENROLL</div>
            <h2 className="shell-heading">Add an existing student</h2>
          </div>
        </div>
        {availableStudents.length === 0
          ? <p className="tw-empty-copy">
              Every student in your list is already enrolled here.
              {' '}<button type="button" className="tw-link-button" onClick={() => onNavigate?.('students')}>Open students</button>
            </p>
          : <form className="tw-inline-form" onSubmit={enrollExisting}>
              <div className="tw-field tw-grow">
                <label htmlFor="enroll-student">Student</label>
                <select id="enroll-student" value={enrollStudentId}
                  onChange={e => setEnrollStudentId(e.target.value)} required>
                  <option value="">Choose a student</option>
                  {availableStudents.map(student => <option key={student.id} value={student.id}>
                    {student.fullName} (@{student.username})
                  </option>)}
                </select>
              </div>
              <button type="submit" className="tw-primary-button" disabled={enrolling || !enrollStudentId}>
                {enrolling ? 'Enrolling…' : 'Enroll student'}
              </button>
            </form>}
      </section>
    </div>
  }

  return <div className="tw-page">
    <div className="shell-section-head tw-head">
      <div>
        <div className="section-kicker"><span/> CLASSROOM MANAGEMENT</div>
        <h1 className="shell-title tw-title">Classrooms</h1>
        <p className="shell-muted">Create classrooms and manage student rosters.</p>
      </div>
      <button type="button" className="tw-primary-button" onClick={() => {
        setShowCreate(value => !value)
        setError('')
        setNotice('')
      }}>{showCreate ? 'Close form' : '+ New classroom'}</button>
    </div>

    <PageNotice notice={notice} error={error}/>

    {showCreate && <form className="tw-panel tw-create-form" onSubmit={createClassroom}>
      <div className="tw-field wide">
        <label htmlFor="new-classroom-name">Classroom name</label>
        <input id="new-classroom-name" value={newName} onChange={e => setNewName(e.target.value)}
          placeholder="e.g. Grade 7 Mathematics" autoFocus required/>
      </div>
      <div className="tw-form-actions">
        <button type="submit" className="tw-primary-button" disabled={creating || !newName.trim()}>
          {creating ? 'Creating…' : 'Create classroom'}
        </button>
        <button type="button" className="tw-secondary-button" onClick={() => { setShowCreate(false); setNewName('') }} disabled={creating}>Cancel</button>
      </div>
    </form>}

    {loading
      ? <section className="tw-loading" role="status"><span className="loading-spinner" aria-hidden="true"/><span>Loading classrooms…</span></section>
      : classrooms.length === 0
        ? <section className="shell-empty-state">
            <span className="shell-empty-icon"><Icon name="school" size={30}/></span>
            <h2 className="shell-heading">No classrooms yet</h2>
            <p>Create your first classroom to start adding students and building rosters.</p>
            <button type="button" className="tw-primary-button" onClick={() => setShowCreate(true)}>+ New classroom</button>
          </section>
        : <section className="tw-classroom-grid" aria-label="Your classrooms">
            {classrooms.map(classroom => <article key={classroom.id} className="tw-classroom-card">
              <div className="tw-classroom-card-top">
                <span className="shell-card-icon"><Icon name="school" size={22}/></span>
                <span className="tw-count-badge">{classroom.studentCount} {classroom.studentCount === 1 ? 'student' : 'students'}</span>
              </div>
              <h2 className="tw-card-title">{classroom.name}</h2>
              <div className="tw-card-foot">
                <button type="button" className="shell-card-action as-button" onClick={() => openClassroom(classroom.id)}>
                  Open classroom <Icon name="arrow" size={16}/>
                </button>
              </div>
            </article>)}
          </section>}
  </div>
}

export function TeacherStudents({ onNavigate }) {
  const [students, setStudents] = useState([])
  const [classrooms, setClassrooms] = useState([])
  const [loading, setLoading] = useState(true)
  const [searching, setSearching] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [query, setQuery] = useState('')
  const [reloadKey, setReloadKey] = useState(0)
  const [showCreate, setShowCreate] = useState(false)

  useEffect(() => {
    let cancelled = false
    apiJson('/api/v1/classrooms')
      .then(data => { if (!cancelled) setClassrooms(data || []) })
      .catch(err => { if (!cancelled) setError(err.message || 'Could not load classrooms.') })
    return () => { cancelled = true }
  }, [reloadKey])

  useEffect(() => {
    const controller = new AbortController()
    const timer = setTimeout(() => {
      setSearching(true)
      const trimmed = query.trim()
      const path = trimmed ? `/api/v1/students?q=${encodeURIComponent(trimmed)}` : '/api/v1/students'
      apiJson(path, { signal: controller.signal })
        .then(data => {
          if (controller.signal.aborted) return
          setStudents(data || [])
          setError('')
        })
        .catch(err => {
          if (!controller.signal.aborted && err.name !== 'AbortError') {
            setError(err.message || 'Could not load students.')
          }
        })
        .finally(() => {
          if (!controller.signal.aborted) {
            setSearching(false)
            setLoading(false)
          }
        })
    }, query.trim() ? 220 : 0)
    return () => {
      clearTimeout(timer)
      controller.abort()
    }
  }, [query, reloadKey])

  function handleCreated(student, meta) {
    const classroom = classrooms.find(item => item.id === meta.classroomId)
    setShowCreate(false)
    setQuery('')
    setError('')
    setNotice(`Student ${student.fullName} created${classroom ? ` in ${classroom.name}` : ''}. Share @${student.username} and the temporary password securely.`)
    setReloadKey(value => value + 1)
  }

  return <div className="tw-page">
    <div className="shell-section-head tw-head">
      <div>
        <div className="section-kicker"><span/> STUDENT DIRECTORY</div>
        <h1 className="shell-title tw-title">Students</h1>
        <p className="shell-muted">Review students, their classrooms and parent contacts.</p>
      </div>
      <button type="button" className="tw-primary-button" disabled={classrooms.length === 0}
        onClick={() => {
          setShowCreate(value => !value)
          setError('')
          setNotice('')
        }}>{showCreate ? 'Close form' : '+ Add student'}</button>
    </div>

    <PageNotice notice={notice} error={error}/>

    {!loading && classrooms.length === 0 && <section className="tw-panel tw-inline-cta">
      <div>
        <h2 className="shell-heading">Create a classroom first</h2>
        <p className="tw-empty-copy">Students are created into a classroom. Set one up before adding students.</p>
      </div>
      <button type="button" className="tw-primary-button" onClick={() => onNavigate?.('classrooms')}>Go to classrooms</button>
    </section>}

    {showCreate && classrooms.length > 0 && <section className="tw-panel">
      <div className="tw-form-subhead">
        <div>
          <div className="section-kicker"><span/> NEW STUDENT</div>
          <p className="tw-hint">Create the student login and their required parent contact.</p>
        </div>
      </div>
      <StudentForm classrooms={classrooms} onCreated={handleCreated} onCancel={() => setShowCreate(false)}/>
    </section>}

    <section className="tw-search-row">
      <div className="tw-search-box">
        <Icon name="student" size={18}/>
        <input type="search" value={query} onChange={e => setQuery(e.target.value)}
          placeholder="Search students by name or username" aria-label="Search students"/>
      </div>
      <span className="tw-search-meta">
        {searching ? 'Searching…' : `${students.length} ${students.length === 1 ? 'student' : 'students'}`}
      </span>
    </section>

    {loading
      ? <section className="tw-loading" role="status"><span className="loading-spinner" aria-hidden="true"/><span>Loading students…</span></section>
      : students.length === 0
        ? <section className="shell-empty-state">
            <span className="shell-empty-icon"><Icon name="student" size={30}/></span>
            <h2 className="shell-heading">{query.trim() ? 'No matching students' : 'No students yet'}</h2>
            <p>{query.trim()
              ? 'Try a different name or username.'
              : 'Add your first student to see their classrooms and parent contacts here.'}</p>
            {!query.trim() && classrooms.length > 0 && <button type="button" className="tw-primary-button" onClick={() => setShowCreate(true)}>+ Add student</button>}
          </section>
        : <section className="tw-student-grid" aria-label="Students">
            {students.map(student => <article key={student.id} className="tw-student-card">
              <div className="tw-identity">
                <span className="tw-avatar" aria-hidden="true">{initialsOf(student.fullName)}</span>
                <div>
                  <strong>{student.fullName}</strong>
                  <small>@{student.username}</small>
                </div>
              </div>
              <div className="tw-student-section">
                <span className="tw-cell-label">Classrooms</span>
                {student.classrooms?.length
                  ? <div className="tw-chip-row">
                      {student.classrooms.map(classroom => <span key={classroom.id} className="tw-chip">{classroom.name}</span>)}
                    </div>
                  : <span className="tw-muted">Not enrolled in a classroom</span>}
              </div>
              <div className="tw-student-section">
                <span className="tw-cell-label">Parent contacts</span>
                <ParentContacts parents={student.parents}/>
              </div>
            </article>)}
          </section>}
  </div>
}
