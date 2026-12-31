import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';

import { useAuth } from '../../auth/useAuth';

import AuthLayout from './components/AuthLayout';
import PasswordField from './components/PasswordField';

function LoginPage() {
    const navigate = useNavigate();
    const location = useLocation();

    const {
        login,
        isAuthenticating
    } = useAuth();

    const [identifier, setIdentifier] = useState('');
    const [password, setPassword] = useState('');

    const [errors, setErrors] = useState({});
    const [formError, setFormError] = useState('');

    function validate() {
        const validationErrors = {};

        if (!identifier.trim()) {
            validationErrors.identifier =
                'Username or email is required.';
        } else if (identifier.trim().length > 255) {
            validationErrors.identifier =
                'Username or email must not exceed 255 characters.';
        }

        if (!password) {
            validationErrors.password =
                'Password is required.';
        } else if (password.length > 100) {
            validationErrors.password =
                'Password must not exceed 100 characters.';
        }

        return validationErrors;
    }

    async function handleSubmit(event) {
        event.preventDefault();

        setFormError('');

        const validationErrors = validate();

        setErrors(validationErrors);

        if (Object.keys(validationErrors).length > 0) {
            return;
        }

        try {
            await login(identifier.trim(), password);

            const destination =
                location.state?.from?.pathname || '/';

            navigate(destination, { replace: true });
        } catch (requestError) {
            setFormError(
                requestError.message ||
                'Unable to sign in. Please try again.'
            );
        }
    }

    function handleIdentifierChange(event) {
        setIdentifier(event.target.value);

        setErrors((current) => ({
            ...current,
            identifier: ''
        }));

        setFormError('');
    }

    function handlePasswordChange(event) {
        setPassword(event.target.value);

        setErrors((current) => ({
            ...current,
            password: ''
        }));

        setFormError('');
    }

    return (
        <AuthLayout
            eyebrow="PLAYER ACCESS"
            title="Welcome back"
            description="Sign in to continue your investigation."
            footer={
                <>
                    Don't have an account?

                    {' '}

                    <Link to="/register">
                        Create an account
                    </Link>
                </>
            }
        >
            <form
                className="auth-form"
                onSubmit={handleSubmit}
                noValidate
            >
                <div className="auth-field">
                    <label htmlFor="login-identifier">
                        Username or email
                    </label>

                    <input
                        id="login-identifier"
                        name="identifier"
                        type="text"
                        value={identifier}
                        onChange={handleIdentifierChange}
                        placeholder="Enter your username or email"
                        autoComplete="username"
                        maxLength={255}
                        disabled={isAuthenticating}
                        required
                        aria-invalid={Boolean(errors.identifier)}
                        aria-describedby={
                            errors.identifier
                                ? 'login-identifier-error'
                                : undefined
                        }
                    />

                    {errors.identifier && (
                        <p
                            className="auth-field__error"
                            id="login-identifier-error"
                        >
                            {errors.identifier}
                        </p>
                    )}
                </div>

                <PasswordField
                    label="Password"
                    name="password"
                    value={password}
                    onChange={handlePasswordChange}
                    error={errors.password}
                    autoComplete="current-password"
                    disabled={isAuthenticating}
                />

                {formError && (
                    <div
                        className="auth-alert auth-alert--error"
                        role="alert"
                    >
                        {formError}
                    </div>
                )}

                <button
                    type="submit"
                    className="auth-submit"
                    disabled={isAuthenticating}
                >
                    {isAuthenticating ? (
                        <>
                            <span className="auth-spinner" />
                            Signing in...
                        </>
                    ) : (
                        'Sign in'
                    )}
                </button>
            </form>
        </AuthLayout>
    );
}

export default LoginPage;