# OIDC login (external identity provider)

## Context

GitHub issue #184 ("SAML/OIDC Login") and a Discord request ask for SSO so communities can manage ASM access from their existing identity provider (IdP), working together with the existing Roles feature.

Today ASM has a single `SecurityFilterChain` (`WebSecurityConfig.java:61`): form login at `/api/login`, in-memory HTTP session (`JSESSIONID`), cookie CSRF, local `users` table (BCrypt), and RBAC where role→permission codes become `GrantedAuthority`s (`JpaUserDetailsService`). About 30 `@PreAuthorize("hasAuthority(...)")` sites check **permission codes only**, so authorization is already decoupled from authentication. Any login that yields an `Authentication` with the local user's permission codes as authorities and `getName()` = local username works with existing RBAC, controllers and frontend unchanged.

Scope: native OIDC login (authorization code flow, ASM as a confidential client), generic and discovery-based (`issuer-uri`), one provider in v1.

### Positioning: local login stays primary
**Local username/password login remains the default and primary way to use ASM.** Most users run ASM for a small group without an IdP and must see **no change** in setup, configuration, UI or behaviour. OIDC is an **opt-in feature for advanced users** (communities that already run an IdP such as Keycloak or Authentik). It only activates when explicitly configured.

Consequences applied throughout this plan:
- **Off by default.** OIDC is inactive unless an `oidc` client registration is configured. `auth.local-login-enabled` defaults to `true`, `auth.oidc.group-sync` to `false`. No new required config keys.
- **Invisible when not configured.** With OIDC off, the login page, profile page, user management and role dialog look and behave exactly as today. No SSO button, no "IdP groups" field, no auth-source chip.
- **Local login never depends on OIDC.** If `GET /auth/config` fails, the login page falls back to the local form. The OAuth2 client starter on the classpath without a registration must not change any behaviour (verified in Phase 0, guarded by tests).
- **Safe migration for existing installs.** All existing users become `auth_source = 'LOCAL'`, no data changes.
- **Disabling local login is an advanced option**, documented with prominent lockout warnings, never suggested as a default.
- **Docs:** OIDC lives in a separate "Advanced: Single sign-on (OIDC)" guide. The main setup docs only get a one-line pointer.

### Resolved decisions
- **OIDC only.** Trusted-proxy header auth and SAML are out of scope (SAML-only IdPs can be bridged by e.g. Authentik).
- **Generic OIDC**, no provider-specific code. v1 supports one registration, fixed id `oidc` (callback `/login/oauth2/code/oidc`). Issuer is stored per user so multi-provider later needs no migration.
- **Identity key = `(issuer, sub)`.** Never link or look up by username/email (`preferred_username` is neither unique nor stable per the OIDC spec, so linking by it allows account takeover).
- **Provisioning = JIT on first login**:
  - Group sync **enabled** → roles = mapped roles from groups claim; no matching group → login rejected and **no account created**.
  - Group sync **disabled** → account created with **zero roles**; admin assigns roles in ASM.
