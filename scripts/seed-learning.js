// Local learning demo data: subjects, practice tasks and classroom subject assignments.
// Run after seed-demo.ps1. Existing seed documents are left unchanged on reruns.
const databaseName = "ai_guided_practice";
const seedTag = "learning-demo-v1";
const classroomSeedTag = "classroom-demo-v1";
const id = n => "30000000-0000-4000-8000-" + String(n).padStart(12, "0");
const demoId = n => "10000000-0000-4000-8000-" + String(n).padStart(12, "0");
const now = new Date();
const session = db.getMongo().startSession();
const seedDb = session.getDatabase(databaseName);

function insertOnce(collection, document) {
  const existing = seedDb.getCollection(collection).findOne({_id: document._id});
  if (existing && existing._seed !== seedTag) {
    throw new Error("ID collision in " + collection + ": " + document._id);
  }
  if (!existing) {
    seedDb.getCollection(collection).insertOne({...document, _seed: seedTag});
  }
}

const subjects = [
  {n: 1, name: "Mathematics", description: "Number sense, algebra and geometry practice"},
  {n: 2, name: "Science", description: "Life, earth and physical science practice"},
  {n: 3, name: "History", description: "World and local history practice"}
];

const tasks = [
  {
    n: 101, teacher: 1, subject: 1, title: "Fractions and Decimals",
    description: "Practice comparing and calculating with fractions and decimals.",
    published: true,
    questions: [
      {
        _id: "q-fd-1", type: "MULTIPLE_CHOICE",
        prompt: "Which fraction is equivalent to 1/2?",
        options: ["2/4", "2/3", "1/3", "3/5"], correctAnswer: "2/4",
        hint: "Multiply the numerator and denominator by the same number.",
        explanation: "2/4 simplifies to 1/2."
      },
      {
        _id: "q-fd-2", type: "MULTIPLE_CHOICE",
        prompt: "What is 0.75 written as a fraction in simplest form?",
        options: ["3/4", "7/5", "3/5", "7/4"], correctAnswer: "3/4",
        hint: "Write 75 over 100 and simplify.",
        explanation: "75/100 simplifies to 3/4."
      },
      {
        _id: "q-fd-3", type: "SHORT_ANSWER",
        prompt: "What is 1/4 + 1/4? Write your answer as a fraction.",
        options: [], correctAnswer: "1/2",
        hint: "Add the numerators and keep the denominator.",
        explanation: "1/4 + 1/4 = 2/4 = 1/2."
      }
    ]
  },
  {
    n: 102, teacher: 1, subject: 2, title: "Plant Cells",
    description: "Review the main parts of a plant cell and how they help the plant.",
    published: true,
    questions: [
      {
        _id: "q-pc-1", type: "MULTIPLE_CHOICE",
        prompt: "Which part of a plant cell captures light energy?",
        options: ["Chloroplast", "Nucleus", "Cell wall", "Vacuole"],
        correctAnswer: "Chloroplast",
        hint: "It contains chlorophyll.",
        explanation: "Chloroplasts contain chlorophyll and carry out photosynthesis."
      },
      {
        _id: "q-pc-2", type: "SHORT_ANSWER",
        prompt: "What is the green pigment that helps plants absorb light?",
        options: [], correctAnswer: "chlorophyll",
        hint: "Its name starts with 'chloro'.",
        explanation: "Chlorophyll absorbs light energy for photosynthesis."
      }
    ]
  },
  {
    n: 103, teacher: 1, subject: 1, title: "Algebra Warm-Up (Draft)",
    description: "Draft task that is not visible to students until published.",
    published: false,
    questions: [
      {
        _id: "q-aw-1", type: "MULTIPLE_CHOICE",
        prompt: "Solve x + 2 = 5.",
        options: ["2", "3", "5", "7"], correctAnswer: "3",
        hint: "Subtract 2 from both sides.",
        explanation: "x = 5 - 2 = 3."
      }
    ]
  },
  {
    n: 104, teacher: 2, subject: 1, title: "Linear Equations",
    description: "Solve one-step linear equations.",
    published: true,
    questions: [
      {
        _id: "q-le-1", type: "MULTIPLE_CHOICE",
        prompt: "Solve x + 3 = 7.",
        options: ["3", "4", "10", "21"], correctAnswer: "4",
        hint: "Subtract 3 from both sides.",
        explanation: "x = 7 - 3 = 4."
      },
      {
        _id: "q-le-2", type: "SHORT_ANSWER",
        prompt: "Solve 2x = 10.",
        options: [], correctAnswer: "5",
        hint: "Divide both sides by 2.",
        explanation: "x = 10 / 2 = 5."
      }
    ]
  }
];

const assignments = [
  {classroom: 101, teacher: 1, subjectIds: [1, 2]},
  {classroom: 102, teacher: 2, subjectIds: [1]}
];

try {
  session.startTransaction();
  for (const n of [1, 2]) {
    if (!seedDb.users.findOne({_id: demoId(n), role: "TEACHER"})) {
      throw new Error("Missing demo teacher " + demoId(n) + "; run seed-demo.ps1 first.");
    }
  }
  for (const subject of subjects) {
    const existing = seedDb.subjects.findOne({name: subject.name});
    if (existing && existing._id !== id(subject.n)) {
      throw new Error("Subject name conflict: " + subject.name);
    }
    insertOnce("subjects", {
      _id: id(subject.n), name: subject.name, description: subject.description, createdAt: now
    });
  }
  for (const task of tasks) {
    insertOnce("practiceTasks", {
      _id: id(task.n), subjectId: id(task.subject), title: task.title,
      description: task.description, questions: task.questions,
      published: task.published, createdBy: demoId(task.teacher), createdAt: now
    });
  }
  for (const assignment of assignments) {
    const classroomId = demoId(assignment.classroom);
    const classroom = seedDb.classrooms.findOne({_id: classroomId});
    if (!classroom) {
      throw new Error("Missing demo classroom " + classroomId + "; run seed-demo.ps1 first.");
    }
    if (classroom._seed !== classroomSeedTag) {
      throw new Error("Classroom ID collision: " + classroomId);
    }
    const current = Array.isArray(classroom.subjectIds) ? classroom.subjectIds : [];
    if (current.length === 0) {
      seedDb.classrooms.updateOne({_id: classroomId}, {
        $set: {subjectIds: assignment.subjectIds.map(id)}
      });
    }
  }
  session.commitTransaction();
  print("Learning seed complete for " + databaseName);
  print("Subjects: " + subjects.map(s => s.name + "=" + id(s.n)).join(" | "));
  print("Tasks: " + tasks.map(t => t.title + "=" + id(t.n)).join(" | "));
  print("Grade 7 subjects: Mathematics, Science | Grade 8 subjects: Mathematics");
} catch (error) {
  try { session.abortTransaction(); } catch (_) {}
  throw error;
} finally {
  session.endSession();
}
