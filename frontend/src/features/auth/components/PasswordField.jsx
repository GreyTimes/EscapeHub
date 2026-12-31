import { useId, useState } from 'react';

function PasswordField({
                           label = 'Password',
                           name = 'password',
                           value,
                           onChange,
                           error,
                           autoComplete = 'current-password',
                           disabled = false,
                           placeholder = 'Enter your password',
                           maxLength = 100
                       }) {
    const generatedId = useId();
    const inputId = `${generatedId}-password`;
    const errorId = `${generatedId}-error`;

    const [visible, setVisible] = useState(false);

    return (
        <div className="auth-field">
            <label htmlFor={inputId}>
                {label}
            </label>

            <div className="auth-password">
                <input
                    id={inputId}
                    name={name}
                    type={visible ? 'text' : 'password'}
                    value={value}
                    onChange={onChange}
                    autoComplete={autoComplete}
                    disabled={disabled}
                    placeholder={placeholder}
                    maxLength={maxLength}
                    required
                    aria-invalid={Boolean(error)}
                    aria-describedby={error ? errorId : undefined}
                />

                <button
                    type="button"
                    className="auth-password__toggle"
                    onClick={() => setVisible((current) => !current)}
                    disabled={disabled}
                    aria-label={
                        visible ? 'Hide password' : 'Show password'
                    }
                >
                    {visible ? 'Hide' : 'Show'}
                </button>
            </div>

            {error && (
                <p
                    className="auth-field__error"
                    id={errorId}
                >
                    {error}
                </p>
            )}
        </div>
    );
}

export default PasswordField;