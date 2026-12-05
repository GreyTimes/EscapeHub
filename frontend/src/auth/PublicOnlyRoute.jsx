import {
    Navigate,
    Outlet
} from 'react-router-dom';

import { useAuth } from './useAuth';

function PublicOnlyRoute() {
    const {
        status,
        error,
        retryInitialization
    } = useAuth();

    if (status === 'initializing') {
        return (
            <main className="auth-page">
                <section className="auth-loading" role="status">
                    <span className="auth-spinner auth-spinner--large" />
                    <p>Initializing EscapeHub...</p>
                </section>
            </main>
        );
    }

    if (status === 'error') {
        return (
            <main className="auth-page">
                <section className="auth-loading">
                    <h2>Unable to connect</h2>

                    <p role="alert">{error}</p>

                    <button
                        type="button"
                        className="auth-submit"
                        onClick={retryInitialization}
                    >
                        Retry
                    </button>
                </section>
            </main>
        );
    }

    if (status === 'authenticated') {
        return <Navigate to="/" replace />;
    }

    return <Outlet />;
}

export default PublicOnlyRoute;