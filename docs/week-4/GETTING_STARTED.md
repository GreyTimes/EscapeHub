# Run EscapeHub Locally

## Requirements

- Windows with PowerShell
- Docker Desktop running
- Java 25
- Node.js and npm

## 1. Configure the environment

From the repository root, create your local environment file if you do not already have one:

```powershell
Copy-Item .env.example .env
```

Open `.env` and set a local value for `POSTGRES_PASSWORD`.

## 2. Start the game

Run this from the repository root in PowerShell:

```powershell
.\scripts\start-dev.ps1
```

The script starts PostgreSQL, the Spring Boot backend, and the Vite frontend. It also prepares frontend dependencies when needed.

Open the game at:

**http://localhost:5173/**

Register or sign in to play.

## 3. Run a two-player demo

Use two separate Firefox profiles so each player has an independent login session:

1. Open `about:profiles` in Firefox and create a second profile.
2. Launch both profiles in separate windows.
3. Open **http://localhost:5173/** in both windows.
4. Sign in with a different account in each profile.
5. Create or join the same team lobby and start the mission.

Do not use two tabs in the same profile for the two accounts; they share the same login cookie.

## 4. Stop EscapeHub

From the repository root, run:

```powershell
.\scripts\stop-dev.ps1
```

The stop script stops the services started by the launcher. PostgreSQL data is kept in the Docker volume, so stopping the game does not delete your local database.
