// Registers (or confirms) a Google email identity for an existing teacher or parent.
// Usage from the project root:
//   .\scripts\register-email.ps1 -Username "demo.maya.patel" -Email "teacher@gmail.com"
//   .\scripts\register-email.ps1 -Phone "+12025550901" -Email "teacher@gmail.com"
const databaseName = "ai_guided_practice";
const now = new Date();
const db = db.getSiblingDB(databaseName);

function normalizePhone(raw) {
  let value = String(raw).trim().replace(/[\s()\-]/g, "");
  if (!value.startsWith("+")) value = "+" + value;
  if (!/^\+[1-9]\d{7,14}$/.test(value)) {
    throw new Error("Phone number must include the country code");
  }
  return value;
}

const email = String(TARGET_EMAIL).trim().toLowerCase();
if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
  throw new Error("A valid email address is required");
}

let user = null;
if (TARGET_PHONE) {
  const identity = db.loginIdentities.findOne({kind: "PHONE", value: normalizePhone(TARGET_PHONE)});
  if (identity) user = db.users.findOne({_id: identity.userId});
} else {
  user = db.users.findOne({username: String(TARGET_USERNAME).trim().toLowerCase()});
}
if (!user) {
  throw new Error("Account not found");
}
if (user.role !== "TEACHER" && user.role !== "PARENT") {
  throw new Error("Google sign-in is available only for teachers and parents");
}

const existing = db.loginIdentities.findOne({kind: "EMAIL", value: email});
if (existing) {
  if (existing.userId !== user._id) {
    throw new Error("Email " + email + " is already registered to another account");
  }
  print("Email " + email + " is already registered for " + user.fullName
      + " (" + user.role + ", " + user.username + ")");
} else {
  const identityId = "email-" + Date.now() + "-" + Math.random().toString(36).slice(2);
  db.loginIdentities.insertOne({
    _id: identityId, userId: user._id, kind: "EMAIL", value: email, createdAt: now
  });
  print("Registered " + email + " for " + user.fullName
      + " (" + user.role + ", " + user.username + ")");
}
