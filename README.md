<a id="top"></a>

<p align="center">
  <img src="docs/amber_banner_lightMode.png#gh-light-mode-only" alt="Amber" width="600">
  <img src="docs/amber_banner_darkMode.png#gh-dark-mode-only" alt="Amber" width="600">
</p>

> Memories, people and places at hand, to help older adults stay active and independent, and give their loved ones peace of mind.

**[Figma](https://www.figma.com/design/wHW7M7HObl4S22BM02lFiK/View?node-id=0-1&t=pVwS4cfDWgUvTzio-1)**: design mockups of the Amber app, showing the screens and navigation for both loved ones and main characters.

**[Amber Presentation (PDF)](docs/Amber_Presentation_ENG.pdf)**: a document presenting the Amber app, written for the healthcare professionals and families we are in contact with.

**Contents:** [App Description](#app-description) · [Research Background](#research-background) · [Architecture](#architecture) · [Using Amber](#using-amber) · [Sensor Use](#sensor-use) · [Offline Mode](#offline-mode) · [Setup](#setup) · [Contribution Guidelines](#contribution-guidelines) · [Team and Contact](#team)

---

## App Description

Memory declines with age, and recent memories are usually the first to fade, while older ones, from childhood, family life or travels, remain accessible much longer. Revisiting these memories with loved ones is a recognised way to stay mentally active and socially connected. **Amber** is an Android app inspired by two established approaches, reminiscence and cognitive stimulation. **Loved ones** (family members, friends and other people close to the person) build a shared collection of memories: they take pictures with the **camera**, record voice memos with the **microphone**, and **location** tagging anchors each memory to where it happened. The older adult at the centre of this collection, the **main character**, then revisits these memories through simple, interactive photo stories. Beyond memories, Amber supports everyday independence: a calendar with appointment reminders, a board presenting the people around them, a map of memories, and step-by-step walking guidance to familiar places.

Amber is designed as a **prevention tool**. It is primarily intended for older adults who are familiar with smartphones, with no memory difficulties or only early signs of dementia. Early adoption is essential: as memory troubles progress, learning to use a new tool becomes increasingly difficult. Amber can therefore be adopted well before old age, so that it is already part of the main character's life when the first signs of memory loss appear. It is not designed for the moderate or severe stages of dementia.

Together, the main character and their loved ones form a **community**. Amber targets these two user groups, represented by two fictional personas: main characters like **Arthur**, who want an easy and enjoyable way to revisit their memories and stay mentally active, and loved ones like **Priya**, who want a simple way to share pictures, voice memos and texts about the memories they have in common. Amber is meant for all the loved ones rather than a single designated person. It does not replace medical care: it is a tool that helps the main character and their loved ones stay connected.

### Personas

*The personas below are fictional examples that represent our target users; they are not real people.*

|                   | Arthur: Main character persona                                                                          | Priya: Loved one persona                                                                    |
|-------------------|---------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------|
| **Age**           | 62                                                                                                      | 34                                                                                          |
| **Situation**     | Retired, no diagnosis, occasional memory lapses; uses his Android phone daily                           | Arthur's daughter, with a busy schedule but close to her father                             |
| **Needs**         | An easy, frustration-free way to revisit his memories and stay mentally active                          | A simple way to share pictures, voice memos and texts about shared memories with her father |
| **Uses Amber to** | Browse photo stories, listen to voice memos, check his appointments and find his way to familiar places | Share pictures, voice memos and texts, and save the places that matter to her father        |

---

## Research Background

Amber draws on **reminiscence**, which uses personal pictures and voice memos as cues to evoke autobiographical memories. Our design choices are based on the scientific literature summarised below and on discussions with healthcare professionals. Amber is meant to *support* everyday life and family ties, not to diagnose, treat or prevent any disease.

**Target.** Older adults who already use an Android smartphone, with no memory difficulties or only early signs of dementia. Most of the research below focuses on people already living with dementia, mainly Alzheimer's disease (the most common form, roughly 40–60% of cases), and its findings do not necessarily translate into the same benefits for older adults without cognitive impairment. Amber draws inspiration from these approaches to support cognitive and social engagement earlier in life, as a preventive tool, but does not claim to diagnose, treat or prevent dementia.

### What the evidence supports

- **Remote memories are preserved longer.** Old autobiographical memories often remain accessible after recent memory has declined, so reminiscence draws on abilities that still work instead of asking the person to learn something new. Amber can therefore be used to favour old memories over recent ones, although what is shared ultimately depends on what loved ones choose to upload.
- **Recommended, with modest benefits.** Clinical guidelines recommend considering reminiscence for people with early to moderate dementia. Systematic reviews report small positive effects on cognition, mood, communication and quality of life, and no evidence of harm. These effects are modest and do not always last without continued stimulation.
- **Multisensory, personalised cues work best.** The most effective cues are pictures, voices and places from the person's own life, revisited regularly.
- **Emotion outlasts memory.** People can stay happier after a pleasant experience even if they forget it.
- **Loved ones matter.** Involving relatives improves quality of life, and social isolation increases dementia risk.

### Known risks and how Amber addresses them

We also looked specifically for drawbacks. The evidence suggests that viewing pictures does not directly "damage" memories (there is no direct evidence of this in dementia), but pictures can interact with vulnerabilities that are already present.

| Risk                                  | Why it matters                                                                                                                | Design response                                                                                                                                                                                                                                                          |
|---------------------------------------|-------------------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Source confusion / false memories** | With memory troubles, people may struggle to tell what they remembered from what they were told (e.g. a loved one's caption). | The main character only browses; all content is added by loved ones. Captions should stay factual (correct dates and places), and information from loved ones should remain distinguishable from the person's own memories. **Planned:** dates and places can be hidden. |
| **Distressing pictures**              | Emotions can persist after the event is forgotten; pictures of bereavement or conflict may upset the person.                  | Only community members can add content. Moderation (approval before the main character sees a memory) and photo/word filtering are **planned**.                                                                                                                          |
| **Pressure to perform**               | Memory tests ("Don't you remember?") can cause frustration and a feeling of failure.                                          | The experience is limited to looking and listening, with no scoring and no correction. Any future question would be optional, simple and low-pressure.                                                                                                                   |
| **Temporal confusion and grief**      | Old events may feel recent, so pictures of deceased relatives can resurface grief.                                            | **Planned:** loved ones can hide pictures that repeatedly cause distress.                                                                                                                                                                                                |

**Confidence.** The idea that a reactivated memory becomes temporarily modifiable (reconsolidation) is a theoretical mechanism, supported by experiments on healthy adults but not by studies in dementia. Source confusion is the better-supported risk, which is why we focus on it.

**Sources.** This section summarises the scientific literature we consulted but does not list references. If you would like the sources behind a specific claim, please [contact us](#team) and we will be happy to share them.

---

## Architecture

### Split-App Model

Amber has **no separately hosted backend**. It is a fully native Android client backed by managed Firebase services, including project-owned server-side Cloud Functions:

| Service                      | Role                                                                                                                                                                                                                                                                                         |
|------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Firebase Authentication**  | User identification, login flows and role management                                                                                                                                                                                                                                         |
| **Cloud Firestore**          | Storage of user profiles, roles, communities and memberships, people without an account, saved places, invitations, stories, appointments, and *metadata* about media (description, author, `storagePath`, …), but not the files themselves; access is protected by Firestore Security Rules |
| **Firebase Storage**         | Storage of pictures, voice memos and profile pictures (Firestore only keeps their paths)                                                                                                                                                                                                     |
| **Firebase Cloud Functions** | Server-side operations for redeeming invitations, deleting accounts and their associated data, provisioning a dedicated Storage bucket for each community, searching places, and computing walking routes (the Places and Routes API keys stay on the server)                                                             |

### Code Architecture

The app follows the **MVVM** pattern: composables render the UI, ViewModels hold the UI state and handle events, and repositories manage all external access. ViewModels never depend on Firebase directly; only the data layer communicates with it, which allows each layer to be tested with fakes.

For detailed architecture documentation, visit our [project wiki](https://github.com/Amber-2-0/amber/wiki).

The diagrams below follow the same layout: the **UI layer** at the top (yellow), the **domain layer** in the middle (repositories and Cloud Functions), and the **data layer** at the bottom (green: Firebase, phone storage and Android services). They still use the names as the files: **Caregiver** for a **loved one**, **Patient** for the **main character** and **care circle** for a **community**. Click a diagram to open it at full size.

#### Authentication and onboarding

[![Architecture diagram: authentication and onboarding](docs/ArchitetureDiagram_Authentication.png)](docs/ArchitetureDiagram_Authentication.png)

On first launch, the user signs in with Google and accepts the Terms of Service. The accepted version is stored on the phone, so the terms are only asked again when they change. Amber then checks the profile: a new user creates one (name checked by `InputValidation.NAME`, optional profile photo, role) and joins a community with an invitation code, which the `redeemInvitation` Cloud Function checks, or creates a new one. From the settings, both roles can sign out: the phone is cleared first through `DeviceLocalPhone`, then the Firebase session ends. They can also delete their account: a deletion marker is set, the `deleteAccount` Cloud Function removes the profile and leaves the communities, and the phone is cleared. If the app is closed midway, the marker lets it finish clearing at the next launch.

#### Communities and invitations

[![Architecture diagram: communities and invitations](docs/ArchitectureDiagram_CareCircle.png)](docs/ArchitectureDiagram_CareCircle.png)

Loved ones create and manage communities. Creating one writes the community and the creator's profile in a single Firestore transaction, which triggers the `provisionCareCircleBucket` Cloud Function to give the community its own Storage bucket. Invitation codes have 8 characters, are generated randomly (a new one is drawn if a code is already taken) and are valid for 30 days. People without an Amber account can be added from the upload screens, with an optional photo (JPEG of at most 2 MiB, cached on the phone). The community shown on screen is remembered for each user on the phone, and every screen of a community uses it.

#### Loved one and main character

[![Architecture diagram: loved one and main character](docs/ArchitectureDiagram_Users.png)](docs/ArchitectureDiagram_Users.png)

**Loved one:** every upload goes through `MediaRepository`, which saves it in the phone's outbox at once, so it works offline; WorkManager sends it once the phone is online, with up to 10 tries. Voice memos are recorded as `.m4a` files (AAC, 44.1 kHz, at most 5 minutes). Saved places are stored in Firestore under the community and found with the `searchPlaces` Cloud Function, and switching community first checks that the user belongs to it.

**Main character:** `MediaRepository` lists the approved memories live from Firestore and reads each file from the phone's 500 MB cache first, downloading it otherwise; `AudioPlayer` plays one voice memo at a time. The map and **Go somewhere** combine the places of memories, the saved places and the live GPS position. Walking routes come from the `getWalkingRoute` Cloud Function (at most 50 a day), and the last route is kept on the phone for offline use.

#### Memory sources, phone services and appointments

[![Architecture diagram: memory sources, phone services and appointments](docs/ArchitetureDiagram_Datas.png)](docs/ArchitetureDiagram_Datas.png)

**Memory sources:** a photo is either taken by the phone's camera app into a file prepared by Amber, or picked from the gallery and copied, straightened and stripped of its location. A picked audio file is copied (`.m4a`, at most 25 MiB). A text has no file: its content is stored directly in its Firestore document. `ConnectivityMonitor` reloads pictures once the phone is back online, and `AddressLookupRepository` shows the street of the main character's position on the map.

**Appointments:** appointments are stored in Firestore under the community, and saved on the phone first so they also work offline. `AppointmentReminderCheck` shows the reminders that are due, then sets one exact alarm for the next one, checking again at least every 6 hours. Tapping a day of the calendar lists its appointments, and tapping one shows its details. Loved ones add an appointment from that list, with optional reminders, and can make it repeat every few days, weeks or months, until an end date or with no end. They can also delete an appointment from its details: for a repeating one, either only that occurrence or the whole series.

If the pictures aren't displayed correctly on your computer, you can download [the Excalidraw file](docs/architectureDiagram.excalidraw) or open it [directly in Excalidraw](https://excalidraw.com/#json=Zv9mGZYP9ay-IorK8-h3T,zJbpKcWngplVbL1QLyK5rQ).

### Multi-User Support

- **Authentication:** Firebase Authentication provides secure sign-in.
- **Roles:** each account is either a **loved one** or the **main character**, each with its own permissions and interface. 
- **Communities:** each community gathers a single main character and any number of loved ones. A loved one can belong to several communities and switch between them. 
- **Isolation:** Firestore and Firebase Storage Security Rules restrict each community's data to its own members, so profiles, pictures and stories are never visible across communities.

---

## Using Amber

Amber is available in English and French, and follows the language of the phone.

### Getting started

1. Open Amber, tap **Sign in with Google**, and accept the Terms of Service and the Privacy Policy.
2. On the first sign-in, create a profile with a name, a surname, an optional nickname and an optional profile photo, then choose **Loved one** or **Main character**.
3. Join a community:
   - A loved one creates a new community or enters an invitation code to join an existing one. A loved one who belongs to no community finds both options on the **Home** screen.
   - The main character enters an invitation code received from a loved one.
   - To invite someone, a loved one opens **Setting > Create invitation**, generates a code and shares it. Each code can be used once and expires after 30 days.

### As a loved one

- **Add memories** from the **Upload** tab: **Upload Picture** takes a photo with the phone's camera app or chooses one from the gallery, **Upload Audio** records a voice memo, and **Upload Text** adds a written story with a title. Each memory has a description and, optionally, a date, a place, and the people involved, including people who have no Amber account. Uploads can be queued offline and are sent when the phone reconnects.
- **See memories** from the same tab, with **See Pictures**, **See Audios** and **See Texts**, the same views as the main character's.
- **Add and follow appointments** on the calendar of the **Home** screen, which highlights the days with an appointment. Tapping a day lists its appointments and their details; **Add an event** creates one on that day, with a title, a time, a duration, an optional note and optional reminders; **Recurrent** makes it repeat every few days, weeks or months, until an end date or with no end. 
- **Save places** that matter, such as home, the doctor or the pharmacy, from **Setting > Saved places**, either by searching an address or by using the current position. Saved places can be renamed or deleted.
- **See the people** of the community from **Setting > All people in my community**.
- **Manage communities** from **Setting**: create a new community, join another one with an invitation code, or switch the active community with **Switch community**.

### As the main character

- **Revisit memories** from the **Medias** tab, with **See Pictures**, **See Audios** and **See Texts**. Each memory can display its date, its place, who added it and who appears in it; tapping a person shows all the memories shared with them.
- **See loved ones** with **See my loved ones** on the **Home** screen, which presents the people of the community with their pictures.
- **Check appointments** on the calendar of the **Home** screen: tapping a day lists its appointments, and tapping one shows its details.
- **Explore the map** from the **Map** tab: memories are pinned where they happened, the user's position is shown, and memories within about 100 m are pointed out. Places can also be looked up by name and are then shown with a pin.
- **Go somewhere** from the **Home** screen or the map: the user chooses a destination among today's appointments, the saved places, the places of memories, or a searched address. Amber then guides them on foot step by step, finds a new route if they take a wrong turn, and announces their arrival.

### For everyone

- **Appointment reminders:** the main character and the loved ones attending an appointment can set a notification before it.
- **Sign out** or **Delete account** from **Setting**. Account deletion is available to both roles and requires confirming the Google account. It is permanent and removes everything the user uploaded; Amber warns the user first if they are the last member of a community or its last loved one.

## Sensor Use

Loved ones use the phone's camera and microphone to add memories to a community. Location services help the main character revisit memories by the place where they happened and find their way to familiar places.

| Sensor or feature  | How Amber uses it                                                                                                                                                                                                                                                                          |
|--------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Camera**         | Loved ones take a picture with the phone's camera app, or choose an existing one from the gallery, before uploading it. Every user can also take a profile photo.                                                                                                                          |
| **Microphone**     | Loved ones record a voice memo in the app and upload it with a description for the community.                                                                                                                                                                                              |
| **Place search**   | Places are suggested by name or address when tagging a memory, saving a place, looking up a place on the map, or choosing a destination. Amber suggests places through its `searchPlaces` Cloud Function, which queries Google's Places API.                                                                                                  |
| **Location (GPS)** | The memories map shows the user's position and points out the memories within about 100 m; guidance follows the user's position along the walking route; **I'm here now** saves the current position as a saved place. The position on the map works without internet, as it uses the GPS. |
| **Notifications**  | Amber shows reminder notifications before appointments, at the scheduled time, even after the phone restarts.                                                                                                                                                                              |

Amber asks for each permission only when a feature first needs it. Before Android asks for the microphone (the first time a loved one records a voice memo) or the camera (before taking a profile or memory photo), a popup explains what the access is for and that it is only used while recording or taking the photo. If the access was refused for good, the popup explains how to turn it back on in the phone's settings instead. Location permission is asked when the map, the guidance, or **I'm here now** first needs it; without it, a message explains that location must be allowed. On Android 13 and later, the notification permission is asked when a loved one opens the screen to add an appointment; if notifications are off, that screen warns that reminders won't show and offers **Turn on notifications**. Taking a picture still opens the phone's own camera app once camera access is allowed. Searching for places and finding a walking route require a network connection.

Amber reads the position only when it is needed: while the memories map is on screen (it stops a few seconds after the map is closed or the app goes to the background), while locating a saved place, and during guidance, which keeps running when the phone is locked and stops on arrival or when the user ends it. Without location permission, the map still works, without the user's position. To compute a walking route, Amber sends the starting point and the destination to its Cloud Function, which requests the route from Google's Routes API without storing the position. The Cloud Function only records in Firestore how many routes each user has requested that day, to enforce a daily limit of 50 routes; this count is deleted with the account. Apart from this, the position stays on the phone and is not shared with the community: loved ones cannot see where the main character is, as Amber has no such feature.

## Offline Mode

- **Viewing:** story and media metadata are cached by Firestore's built-in offline persistence. Pictures and voice memos already opened or added on this phone are kept in an on-device media cache, which removes the least recently used ones first when it is full. This lets the main character keep browsing their memories without a connection. **Coil** only decodes and displays these files; it doesn't download them or keep them on disk.
- **Adding:** a new photo, voice memo or text is first saved on the phone, in an **outbox** that is never cleared to free space, so it can be added offline. **WorkManager** sends it once connectivity returns, even if the app was closed in the meantime: the file is uploaded to Firebase Storage before its metadata is written to Firestore, reducing the risk of incomplete media entries.
- **Guidance:** the last walking route found is kept on the phone, so the guidance can continue if the connection drops; finding a new route requires a connection.
- **Privacy:** signing out or deleting the account erases from the phone the cached media, the outbox, the profile pictures, the last walking route and the appointment reminders. Media not sent yet would be lost, so the app warns first.

---

## Setup

### Prerequisites

- **Android Studio** (recent version) with **JDK 17** or later
- An Android phone or emulator running **Android 9 (API 28)** or later
- **Node.js 22** and the **Firebase CLI** (`npm install --global firebase-tools`), to run the Firebase emulators and the Cloud Functions tests
- The project's **`google-services.json`** and a **Google Maps API key**, which are not included in the repository and can be requested from the team

### Build and run

1. Clone the repository and open it in Android Studio:
   ```bash
   git clone https://github.com/Amber-2-0/amber.git
   ```
2. Place `google-services.json` in the `app/` folder.
3. Add the Maps key to `local.properties` at the root of the project (without it, the app still builds but the map shows no tiles):
   ```properties
   MAPS_API_KEY=your_key
   ```
   Walking routes and place search are computed by Cloud Functions, whose Google API keys (`ROUTES_API_KEY`, `PLACES_API_KEY`) are stored as Firebase secrets and are only needed to deploy the functions (see [Deploy](#deploy)).
4. Once Gradle has synced, run the `app` configuration on your phone or emulator (or run `./gradlew installDebug`).

### Run the checks

The tests never access the production Firebase project; they rely on test doubles or on the local Firebase emulators.

```bash
# Formatting (CI fails if the code isn't formatted)
./gradlew ktfmtFormat

# Build, lint and unit tests, with the Firestore and Storage emulators for the rules tests
firebase emulators:exec --only firestore,storage './gradlew check'

# Instrumented (UI) tests, on a connected phone or emulator
firebase emulators:exec --project demo-amber --only auth,firestore,functions './gradlew connectedCheck'

# Cloud Functions tests
npm ci --prefix functions && npm test --prefix functions
```

### Deploy

- **Cloud Functions** deploy by themselves when `main` changes `functions/` (the *Deploy Cloud Functions* workflow). If a deploy fails, fix the cause and re-run the workflow from the Actions tab; don't deploy from a laptop. The workflow's service account needs Secret Manager Viewer, and the functions' runtime account (`<project-number>-compute@developer.gserviceaccount.com`) needs Secret Manager Secret Accessor, both for the whole project, so the functions can use their secrets.
- **Firestore rules and indexes** deploy by themselves when `main` changes them (the *Deploy Firestore rules* workflow).
- **Storage rules** (`functions/storage.rules`) ship with the functions, so the bucket of each new care circle gets them. The buckets of existing circles are updated by hand: after changing the rules, run `node scripts/refreshFamilyBucketRules.js` from `functions/`.

---

## Contribution Guidelines

> External contributions require our prior permission: please [contact us](#team) if you wish to contribute.

Team members follow the rules below.

- **Branches:** create a branch from `main` named after its purpose (`feature/...`, `fix/...`, `style/...`, `chore/...`), and never push directly to `main`.
- **Small, focused PRs:** aim for around 500 lines or fewer for UI changes and 200 to 500 lines for logic changes. Keep a feature's code and its tests in the same PR.
- **Commits:** start messages with their type, e.g. `fix:`, `test:`, `refactor:`, `doc:`.
- **Architecture:** follow MVVM; ViewModels must never import Firebase, only the data layer does.
- **Text and translation:** user-visible text goes in `strings.xml` with its French version in `values-fr`, never hardcoded in Kotlin.
- **Design:** reuse the shared UI components and theme resources, follow [`UI_CONVENTIONS_AGENT.md`](UI_CONVENTIONS_AGENT.md), and keep the corresponding [Figma](https://www.figma.com/design/wHW7M7HObl4S22BM02lFiK/View?node-id=0-1&t=pVwS4cfDWgUvTzio-1) designs up to date whenever a screen is modified.
- **Tests:** add unit tests and UI tests for new behaviour, using fakes or mocks for repositories; tests must never reach the network or live services. UI tests check elements through test tags.
- **Checks:** format with `ktfmtFormat` and make sure the CI passes (build, lint, tests and coverage) before asking for a review.
- **Pull requests:** fill in the PR template, with screenshots and a navigation video for UI changes, and get a review from a teammate before merging.
- **Credits:** add a credit line at the top of each file you write or modify, e.g. `// Written by [author], with assistance from [AI agent, if any]` or `// Modified by [author], with assistance from [AI agent, if any]`, and keep existing credits.
- **AI agents:** coding agents follow [`AGENTS.md`](AGENTS.md). For more information, see our [Agentic workflow](https://github.com/Amber-2-0/amber/wiki/Agentic-Workflow).

---

## Team

Amber is a **student project**. Its code, name and hand-made logo may not be used, copied or adapted without our permission.
This project is currently not licensed for public use. All rights are reserved by the Amber development team.
For any request, including the sources behind our research or feedback on the app, please contact us at **amber.committees@gmail.com**.

| Member                                                 | Role                                             |
|--------------------------------------------------------|--------------------------------------------------|
| [@Alaabrine](https://github.com/Alaabrine)             | Backend + Frontend                               |
| [@camomille299](https://github.com/camomille299)       | Frontend + External communication                |
| [@feiyang2521](https://github.com/feiyang2521)         | Frontend                                         |
| [@LaMaier](https://github.com/LaMaier)                 | Frontend + Logo + support External communication |
| [@MeiliV](https://github.com/MeiliV)                   | Frontend + External communication                |
| [@nehachak1](https://github.com/nehachak1)             | Backend + support Frontend                       |
| [@ViktorJurczenko](https://github.com/ViktorJurczenko) | Backend                                          |

---
<p align="center">
  <a href="#top">↑ Back to top</a>
</p>
