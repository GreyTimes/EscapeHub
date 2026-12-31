import {
    Navigate,
    Outlet,
    useLocation
} from 'react-router-dom';

import { useAuth } from './useAuth.jsx';

function ProtectedRoute() {
    const {
        status,
        error,
        retryInitialization
    } = useAuth();

    const location = useLocation();

    if (status === 'initializing') {
        return (
            <main className="app">
                <section
                    className="auth-loading"
                    role="status"
                    aria-live="polite"
                >
                    <div className="mission-catalogue__loader" />

                    <h2>Restoring your session</h2>

                    <p>
                        Please wait while EscapeHub verifies your authentication.
                    </p>
                </section>
            </main>
        );
    }

    if (status === 'error') {
        return (
            <main className="app">
                <section
                    className="mission-catalogue__state mission-catalogue__state--error"
                >
                    <h2>Unable to initialize authentication</h2>

                    <p role="alert">{error}</p>

                    <button
                        type="button"
                        className="button button--primary"
                        onClick={retryInitialization}
                    >
                        Retry
                    </button>
                </section>
            </main>
        );
    }

    if (status !== 'authenticated') {
        return (
            <Navigate
                to="/login"
                replace
                state={{ from: location }}
            />
        );
    }

    return <Outlet />;
}

export default ProtectedRoute;