// Local development auth backfill for the seeded teachers, parents and students.
// Every seeded account gets the development password "Password123!".
// Seeded accounts must change it at first login.
// Real deployments must provision accounts separately; never reuse this password.
const databaseName = "ai_guided_practice";
const devPasswordHash = "$2a$10$eos1vAFCyPq5KrD6sFI6KehTMLRdKly2IyPTezrdVaOJ8/XRm1buy";
const demoTag = "classroom-demo-v1";
const bulkTag = "classroom-bulk-v1";
const demoId = n => "10000000-0000-4000-8000-" + String(n).padStart(12, "0");
const bulkId = n => "20000000-0000-4000-8000-" + String(n).padStart(12, "0");
const now = new Date();
const db = db.getSiblingDB(databaseName);

const teacherAccounts = [];
for (let n = 1; n <= 2; n++) {
  teacherAccounts.push({
    userId: demoId(n), identityId: demoId(900 + n),
    phone: "+1202555090" + n, seed: demoTag
  });
}
for (let i = 0; i < 12; i++) {
  teacherAccounts.push({
    userId: bulkId(1 + i), identityId: bulkId(3101 + i),
    phone: "+1202555" + String(911 + i).padStart(4, "0"), seed: bulkTag
  });
}

function ensureIdentity(identityId, userId, phone, seed) {
  const existing = db.loginIdentities.findOne({kind: "PHONE", value: phone});
  if (existing) {
    if (existing.userId !== userId) {
      throw new Error("Phone " + phone + " is already assigned to another user");
    }
    return false;
  }
  db.loginIdentities.insertOne({
    _id: identityId, userId, kind: "PHONE", value: phone, createdAt: now, _seed: seed
  });
  return true;
}

let teachersUpdated = 0;
let parentsUpdated = 0;
let studentsUpdated = 0;
let identitiesCreated = 0;

for (const t of teacherAccounts) {
  const teacher = db.users.findOne({_id: t.userId, role: "TEACHER"});
  if (!teacher) continue;
  db.users.updateOne({_id: t.userId}, {
    $set: {passwordHash: devPasswordHash, mustChangePassword: true}
  });
  teachersUpdated++;
  if (ensureIdentity(t.identityId, t.userId, t.phone, t.seed)) identitiesCreated++;
}

for (const seed of [demoTag, bulkTag]) {
  const parents = db.users.find({role: "PARENT", _seed: seed}).toArray();
  for (const parent of parents) {
    const contact = db.parentContacts.findOne({parentId: parent._id});
    if (!contact) continue;
    let identityId;
    if (seed === demoTag) {
      identityId = demoId(950 + Number(parent._id.slice(-3)));
    } else {
      identityId = bulkId(3201 + Number(parent._id.slice(-3)) - 401);
    }
    db.users.updateOne({_id: parent._id}, {
      $set: {passwordHash: devPasswordHash, mustChangePassword: true}
    });
    parentsUpdated++;
    if (ensureIdentity(identityId, parent._id, contact.phone, seed)) identitiesCreated++;
  }

  const students = db.users.find({role: "STUDENT", _seed: seed}).toArray();
  for (const student of students) {
    db.users.updateOne({_id: student._id}, {
      $set: {passwordHash: devPasswordHash, mustChangePassword: true}
    });
    studentsUpdated++;
  }
}

print("Auth seed complete for " + databaseName);
print("Teachers updated: " + teachersUpdated + ", parents updated: " + parentsUpdated
    + ", students updated: " + studentsUpdated);
print("Login identities created: " + identitiesCreated);
print("Development password for seeded accounts: Password123! (change required at first login)");
