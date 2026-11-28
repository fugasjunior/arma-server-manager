# Advanced: Single sign-on (OIDC)

> **You don't need this for normal use.** ASM's built-in username/password login works out of the box and stays
> the default. This guide is for communities that already run an identity provider (IdP) such as
> [Authentik](https://goauthentik.io/) or [Keycloak](https://www.keycloak.org/) and want their members to log in
> to ASM with it.

## How it works

- When OIDC is configured, the login page shows a **"Sign in with …"** button below the normal login form. Local
  login keeps working, so the admin account you already have is unaffected.
- The first time someone signs in through the IdP, ASM **creates their account automatically**. Users are identified
  by the IdP's issuer plus their stable user ID (`sub`), never by username or email. An IdP account can't take over
  an existing ASM account.
- Roles can be managed in one of two ways:
  - **Manually (default):** new SSO users start with **no roles**. They can log in but see nothing until an admin
    assigns roles in *User Management*.
  - **Group sync (optional, `group-sync=true`):** you link IdP groups to ASM roles. On **every login** the user's
    roles are set to exactly the roles linked to their groups, so roles are added and removed as group membership
    changes. Users in no linked group are refused, and no account is created for them. Role assignment for SSO users
    is then read-only in ASM.
- SSO users have no ASM password; password change and reset aren't available for them.

## 1. Configure the identity provider

Create an OIDC client (often called an *application* or *provider*) with:

| Setting | Value |
|---|---|
| Client type | Confidential (client ID + client secret) |
| Grant type / flow | Authorization code (PKCE S256 is sent automatically and may be required) |
| Redirect URI | `https://<your-asm-address>/login/oauth2/code/oidc`, exactly |
| Scopes | `openid`, `profile`, `email` |
| ID token signing | An **asymmetric key (e.g. RS256)** published via JWKS |

**Restrict who can use the application in the IdP.** ASM creates an account for everyone the IdP lets through.
Without group sync these accounts have no permissions, but they still fill the user list and claim usernames. Bind the
application to the users or groups who should have access, and don't allow self-registration (e.g. Authentik
enrollment flows, Keycloak "User registration") for it.

For group sync, the IdP must also send the user's groups as a **`groups` claim**: a list of group names, in the ID
token or from the userinfo endpoint. ASM compares group names **exactly** (case, accents and spaces matter), so the
names you link in ASM must match what the IdP sends. Some providers send IDs instead of names; Microsoft Entra ID, for
example, sends group object IDs.

> **Only link groups that only administrators can create and join.** A role linked to a group is granted to anyone
> in that group. If users can create groups or add themselves to groups in your IdP (self-service groups, or an IdP
> such as GitLab where users create their own groups), they could give themselves ASM roles.

### Authentik

1. In the admin interface, go to **Applications → Applications** and create a new application together with its
   provider. Give it a name and slug, e.g. `asm`.
2. Choose the provider type **OAuth2/OpenID Connect** and configure it:
   - Client type **Confidential**. Note the generated client ID and client secret.
   - **Redirect URIs:** the exact ASM callback URL, e.g. `https://asm.example.com/login/oauth2/code/oidc`. Authentik
     can also treat entries as regular expressions; if you use that, escape dots (`\.`).
   - **Signing Key:** select a certificate, e.g. the built-in self-signed one. **This is required.** Without a
     signing key, Authentik signs tokens with HS256 using the client secret and publishes no JWKS, and ASM rejects
     the tokens.
   - **Subject mode:** keep the default (hashed user ID) or use the user's UUID. Don't base `sub` on the username
     or email: these can change, and ASM would then treat the person as a new user.
3. Authentik's default `profile` scope already includes a `groups` claim with the user's group names (in the ID
   token and from the userinfo endpoint), so no extra property mapping is needed. Make sure the provider uses the
   default `openid`, `profile` and `email` scope mappings.
4. The **issuer URL** is `https://<authentik-host>/application/o/<slug>/`, **with** the trailing slash. It must
   match exactly. Check it with:
   `curl https://<authentik-host>/application/o/<slug>/.well-known/openid-configuration` and look at `"issuer"`.
