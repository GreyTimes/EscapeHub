import { useEffect, useState } from 'react';
import GlobalErrorBanner from './components/GlobalErrorBanner';

import {
    BrowserRouter,
    Navigate,
    Route,
    Routes,
    useNavigate
} from 'react-router-dom';

import { apiRequest } from './services/api';
import { getActiveSession } from './services/sessionApi';

import { useAuth } from './auth/useAuth';
import ProtectedRoute from './auth/ProtectedRoute';
import PublicOnlyRoute from './auth/PublicOnlyRoute';

import LoginPage from './features/auth/LoginPage';
import RegisterPage from './features/auth/RegisterPage';

import TeamsPage from './features/teams/TeamsPage.jsx';
import MissionCatalogue from './features/mission-catalogue/MissionCatalogue';
import PlayModeSelector from './features/mission-session/PlayModeSelector';
import ActiveSession from './features/session/ActiveSession';

function GameApplication() {
    const navigate = useNavigate();

    const {
        user,
        logout,
        isAuthenticating
    } = useAuth();

    const [backendStatus, setBackendStatus] = useState('Checking...');

    const [selectedMission, setSelectedMission] = useState(null);
    const [startedSession, setStartedSession] = useState(null);

    const [inTeamSetup, setInTeamSetup] = useState(false);

    const [recoverableSession, setRecoverableSession] = useState(null);
    const [recoveryStatus, setRecoveryStatus] = useState('checking');
    const [recoveryError, setRecoveryError] = useState('');
    const [recoveryAttempt, setRecoveryAttempt] = useState(0);

    const [logoutError, setLogoutError] = useState('');

    useEffect(() => {
        let cancelled = false;

        async function checkBackend() {
            try {
                const response = await apiRequest('/health');

                if (!cancelled) {
                    setBackendStatus(
                        response.status === 'ok'
                            ? 'Connected'
                            : 'Unexpected response'
                    );
                }
            } catch (error) {
                if (!cancelled) {
                    setBackendStatus(`Unavailable: ${error.message}`);
                }
            }
        }

        checkBackend();

        return () => {
            cancelled = true;
        };
    }, []);

    useEffect(() => {
        let cancelled = false;

        async function checkActiveSession() {
            setRecoveryStatus('checking');
            setRecoveryError('');

            try {
                const session = await getActiveSession();

                if (cancelled) {
                    return;
                }

                setRecoverableSession(session);
                setRecoveryStatus(session ? 'available' : 'none');
            } catch (error) {
                if (!cancelled) {
                    setRecoverableSession(null);
                    setRecoveryError(error.message);
                    setRecoveryStatus('error');
                }
            }
        }

        checkActiveSession();

        return () => {
            cancelled = true;
        };
    }, [recoveryAttempt]);

    function handleSessionAbandoned() {
        setStartedSession(null);
        setRecoverableSession(null);
        setRecoveryStatus('none');
        setInTeamSetup(false);
        setSelectedMission(null);
    }

    function handleContinueMission() {
        setStartedSession(recoverableSession);
        setRecoverableSession(null);
    }

    async function handleLogout() {
        setLogoutError('');

        try {
            await logout();

            navigate('/login', { replace: true });
        } catch (error) {
            setLogoutError(
                error.message || 'Unable to sign out. Please try again.'
            );
        }
    }

    const playerName =
        user?.displayName || user?.username || 'Player';

    return (
        <main className="app">
            {startedSession ? (
                <ActiveSession
                    session={startedSession}
                    mission={selectedMission}
                    onSessionAbandoned={handleSessionAbandoned}
                    onLogout={handleLogout}
                    logoutLoading={isAuthenticating}
                    logoutError={logoutError}
                />
            ) : (
                <>
                    <header className="app-header">
                        <div className="app-header__identity">
                            <h1>EscapeHub</h1>

                            <p>
                                Collaborative Mystery and Escape Room Platform
                            </p>
                        </div>

                        <div className="app-header__actions">
                            <div className="app-header__user">
                                <span className="app-header__user-label">
                                    SIGNED IN AS
                                </span>

                                <strong>{playerName}</strong>
                            </div>

                            <button
                                type="button"
                                className="button button--secondary"
                                onClick={handleLogout}
                                disabled={isAuthenticating}
                            >
                                {isAuthenticating
                                    ? 'Signing out...'
                                    : 'Logout'}
                            </button>
                        </div>
                    </header>

                    {logoutError && (
                        <p
                            className="app-auth-error"
                            role="alert"
                        >
                            {logoutError}
                        </p>
                    )}

                    {backendStatus !== 'Connected' &&
                        backendStatus !== 'Checking...' && (
                        <section
                            className="app-environment app-environment--warning"
                            role="status"
                        >
                            <h2>Connection problem</h2>
                            <p>Backend: {backendStatus}</p>
                        </section>
                    )}

                    <div className="app-screen">

                    {recoveryStatus === 'checking' ? (
                        <section className="app-card app-card--quiet">
                            <h2>Checking for an active mission...</h2>

                            <p>
                                Please wait while EscapeHub checks your
                                saved progress.
                            </p>
                        </section>
                    ) : recoveryStatus === 'error' ? (
                        <section className="app-card">
                            <h2>Unable to check your active mission</h2>

                            <p role="alert">{recoveryError}</p>

                            <button
                                type="button"
                                className="button button--primary"
                                onClick={() =>
                                    setRecoveryAttempt((attempt) => attempt + 1)
                                }
                            >
                                Retry
                            </button>
                        </section>
                    ) : recoverableSession ? (
                        <section className="app-card resume-card">
                            <span className="app-card__eyebrow">
                                INVESTIGATION IN PROGRESS
                            </span>

                            <h2>Active Mission Found</h2>

                            <p>
                                You already have an active mission saved.
                                Pick up where you left off.
                            </p>

                            <dl className="resume-card__facts">
                                <div>
                                    <dt>Mode</dt>
                                    <dd>
                                        {recoverableSession.mode === 'TEAM'
                                            ? 'Team'
                                            : 'Solo'}
                                    </dd>
                                </div>

                                <div>
                                    <dt>Started</dt>
                                    <dd>
                                        {recoverableSession.startedAt
                                            ? new Date(
                                                recoverableSession.startedAt
                                            ).toLocaleString()
                                            : 'Unknown'}
                                    </dd>
                                </div>
                            </dl>

                            <button
                                type="button"
                                className="button button--primary"
                                onClick={handleContinueMission}
                            >
                                Continue Mission
                            </button>
                        </section>
                    ) : !selectedMission ? (
                        <MissionCatalogue
                            onSelectMission={setSelectedMission}
                        />
                    ) : inTeamSetup ? (
                        <TeamsPage
                            missionVersionId={selectedMission.missionVersionId}
                            currentUserId={user.id}
                            onSessionStarted={(session) => {
                                setStartedSession(session);
                                setInTeamSetup(false);
                            }}
                            onBack={() => setInTeamSetup(false)}
                        />
                    ) : (
                        <div className="mission-setup">
                            <button
                                type="button"
                                className="button button--secondary mission-setup__back"
                                onClick={() => setSelectedMission(null)}
                            >
                                Back to Missions
                            </button>

                            <PlayModeSelector
                                missionId={selectedMission.missionId}
                                missionVersionId={
                                    selectedMission.missionVersionId
                                }
                                missionTitle={selectedMission.title}
                                missionDescription={selectedMission.description}
                                onSoloStarted={setStartedSession}
                                onTeamSelected={() => setInTeamSetup(true)}
                            />
                        </div>
                    )}
                    </div>
                </>
            )}
        </main>
    );
}

function AppRoutes() {
    return (
        <Routes>
            <Route element={<PublicOnlyRoute />}>
                <Route
                    path="/login"
                    element={<LoginPage />}
                />

                <Route
                    path="/register"
                    element={<RegisterPage />}
                />
            </Route>

            <Route element={<ProtectedRoute />}>
                <Route
                    path="/"
                    element={<GameApplication />}
                />
            </Route>

            <Route
                path="*"
                element={<Navigate to="/" replace />}
            />
        </Routes>
    );
}

function App() {
    return (
        <BrowserRouter>
            <GlobalErrorBanner />
            <AppRoutes />
        </BrowserRouter>
    );
}

export default App;