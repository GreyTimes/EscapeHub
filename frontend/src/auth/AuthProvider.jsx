import {
    useCallback,
    useEffect,
    useMemo,
    useRef,
    useState
} from 'react';

import {
    getCurrentUser,
    loginUser,
    logoutUser,
    registerUser
} from '../features/auth/authApi';

import {
    initializeCsrfProtection
} from '../services/api';

import { registerUnauthorizedHandler }
    from '../services/apiErrorHandler';

import { AuthContext } from './AuthContext.jsx';

export function AuthProvider({ children }) {
    const [user, setUser] = useState(null);

    const [status, setStatus] = useState('initializing');

    const [error, setError] = useState('');

    const [isAuthenticating, setIsAuthenticating] = useState(false);

    const initializationAttempt = useRef(0);

    const initialize = useCallback(async () => {
        const attempt = ++initializationAttempt.current;

        setStatus('initializing');
        setError('');

        try {
            // Initialize CSRF protection before making API requests.
            await initializeCsrfProtection();

            let currentUser;

            try {
                currentUser = await getCurrentUser();
            } catch (requestError) {
                if (requestError.status === 401) {
                    if (attempt === initializationAttempt.current) {
                        setUser(null);
                        setStatus('unauthenticated');
                    }

                    return;
                }

                throw requestError;
            }

            if (attempt === initializationAttempt.current) {
                setUser(currentUser);
                setStatus('authenticated');
            }
        } catch (requestError) {
            if (attempt === initializationAttempt.current) {
                setUser(null);
                setStatus('error');
                setError(
                    requestError.message ||
                    'Unable to initialize authentication.'
                );
            }
        }
    }, []);

    useEffect(() => {
        initialize();

        return () => {
            initializationAttempt.current += 1;
        };
    }, [initialize]);
    
    useEffect(() => {
        return registerUnauthorizedHandler(() => {
            setUser(null);
            setStatus('unauthenticated');
        });
    }, []);

    const authenticate = useCallback(async (operation) => {
        setIsAuthenticating(true);
        setError('');

        try {
            const response = await operation();

            if (!response?.user) {
                throw new Error(
                    'The authentication response did not contain a user profile.'
                );
            }

            setUser(response.user);
            setStatus('authenticated');

            return response.user;
        } finally {
            setIsAuthenticating(false);
        }
    }, []);

    const login = useCallback((identifier, password) => {
        return authenticate(() => (
            loginUser(identifier, password)
        ));
    }, [authenticate]);

    const register = useCallback((registrationData) => {
        return authenticate(() => (
            registerUser(registrationData)
        ));
    }, [authenticate]);

    const logout = useCallback(async () => {
        setIsAuthenticating(true);
        setError('');

        try {
            await logoutUser();

            setUser(null);
            setStatus('unauthenticated');
        } catch (requestError) {
            // A 401 means the session is already invalid.
            if (requestError.status === 401) {
                setUser(null);
                setStatus('unauthenticated');
                return;
            }

            // Network and server failures should not silently
            // pretend that the server-side session was revoked.
            throw requestError;
        } finally {
            setIsAuthenticating(false);
        }
    }, []);

    const refreshUser = useCallback(async () => {
        try {
            const currentUser = await getCurrentUser();

            setUser(currentUser);
            setStatus('authenticated');

            return currentUser;
        } catch (requestError) {
            if (requestError.status === 401) {
                setUser(null);
                setStatus('unauthenticated');
            }

            throw requestError;
        }
    }, []);

    const value = useMemo(() => ({
        user,

        status,

        error,

        isAuthenticated: status === 'authenticated',

        isInitializing: status === 'initializing',

        isAuthenticating,

        login,
        register,
        logout,

        refreshUser,

        retryInitialization: initialize
    }), [
        user,
        status,
        error,
        isAuthenticating,
        login,
        register,
        logout,
        refreshUser,
        initialize
    ]);

    return (
        <AuthContext.Provider value={value}>
            {children}
        </AuthContext.Provider>
    );
}
