# ForenSight AI

A digital-forensics workspace with a Vite frontend and Spring Boot REST API. It supports investigation/case management, evidence uploads, metadata review, Error Level Analysis (ELA), optional TruFor integration, and PDF reports.

## Repository layout

- `frontend/` — Vite frontend
- `backend/` — Spring Boot REST API (Java 25, MongoDB)
- `Dockerfile` — backend container build
- `.github/workflows/build-and-deploy.yml` — frontend/backend verification and Pages deployment on main

## Run locally

### Prerequisites

- Node.js 22 or newer
- JDK 25
- MongoDB local instance or MongoDB Atlas connection string

### Backend

Set `APP_PASSWORD` to a unique local password, and set `MONGODB_URI` and optionally `MONGODB_DATABASE` in your shell or environment. The default username is `investigator`. Do not put credentials in source files.

```bash
cd backend
bash ./mvnw spring-boot:run
```

The API listens on port `8080` by default. Without `MONGODB_URI`, it attempts to use a local MongoDB at `mongodb://localhost:27017/forensight_db`.

### Frontend

Open a second terminal:

```bash
cd frontend
npm ci
npm run dev
```

Open the Vite URL shown in the terminal. During local development the frontend uses `http://localhost:8080` for the backend. Set `VITE_API_BASE_URL` when the API is hosted elsewhere.

## GitHub Actions: build and verify

