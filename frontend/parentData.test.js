import test from 'node:test'
import assert from 'node:assert/strict'
import { accuracy, summarize, tutorSummary } from './src/parentData.js'

const math = { taskId:'m', subjectId:'math', subjectName:'Math', taskTitle:'Fractions',
  correctCount:2, totalQuestions:2, percent:100, completedAt:'2026-05-02' }
const earlier = { ...math, correctCount:0, percent:0, completedAt:'2026-05-01' }
const science = { ...math, subjectId:'sci', subjectName:'Science', taskId:'s', totalQuestions:8, percent:25 }
const report = { history:[math, science, earlier], assignments:[{id:'m', attemptCount:2}, {id:'pending', attemptCount:0}] }

test('weighted accuracy distinguishes no data and a zero score', () => {
  assert.equal(accuracy([]), null)
  assert.equal(accuracy([earlier]), 0)
  assert.equal(accuracy([math, science]), 40)
})

test('retakes count once for current completion and history includes retired sets', () => {
  const result = summarize(report)
  assert.equal(result.completed, 1)
  assert.equal(result.pending[0].id, 'pending')
  assert.equal(result.percent, 33)
  assert.equal(result.scores[0].percent, 50)
  assert.equal(result.revisit.name, 'Science')
  assert.equal(result.improvement.previous, 0)
  assert.equal(result.recent[0], earlier)
})

test('only the most recent pair of attempts can suggest improvement', () => {
  assert.equal(summarize({ ...report, history:[earlier, math, earlier] }).improvement, null)
  assert.equal(summarize({ ...report, history:[math] }).revisit, undefined)
  assert.equal(summarize({ ...report, history:[] }).improvement, null)
})

test('chart shows the newest eight in chronological order', () => {
  const history = Array.from({ length: 10 }, (_, i) => ({ ...math, id: i }))
  assert.deepEqual(summarize({ ...report, history }).recent.map(a => a.id), [7,6,5,4,3,2,1,0])
})

test('tutor insights separate automatic hints from chat and handle no activity', () => {
  assert.equal(tutorSummary([], report), null)
  const result = tutorSummary([{scope:'overall', activeStudents:1, tutorReplies:7, chats:4},
    {scope:'subject', subjectId:'math', incorrectChecks:3, tutorReplies:5}], report)
  assert.equal(result.hints, 3)
  assert.equal(result.subjects[0].name, 'Math')
})
