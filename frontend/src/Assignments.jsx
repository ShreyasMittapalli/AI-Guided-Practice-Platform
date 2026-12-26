import React, { useEffect, useState, useRef } from 'react'
import { apiJson } from './api'
import { Heading, Status, useData } from './WorkspaceCommon'
import { quantity, newQuestion, editQuestion, payload, removeOption } from './teacherData'

function QuestionEditor({ q, index, update }) {
  const choice = q.type === 'MULTIPLE_CHOICE'
  return <div className="th-fields">
    <label>Question type<select value={q.type} onChange={e => update({ type: e.target.value, correctAnswer: '', correctIndex: -1 })}>
      <option value="MULTIPLE_CHOICE">Multiple choice</option><option value="SHORT_ANSWER">Short answer</option>
    </select></label>
    <label>Question prompt<textarea rows="3" value={q.prompt} placeholder="What should students solve?" onChange={e => update({ prompt: e.target.value })}/></label>
    {choice ? <div className="th-fields">
      <b>Choices</b><small>Select the circle next to the correct answer.</small>
      {q.options.map((text, i) => <div className={'th-choice' + (i === q.correctIndex ? ' selected' : '')} key={i}>
        <input type="radio" name={'answer-' + index} aria-label={'Mark choice ' + (i + 1) + ' correct'} checked={q.correctIndex === i}
          onChange={() => update({ correctIndex: i })}/>
        <input aria-label={'Choice ' + (i + 1)} placeholder={'Choice ' + (i + 1)} value={text}
          onChange={e => update({ options: q.options.map((s, j) => j === i ? e.target.value : s) })}/>
        <button className="th-link" aria-label={'Remove choice ' + (i + 1)} disabled={q.options.length <= 2}
          onClick={() => update(removeOption(q, i))}>×</button>
      </div>)}
      <button className="th-link" onClick={() => update({ options: [...q.options, ''] })}>+ Add choice</button>
    </div> : <label>Correct answer<input value={q.correctAnswer} onChange={e => update({ correctAnswer: e.target.value })}/>
      <small>Short answers ignore capitalization and surrounding spaces.</small></label>}
    <div className="th-split">
      <label>Tutor hint · optional<textarea rows="3" placeholder="Suggest a first step without giving the answer." value={q.hint} onChange={e => update({ hint: e.target.value })}/></label>
      <label>Explanation · optional<textarea rows="3" placeholder="Explain the solution after checking." value={q.explanation} onChange={e => update({ explanation: e.target.value })}/></label>
    </div>
  </div>
}

