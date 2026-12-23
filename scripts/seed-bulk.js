// Bulk local classroom data. Reruns do not overwrite existing documents.
const databaseName = "ai_guided_practice";
const tag = "classroom-bulk-v1";
const devPasswordHash = "$2a$10$eos1vAFCyPq5KrD6sFI6KehTMLRdKly2IyPTezrdVaOJ8/XRm1buy";
const id = n => "20000000-0000-4000-8000-" + String(n).padStart(12, "0");
const now = new Date();
const teacherNames = [
  "Meera Shah", "Arun Desai", "Nina Kapoor", "Owen Brooks", "Sana Iyer", "Leo Martin",
  "Priya Nair", "Eva Kim", "Rohan Sethi", "Grace Miller", "Amira Khan", "Noah Rivera"
];
const surnames = ["Patel", "Chen", "Morgan", "Reyes", "Rao", "Shah", "Lee", "Wilson",
  "Singh", "Kim", "Garcia", "Das", "Brown", "Kapoor", "Park", "Mehta", "Ali", "Taylor", "Nguyen", "Sethi"];
const parentFirst = ["Anita", "Wei", "Jordan", "Elena", "Raj"];
const studentFirst = ["Asha", "Arjun", "Nora", "Eli", "Lily", "Sofia", "Mira", "Leo",
  "Isha", "Omar", "Ava", "Kai", "Diya", "Noah", "Zoe"];
// US fictional-use numbers, excluding the numbers used by the small demo.
const phones = Array.from({length: 100}, (_, i) => i + 100)
  .filter(n => n < 101 || n > 105)
  .map(n => "+1202555" + String(n).padStart(4, "0"));

const users = [], contacts = [], classrooms = [], links = [], enrollments = [], identities = [];
for (let i = 0; i < 12; i++) {
  const phone = "+1202555" + String(911 + i).padStart(4, "0");
  users.push({_id: id(1 + i), username: "bulk.teacher." + String(i + 1).padStart(2, "0"),
    fullName: teacherNames[i], role: "TEACHER", passwordHash: devPasswordHash,
    mustChangePassword: true, createdBy: null, createdAt: now});
  identities.push({_id: id(3101 + i), userId: id(1 + i), kind: "PHONE", value: phone, createdAt: now});
  identities.push({_id: id(3001 + i), userId: id(1 + i), kind: "EMAIL",
    value: teacherNames[i].toLowerCase().replace(" ", ".") + "@example.com", createdAt: now});
  for (let grade = 0; grade < 2; grade++) {
    classrooms.push({_id: id(101 + i * 2 + grade), teacherId: id(1 + i),
      name: "Grade " + (7 + grade) + " Mathematics - " + teacherNames[i]});
  }
}
for (let i = 0; i < 95; i++) {
  const family = surnames[i % surnames.length];
  const teacher = i % 12;
  users.push({_id: id(401 + i), username: "bulk.parent." + String(i + 1).padStart(3, "0"),
    fullName: parentFirst[Math.floor(i / surnames.length)] + " " + family,
    role: "PARENT", passwordHash: devPasswordHash, mustChangePassword: true,
    createdBy: id(1 + teacher), createdAt: now});
  const email = "bulk.parent." + String(i + 1).padStart(3, "0") + "@example.com";
  contacts.push({_id: id(601 + i), parentId: id(401 + i), phone: phones[i], email});
  identities.push({_id: id(3201 + i), userId: id(401 + i), kind: "PHONE", value: phones[i], createdAt: now});
  identities.push({_id: id(3301 + i), userId: id(401 + i), kind: "EMAIL", value: email, createdAt: now});
}
for (let i = 0; i < 150; i++) {
  const parent = i % 95;
  const teacher = parent % 12;
  const grade = Math.floor(i / 95);
  const studentId = id(201 + i);
  users.push({_id: studentId, username: "bulk.student." + String(i + 1).padStart(3, "0"),
    fullName: studentFirst[i % studentFirst.length] + " " + surnames[parent % surnames.length],
    role: "STUDENT", passwordHash: devPasswordHash, mustChangePassword: true,
    createdBy: id(1 + teacher), createdAt: now});
  links.push({_id: id(801 + i), parentId: id(401 + parent), studentId,
    createdBy: id(1 + teacher), createdAt: now});
  enrollments.push({_id: id(1001 + i), classroomId: id(101 + teacher * 2 + grade), studentId});
}

const session = db.getMongo().startSession();
const target = session.getDatabase(databaseName);

function checkField(collection, docs, field) {
  const values = docs.map(d => d[field]);
  const ids = docs.map(d => d._id);
  const conflict = target.getCollection(collection).findOne({[field]: {$in: values}, _id: {$nin: ids}});
  if (conflict) throw new Error("Existing " + collection + " conflicts on " + field);
}
function checkPairs(collection, docs, fields) {
  const pairs = docs.map(d => Object.fromEntries(fields.map(f => [f, d[f]])));
  const conflict = target.getCollection(collection).findOne({
    $or: pairs, _id: {$nin: docs.map(d => d._id)}
  });
  if (conflict) throw new Error("Existing " + collection + " conflicts on a relationship");
}
function insertOnce(collection, docs) {
  const operations = docs.map(doc => {
    const {_id, ...fields} = doc;
    return {updateOne: {filter: {_id, _seed: tag}, update: {$setOnInsert: fields}, upsert: true}};
  });
  const result = target.getCollection(collection).bulkWrite(operations);
  return result.upsertedCount;
}

try {
  session.startTransaction();
  checkField("users", users, "username");
  checkField("parentContacts", contacts, "parentId");
  checkField("parentContacts", contacts, "phone");
  checkField("parentContacts", contacts, "email");
  checkPairs("parentLinks", links, ["parentId", "studentId"]);
  checkPairs("enrollments", enrollments, ["classroomId", "studentId"]);
  const counts = {
    users: insertOnce("users", users),
    loginIdentities: insertOnce("loginIdentities", identities),
    parentContacts: insertOnce("parentContacts", contacts),
    classrooms: insertOnce("classrooms", classrooms),
    parentLinks: insertOnce("parentLinks", links),
    enrollments: insertOnce("enrollments", enrollments)
  };
  session.commitTransaction();
  print("Bulk seed complete for " + databaseName);
  print("New documents: " + JSON.stringify(counts));
  print("Dataset: 12 teachers, 150 students, 95 parents, 24 classrooms.");
  print("First classroom: " + id(101));
  print("First teacher: " + id(1) + " (phone +12025550911)");
  print("First student: " + id(201));
} catch (error) {
  try { session.abortTransaction(); } catch (_) {}
  throw error;
} finally {
  session.endSession();
}