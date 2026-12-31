import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';

import { useAuth } from '../../auth/useAuth';

import AuthLayout from './components/AuthLayout';
import PasswordField from './components/PasswordField';

const USERNAME_PATTERN = /^[A-Za-z0-9_.-]+$/;

function RegisterPage() {
    const navigate = useNavigate();

    const {
        register,
        isAuthenticating
    } = useAuth();

    const [form, setForm] = useState({
        username: '',
        email: '',
        displayName: '',
        password: ''
    });

    const [errors, setErrors] = useState({});
    const [formError, setFormError] = useState('');

    function updateField(event) {
        const { name, value } = event.target;

        setForm((current) => ({
            ...current,
            [name]: value
        }));

        setErrors((current) => ({
            ...current,
            [name]: ''
        }));

        setFormError('');
    }

    function validate() {
        const validationErrors = {};

        const username = form.username.trim();
        const email = form.email.trim();
        const displayName = form.displayName.trim();

        if (!username) {
            validationErrors.username = 'Username is required.';
        } else if (username.length < 3 || username.length > 50) {
            validationErrors.username =
                'Username must contain between 3 and 50 characters.';
        } else if (!USERNAME_PATTERN.test(username)) {
            validationErrors.username =
                'Use only letters, numbers, underscores, dots and hyphens.';
        }

        if (!email) {
            validationErrors.email = 'Email is required.';
        } else if (
            email.length > 255 ||
            !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)
        ) {
            validationErrors.email =
                'Enter a valid email address.';
        }

        if (!displayName) {
            validationErrors.displayName =
                'Display name is required.';
        } else if (
            displayName.length < 2 ||
            displayName.length > 100
        ) {
            validationErrors.displayName =
                'Display name must contain between 2 and 100 characters.';
        }

        if (!form.password) {
            validationErrors.password =
                'Password is required.';
        } else if (
            form.password.length < 8 ||
            form.password.length > 100
        ) {
            validationErrors.password =
                'Password must contain between 8 and 100 characters.';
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
            await register({
                username: form.username.trim(),
                email: form.email.trim(),
                displayName: form.displayName.trim(),
                password: form.password
            });

            // Registration automatically creates an authenticated session.
            navigate('/', { replace: true });
        } catch (requestError) {
            setFormError(
                requestError.message ||
                'Unable to create your account. Please try again.'
            );
        }
    }

    return (
        <AuthLayout
            eyebrow="NEW PLAYER"
            title="Create your account"
            description="Join EscapeHub and begin your investigation."
            footer={
                <>
                    Already have an account?

                    {' '}

                    <Link to="/login">
                        Sign in
                    </Link>
                </>
            }
        >
            <form
                className="auth-form auth-form--register"
                onSubmit={handleSubmit}
                noValidate
            >
                <div className="auth-field">
                    <label htmlFor="register-username">
                        Username
                    </label>

                    <input
                        id="register-username"
                        name="username"
                        type="text"
                        value={form.username}
                        onChange={updateField}
                        placeholder="Choose a username"
                        autoComplete="username"
                        maxLength={50}
                        disabled={isAuthenticating}
                        required
                        aria-invalid={Boolean(errors.username)}
                        aria-describedby={
                            errors.username
                                ? 'register-username-error'
                                : undefined
                        }
                    />

                    {errors.username && (
                        <p
                            className="auth-field__error"
                            id="register-username-error"
                        >
                            {errors.username}
                        </p>
                    )}
                </div>

                <div className="auth-field">
                    <label htmlFor="register-email">
                        Email address
                    </label>

                    <input
                        id="register-email"
                        name="email"
                        type="email"
                        value={form.email}
                        onChange={updateField}
                        placeholder="you@example.com"
                        autoComplete="email"
                        maxLength={255}
                        disabled={isAuthenticating}
                        required
                        aria-invalid={Boolean(errors.email)}
                        aria-describedby={
                            errors.email
                                ? 'register-email-error'
                                : undefined
                        }
                    />

                    {errors.email && (
                        <p
                            className="auth-field__error"
                            id="register-email-error"
                        >
                            {errors.email}
                        </p>
                    )}
                </div>

                <div className="auth-field">
                    <label htmlFor="register-display-name">
                        Display name
                    </label>

                    <input
                        id="register-display-name"
                        name="displayName"
                        type="text"
                        value={form.displayName}
                        onChange={updateField}
                        placeholder="How should other players see you?"
                        autoComplete="nickname"
                        maxLength={100}
                        disabled={isAuthenticating}
                        required
                        aria-invalid={Boolean(errors.displayName)}
                        aria-describedby={
                            errors.displayName
                                ? 'register-display-name-error'
                                : undefined
                        }
                    />

                    {errors.displayName && (
                        <p
                            className="auth-field__error"
                            id="register-display-name-error"
                        >
                            {errors.displayName}
                        </p>
                    )}
                </div>

                <PasswordField
                    label="Password"
                    name="password"
                    value={form.password}
                    onChange={updateField}
                    error={errors.password}
                    autoComplete="new-password"
                    disabled={isAuthenticating}
                    placeholder="At least 8 characters"
                />

                <p className="auth-form__hint">
                    Your password must contain between 8 and 100 characters.
                </p>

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
                            Creating account...
                        </>
                    ) : (
                        'Create account'
                    )}
                </button>
            </form>
        </AuthLayout>
    );
}

export default RegisterPage;