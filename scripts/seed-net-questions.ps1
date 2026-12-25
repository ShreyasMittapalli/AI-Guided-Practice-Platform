$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Runtime

# Pull multiple-choice question sets from Open Trivia DB and save them as task sets.
# Existing seeded task sets are left unchanged on reruns.
$subjectDefs = @(
  [ordered]@{ id = '30000000-0000-4000-8000-000000000001'; name = 'Mathematics'; description = 'Number sense, algebra and geometry practice' },
  [ordered]@{ id = '30000000-0000-4000-8000-000000000002'; name = 'Science'; description = 'Life, earth and physical science practice' },
  [ordered]@{ id = '30000000-0000-4000-8000-000000000003'; name = 'History'; description = 'World and local history practice' },
  [ordered]@{ id = '30000000-0000-4000-8000-000000000004'; name = 'General Knowledge'; description = 'General knowledge and trivia practice' }
)

$setDefs = @(
  [ordered]@{ id = '40000000-0000-4000-8000-000000000101'; key = 'math'; title = 'Mathematics Quiz Set 1'; subject = 'Mathematics'; category = 19; description = 'Mathematics multiple-choice set pulled from Open Trivia DB.' },
  [ordered]@{ id = '40000000-0000-4000-8000-000000000102'; key = 'science'; title = 'Science Quiz Set 1'; subject = 'Science'; category = 17; description = 'Science multiple-choice set pulled from Open Trivia DB.' },
  [ordered]@{ id = '40000000-0000-4000-8000-000000000103'; key = 'history'; title = 'History Quiz Set 1'; subject = 'History'; category = 23; description = 'History multiple-choice set pulled from Open Trivia DB.' },
  [ordered]@{ id = '40000000-0000-4000-8000-000000000104'; key = 'gk'; title = 'General Knowledge Quiz Set 1'; subject = 'General Knowledge'; category = 9; description = 'General knowledge multiple-choice set pulled from Open Trivia DB.' }
)

function Decode-Html([string]$value) {
  return [System.Net.WebUtility]::HtmlDecode($value).Trim()
}

function Get-TriviaQuestions([int]$category, [string]$key) {
  $uri = "https://opentdb.com/api.php?amount=10&category=$category&type=multiple"
  $response = $null
  for ($attempt = 1; $attempt -le 5; $attempt++) {
    try {
      $candidate = Invoke-RestMethod -Uri $uri -TimeoutSec 30 `
        -Headers @{ 'User-Agent' = 'AI-Guided-Practice-LocalSeed/1.0' }
      if ($candidate.response_code -eq 0 -and $candidate.results -and $candidate.results.Count -gt 0) {
        $response = $candidate
        break
      }
      Write-Warning "Category $category returned response_code $($candidate.response_code); retrying..."
    } catch {
      Write-Warning "Category $category request failed: $($_.Exception.Message); retrying..."
    }
    Start-Sleep -Seconds (3 * $attempt)
  }
  if (-not $response) { throw "Could not fetch trivia questions for category $category." }

  $questions = @()
  $index = 0
  foreach ($item in $response.results) {
    $index++
    $options = @()
    $options += Decode-Html ([string]$item.correct_answer)
    foreach ($wrong in @($item.incorrect_answers)) {
      $options += Decode-Html ([string]$wrong)
    }
    $shuffled = @($options | Sort-Object { Get-Random })
    $questions += [ordered]@{
      _id = "$key-$index"
      type = 'MULTIPLE_CHOICE'
      prompt = Decode-Html ([string]$item.question)
      options = @($shuffled)
      correctAnswer = Decode-Html ([string]$item.correct_answer)
      hint = $null
      explanation = $null
    }
  }
  return $questions
}

$tasks = @()
foreach ($def in $setDefs) {
  Write-Output "Fetching $($def.title) (Open Trivia category $($def.category))..."
  $questions = @(Get-TriviaQuestions -category $def.category -key $def.key)
  if ($questions.Count -eq 0) { throw "No questions returned for $($def.title)." }
  Write-Output "  fetched $($questions.Count) questions"
  $tasks += [ordered]@{
    id = $def.id
    subjectName = $def.subject
    title = $def.title
    description = $def.description
    published = $true
    questions = @($questions)
  }
  Start-Sleep -Seconds 2
}

$subjectsJson = $subjectDefs | ConvertTo-Json -Depth 6 -Compress
$tasksJson = $tasks | ConvertTo-Json -Depth 12 -Compress
$nowIso = (Get-Date).ToUniversalTime().ToString('o')

$template = @'
const databaseName = "ai_guided_practice";
const seedTag = "net-questions-v1";
const classroomSeedTag = "classroom-demo-v1";
const demoClassroomId = "10000000-0000-4000-8000-000000000101";
const subjectsInput = __SUBJECTS__;
const tasksInput = __TASKS__;
const now = new Date("__NOW__");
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

try {
  session.startTransaction();
  const subjectIds = {};
  for (const subject of subjectsInput) {
    const existingById = seedDb.subjects.findOne({_id: subject.id});
    if (existingById && existingById.name !== subject.name) {
      throw new Error("Subject ID collision: " + subject.id);
    }
    const existingByName = seedDb.subjects.findOne({name: subject.name});
    if (existingByName) {
      subjectIds[subject.name] = existingByName._id;
      continue;
    }
    insertOnce("subjects", {
      _id: subject.id, name: subject.name, description: subject.description, createdAt: now
    });
    subjectIds[subject.name] = subject.id;
  }

  for (const task of tasksInput) {
    const subjectId = subjectIds[task.subjectName];
    if (!subjectId) throw new Error("Missing subject: " + task.subjectName);
    insertOnce("practiceTasks", {
      _id: task.id, subjectId, title: task.title, description: task.description,
      questions: task.questions, published: task.published, createdBy: null, createdAt: now
    });
  }

  const classroom = seedDb.classrooms.findOne({_id: demoClassroomId});
  if (classroom && classroom._seed === classroomSeedTag) {
    const gkId = subjectIds["General Knowledge"];
    const current = Array.isArray(classroom.subjectIds) ? classroom.subjectIds : [];
    if (current.length === 0) {
      const defaults = [subjectIds["Mathematics"], subjectIds["Science"], gkId].filter(Boolean);
      seedDb.classrooms.updateOne({_id: demoClassroomId}, {$set: {subjectIds: defaults}});
    } else if (gkId && !current.includes(gkId)) {
      seedDb.classrooms.updateOne({_id: demoClassroomId}, {$addToSet: {subjectIds: gkId}});
    }
  }

  session.commitTransaction();
  print("Net question seed complete for " + databaseName);
  for (const task of tasksInput) {
    print(task.title + "=" + task.id + " (" + task.questions.length + " questions)");
  }
  print("Subjects: " + Object.keys(subjectIds).join(", "));
} catch (error) {
  try { session.abortTransaction(); } catch (_) {}
  throw error;
} finally {
  session.endSession();
}
'@

$js = $template.Replace('__SUBJECTS__', $subjectsJson).Replace('__TASKS__', $tasksJson).Replace('__NOW__', $nowIso)
# Keep the piped script ASCII-only; JS/JSON \u escapes preserve non-ASCII question text.
$js = [regex]::Replace($js, '[^\x00-\x7F]', { param($match) '\u' + ([int][char]$match.Value).ToString('x4') })
$OutputEncoding = New-Object System.Text.UTF8Encoding($false)
$js | docker exec -i practice-mongodb mongosh --quiet --file /dev/stdin
if ($LASTEXITCODE -ne 0) { throw "MongoDB net question seed failed (exit code $LASTEXITCODE)." }