function Editor({ task, rooms, subjects, links, roomId, close }) {
  const room = rooms.find(r => r.id === roomId)
  const [form, set] = useState(() => ({
    title: task?.title || '', description: task?.description || '',
    subjectId: task?.subjectId || room?.subjects[0]?.id || subjects[0]?.id || '',
    questions: task ? task.questions.map(editQuestion) : [newQuestion()],
    classroomIds: task ? links[task.id] || [] : room?.subjects.length ? [room.id] : []
  }))
  const [index, select] = useState(0)
  const [busy, saving] = useState(false)
  const [error, fail] = useState('')
  const [preview, showPreview] = useState(false)
  const [dirty, mark] = useState(false)
  const leaving = useRef(false)
  function finish(message) {
    leaving.current = true
    close(message)
  }
  useEffect(() => {
    if (!dirty) return
    function warn(e) { e.preventDefault(); e.returnValue = '' }
    const original = window.location.hash
    function checkNavigation(event) {
      if (leaving.current || window.location.hash === original) return
      if (busy || !window.confirm('Discard unsaved assignment changes?')) {
        event.stopImmediatePropagation()
        window.history.replaceState(null, '', original)
      }
    }
    window.addEventListener('hashchange', checkNavigation, true)
    window.addEventListener('beforeunload', warn)
    return () => {
      window.removeEventListener('hashchange', checkNavigation, true)
      window.removeEventListener('beforeunload', warn)
    }
  }, [dirty, busy])
  const qs = form.questions
  const q = qs[index]
  const eligible = id => rooms.filter(r => r.subjects.some(s => s.id === id))
  function change(values) { mark(true); fail(''); set({ ...form, ...values }) }
  function update(values) { change({ questions: qs.map((item, i) => i === index ? { ...item, ...values } : item) }) }
  function move(offset) {
    const next = [...qs]
    next.splice(index, 1)
    next.splice(index + offset, 0, q)
    change({ questions: next })
    select(index + offset)
  }
  function remove() {
    if (q.prompt && !window.confirm('Remove this question?')) return
    change({ questions: qs.filter((_, i) => i !== index) })
    select(Math.max(0, index - 1))
  }
  async function save(published) {
    if (busy) return
    try {
      const body = payload(form, published)
      if (task?.published && (!published || task.subjectId !== form.subjectId)
        && !window.confirm('This will remove existing classroom access, including unlocks by other teachers. Continue?')) return
      saving(true)
      const path = '/api/v1/tasks' + (task ? '/' + encodeURIComponent(task.id) : '')
      await apiJson(path, { method: task ? 'PATCH' : 'POST', body })
      finish(published ? 'Published · Assigned to ' + quantity(body.classroomIds.length, 'classroom') + '.' : 'Draft saved.')
    } catch (err) { fail(err.message); saving(false) }
  }
  return <fieldset disabled={busy} className="th th-editor">
    <Heading title={task ? 'Edit assignment' : 'New assignment'} caption="ASSIGNMENTS">
      <button className="tw-secondary-button" onClick={() => { if (!dirty || window.confirm('Discard your changes?')) finish('') }}>Cancel</button>
    </Heading>
    <section className="tw-panel th-fields">
      <div className="th-split"><label>Assignment title<input value={form.title} placeholder="e.g. Adding fractions" onChange={e => change({ title: e.target.value })}/></label>
        <label>Subject<select value={form.subjectId} onChange={e => {
          const subjectId = e.target.value
          change({ subjectId, classroomIds: eligible(subjectId).filter(r => form.classroomIds.includes(r.id)).map(r => r.id) })
        }}>{subjects.map(s => <option key={s.id} value={s.id}>{s.name}</option>)}</select></label></div>
      <label>Instructions · optional<textarea rows="2" value={form.description} onChange={e => change({ description: e.target.value })}/></label>
      <b>Assign on publication</b>
      <div className="th-flex">{eligible(form.subjectId).map(r => <label key={r.id} className="th-check">
        <input type="checkbox" checked={form.classroomIds.includes(r.id)} onChange={e => change({
          classroomIds: e.target.checked ? [...form.classroomIds, r.id] : form.classroomIds.filter(id => id !== r.id)
        })}/>{r.name}</label>)}</div>
      <small>{eligible(form.subjectId).length ? 'Publishing unlocks this set in selected classrooms and lists it in the shared subject library. Drafts have no classroom assignments.' : 'No classrooms teach this subject yet. You can assign the published set later.'}</small>
    </section>
    <section className="tw-panel th-fields">
      <div className="th-between"><h2>Questions · {qs.length}</h2><div className="th-flex">
        {qs.length > 0 && <button className="th-link" onClick={() => showPreview(!preview)}>{preview ? 'Edit questions' : 'Student preview'}</button>}
        <button className="tw-secondary-button" onClick={() => { change({ questions: [...qs, newQuestion()] }); select(qs.length); showPreview(false) }}>+ Add question</button>
      </div></div>
      {!q ? <p>Add a question to begin. You can save a draft without questions.</p> : preview ? qs.map((item, i) =>
        <div key={item.id} className="th-preview"><b>{i + 1}. {item.prompt || 'Untitled question'}</b>
          {item.type === 'MULTIPLE_CHOICE' ? item.options.map((option,j) => <p key={j}>○ {option}</p>) : <p>Short answer</p>}</div>) : <>
        <div className="th-between"><div className="th-flex">{qs.map((item, i) =>
          <button className="th-tab" aria-pressed={index === i} key={item.id} onClick={() => select(i)}>Q{i + 1}</button>)}</div>
          <div className="th-flex"><button className="th-link" disabled={!index} onClick={() => move(-1)}>← Earlier</button>
            <button className="th-link" disabled={index === qs.length - 1} onClick={() => move(1)}>Later →</button>
            <button className="th-link th-warn" onClick={remove}>Remove</button></div></div>
        <QuestionEditor q={q} key={q.id} index={index} update={update}/>
      </>}
    </section>
    {error && <div role="alert" className="th-error">{error}</div>}
    <div className="th-between th-save"><small>{busy ? 'Saving…' : quantity(form.classroomIds.length, 'classroom') + ' selected'}</small>
      <div className="th-flex"><button className="tw-secondary-button" onClick={() => save(false)}>{task?.published ? 'Move to draft' : 'Save draft'}</button>
        <button className="tw-primary-button" onClick={() => save(true)}>{task?.published ? 'Save changes' : 'Publish assignment'}</button></div></div>
  </fieldset>
}

