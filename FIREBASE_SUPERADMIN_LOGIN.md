# Superadmin web login

The web form validates email and password with Firebase Authentication, then reads
`users/{uid}` through Firestore REST using the returned ID token. The profile must
have `role: SUPERADMIN` and `active: true`. Firestore rules must allow the user to
read their own profile. SQL passwords are no longer used by the web login.

Required server settings: `IOTELITO_FIREBASE_WEB_API_KEY` and
`FIREBASE_PROJECT_ID` (defaults to `iot-telito`). No private service-account key is
required for login. Passwords and Firebase tokens are not persisted or logged.

After verification, the provider creates or links a SQL SUPERADMIN record with
the verified UID so the existing panel and audit records continue to work. It
rejects existing accounts of another role or linked to a different UID.
Existing SQL records and password hashes are retained; there is no SQL fallback.
Role and active status are checked at login; existing sessions are not revoked
automatically when the Firestore profile changes.

Use the HTTPS API Gateway entry point when entering real account credentials.
The EC2 HTTP health endpoint is for server diagnostics.

Validation: Maven tests use simulated Firebase responses and H2; a real login
must still be checked with an existing active Firebase SUPERADMIN account.
