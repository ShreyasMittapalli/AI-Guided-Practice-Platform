export const quantity = (n, word) => n + ' ' + word + (n === 1 ? '' : 's')

export function newQuestion() {
  return { id: crypto.randomUUID(), prompt: '', type: 'MULTIPLE_CHOICE', options: ['', '', '', ''],
    correctIndex: -1, correctAnswer: '', hint: '', explanation: '' }
}

export function editQuestion(q) {
  return { ...q, options: q.options?.length ? q.options : ['', ''], correctIndex: q.options?.indexOf(q.correctAnswer) ?? -1,
    hint: q.hint || '', explanation: q.explanation || '' }
}

export function payload(form, published) {
  if (!form.title.trim() || !form.subjectId) throw new Error('Enter a title and choose a subject.')
  const questions = form.questions.flatMap((q, index) => {
    if (!published && !q.prompt.trim() && !q.hint.trim() && !q.explanation.trim()
      && !q.correctAnswer.trim() && q.options.every(option => !option.trim())) return []
    const fail = message => { throw new Error('Question ' + (index + 1) + ' — ' + message) }
    const choice = q.type === 'MULTIPLE_CHOICE'
    const options = choice ? q.options.map(text => text.trim()) : []
    if (!q.prompt.trim()) fail('Enter a prompt or remove the question.')
    if (choice && (options.length < 2 || options.some(o => !o))) fail('Complete or remove empty choices.')
    if (new Set(options).size !== options.length) fail('Each choice must be unique.')
    const correctAnswer = choice ? options[q.correctIndex] : q.correctAnswer.trim()
    if (!correctAnswer) fail('Set the correct answer.')
    return { id: q.id, type: q.type, prompt: q.prompt.trim(), options, correctAnswer,
      hint: q.hint.trim(), explanation: q.explanation.trim() }
  })
  if (published && !questions.length) throw new Error('Add a question before publishing.')
  return { subjectId: form.subjectId, title: form.title.trim(), description: form.description.trim(),
    questions, published, classroomIds: published ? form.classroomIds : [] }
}

export function removeOption(q, index) {
  const active = q.correctIndex
  return { options: q.options.filter((_, i) => i !== index),
    correctIndex: active === index ? -1 : active > index ? active - 1 : active }
}

export function dashboardRows(rows, students) {
  const total = rows.find(r => r.scope === 'overall') || {}
  const byId = new Map(rows.filter(r => r.scope === 'student').map(r => [r.studentId, r]))
  const roster = students.map(s => ({ ...s, ...byId.get(s.id) }))
    .sort((a,b) => (a.accuracyPercent ?? 101) - (b.accuracyPercent ?? 101) || (b.incorrectChecks || 0) - (a.incorrectChecks || 0))
  const questions = rows.filter(r => r.scope === 'question')
    .map(r => ({ ...r, misses: r.answers - r.correctAnswers }))
    .sort((a,b) => b.misses - a.misses || b.incorrectChecks - a.incorrectChecks)
  return { total, roster, questions, subjects: rows.filter(r => r.scope === 'subject') }
}
