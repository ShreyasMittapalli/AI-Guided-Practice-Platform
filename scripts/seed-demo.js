// Local classroom demo data. Existing documents are left unchanged on reruns.
const databaseName = "ai_guided_practice";
const seedTag = "classroom-demo-v1";
const devPasswordHash = "$2a$10$eos1vAFCyPq5KrD6sFI6KehTMLRdKly2IyPTezrdVaOJ8/XRm1buy";
const id = n => "10000000-0000-4000-8000-" + String(n).padStart(12, "0");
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

function checkUnique(collection, fields, recordId) {
  const match = seedDb.getCollection(collection).findOne({...fields, _id: {$ne: recordId}});
  if (match) throw new Error("Existing data conflicts in " + collection + ": " + JSON.stringify(fields));
}

const teachers = [
  {n: 1, username: "demo.maya.patel", name: "Maya Patel", email: "maya.patel@example.com"},
  {n: 2, username: "demo.daniel.lee", name: "Daniel Lee", email: "daniel.lee@example.com"}
];
const students = [
  {n: 201, username: "demo.asha.rao", name: "Asha Rao", parent: 301, classroom: 101},
  {n: 202, username: "demo.arjun.rao", name: "Arjun Rao", parent: 301, classroom: 101},
  {n: 203, username: "demo.nora.chen", name: "Nora Chen", parent: 302, classroom: 101},
  {n: 204, username: "demo.eli.morgan", name: "Eli Morgan", parent: 303, classroom: 102},
  {n: 205, username: "demo.lily.morgan", name: "Lily Morgan", parent: 303, classroom: 102},
  {n: 206, username: "demo.sofia.reyes", name: "Sofia Reyes", parent: 304, classroom: 102}
];
const parents = [
  {n: 301, name: "Anita Rao", phone: "+12025550101", email: "anita.rao@example.com"},
  {n: 302, name: "Wei Chen", phone: "+12025550102", email: "wei.chen@example.com"},
  {n: 303, name: "Jordan Morgan", phone: "+12025550103", email: "jordan.morgan@example.com"},
  {n: 304, name: "Elena Reyes", phone: "+12025550104", email: "elena.reyes@example.com"}
];

try {
  session.startTransaction();
  for (const t of teachers) {
    const phone = "+1202555090" + t.n;
    checkUnique("users", {username: t.username}, id(t.n));
    checkUnique("loginIdentities", {kind: "PHONE", value: phone}, id(900 + t.n));
    checkUnique("loginIdentities", {kind: "EMAIL", value: t.email}, id(902 + t.n));
    insertOnce("users", {_id: id(t.n), username: t.username, fullName: t.name,
      role: "TEACHER", passwordHash: devPasswordHash, mustChangePassword: true,
      createdBy: null, createdAt: now});
    insertOnce("loginIdentities", {_id: id(900 + t.n), userId: id(t.n), kind: "PHONE",
      value: phone, createdAt: now});
    insertOnce("loginIdentities", {_id: id(902 + t.n), userId: id(t.n), kind: "EMAIL",
      value: t.email, createdAt: now});
  }
  for (const p of parents) {
    const username = "demo.parent." + p.n;
    checkUnique("users", {username}, id(p.n));
    checkUnique("parentContacts", {phone: p.phone}, id(p.n + 100));
    checkUnique("parentContacts", {email: p.email}, id(p.n + 100));
    checkUnique("loginIdentities", {kind: "PHONE", value: p.phone}, id(950 + p.n));
    checkUnique("loginIdentities", {kind: "EMAIL", value: p.email}, id(1300 + p.n - 300));
    insertOnce("users", {_id: id(p.n), username, fullName: p.name, role: "PARENT",
      passwordHash: devPasswordHash, mustChangePassword: true,
      createdBy: id(p.n <= 302 ? 1 : 2), createdAt: now});
    insertOnce("parentContacts", {_id: id(p.n + 100), parentId: id(p.n), phone: p.phone, email: p.email});
    insertOnce("loginIdentities", {_id: id(950 + p.n), userId: id(p.n), kind: "PHONE",
      value: p.phone, createdAt: now});
    insertOnce("loginIdentities", {_id: id(1300 + p.n - 300), userId: id(p.n), kind: "EMAIL",
      value: p.email, createdAt: now});
  }
  for (const c of [
    {n: 101, teacher: 1, name: "Grade 7 Mathematics"},
    {n: 102, teacher: 2, name: "Grade 8 Mathematics"}
  ]) {
    insertOnce("classrooms", {_id: id(c.n), teacherId: id(c.teacher), name: c.name});
  }
  for (const s of students) {
    const teacher = s.classroom === 101 ? 1 : 2;
    checkUnique("users", {username: s.username}, id(s.n));
    checkUnique("parentLinks", {parentId: id(s.parent), studentId: id(s.n)}, id(s.n + 300));
    checkUnique("enrollments", {classroomId: id(s.classroom), studentId: id(s.n)}, id(s.n + 400));
    insertOnce("users", {_id: id(s.n), username: s.username, fullName: s.name,
      role: "STUDENT", passwordHash: devPasswordHash, mustChangePassword: true,
      createdBy: id(teacher), createdAt: now});
    insertOnce("parentLinks", {_id: id(s.n + 300), parentId: id(s.parent), studentId: id(s.n),
      createdBy: id(teacher), createdAt: now});
    insertOnce("enrollments", {_id: id(s.n + 400), classroomId: id(s.classroom), studentId: id(s.n)});
  }
  session.commitTransaction();
  print("Seed complete for " + databaseName);
  print("Teacher Maya: " + id(1) + " | Daniel: " + id(2));
  print("Classroom Grade 7: " + id(101) + " | Grade 8: " + id(102));
  print("Student Asha: " + id(201) + " | Arjun: " + id(202));
} catch (error) {
  try { session.abortTransaction(); } catch (_) {}
  throw error;
} finally {
  session.endSession();
}