- **Group→role mapping stored in DB**, edited in the role dialog. **Authoritative sync on every login** when enabled; role assignment is read-only in the UI for synced OIDC users.
- **Group sync on/off is an explicit config flag** (`auth.oidc.group-sync`), not derived from "some role has groups". Otherwise linking the first group to a role would silently switch everyone to reject-if-no-match.
- **Username collision** (new OIDC user's username already taken, e.g. by a local user) → login rejected with a clear error. No auto-linking. Admin deletes/renames the local user; with sync, roles come back from the IdP.
- **Local login can be disabled entirely** via config. Recovery from a broken IdP setup = re-enable in `application.properties` + restart (documented).
- **First admin:** documented procedure. Configure OIDC while local login is still on, then either link an IdP group to the Admin role (sync) or promote the first OIDC account (no sync), then disable local login. No bootstrap-admin config key.
- **Username is fixed after JIT creation** (not updated from later claim changes). Avoids rename collisions; display only.
- **Logout** = ASM session only in v1. The IdP session survives, so clicking SSO again logs straight back in (normal SSO behaviour). RP-initiated logout is a follow-up.
- **Revocation latency:** IdP removal / group change takes effect at the next ASM login. Existing sessions keep their authorities until session timeout (`server.servlet.session.timeout`, 2h by default). Documented.

### Verified framework facts (Spring Boot 4.0.6 / Spring Security 7)
- Starter: `org.springframework.boot:spring-boot-starter-security-oauth2-client` (old `spring-boot-starter-oauth2-client` deprecated). Test starter: `spring-boot-starter-security-oauth2-client-test`.
- Properties unchanged: `spring.security.oauth2.client.registration.<id>.*`, `spring.security.oauth2.client.provider.<id>.issuer-uri`.
- DSL: `oauth2Login(o -> o.userInfoEndpoint(u -> u.oidcUserService(svc)))`; delegate pattern around `new OidcUserService()` is still the documented way to build a custom principal.
- `oidcLogin()` MockMvc post-processor exists in spring-security-test.
- `server.forward-headers-strategy` still exists (bootJar unaffected by the WAR change).

### Phase 0 results (verified 2026-11-28)
Checked with `javap` against resolved jars (spring-security-config 7.0.5, spring-boot-web-server 4.0.6) and a throwaway end-to-end spike test, since reverted.

- **DSL methods exist:** `OAuth2LoginConfigurer.loginPage(String)`, `userInfoEndpoint(Customizer)`, `UserInfoEndpointConfig.oidcUserService(...)` / `userAuthoritiesMapper(...)`. `successHandler`, `failureHandler`, `defaultSuccessUrl(String, boolean)` and `failureUrl` are inherited from `AbstractAuthenticationFilterConfigurer`.
- **`oidcLogin()` / `oauth2Login()`** live in `org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors`.
- **`server.forward-headers-strategy`**: enum `ServerProperties.ForwardHeadersStrategy` (now in package `org.springframework.boot.web.server.autoconfigure`) has values `NATIVE`, `FRAMEWORK`, `NONE`, so `framework` is valid.
- **Starter without registration changes nothing:** with `spring-boot-starter-security-oauth2-client`, its test starter and `mock-oauth2-server` on the classpath and no `oidc` registration, the full backend suite passed (328 tests, 0 failures). With the existing chain unchanged, `GET /login` serves the SPA `index.html` and unauthenticated `/api/**` returns the JSON 401.
- **Integration-test tool = `no.nav.security:mock-oauth2-server:7.0.2`.** The spike (`@SpringBootTest(RANDOM_PORT)` extending `AbstractIntegrationTest`, server started in a companion object, issuer via `@DynamicPropertySource`, JDK `HttpClient` with cookie manager and redirects off) completed the full flow: `/oauth2/authorization/oidc` → mock IdP → `/login/oauth2/code/oidc` → 302 `/` → `/api/users/me` 200.
  - Classpath note: the Boot BOM downgrades its netty (4.2.21→4.2.12), Jackson 3 (3.3.0→3.1.2) and freemarker. It still works. It also bumps `com.nimbusds:oauth2-oidc-sdk` 11.26.1→11.39 **on the test classpath only** (main stays 11.26.1). Acceptable; revisit only if a test-only behaviour difference shows up.
- **Keycloak Testcontainer fallback is not usable as-is:** `testcontainers-keycloak:4.4.1` depends on Testcontainers **2.0.5**; the project is on 1.20.4. Not needed, since mock-oauth2-server works. Keycloak stays the local dev IdP via docker-compose only.
- **With `oauth2Login(o -> o.loginPage("/login"))` added:** the explicit `RestAuthenticationEntryPoint` still wins (unauthenticated `/api/**` → JSON 401, no redirect), `GET /login` still serves the SPA, and with no saved request the default success redirect is `/`. So `defaultSuccessUrl("/", true)` is enough; no custom success handler needed.
- **PKCE is on by default:** Spring Security 7 sends `code_challenge` (S256) even for confidential clients. Mention in docs (IdP must accept PKCE; all mainstream ones do).
- **Confirms the need for `LocalOidcUser`:** with the default `OidcUserService`, `getName()` = `sub`. In the spike, an IdP `sub` equal to an existing local username (`testuser`) was resolved as that local user by `/users/me`. Default Spring behaviour is therefore an impersonation risk for this codebase. The custom user service (Phase 3.3) is mandatory, and a Phase 3 integration test must assert that an IdP `sub`/username equal to an existing local username does **not** log in as that local user.

---

## Phase 0: Verification spike (no production code)

Short spike on a scratch branch. Add the starter, confirm the app boots with and without an `oidc` registration configured, and resolve every item in "Still to verify". Record the outcomes in this plan before Phase 2.

**Done when:** every open framework question is answered; integration-test tool chosen (mock-oauth2-server preferred: in-JVM, no Docker; fallback Keycloak Testcontainer); confirmed that adding the starter **without** a registration leaves the filter chain, `/login`, `/api/login` and 401 handling unchanged (no auto-configured login page, no redirects).

---

## Phase 1: Data model (no behaviour change)

### 1.1 Migration
New `backend/src/main/resources/db/migration/V1_3_21__OIDC_EXTERNAL_IDENTITY.sql` (V1_3_20 is current latest; re-check before merging):
```sql
ALTER TABLE users ADD COLUMN auth_source VARCHAR(16) NOT NULL DEFAULT 'LOCAL';
ALTER TABLE users ADD COLUMN external_issuer VARCHAR(255) NULL;
ALTER TABLE users ADD COLUMN external_subject VARCHAR(255) NULL;
ALTER TABLE users MODIFY password_hash VARCHAR(255) NULL;
ALTER TABLE users ADD UNIQUE KEY uq_users_external_identity (external_issuer, external_subject);

CREATE TABLE role_idp_groups (
    role_id    BIGINT       NOT NULL,
    group_name VARCHAR(255) NOT NULL,
    PRIMARY KEY (role_id, group_name),
    CONSTRAINT fk_role_idp_groups_role FOREIGN KEY (role_id) REFERENCES roles (id) ON DELETE CASCADE
);
```
- MySQL unique keys allow multiple `NULL`s, so local users (null issuer/subject) don't conflict.
- `group_name` is an opaque string, so Entra GUIDs and Keycloak path-style names (`/asm/admins`) both work.
- One group may map to several roles; the user gets the union.

### 1.2 Entities
- New `backend/src/main/kotlin/.../security/user/AuthSource.kt`: `enum class AuthSource { LOCAL, OIDC }`.
- `security/user/User.java`: add `@Enumerated(STRING) authSource = LOCAL`, `externalIssuer`, `externalSubject`; `passwordHash` nullable.
- `security/role/Role.java`: add `@ElementCollection(fetch = EAGER) @CollectionTable(name = "role_idp_groups") @Column(name = "group_name") Set<String> idpGroups` (EAGER matches existing `permissions`).
- `UserRepository`: `findByExternalIssuerAndExternalSubject(issuer, subject)`.
- `RoleRepository`: query for roles whose `idpGroups` intersect a given set (`findDistinctByIdpGroupsIn`).

### 1.3 Local login must ignore OIDC users
`JpaUserDetailsService.loadUserByUsername`: throw `UsernameNotFoundException` when `authSource != LOCAL`. Spring's `User` constructor rejects a null password, and OIDC users must never authenticate via the form.

**Done when:** `:backend:test` green, existing behaviour unchanged.

---

## Phase 2: API contract + admin-side backend

Contract first (`openapi/openapi.yaml` + `openapi/components/schemas/user-management.yaml`), then regenerate.

### 2.1 OpenAPI
- `UserDto`: add `authSource` (enum `LOCAL|OIDC`), `rolesManagedExternally` (boolean; true when OIDC user and group sync on).
- `CurrentUserDto`: add `authSource` (profile page hides password section).
- `RoleDto`, `CreateRoleRequest`, `UpdateRoleRequest`: add `idpGroups: string[]` (update semantics match `permissions`: null = unchanged).
- New `GET /auth/config` with `security: []` (public) → `AuthConfigDto`:
  - `localLoginEnabled: boolean`
  - `oidcEnabled: boolean`
  - `oidcDisplayName: string` (button label, e.g. "Sign in with Authentik")
  - `oidcLoginUrl: string` (`/oauth2/authorization/oidc`)

  Group-sync state is deliberately **not** exposed publicly; the admin UI gets it per user via `rolesManagedExternally`.

### 2.2 Configuration
New `backend/src/main/kotlin/.../security/AuthProperties.kt`, `@ConfigurationProperties("auth")` (register like `LogRotationProperties` via `@EnableConfigurationProperties`):
```
auth.local-login-enabled=true                 # default
auth.oidc.display-name=SSO
auth.oidc.username-claim=preferred_username   # fallback chain: claim → email → sub
auth.oidc.groups-claim=groups
auth.oidc.group-sync=false
```
`auth.username` / `auth.password` stay as they are (`@Value` in `SecurityBootstrap`). OIDC is "enabled" iff a `ClientRegistrationRepository` contains registration `oidc` (obtained via `ObjectProvider`, since Boot only creates it when registration properties exist).

### 2.3 Services / controllers
- `UserManagementMapper`: map `authSource`, `rolesManagedExternally`, `idpGroups`.
- `RoleService.createRole/updateRole`: accept and persist `idpGroups` (trim, drop blanks, dedupe).
- `UserService` guards for OIDC users (400 with a clear message):
  - `changePassword` (admin reset) and `changeOwnPassword` → rejected.
  - `setUserRoles` → rejected when `rolesManagedExternally`.
- `UserService.createUser` → rejected (400) when local login is disabled (creating a local user would be useless).
- New `AuthConfigController.kt` implementing the generated interface; `WebSecurityConfig` permits `/api/auth/config`.

**Implementation notes (done):**
- `spring-boot-starter-security-oauth2-client` was added in this phase, not Phase 3. `AuthSettings` needs `ClientRegistrationRepository` to detect whether OIDC is configured; Phase 0 showed the starter is inert without a registration.
- OIDC detection plus derived flags (`localLoginEnabled`, `groupSyncEnabled`, `rolesManagedExternally(user)`) live in `security/AuthSettings.kt`, used by the mapper, `UserService` and `AuthConfigController`.
- The `AuthSource` schema is mapped onto the Kotlin enum via `importMappings` (same pattern as `ServerType`).
- `UpdateRoleRequest.idpGroups` is `nullable: true`, so the generator leaves it `null` when omitted. Without that, omitted arrays default to an empty list. The existing `permissions` field has exactly that pre-existing quirk (omitting it clears permissions); the frontend always sends it. Left unchanged.

**Done when:** unit tests for mapper/guards, integration tests for `GET /auth/config` (unauthenticated 200; default config → `localLoginEnabled=true`, `oidcEnabled=false`), role `idpGroups` CRUD, and guards on an OIDC user created via repository; `:backend:test` green; `npm run generate` compiles.

---

## Phase 3: OIDC login core

### 3.1 Dependencies
- Main starter already added in Phase 2.
- Test: `spring-boot-starter-security-oauth2-client-test`, `no.nav.security:mock-oauth2-server:7.0.2`.

### 3.2 Principal
New `security/oidc/LocalOidcUser.kt`: extends `DefaultOidcUser`, carries the **local username** and overrides `getName()` to return it. Authorities = local user's permission codes as `SimpleGrantedAuthority` (same mapping as `JpaUserDetailsService`). This keeps `UserController.getCurrentUser` (lookup by `getName()`), `ConfigOverrideService` audit log (`authentication.name`) and `ServerSecretsMasker` (authority-only) working unchanged.

### 3.3 Provisioning service
New `security/oidc/OidcUserProvisioningService.kt` (`@Transactional`), called from an `OAuth2UserService<OidcUserRequest, OidcUser>` that delegates to `OidcUserService` first:

1. `issuer = idToken.issuer`, `subject = idToken.subject`.
2. Group sync on: read `groups-claim` (accept JSON array or single string; missing → empty). `mappedRoles = roleRepository.findDistinctByIdpGroupsIn(groups)`. Empty → reject `no_matching_group` (**before** any user is created).
3. Look up by `(issuer, subject)`. If none, JIT-create:
   - username = `username-claim` → `email` → `sub`; length must be 3–64 (as in `CreateUserRequest`), else reject `invalid_username`;
   - `existsByUsername` → reject `username_taken`;
   - `authSource = OIDC`, `passwordHash = null`, `enabled = true`, roles = `mappedRoles` (sync) or empty.
4. Existing user and sync on: replace roles with `mappedRoles`. The last-admin guard is **not** applied here; the IdP is authoritative (documented, with local-login recovery).
5. `!enabled` → reject `account_disabled`.
6. Return `LocalOidcUser`.

Rejections throw `OAuth2AuthenticationException(OAuth2Error(code))`.

### 3.4 Security config (`WebSecurityConfig.java`)
Only when the `oidc` registration exists:
```java
http.oauth2Login(o -> o
    .loginPage("/login")                       // SPA route; prevents Spring's generated login page from shadowing it
    .userInfoEndpoint(u -> u.oidcUserService(asmOidcUserService))
    .defaultSuccessUrl("/", true)              // Phase 0: sufficient, no custom handler
    .failureHandler(/* redirect "/login?error=<OAuth2Error code or sso_failed>" */));
```
Checks:
- The explicit `RestAuthenticationEntryPoint` must still win for `/api/**`: unauthenticated API call → JSON 401, **not** a redirect to the IdP.
- `GET /login` must still serve the SPA `index.html`.
- `/oauth2/authorization/**` and `/login/oauth2/code/**` are outside `/api` (already `permitAll`); the filter handles them before `WebConfiguration.ReactResourceResolver`.

### 3.5 Reverse proxy / redirect URI
Behind a TLS proxy, Spring builds `redirect_uri` from the request, so it would be `http://…` and the IdP rejects it. Do **not** change the global default. Document both options in `application.properties.EXAMPLE`:
- explicit `spring.security.oauth2.client.registration.oidc.redirect-uri=https://asm.example.com/login/oauth2/code/oidc` (recommended), or
- `server.forward-headers-strategy=framework` (only when ASM is reachable solely via the proxy).

### 3.6 Dev IdP
New `docker-compose.oidc-dev.yml` (separate from `docker-compose.yml`, which ships the app service) with a Keycloak service and realm import `dev/keycloak/asm-realm.json`:
- confidential client `asm` with redirect URI for backend (8080) and Vite (5173);
- groups mapper emitting the `groups` claim with plain group names;
- users: `alice` (group `asm-admins`), `bob` (group `asm-operators`), `carol` (no group).

Vite dev proxy (`frontend/vite.config.ts`): also proxy `/oauth2` and `/login/oauth2` to the backend (not `/login` itself, which is the SPA route). Verify that the redirect URI stays on `localhost:5173` in dev.

**Done when:**
- Unit tests (`OidcUserProvisioningServiceTest`, Mockito + AssertJ, stub-only): existing user by sub; JIT create; username claim fallback chain; invalid username; collision rejected; sync replaces roles; sync with no match rejects and creates nothing; sync off creates zero-role user; sync off leaves existing roles untouched; disabled user rejected; groups claim as array / string / missing.
- Integration: authorization with a `LocalOidcUser` principal (permission enforced, `/users/me` returns local user); unauthenticated `/api/**` still JSON 401; `GET /login` serves the SPA.
- Regression: the existing integration/journey suite (default config, no `oidc` registration) passes unchanged. `oauth2Login` is not configured and `/oauth2/authorization/oidc` is not handled.
- One full redirect-flow test against mock-oauth2-server (`RANDOM_PORT`, cookie-aware client, same setup as the Phase 0 spike): authorize → IdP → callback → session → `/api/users/me`.
- Impersonation guard: IdP user whose `sub` and username claim equal an existing local username is rejected (`username_taken`) and does not get that local user's session.
- Manual check against Keycloak dev realm for alice/bob/carol.

---

**Implementation notes (done):**
- Files in `security/oidc/`: `LocalOidcUser`, `OidcUserProvisioningService`, `LocalOidcUserService` (delegates to `OidcUserService`), `OidcLoginFailureHandler`, `OidcLoginError` (codes + `reject`). `WebSecurityConfig.configureOidcLogin` runs only when `AuthSettings.oidcEnabled`.
- The failure handler passes only the known codes through; anything else (IdP or Spring errors) becomes `sso_failed` and is logged at WARN.
- Flow tests share `AbstractOidcFlowTest` (mock-oauth2-server, `RANDOM_PORT`). `OidcLoginFlowTest` covers sync off; `OidcGroupSyncFlowTest` covers sync on.
- Manual check against the dev Keycloak (`docker-compose.oidc-dev.yml`, image `26.8.1`), done as a scripted throwaway test with ASM on port 5173: alice (`asm-admins`, linked to a role) got that role's permissions; carol (no group) was redirected to `no_matching_group`. Keycloak's login cookies are `Secure`, so a scripted Java client on plain-http localhost must strip that attribute (browsers treat localhost as secure). Not an issue for real browsers.

---

## Phase 4: Disable local login

- `auth.local-login-enabled=false` → `formLogin` is not configured; `POST /api/login` no longer authenticates.
- Startup validation (fail fast):
  - local login disabled **and** no `oidc` registration → `IllegalStateException` ("nobody could log in").
  - local login disabled, group sync on, and no role has any `idpGroups` → WARN log (every login would be rejected).
- `SecurityBootstrap.seedAdminUser` unchanged (harmless if it can't be used).
- `AuthTestHelper` keeps form login; new integration tests use a separate profile/property override for the disabled case.

**Done when:** integration tests for disabled form login and for both startup validations.

**Implementation notes (done):**
- `WebSecurityConfig` adds `formLogin` (`configureLocalLogin`) only when local login is enabled, just as `oauth2Login` is added only when OIDC is enabled.
- Startup checks are in `security/AuthStartupValidator.kt` (`@PostConstruct`): fail fast with an `IllegalStateException` when local login is disabled without an `oidc` registration; WARN when local login is disabled, sync is on, and no role has IdP groups.
- The startup checks are covered by unit tests (`AuthStartupValidatorTest`), not integration tests: booting a context that is meant to fail adds nothing over the unit test. `LocalLoginDisabledFlowTest` (integration, mock IdP) covers: `/auth/config` reports SSO only, valid local credentials no longer authenticate, SSO still works.

---

## Phase 5: Frontend

All OIDC UI is conditional. With default config (OIDC off) every screen below renders exactly as today.

- `components/auth/Login.tsx`: fetch `GET /auth/config` on mount.
  - Local form stays the main element. **If the request fails or is still loading, show the local form** (never block primary login on the new endpoint).
  - `oidcEnabled` → additional button `Sign in with {oidcDisplayName}` below the form (separated by "or"), as a plain link to `oidcLoginUrl` (full page navigation, not axios). Only when local login is disabled does the button become the sole element.
  - `localLoginEnabled=false` and `oidcEnabled=false` can't happen (startup validation); no special UI.
  - `?error=<code>` → mapped message (`no_matching_group`, `username_taken`, `account_disabled`, `invalid_username`, `sso_failed`), new map in `util/`.
- `pages/ProfilePage.tsx`: hide "Change password" section when `authSource === 'OIDC'`.
- `components/user-management/UsersTab.tsx`: source chip (Local / SSO) shown only when `oidcEnabled`; hide reset-password for OIDC users; disable "Edit roles" with tooltip when `rolesManagedExternally`; hide "Create user" when `!localLoginEnabled`.
- `components/user-management/RoleFormDialog.tsx`: "IdP groups" field (multi-value free-text Autocomplete, chips), shown only when `oidcEnabled`.
- Tests (Jest, `jest.mocked()`): Login with default config renders only the local form (no SSO button); Login falls back to the local form when `/auth/config` fails; Login renders button/form per config and maps error codes; UsersTab/RoleFormDialog show no OIDC elements when `oidcEnabled=false`; ProfilePage hides password for OIDC; UsersTab disables role edit when managed externally; RoleFormDialog submits `idpGroups`.

**Done when:** `npm test` green, manual run against the Keycloak dev realm.

**Implementation notes (done):**
- `hooks/queries/useAuthConfig.ts` (TanStack Query, `staleTime: Infinity`, no retry) is shared by Login, UsersTab and RoleFormDialog. The API client interceptor skips the error toast for `/auth/config`, so a failure silently falls back to the local form.
- Error messages live in `util/ssoLoginErrors.ts`; unknown codes show the generic `sso_failed` text.
- RoleFormDialog sends `idpGroups` only when OIDC is enabled (otherwise omitted, so the backend keeps existing links). The field uses MUI 9 `Autocomplete` (`multiple`, `freeSolo`, `renderValue`); values are trimmed and blanks dropped.
- UsersTab: the "SSO" chip shows only when OIDC is enabled; "Edit roles" is disabled with a hint when `rolesManagedExternally`; "Reset password" is hidden for SSO users; "New user" is hidden when local login is disabled.
- Tests: 15 new Jest tests (Login 6, ProfilePage 2, UsersTab 4, RoleFormDialog 3); shared mock helper `__tests__/helpers/authConfigQuery.ts`. Full suite: 257 passing. ESLint: no new findings (3 pre-existing in `Login.tsx` / `RoleFormDialog.tsx`, left untouched).
- Manual browser run against the Keycloak dev realm: done by the user (2026-11-28). Fixes from it:
  - Vite proxy for `/oauth2` and `/login/oauth2` uses `changeOrigin: false`. With `true`, the backend saw `Host: localhost:8080` and redirected to :8080 after login, because Boot's Tomcat sends absolute redirects.
  - The groups field uses `MuiChipsInput` with `addOnBlur`, consistent with custom launch parameters. The library commits on click-away (a document `click` listener), which fires *after* the Save button's handler, so the dialog also tracks the uncommitted input (`inputValue`/`onInputChange`) and includes it in the payload. The server form doesn't need this because its Save is a form submit, which fires after the click finishes.

---

## Phase 6: Documentation

- Main setup docs: unchanged apart from a one-line pointer ("Advanced: SSO via OIDC, see …"). Local login stays the documented default path.
- `config/application.properties.EXAMPLE`: OIDC block at the end, fully commented out and headed "Advanced (optional): single sign-on via OIDC — not needed for normal use" (registration `oidc`, `issuer-uri`, client id/secret, scopes `openid,profile,email` (+ `groups` where the IdP needs it), redirect-uri, `auth.*` keys).
- Separate "Advanced: Single sign-on (OIDC)" guide (own page in `docs/` or a collapsed/advanced README section), opening with who it's for (communities with an existing IdP) and that local login needs no extra setup:
  - IdP-side client setup (Keycloak, Authentik examples), callback URL, groups claim;
  - first-admin procedure;
  - disabling local login as an explicitly advanced step, with a prominent lockout warning;
  - lockout recovery (re-enable local login + restart);
  - revocation latency and logout behaviour;
  - reverse-proxy redirect URI.
- CHANGELOG entry framed as an optional advanced feature ("Optional SSO via OIDC for advanced setups; local login unchanged").

**Implementation notes (done):**
- Guide: `docs/sso-oidc.md`, covering how it works, IdP setup (generic, Authentik, Keycloak), ASM config (Docker first, then properties, full settings table), group sync and first admin, disabling local login (lockout and recovery), reverse proxy, logout and revocation, troubleshooting by error code.
- **Docker is the primary hosting path:** `docker-compose.yml` passes the OIDC variables through (`- VAR` with no value). Verified: with `docker compose`, values come from `.env`, and unset variables are absent in the container (not empty), so default installs are unaffected. `.env.EXAMPLE` has a commented template. Env names verified against Spring relaxed binding with a throwaway `Binder` test, e.g. `SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_OIDC_CLIENTID`, `AUTH_OIDC_GROUPSYNC`, `AUTH_LOCALLOGINENABLED`.
- `config/application.properties.EXAMPLE`: commented "Advanced (optional)" block. README: two-line pointer under *User management*. CHANGELOG: `[Unreleased]` entry.
- Authentik facts are from goauthentik.io docs (researched 2026-11-28):
  - issuer `https://<host>/application/o/<slug>/` with a trailing slash;
  - the default `profile` scope includes `groups` (group names);
  - **a signing key must be selected**, otherwise tokens are HS256 with no JWKS;
  - subject mode: keep the hashed ID or UUID, not username/email.

  Not verified: exact UI labels for client type and redirect matching. The guide words these generically.
- `AuthStartupValidator` now warns about "group sync on, no role linked to a group" regardless of the local-login setting; the message suggests the matching fix.
- Decisions from the user (2026-11-28): logging out at the IdP (RP-initiated logout) stays **out of scope**; the compose file comment stays as is.
- **Finding, fixed:** ASM failed to start when the issuer was unreachable at startup (Boot resolves `issuer-uri` discovery eagerly while building the `ClientRegistrationRepository`). Verified with a throwaway test. The user chose to fix it (2026-11-28):
  - `security/oidc/LazyOidcClientRegistrationRepository` resolves the `oidc` registration through Boot's own `OAuth2ClientPropertiesMapper` on first lookup and caches it. Failures are not cached, so the next attempt retries.
  - `security/oidc/OidcClientRegistrationConfig` provides it under `@ConditionalOnProperty(spring.security.oauth2.client.registration.oidc.client-id)`, so Boot's eager repository backs off. Properties are still bound and validated at startup, so misconfiguration fails fast.
  - `AuthSettings.oidcEnabled` = presence of that bean. It doesn't look up the registration, because a lookup would contact the IdP.
  - `OAuth2AuthorizationRequestRedirectFilter` gets `OidcLoginFailureHandler` via `addObjectPostProcessor` (Security 7 has no `withObjectPostProcessor`), so an unreachable IdP when starting SSO redirects to `/login?error=sso_failed` instead of a 500.
  - Tests: `LazyOidcClientRegistrationRepositoryTest` (unit); `IdpUnreachableAtStartupTest` (integration: context starts, `oidcEnabled` true, local login works, SSO attempt redirects to `sso_failed`).
- **Relative redirects on by default** (user decision 2026-11-28): new classpath `backend/src/main/resources/application.properties` with `server.tomcat.use-relative-redirects=true`. It's in the jar rather than `config/application-docker.properties`, because existing Docker installs keep their old `config` volume. External config can still override it.
  - Post-login and error redirects are now `Location: /` and `/login?error=...`; the flow tests were updated.
  - The guide recommends an explicit redirect URI behind a proxy, with forwarded headers as the alternative.

**Local Authentik check (2026-11-28):**
- `docker-compose.authentik-dev.yml` runs Authentik `2026.8.5`: postgres, server and worker; Redis isn't needed in this release. The blueprint `dev/authentik/asm-blueprint.yaml` provisions groups `asm-admins`/`asm-operators`, users alice/bob/carol (password = username), and the confidential provider `asm` / `asm-dev-secret` with strict redirect URIs for :8080 and :5173, the self-signed signing key and the default openid/profile/email mappings, plus application slug `asm`.
- Finding: a provider's `grant_types` defaults to an **empty list**, meaning no grant allowed, when created via blueprint. Authorize then fails with `invalid_request`, and the server log says `Invalid grant_type for provider`. The blueprint sets `[authorization_code, refresh_token]`, and the guide mentions it.
- Verified with a scripted login through the authorize endpoint, the flow executor API and the token endpoint (throwaway script in the scratchpad):
  - discovery issuer `http://localhost:9000/application/o/asm/` (trailing slash), RS256, PKCE S256 supported;
  - ID token `preferred_username`, `email`, hashed `sub`;
  - `groups` in both the ID token and userinfo: alice `["asm-admins"]`, bob `["asm-operators"]`, carol `[]`.
- The ASM end-to-end browser check against Authentik is done by the user (ports 8080/5173 are in use by their dev processes).
- **Finding, fixed:** the first browser login against Authentik failed with `sso_failed` / `invalid_token_response ... content type [text/plain]`.
  - Cause: Spring Security's token client uses Java's `HttpClient`, which on `http://` URLs attempts an HTTP/2 cleartext upgrade (`Upgrade: h2c`). Authentik's server rejects that with `400 Invalid HTTP request received.` Keycloak accepts it, and HTTPS isn't affected (ALPN).
  - Reproduced with a standalone Java program: default client gets the 400 `text/plain`, HTTP/1.1 gets a normal OAuth error response.
  - Relevant beyond dev, e.g. an internal Docker issuer `http://authentik-server:9000`.
  - Fix: `security/oidc/OidcTokenResponseClient` is Spring's default token client (same converters and error handler) on an HTTP/1.1 `JdkClientHttpRequestFactory`, wired via `oauth2Login().tokenEndpoint(...)`. Discovery, JWKS and userinfo use `RestTemplate`/`HttpURLConnection` (HTTP/1.1) and were unaffected.
  - Test: `OidcTokenResponseClientTest`, with a local token endpoint that rejects `Upgrade` like Authentik; a control test asserts Spring's default client fails there.

---

## Out of scope (v1)
Trusted-proxy header auth · SAML · multiple providers · RP-initiated / back-channel logout · plain-OAuth2 providers (Discord) and providers without groups for sync (Google works only with sync off) · SCIM · linking existing local accounts to OIDC identities · updating username from IdP claims · nested claim paths (e.g. Keycloak `realm_access.roles`), pending reporter's IdP answer · E2E (Playwright) coverage of the SSO flow.

## External input (answered 2026-11-28)
The reporter on issue #184 uses **Authentik** and wants automatic role sync (roles added and removed from Authentik groups) **as an optional setting**, so others can keep managing roles manually. This matches the design as is: `auth.oidc.group-sync` is opt-in and authoritative; no change needed. Nested-claim support stays out of scope.

To do in Phase 6: confirm from Authentik's docs (or a local Authentik instance) how its default scope mappings emit the `groups` claim and which scope is needed. Document the Authentik setup (provider, application, redirect URI, groups) as a first-class example next to Keycloak.
