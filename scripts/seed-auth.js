// Local development auth backfill for the seeded teachers, parents and students.
// Every seeded account gets the development password "Password123!".
// Seeded accounts must change it at first login.
// Seeded teachers and parents also get dev email identities for Google sign-in.
// Real deployments must provision accounts separately; never reuse this password.
const databaseName = "ai_guided_practice";
const devPasswordHash = "$2a$10$eos1vAFCyPq5KrD6sFI6KehTMLRdKly2IyPTezrdVaOJ8/XRm1buy";
const demoTag = "classroom-demo-v1";
const bulkTag = "classroom-bulk-v1";
const demoId = n => "10000000-0000-4000-8000-" + String(n).padStart(12, "0");
const bulkId = n => "20000000-0000-4000-8000-" + String(n).padStart(12, "0");
const now = new Date();
const db = db.getSiblingDB(databaseName);

const bulkTeacherEmails = [
  "meera.shah@example.com", "arun.desai@example.com", "nina.kapoor@example.com",
  "owen.brooks@example.com", "sana.iyer@example.com", "leo.martin@example.com",
  "priya.nair@example.com", "eva.kim@example.com", "rohan.sethi@example.com",
  "grace.miller@example.com", "amira.khan@example.com", "noah.rivera@example.com"
];

const teacherAccounts = [];
for (let n = 1; n <= 2; n++) {
  teacherAccounts.push({
    userId: demoId(n), phoneIdentityId: demoId(900 + n), emailIdentityId: demoId(902 + n),
    phone: "+1202555090" + n,
    email: n === 1 ? "maya.patel@example.com" : "daniel.lee@example.com",
    seed: demoTag
  });
}
for (let i = 0; i < 12; i++) {
  teacherAccounts.push({
    userId: bulkId(1 + i), phoneIdentityId: bulkId(3101 + i), emailIdentityId: bulkId(3001 + i),
    phone: "+1202555" + String(911 + i).padStart(4, "0"),
    email: bulkTeacherEmails[i], seed: bulkTag
  });
}

function ensureIdentity(identityId, userId, kind, value, seed) {
  const existing = db.loginIdentities.findOne({kind, value});
  if (existing) {
    if (existing.userId !== userId) {
      throw new Error(kind + " " + value + " is already assigned to another user");
    }
    return false;
  }
  db.loginIdentities.insertOne({
    _id: identityId, userId, kind, value, createdAt: now, _seed: seed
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
  if (ensureIdentity(t.phoneIdentityId, t.userId, "PHONE", t.phone, t.seed)) identitiesCreated++;
  if (ensureIdentity(t.emailIdentityId, t.userId, "EMAIL", t.email, t.seed)) identitiesCreated++;
}

for (const seed of [demoTag, bulkTag]) {
  const parents = db.users.find({role: "PARENT", _seed: seed}).toArray();
  for (const parent of parents) {
    const contact = db.parentContacts.findOne({parentId: parent._id});
    if (!contact) continue;
    const suffix = Number(parent._id.slice(-3));
    let phoneIdentityId, emailIdentityId;
    if (seed === demoTag) {
      phoneIdentityId = demoId(950 + suffix);
      emailIdentityId = demoId(1300 + suffix - 300);
    } else {
      phoneIdentityId = bulkId(3201 + suffix - 401);
      emailIdentityId = bulkId(3301 + suffix - 401);
    }
    db.users.updateOne({_id: parent._id}, {
      $set: {passwordHash: devPasswordHash, mustChangePassword: true}
    });
    parentsUpdated++;
    if (ensureIdentity(phoneIdentityId, parent._id, "PHONE", contact.phone, seed)) identitiesCreated++;
    if (contact.email) {
      const email = String(contact.email).trim().toLowerCase();
      if (ensureIdentity(emailIdentityId, parent._id, "EMAIL", email, seed)) identitiesCreated++;
    }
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