5. Bind the application to the users or groups that should have access (see "Restrict who can use the
   application" above).

If logins fail right away with `invalid_request` and the Authentik server log says
`Invalid grant_type for provider`, allow the **authorization code** grant type on the provider. Providers created
through blueprints or the API allow none by default.

A ready-made local Authentik for trying this out is in `docker-compose.authentik-dev.yml`. It provisions the
`asm` application, groups and test users through the blueprint in `dev/authentik/`; see the comment at the top of
that file.

### Keycloak

1. **Clients → Create client:** type *OpenID Connect*, client ID e.g. `asm`. Turn on **Client authentication**
   (confidential) and **Standard flow**.
2. **Valid redirect URIs:** the exact ASM callback URL. Copy the client secret from the *Credentials* tab.
3. For group sync: in the client's **Client scopes** tab open **`asm-dedicated` → Add mapper → By configuration →
   Group Membership**. Set the
   token claim name to `groups`, turn **Full group path off** (otherwise names look like `/asm-admins`), and enable
   *Add to ID token* and *Add to userinfo*.
4. The issuer URL is `https://<keycloak-host>/realms/<realm>`.

A ready-made local Keycloak for trying this out is in `docker-compose.oidc-dev.yml` (see the comment at the top of
that file).

## 2. Configure ASM

### Docker (recommended)

The `docker-compose.yml` from this repository already passes the OIDC settings through; set them in your `.env`.
There is a commented template at the end of `.env.EXAMPLE`. Settings you leave unset are not passed to the
container.

```dotenv
SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_OIDC_CLIENTID=asm
SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_OIDC_CLIENTSECRET=<client secret>
SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_OIDC_SCOPE=openid,profile,email
SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_OIDC_REDIRECTURI=https://asm.example.com/login/oauth2/code/oidc
SPRING_SECURITY_OAUTH2_CLIENT_PROVIDER_OIDC_ISSUERURI=https://auth.example.com/application/o/asm/
AUTH_OIDC_DISPLAYNAME=Authentik
# optional, see "Group sync" below:
# AUTH_OIDC_GROUPSYNC=true
```

Then recreate the container: `docker compose up -d`.

If you use an older copy of `docker-compose.yml`, add the variable names under `environment:` of the
`armaservermanager` service, as in the current file.

### Without Docker

Add the equivalent properties to `config/application.properties`; see the commented block at the end of
`config/application.properties.EXAMPLE`:

```properties
spring.security.oauth2.client.registration.oidc.client-id=asm
spring.security.oauth2.client.registration.oidc.client-secret=<client secret>
spring.security.oauth2.client.registration.oidc.scope=openid,profile,email
spring.security.oauth2.client.registration.oidc.redirect-uri=https://asm.example.com/login/oauth2/code/oidc
spring.security.oauth2.client.provider.oidc.issuer-uri=https://auth.example.com/application/o/asm/
auth.oidc.display-name=Authentik
```

### All settings

| Property (`application.properties`) | Docker / `.env` variable | Default | Meaning |
|---|---|---|---|
| `spring.security.oauth2.client.registration.oidc.client-id` | `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_OIDC_CLIENTID` | — | Client ID; setting the client registration enables OIDC |
| `…registration.oidc.client-secret` | `…_REGISTRATION_OIDC_CLIENTSECRET` | — | Client secret |
| `…registration.oidc.scope` | `…_REGISTRATION_OIDC_SCOPE` | — | Use `openid,profile,email` |
| `…registration.oidc.redirect-uri` | `…_REGISTRATION_OIDC_REDIRECTURI` | built from the request | Public callback URL, recommended behind a proxy |
| `spring.security.oauth2.client.provider.oidc.issuer-uri` | `SPRING_SECURITY_OAUTH2_CLIENT_PROVIDER_OIDC_ISSUERURI` | — | Exact issuer; endpoints are discovered from it |
| `auth.oidc.display-name` | `AUTH_OIDC_DISPLAYNAME` | `SSO` | Button label "Sign in with …" |
| `auth.oidc.group-sync` | `AUTH_OIDC_GROUPSYNC` | `false` | Roles follow IdP groups on every login |
| `auth.oidc.groups-claim` | `AUTH_OIDC_GROUPSCLAIM` | `groups` | Claim holding the group list |
| `auth.oidc.username-claim` | `AUTH_OIDC_USERNAMECLAIM` | `preferred_username` | Username for new accounts; falls back to `email`, then `sub` |
| `auth.local-login-enabled` | `AUTH_LOCALLOGINENABLED` | `true` | See "Disabling local login" |
| `server.forward-headers-strategy` | `SERVER_FORWARDHEADERSSTRATEGY` | — | See "Running behind a reverse proxy" |

The username is taken from the IdP once, when the account is created, and doesn't change afterwards. If the
username already belongs to another ASM account (for example a local user with the same name), the SSO login is
refused. Rename or delete the local account, then sign in again.

**Changing the issuer URL** (for example renaming the Authentik application slug, a new IdP host name, or switching
from `http://` to `https://`) makes all existing SSO users unknown to ASM: they are identified by issuer plus `sub`,
and their next login is refused with "username already exists". Before switching, update the stored issuer in the
database, then restart ASM with the new issuer URL:

```sql
UPDATE users SET external_issuer = 'https://auth.example.com/application/o/asm/'
WHERE external_issuer = 'http://auth.example.com/application/o/asm/';
```

This only works if the user IDs (`sub`) stay the same, which is the case when only the URL changes. A completely new
IdP creates new accounts.

## 3. Group sync and the first admin

Group sync refuses everyone until at least one group is linked to a role, so set up the links **before** enabling
it:

1. Log in with your **local admin account**.
2. *User Management → Roles*: edit a role (e.g. **Admin**) and add the IdP group name (e.g. `asm-admins`) under
   **Identity provider groups**. Repeat for other roles, e.g. `asm-operators` → Operator.
3. Enable group sync (`AUTH_OIDC_GROUPSYNC=true` / `auth.oidc.group-sync=true`) and restart ASM.
4. Sign in through the IdP with an account in `asm-admins` and check that it got the Admin role.

If group sync is enabled but no role is linked to a group, ASM logs a warning at startup.

Without group sync, the first SSO login creates an account with no roles. Promote it from the local admin account.

## 4. Disabling local login (optional, careful)

> **Lockout warning.** With `AUTH_LOCALLOGINENABLED=false` / `auth.local-login-enabled=false`, nobody can log in
> with a username and password, the local admin included. If the IdP is down or misconfigured, nobody can log in to
> ASM through the web UI.

Only disable local login after SSO works and at least one SSO account has the Admin role (via group sync or
promoted manually). ASM refuses to start if local login is disabled without OIDC configured.

With group sync, **the IdP decides who is an admin**. ASM's "at least one admin" protection only covers changes
made in ASM. If everyone is removed from the group linked to the Admin role, the next logins take Admin away from
all SSO users. Group sync never changes local accounts, so keep the local admin account with the Admin role as a
way back in.

**Recovery:** set `AUTH_LOCALLOGINENABLED=true` (or remove the line) and restart ASM. The local admin account still
exists and works again.

## 5. Running behind a reverse proxy

Most installations put ASM behind a reverse proxy (nginx, Caddy, Traefik) that terminates HTTPS. ASM then receives
plain `http://` requests, sometimes addressed to an internal host such as `127.0.0.1:8080`.

ASM's own redirects (after login, or back to the login page with an error) are relative, so the browser always stays
on the public address you used. Only one URL needs attention: the **redirect URI** that ASM sends to the IdP. By
default ASM builds it from the incoming request, so behind a proxy it may come out as `http://asm.example.com/...` or
`http://127.0.0.1:8080/...`. The IdP then rejects the login because it doesn't match the registered `https://` URL.

**Recommended:** set the redirect URI explicitly to your public address:

```dotenv
SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_OIDC_REDIRECTURI=https://asm.example.com/login/oauth2/code/oidc
```

This works with any proxy and needs no proxy configuration.

**Alternative:** let ASM build URLs from the proxy's forwarded headers with
`SERVER_FORWARDHEADERSSTRATEGY=framework` (`server.forward-headers-strategy=framework`). ASM then uses
`X-Forwarded-Proto`/`X-Forwarded-Host`. Caddy and Traefik send these by default; for nginx add:

```nginx
proxy_set_header Host $host;
proxy_set_header X-Forwarded-Proto $scheme;
proxy_set_header X-Forwarded-Host $host;
proxy_set_header X-Forwarded-For $remote_addr;
# ASM also reads these; clear them so clients cannot set them
proxy_set_header Forwarded "";
proxy_set_header X-Forwarded-Port "";
proxy_set_header X-Forwarded-Prefix "";
proxy_set_header X-Forwarded-Ssl "";
```

Only use this if ASM is reachable **only** through the proxy, and the proxy **replaces or removes** every forwarding
header sent by clients: `Forwarded` and all `X-Forwarded-*` headers (the nginx lines above do). Otherwise clients can
set these headers themselves.
With the default `network_mode: host`, make sure port 8080 isn't reachable from the internet, e.g. with a firewall.

## Logging out

ASM's **Logout** ends the ASM session only. You stay signed in at the IdP, so clicking "Sign in with …" again logs
you straight back in without a password prompt. To sign out completely, also sign out at the IdP. Single logout
from ASM isn't supported.

## Revoking access

- **Disable the user in *User Management*** to block their future logins. Disabling, or removing them in the IdP,
  is the way to revoke access.
- **Don't rely on deleting SSO users:** the account is recreated automatically on their next SSO login, with the same
  roles if group sync is on. The delete dialog warns about this.
- **Open sessions are not cut off.** Disabling a user, changing their roles in ASM, or removing them from a group in
  the IdP takes effect at their **next login**. A session that is already open keeps its permissions until it times
  out. The same applies to local users. The timeout is `server.servlet.session.timeout` (2 hours by default;
  `SERVER_SERVLET_SESSION_TIMEOUT` in Docker). Lower it if you need revocation to take effect sooner.

## Troubleshooting

After a failed SSO login, the login page shows a message, and the ASM log has a `WARN` line with details
(`Single sign-on login failed (<code>): …`).

| Message / code | Cause | Fix |
|---|---|---|
| *not in any group that has access* (`no_matching_group`) | Group sync is on and none of the user's groups is linked to a role. The log line lists the groups received; `[]` means no `groups` claim arrived | Link the group to a role; check the IdP sends the `groups` claim and the `profile` scope is requested |
| *username already exists* (`username_taken`) | Another ASM account (often a local one) has the same username | Rename or delete that account, then sign in again |
| *account has been disabled* (`account_disabled`) | The user is disabled in ASM | Enable the user in *User Management* |
| *did not supply a valid username* (`invalid_username`) | The username claim is shorter than 3 or longer than 64 characters | Use another claim (`AUTH_OIDC_USERNAMECLAIM`) or adjust the user in the IdP |
| *Single sign-on failed* (`sso_failed`) | Anything else: invalid client secret, token signature, issuer mismatch, expired login attempt | Check the log line; see below |

Common configuration mistakes:

- **`sso_failed` and the log mentions the issuer:** the issuer URL must match the IdP's `issuer` value exactly,
  including any trailing slash, and ASM must be able to reach it.
- **The IdP is down:** ASM starts and local login works without the IdP. ASM reads the IdP's configuration on the
  first single sign-on attempt after startup. While the IdP is unreachable, SSO attempts return to the login page
  with "Single sign-on failed", and the next attempt retries automatically.
- **IdP shows "invalid redirect URI":** the redirect URI registered in the IdP and the one ASM sends differ. Set
  `…_REGISTRATION_OIDC_REDIRECTURI` explicitly; see "Running behind a reverse proxy".
- **`sso_failed` with a signature or algorithm error in the log:** the IdP signs ID tokens with HS256. Select an
  asymmetric signing key (in Authentik: *Signing Key*).
- **The "Sign in with …" button doesn't appear:** OIDC isn't configured as far as ASM can tell. Check that the
  variables reach the container (`docker compose exec armaservermanager env | grep OAUTH2`), then reload the page.
