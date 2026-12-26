import test from 'node:test'
import assert from 'node:assert/strict'
import { dashboardRows, editQuestion, payload, removeOption } from './src/teacherData.js'

const question = { id: 'q1', type: 'MULTIPLE_CHOICE', prompt: 'Select two.', options: ['1', '2', '3'],
  correctAnswer: '2', hint: 'Count.', explanation: 'Two.' }
const form = { title: ' Quiz ', subjectId: 'math', description: '', questions: [editQuestion(question)], classroomIds: ['r1'] }

test('published choices preserve the selected index through text edits and reorder', () => {
  const q = editQuestion(question)
  q.options[1] = 'Two'
  Object.assign(q, removeOption(q, 0))
  const saved = payload({ ...form, questions: [q] }, true)
  assert.equal(saved.questions[0].correctAnswer, 'Two')
  assert.equal(saved.questions[0].id, question.id)
  assert.equal(saved.title, 'Quiz')
  assert.deepEqual(saved.classroomIds, ['r1'])
  Object.assign(q, removeOption(q, 0))
  assert.equal(q.correctIndex, -1)
})

test('drafts clear room access and publishing requires a question', () => {
  assert.deepEqual(payload(form, false).classroomIds, [])
  assert.throws(() => payload({ ...form, questions: [] }, true))
  assert.equal(payload({ ...form, questions: [] }, false).questions.length, 0)
  const blank = { prompt: '', hint: '', explanation: '', correctAnswer: '', options: ['', ''] }
  assert.deepEqual(payload({ ...form, questions: [blank] }, false).questions, [])
})

test('invalid answer keys and duplicate choices are rejected', () => {
  for (const change of [{ correctIndex: -1 }, { options: ['A', ' A '] }, { prompt: ' ' }]) {
    assert.throws(() => payload({ ...form, questions: [{ ...form.questions[0], ...change }] }, true))
  }
})

test('short answers drop old options and trim the answer', () => {
  const q = { ...form.questions[0], type: 'SHORT_ANSWER', correctAnswer: '  42  ' }
  const saved = payload({ ...form, questions: [q] }, true).questions[0]
  assert.equal(saved.correctAnswer, '42')
  assert.deepEqual(saved.options, [])
})

test('roster keeps zero accuracy distinct from no submissions and ranks by misses', () => {
  const { roster, questions } = dashboardRows([
    { scope: 'student', studentId: 'one', accuracyPercent: 0 },
    { scope: 'student', studentId: 'former', accuracyPercent: 100 },
    { scope: 'question', answers: 4, correctAnswers: 3 },
    { scope: 'question', answers: 8, correctAnswers: 2 }
  ], [{ id: 'two' }, { id: 'one' }])
  assert.deepEqual(roster.map(r => r.id), ['one', 'two'])
  assert.deepEqual(questions.map(q => q.misses), [6, 1])
})
