import {ChangeEvent, FormEvent, useContext, useState} from 'react';
import {toast} from 'react-toastify';
import {useNavigate, useSearchParams} from 'react-router';
import {Alert, Box, Button, Divider, Stack, TextField, Typography} from '@mui/material';
import {AuthContext} from '../../store/auth-context';
import {useAuthConfig} from '../../hooks/queries/useAuthConfig';
import {ssoLoginErrorMessage} from '../../util/ssoLoginErrors';

const Login = () => {
    const [username, setUsername] = useState('');
    const [password, setPassword] = useState('');

    const authCtx = useContext(AuthContext);

    const navigate = useNavigate();
    const [searchParams] = useSearchParams();
    const ssoError = ssoLoginErrorMessage(searchParams.get('error'));

    // Local login is the default; it stays visible while the config loads or if the request fails.
    const {data: authConfig} = useAuthConfig();
    const localLoginEnabled = authConfig?.localLoginEnabled ?? true;
    const oidcEnabled = authConfig?.oidcEnabled ?? false;

    const handleSubmit = async (e: FormEvent<HTMLFormElement>) => {
        e.preventDefault();
        try {
            await authCtx.login(username, password);
            navigate('/');
        } catch {
            toast.error('Invalid username or password.');
        }
    };

    const handleUsernameChange = (e: ChangeEvent<HTMLTextAreaElement>) => {
        setUsername(e.target.value);
    };

    const handlePasswordChange = (e: ChangeEvent<HTMLTextAreaElement>) => {
        setPassword(e.target.value);
    };

    if (authCtx.isLoggedIn) {
        navigate('/');
    }

    return (
        <Box
            sx={{
                position: 'absolute',
                top: '50%',
                left: '50%',
                transform: 'translate(-50%, -50%)',
                textAlign: 'center',
                bgcolor: 'background.paper',
                boxShadow: 24,
                p: 4,
                alignContent: 'center',
            }}
        >
            <Stack spacing={2}>
                <Typography variant="h4" component="h2">
                    Log in
                </Typography>
                {ssoError && <Alert severity="error">{ssoError}</Alert>}
                {localLoginEnabled && (
                    <form onSubmit={handleSubmit}>
                        <Stack spacing={2}>
                            <TextField
                                type="text"
                                id="username"
                                name="username"
                                placeholder="Enter username"
                                label="User name"
                                required
                                value={username}
                                onChange={handleUsernameChange}
                            />
                            <TextField
                                type="password"
                                id="password"
                                name="password"
                                placeholder="Password"
                                label="Password"
                                required
                                value={password}
                                onChange={handlePasswordChange}
                            />
                            <Button
                                fullWidth
                                variant="contained"
                                size="large"
                                type="submit"
                                data-testid="login-submit"
                                disabled={authCtx.isLoadingUser}
                            >
                                Submit
                            </Button>
                        </Stack>
                    </form>
                )}
                {localLoginEnabled && oidcEnabled && <Divider>or</Divider>}
                {oidcEnabled && (
                    // Full page navigation: the backend redirects to the identity provider
                    <Button
                        fullWidth
                        variant={localLoginEnabled ? 'outlined' : 'contained'}
                        size="large"
                        href={authConfig?.oidcLoginUrl}
                        data-testid="sso-login"
                    >
                        Sign in with {authConfig?.oidcDisplayName}
                    </Button>
                )}
            </Stack>
        </Box>
    );
};

export default Login;
