# Firestore security rules

Read before you change `firestore.rules`, add a Firestore collection, or change what the app writes
to Firestore.

## What the rules allow
The app has no Firebase Auth. Every app client is anonymous, so a rule cannot tell the owner apart
from a user. The rules therefore give every client the same rights:

| Collection | App clients | Who writes it |
|---|---|---|
| `release-notes` | read | `scripts/publish-release-notes.mjs`, `scripts/activate-live-releases.mjs` ([RELEASE.md](RELEASE.md)) |
| `announcements` | read | the Firebase console ([DEEP_LINKING.md](DEEP_LINKING.md#announcement-cards)) |
| `rover-missions`, `educational_facts` | read | the Firebase console or a script |
| `rovers` | read | nobody; app versions 3.0.0 to 5.5.0 read the InSight photo count from it |
| `mars-rover-photos` | read, create, bump counters | the app (`FirebasePhotosImpl`) |
| any other path | nothing | |

A client write to `mars-rover-photos/{photoId}` passes only when all of these are true:

- it touches only `id`, `sol`, `name`, `imageUrl`, `earthDate`, `roverId` and the five counters
  (`seeCounter`, `scaleCounter`, `saveCounter`, `shareCounter`, `favoriteCounter`);
- `id` equals the document id, `imageUrl` is on a `*.nasa.gov` host, and each field has its type;
- each counter moves by 0 or +1 from its stored value. `favoriteCounter` may also move by −1.

Clients cannot delete a photo. Remove stale photos (an image that no longer loads) with
`node scripts/prune-stale-photos.mjs`. It only reports unless you add `--delete`, and its header
lists the options. It takes your `gcloud` login and needs no `npm install`. A full pass sends one
HEAD request per photo, so try `--limit 1000` first.

Service credentials skip the rules. These are the `gcloud` login the scripts use and the
service account in the `Activate live releases` workflow. So the scripts and the console keep
full write access.

## Gotchas
- **Every shipped app version must keep working.** Versions up to 5.5.0 read the photo document,
  add 1 and send absolute values with `set(merge)`. Versions from 5.6.0 send `FieldValue.increment`.
  The rules see the resulting document in both cases, so one counter check covers both. The 2.x
  Android app creates the document with zero counters first, then merges the bumped object.
- **Old photo documents do not match the current shape.** Of the 267,600 documents (sampled
  2026-11-30), about half store `id` as a number and `name` as null. Some carry `viewId`,
  `viewType` or `idStr`, and some have no `name` or `favoriteCounter`. Every bump rewrites the
  identity fields as strings. So identity fields may change when the new values are valid, and
  legacy keys the write does not touch are ignored. A rule that requires the identity fields to
  stay unchanged stops the counters on these documents without an error the user sees.
- **A new collection the app reads needs a rule.** Any path the rules do not match is denied, and
  the read fails in the app.
- A stale read in versions up to 5.5.0 can send a counter lower than the stored value. The rules
  deny that write. It would have lost a count anyway.

## Test and deploy
The tests run the rules in the Firestore emulator. They cover every read the app does, the exact
write of each shipped app version, the document shapes found in the live data, and the writes
that must fail. They need Node 20+ and a JDK 21+ (`firebase-tools` refuses older Java). The `Firestore rules`
job in `.github/workflows/ci.yml` runs them on every push and pull request.

```bash
cd firestore
npm install
JAVA_HOME=<jdk-21-home> PATH="<jdk-21-home>/bin:$PATH" npm test
```

Deploy from the repository root after the tests pass. `firebase deploy` fails in this project:
it first queries the Service Usage API, which is disabled. Deploy through the Firebase Rules API
with the `gcloud` application-default login instead (`gcloud auth application-default login`):

```bash
TOKEN=$(gcloud auth application-default print-access-token)
API=https://firebaserules.googleapis.com/v1/projects/mars-rover-photos
AUTH=(-H "Authorization: Bearer $TOKEN" -H "x-goog-user-project: mars-rover-photos" -H "Content-Type: application/json")
# 1. Upload and compile the rules; prints the new ruleset name.
python3 -c "import json; print(json.dumps({'source':{'files':[{'name':'firestore.rules','content':open('firestore.rules').read()}]}}))" \
  | curl -s "${AUTH[@]}" -X POST "$API/rulesets" --data @- | python3 -c "import json,sys; print(json.load(sys.stdin)['name'])"
# 2. Make that ruleset live.
RULESET=projects/mars-rover-photos/rulesets/<id from step 1>
curl -s "${AUTH[@]}" -X PATCH "$API/releases/cloud.firestore" \
  --data "{\"release\":{\"name\":\"projects/mars-rover-photos/releases/cloud.firestore\",\"rulesetName\":\"$RULESET\"}}"
```

Step 2 replaces the live rules within about a minute. To undo it, run step 2 again with the
previous ruleset name. The Firebase console lists every ruleset under **Firestore → Rules**.
