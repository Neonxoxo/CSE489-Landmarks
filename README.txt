CSE 489 Lab Exam - Smart Geo-Tagged Landmarks
Student ID: 23301518
Name: Projukti Sinha

PROJECT OVERVIEW
An Android app (Kotlin, XML layouts) that uses the faculty-provided REST API
(https://labs.anontech.info/cse489/exm3/api.php) to view, visit, filter, add and
soft-delete geo-tagged landmarks. Landmarks are shown on an OpenStreetMap map and
in a list. Visits are queued locally and synced in the background with WorkManager,
so they work offline.

HOW TO RUN
1. Open the project-root folder in Android Studio (Hedgehog or newer).
2. Let Gradle sync. Android Studio downloads the dependencies.
3. Run the "app" configuration on an emulator or device (Android 8.0 / API 26+).
4. Grant the location permission when asked. Visits and GPS auto-fill need it.

FEATURES IMPLEMENTED
- Bottom navigation with 4 tabs: Map, Landmarks, Activity, Add/View.
- Map: centred on Bangladesh. Each landmark is a marker whose colour follows its
  score (red = low, green = high). Tapping a marker shows its details and a Visit button.
- Landmarks: list with image, title and score. Sort by score (toggle) and filter
  by minimum score. Refresh button.
- Visit: gets the current GPS fix and saves the visit. The app then calls
  visit_landmark, receives a job_id, and polls get_job_status in WorkManager until
  the job is done. The distance is shown in the Activity tab. The app never waits on
  the UI thread and never assumes the distance is in the visit response.
- Activity: recent visits with landmark name, visit time, and status or distance.
- Add/View: add a landmark (title, latitude, longitude, image from the photo picker).
  Latitude and longitude are filled from GPS automatically and can be refreshed.
  The image is sent as multipart/form-data, max 2 MB. Also lists landmarks with
  Delete (soft delete) and a Restore button for the most recently deleted one.
- Soft-deleted landmarks disappear from the list after the next refresh.
- Offline: landmarks cached in Room; images cached by Coil; visits queued in Room.
- Error handling: Toast messages for success and failure; dialogs for invalid input,
  oversized images and unexpected errors.

API USAGE
Base URL: https://labs.anontech.info/cse489/exm3/   (physical endpoint: api.php)
Every request carries key=23301518 (the student ID, as the exam requires).
- GET  api.php?action=get_landmarks&key=...            -> landmarks list
- POST api.php?action=visit_landmark&key=...           -> JSON body {landmark_id, user_lat, user_lon}, returns {job_id, status}
- GET  api.php?action=get_job_status&key=...&job_id=N  -> poll until status == "done", then "distance"
- POST api.php?action=create_landmark&key=...          -> multipart/form-data: title, lat, lon, image
- POST api.php?action=delete_landmark&key=...          -> form-urlencoded: id
- POST api.php?action=restore_landmark&key=...         -> form-urlencoded: id
A JSON 403 {"error":"invalid_or_expired_key"} means a bad key. A 403 HTML page from
nginx means the web server blocked the request, and the app reports the two differently.
HTTP 404 on a job means job_not_found. A job can also end with status "failed".
Retrofit (with Gson) is used for all HTTP calls. Every request and reply is logged to
Logcat under the tag LANDMARKS (with the key masked) for debugging.

OFFLINE STRATEGY
- Read: every successful get_landmarks replaces the Room "landmarks" table. The UI
  observes Room through Flows, so it always shows the cache. When the network is
  down the cached list still shows, with a message saying so.
- Write (visits): a visit is saved to the Room "visits" table with status "queued"
  and never lost. VisitSyncWorker runs only when the network is connected
  (NetworkType.CONNECTED), so queued visits are submitted when the device goes back online.
- Statuses: queued -> pending (job_id received) -> done (distance stored) or failed.
- Retry: WorkManager retries with exponential backoff (15 s base). Network failures,
  server blocks, 5xx errors and unfinished jobs return Result.retry(). Permanent errors
  (bad key, unknown landmark or job, bad request, job status "failed") mark the visit
  failed instead of retrying. The worker gives up after 40 attempts.
- Restart safety: the worker is enqueued on every app start, so visits left queued
  or pending from an earlier session continue to sync.
- Creating a landmark needs the network, because it uploads an image. This is the
  only action that is not queued offline.

ARCHITECTURE USED
MVVM with a Repository and a single source of truth.
- data/      Retrofit API interface (Api.kt), Room entities and DAOs (Database.kt),
             LandmarkRepository (network + cache + sync logic)
- work/      VisitSyncWorker (WorkManager, CoroutineWorker)
- ui/        MainActivity (bottom navigation), fragments for each tab,
             LandmarkViewModel (StateFlow and SharedFlow for messages)
- util/      location permission check and the GPS fetch helper
- App.kt     Application: creates the repository and configures osmdroid
Libraries: Retrofit + Gson, OkHttp, Room (KSP), WorkManager, Coil, osmdroid
(OpenStreetMap, no API key needed), Google Play Services Location, Material Components.

CHALLENGES FACED
- Multipart upload: a raw JSON body leaves $_FILES empty on the server, so the
  create request uses @Multipart with a MultipartBody.Part for the image.
- Asynchronous visits: the distance is not returned by visit_landmark, so the app
  must poll the job in the background. WorkManager was used instead of a timer or a
  blocking loop, so polling survives app restarts and bad connectivity.
- Keeping the cache correct when landmarks are soft-deleted: each refresh replaces
  the cache, so deleted items drop out without the app crashing.
- Map markers coloured by a relative score: colours are calculated from the minimum
  and maximum score in the current data.
- Server access: from my network the server was unreachable (connection timed out).
  Through a VPN it worked, but only for 2-3 minutes per VPN server before requests
  were blocked again. Reading landmarks and visiting (distance) worked, but
  create_landmark returned an nginx "403 Forbidden" HTML page, not the API's JSON key
  error. This points to a block on the server side, not an invalid key. Logcat
  output from the LANDMARKS tag was used to find this.
- Add landmark never worked, even with the VPN on and on a fresh VPN server where
  reading landmarks and visiting still worked at the same time. So the Add feature
  could not be confirmed against the live server; the multipart request follows the
  API reference (title, lat, lon, optional image).
