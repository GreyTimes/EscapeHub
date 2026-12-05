import '../../../styles/auth.css';

function AuthLayout({
                        eyebrow,
                        title,
                        description,
                        children,
                        footer
                    }) {
    return (
        <main className="auth-page">
            <div className="auth-shell">
                <section className="auth-brand">
                    <div className="auth-brand__content">
                        <span className="auth-brand__eyebrow">
                            COLLABORATIVE MYSTERY PLATFORM
                        </span>

                        <h1>EscapeHub</h1>

                        <div className="auth-brand__divider" />

                        <h2>
                            Every mystery has a story.
                            Every story needs a detective.
                        </h2>

                        <p>
                            Gather evidence, solve puzzles and work
                            together to uncover the truth.
                        </p>
                    </div>

                    <div className="auth-brand__decoration">
                        <span>EH</span>
                    </div>

                    <span className="auth-brand__version">
                        INVESTIGATION SYSTEM / PLAYER ACCESS
                    </span>
                </section>

                <section className="auth-panel">
                    <div className="auth-panel__content">
                        <div className="auth-heading">
                            <span className="auth-heading__eyebrow">
                                {eyebrow}
                            </span>

                            <h2>{title}</h2>

                            <p>{description}</p>
                        </div>

                        {children}

                        {footer && (
                            <div className="auth-footer">
                                {footer}
                            </div>
                        )}
                    </div>

                    <div className="auth-panel__bottom">
                        <span>ESCAPEHUB</span>
                        <span>YOUR INVESTIGATION STARTS HERE</span>
                    </div>
                </section>
            </div>
        </main>
    );
}

export default AuthLayout;