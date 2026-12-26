export function accuracy(answers) {
  let correct = 0
  let total = 0
  for (const attempt of answers) {
    correct += attempt.correctCount
    total += attempt.totalQuestions
  }
  return total ? Math.round(100 * correct / total) : null
}

// History is newest first. Count each currently unlocked set once, including retakes.
export function summarize({ assignments, history }) {
  const pending = assignments.filter(t => !t.attemptCount)
  const subjects = new Map()
  const latest = new Map()
  let improvement = null
  for (const attempt of history) {
    if (!subjects.has(attempt.subjectId)) {
      subjects.set(attempt.subjectId, { name: attempt.subjectName, id: attempt.subjectId, attempts: [] })
    }
    subjects.get(attempt.subjectId).attempts.push(attempt)
    if (!latest.has(attempt.taskId)) latest.set(attempt.taskId, attempt)
    else if (latest.get(attempt.taskId)) {
      const newer = latest.get(attempt.taskId)
      if (newer.percent > attempt.percent && (!improvement || newer.completedAt > improvement.completedAt))
        improvement = { ...newer, previous: attempt.percent }
      latest.set(attempt.taskId, null)
    }
  }
  const scores = Array.from(subjects.values(), s => ({
    id: s.id, name: s.name, percent: accuracy(s.attempts), attempts: s.attempts.length,
    missed: s.attempts.reduce((n, a) => n + a.totalQuestions - a.correctCount, 0)
  })).sort((a,b) => b.percent - a.percent || a.name.localeCompare(b.name))
  const revisit = [...scores].reverse().find(s => s.missed > 0)
  return { pending, completed: assignments.length - pending.length, percent: accuracy(history),
    scores, improvement, revisit, recent: history.slice(0, 8).reverse() }
}

export function tutorSummary(rows, report) {
  const overall = rows.find(r => r.scope === 'overall')
  if (!overall?.activeStudents) return null
  const names = new Map([...report.history, ...report.assignments].map(t => [t.subjectId, t.subjectName]))
  const subjects = rows.filter(r => r.scope === 'subject' && (r.incorrectChecks || r.tutorReplies))
    .map(r => ({ ...r, name: names.get(r.subjectId) || 'Earlier subject' }))
    .sort((a,b) => b.incorrectChecks - a.incorrectChecks || b.tutorReplies - a.tutorReplies)
  return { hints: overall.tutorReplies - overall.chats, chats: overall.chats,
    checks: overall.checks, incorrect: overall.incorrectChecks, subjects }
}