export default function Assignments({ params, navigate }) {
  const load = useData('tasks', 'subjects', 'classrooms', 'tasks/assignments')
  const [filter, setFilter] = useState('All')
  const [search, setSearch] = useState('')
  const [notice, setNotice] = useState('')
  const [error, fail] = useState('')
  const edit = params.get('edit')
  useEffect(() => { window.scrollTo(0, 0) }, [edit])
  if (!load.data) return <Status load={load}/>
  const [tasks, subjects, rooms, links] = load.data
  const task = tasks.find(t => t.id === edit)
  function close(message) {
    if (message) { setFilter('All'); setSearch(''); load.retry() }
    setNotice(message)
    fail('')
    navigate('assignments')
  }
  async function remove(t) {
    if (!window.confirm('Delete “' + t.title + '” from all classrooms? Saved attempts will remain.')) return
    try {
      await apiJson('/api/v1/tasks/' + encodeURIComponent(t.id), { method: 'DELETE' })
      close('Assignment deleted.')
    } catch (err) { fail(err.message) }
  }
  if (edit && (edit === 'new' || task)) return <Editor key={edit} roomId={params.get('room')} task={task} subjects={subjects} rooms={rooms} links={links} close={close}/>
  const name = t => subjects.find(s => s.id === t.subjectId)?.name || t.subjectId
  const visible = tasks.filter(t => (filter === 'All' || (t.published ? 'Published' : 'Drafts') === filter)
    && (t.title + ' ' + name(t)).toLowerCase().includes(search.toLowerCase().trim()))
  return <div className="th">
    <Heading title="Assignments" caption="MY LIBRARY">
      <button className="tw-primary-button" onClick={() => navigate('assignments', { edit: 'new' })}>+ New assignment</button>
    </Heading>
    <div className="th-between"><div className="th-flex">{['All', 'Published', 'Drafts'].map(item =>
      <button key={item} className="th-tab" aria-pressed={filter === item} onClick={() => setFilter(item)}>{item}</button>)}</div>
      <input type="search" aria-label="Search assignments" placeholder="Search by title or subject" value={search} onChange={e => setSearch(e.target.value)}/></div>
    {notice && <div className="th-success" role="status">{notice}</div>}
    {(error || edit) && <div role="alert" className="th-error">{error || 'Assignment unavailable.'}</div>}
    {!visible.length && <section className="tw-panel"><h2>{tasks.length ? 'No matching assignments' : 'Create your first assignment'}</h2>
      <p>{tasks.length ? 'Try a different title or filter.' : 'Build questions, add tutor hints and publish to your classrooms.'}</p></section>}
    {visible.map(t => <article key={t.id} className="tw-panel th-between">
      <div><div className="th-flex"><span className="tw-tag subject">{name(t)}</span>
        <span className={'tw-tag ' + (t.published ? 'published' : 'draft')}>{t.published ? 'Published' : 'Draft'}</span></div>
        <h2 className="th-name">{t.title}</h2><small>{quantity(t.questions.length, 'question')} · {rooms.filter(r => links[t.id]?.includes(r.id)).map(r => r.name).join(', ') || 'Unassigned'}</small></div>
      <div className="th-flex"><button className="th-link th-warn" onClick={() => remove(t)}>Delete</button>
        <button className="tw-secondary-button" onClick={() => navigate('assignments', { edit: t.id })}>Edit</button></div>
    </article>)}
  </div>
}