Open the [Actions tab](https://github.com/Sindhujakamban/Forensight-/actions). The `ForenSight Build and Deploy` workflow tests and builds the frontend and runs the Java test suite on pushes and pull requests targeting `main`. Deployments run on main only. You can also start it manually using **Run workflow**.

## Publish the frontend

GitHub Pages serves only static frontend files; it does not host the Spring Boot API or MongoDB.

1. The repository is public and Pages publishes only the static frontend. The Spring Boot API and MongoDB must be hosted separately.
2. Pages websites are public to anyone on the internet, even when the source repository is private. Do not publish evidence, case records, API keys, or private data in the frontend.
3. GitHub Pages is already configured through GitHub Actions; the most recent deployment completed successfully. The public frontend is `https://sindhujakamban.github.io/Forensight-/`.
4. The frontend build defaults to `https://forensight-api-br5x.onrender.com`. To use another backend, add a repository Actions variable named `VITE_API_BASE_URL` with its public API base URL.
5. The workflow deploys Pages on the main branch after both build jobs succeed. Pull requests are verified but not deployed.

## Deploy the backend

[![Deploy to Render](https://render.com/images/deploy-to-render-button.svg)](https://render.com/deploy?repo=https://github.com/Sindhujakamban/Forensight-)

The included `render.yaml` is a Render Blueprint for the backend. Open the Deploy to Render button, sign in to Render, connect GitHub if asked, review the service, and apply the Blueprint. The expected service URL is `https://forensight-api-br5x.onrender.com`; if Render assigns a different URL, set that URL as the GitHub Actions variable `VITE_API_BASE_URL`.

Create a fresh free MongoDB Atlas cluster at [MongoDB Atlas](https://www.mongodb.com/atlas/database), create a database user, configure the Atlas IP access list for the Render service, and copy its new connection string. During the Render Blueprint setup, enter that value for `MONGODB_URI` and set a new strong `APP_PASSWORD`. Never reuse the credential embedded in the original ZIP. Do not paste either secret into GitHub source or chat.

- `MONGODB_URI` — a newly rotated MongoDB Atlas connection string (secret)
- `APP_PASSWORD` — a unique, strong password for the investigator account (secret)
- `APP_USERNAME` — defaults to `investigator`
- `MONGODB_DATABASE` — defaults to `forensight_db`
- `TRUFOR_ENABLED=false` — keep disabled until TruFor model code and pretrained weights are installed
- `TRUFOR_PYTHON` and `TRUFOR_BRIDGE` — set only when configuring TruFor

All `/api/**` endpoints require HTTP Basic authentication; only `/api/health` is public for host health checks. The health check now verifies MongoDB connectivity, so Render will not mark the API healthy until the database can be reached. GitHub Pages shows an investigator sign-in screen and keeps the password in memory only. The existing Render Blueprint remains on Free for a lightweight fallback only. The complete model-enabled deployment target is Vercel Hobby; it does not require a paid Render instance or disk.

## Forensic scoring

The ZIP's original calculation is **TruFor authenticity 75% + ELA supporting score 25%**:

`Final Authenticity = (TruFor authenticity × 0.75) + (ELA score × 0.25)`

TruFor authenticity is calculated as `(1 − native TruFor manipulation score) × 100`. Metadata is extracted and shown as forensic context only; it is not part of the original score. The ZIP's original result threshold is AUTHENTIC at 80% or above, otherwise MANIPULATED. Risk bands are LOW at 80% or above, MEDIUM from 50% to below 80%, and HIGH below 50%.

ELA uses a monotonic heuristic supporting score: `max(0, 1 − average RGB difference / 8) × 100`. Larger recompression differences never increase authenticity. This is not a calibrated probability. Combined scores stored before scoring version 2 are marked inconclusive until re-analyzed; they are excluded from the dashboard's completed counts. If TruFor is disabled or fails, the system saves an inconclusive assessment, and any successfully generated JPEG ELA artifact is preliminary context only.

The ZIP's ELA implementation supports JPEG/JPG. For image formats where ELA is unsupported, the original backend uses TruFor alone and discloses that the 75/25 combined formula was not applied. A complete 75/25 result requires the real TruFor model, its pretrained weights, and the bridge runtime. These model weights are not included in the uploaded ZIP and must be installed on the backend before enabling TruFor. Do not substitute a made-up TruFor score.

## TruFor limitation

The uploaded ZIP includes the Java scoring pipeline and Python bridge but not the upstream TruFor code or pretrained checkpoint. The zero-cost setup downloads the official GRIP-UNINA inference source and pretrained weights to the investigator's own Windows computer, verifies the weight archive MD5, and runs the model locally. The weight files stay out of Git. The user's computer performs inference; Render Free is used only for the lightweight demo API.

**License restriction:** GRIP-UNINA's TruFor code and weights are licensed for informational and nonprofit purposes only; industrial or profit-oriented use is prohibited. Use this setup only for academic/informational, nonprofit work, retain both upstream license notices, and cite GRIP-UNINA when publishing results. Do not use it commercially without written permission.

## Run regression tests

```bash
(cd frontend && npm ci && npm test && npm run build)
(cd backend && bash ./mvnw verify)
python3 -m py_compile backend/trufor/trufor_bridge.py
# With the bridge Python dependencies installed:
python3 -m unittest discover -s backend/trufor -p 'test_*.py'
```

The Java test suite uses synthetic credentials, mocks and local-only connection settings. It does not require a live Atlas cluster or the pretrained model. Its mocked bridge tests are not a measurement of TruFor accuracy.

## Evidence integrity and report API

- JPG, JPEG and PNG contents must match their extensions, be readable, and fit the 4 MiB upload limit, 12.5 megapixel limit and maximum dimension of 8192 pixels.
- New uploads store a SHA-256 digest of the original bytes, checked before analysis; old evidence without a digest is explicitly labelled as not recorded. This is not a complete chain-of-custody audit trail.
- Download a PDF with authenticated `GET /api/pdf/report/{evidenceId}`. The previous body-based POST endpoint is removed: reports are assembled from persisted evidence and analysis records on the server. Deploy the backend and frontend together.
- `CORS_ALLOWED_ORIGINS` is a comma-separated allow-list of exact frontend origins. Defaults cover localhost:5173, 127.0.0.1:5173, and the repository's GitHub Pages origin. Add your exact origin for any alternate dev port or cross-origin deployment. Same-origin deployments do not require an additional origin.
- `TRUFOR_TIMEOUT_SECONDS` defaults to 105. Model invocations use per-run temporary directories that are removed after processing; the bridge's configured output directory is overridden by the Java caller. Keep server request limits in mind if changing the timeout.
- Health reports whether TruFor is configured, not whether model inference has been verified.

## Security and included files

Local `.env` files, MongoDB credentials, evidence uploads, generated analysis data, dependency folders, and build outputs are excluded from Git. Supply all credentials through environment variables/secrets. Rotate the MongoDB credential that was present in the original ZIP before deploying.



## Deploy the full application on Vercel Hobby

The root `Dockerfile.vercel` packages the Vite frontend, Spring Boot API, official CPU TruFor implementation, and pretrained checkpoint into one Vercel Container Runtime deployment. Spring Boot serves the frontend and API from the same origin. The container is stateless, so uploaded evidence, ELA images, TruFor heatmaps, and confidence maps are persisted in MongoDB Atlas GridFS.

Vercel Hobby is free for personal, non-commercial projects and currently includes 4 active CPU-hours and 360 GB-hours of provisioned memory per month. Hobby functions use 2 GB / 1 vCPU and have a 5-minute maximum duration with Fluid Compute. Vercel's function request payload limit is 4.5 MB, so this deployment caps image uploads at 4 MB to leave room for multipart overhead. The free limits can pause further compute when exhausted; do not upgrade or enable paid usage.

### MongoDB Atlas environment variables for Vercel

In Vercel Project Settings → Environment Variables, add `MONGODB_URI` (the private Atlas connection string), `MONGODB_DATABASE=forensight_db`, `APP_USERNAME=investigator`, and a new `APP_PASSWORD`. Do not commit secrets to GitHub or paste them into chat. The existing Atlas Free cluster has a 512 MB storage cap shared by records, indexes, and GridFS uploads; monitor usage and remove test evidence you no longer need.

### Import into Vercel

1. Sign in to Vercel and choose **Add New → Project**.
2. Import `Sindhujakamban/Forensight-` from GitHub.
3. Keep the project root as `./`. Vercel reads `vercel.json` and uses `Dockerfile.vercel` as the container deployment source.
4. Select the **Hobby** plan only. Do not start a Pro trial, add paid usage, or change billing.
5. Add the four environment variables listed above before deploying.
6. Deploy. The production URL serves both the frontend and API from one origin.

This deployment is for personal academic/non-commercial use only. TruFor is also licensed by GRIP-UNINA for informational and nonprofit use; retain the upstream licence files and cite the authors in published results.

