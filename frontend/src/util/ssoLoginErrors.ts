const SSO_LOGIN_ERROR_MESSAGES: Record<string, string> = {
    no_matching_group:
        'Your account is not in any group that has access to Arma Server Manager. Ask an administrator to grant access.',
    username_taken:
        'An Arma Server Manager account with your username already exists. Ask an administrator to resolve the conflict.',
    account_disabled: 'Your account has been disabled.',
    invalid_username: 'Your identity provider did not supply a valid username (3–64 characters).',
    sso_failed: 'Single sign-on failed. Please try again or contact an administrator.',
};

/** Maps the `?error=<code>` set by the backend after a failed single sign-on to a user-facing message. */
export function ssoLoginErrorMessage(code: string | null): string | null {
    if (!code) return null;
    return SSO_LOGIN_ERROR_MESSAGES[code] ?? SSO_LOGIN_ERROR_MESSAGES.sso_failed;
}
