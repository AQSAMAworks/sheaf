# Setting up Google Drive sync

Google lets an app into someone's Drive only if the app is registered with Google. This page is for whoever builds
Sheaf: it makes two client ids, one for Android and one for the desktop, and says where to put them. Without them
Sheaf works as before, and the Google Drive choice says it isn't set up in this build. WebDAV and folder sync need
none of this.

Sheaf asks for one permission, `drive.appdata`: a hidden folder of its own in the person's Drive. It can't see any
other file. Google counts this as a non-sensitive scope, so its longer review for sensitive scopes doesn't apply.

Google renames things in its console now and then. The names below were checked against Google's documentation in
December 2026, and gone through in the console on the 29th.

## 1. A project

1. Open <https://console.cloud.google.com/> and make a project, for example "Sheaf".
2. Under **APIs & Services > Library**, find **Google Drive API** and press **Enable**.

## 2. The consent screen

Open **Google Auth Platform** (<https://console.cloud.google.com/auth/overview>) and go through its first setup:

1. **Branding**: the app's name ("Sheaf"), a support address and a contact address. The person signing in sees them.
   *Publish app* stays off until the home page and the privacy policy are filled in too, with their domain under
   **Authorized domains**: the two addresses in `services.properties`, and `github.com`. No logo: one asks for a review.
2. **Audience**: **External**.
3. **Data access > Add or remove scopes**: add `https://www.googleapis.com/auth/drive.appdata`.
4. **Audience > Publishing status**: press **Publish app**, so it says **In production**. While it says "Testing", only
   the accounts you list can sign in, and Google ends every sign-in after seven days: sync would stop each week.

## 3. The Android client

Make two, with **Clients > Create client > Android**:

| | Sheaf | Sheaf Preview |
|---|---|---|
| Package name | `io.github.aqsamaworks.sheaf` | `io.github.aqsama.sheaf` |
| SHA-1 fingerprint | the release key's ([RELEASING.md](RELEASING.md)) | the preview key's, below |
| Line in `services.properties` | `google.client` | `google.client.preview` |

```sh
keytool -list -v -keystore app/android/preview.keystore -alias preview -storepass sheaf-preview | grep SHA1
```

The preview key is public, so its client must never be used for the official app. F-Droid's APK carries the release
key's signature, so it uses the first. For each:

- Under **Advanced settings** turn on **Enable custom URI scheme**, and answer **Yes**. Google leaves this off
  and advises against it, because another app could claim the same address. Sheaf needs it: the alternative is
  Google's own closed library. An app that caught the answer couldn't use it, since only Sheaf holds the other half
  (PKCE). If Google ever removes the setting, Drive sync on Android has to change.

Copy the client id. There is no secret. The browser comes back to `<package name>:/oauth2redirect`, which needs no entry
anywhere.

## 4. The desktop client

**Clients > Create client > Desktop app**. Copy the client id and the client secret. Google asks for the secret, but
a program anyone can download can't keep one, and Google's documentation says so: it protects nothing by itself.

## 5. Give them to the build

The Android ids go in `services.properties`, which is committed: they are public. The desktop's, as Gradle properties in `~/.gradle/gradle.properties` (never in this repository's `gradle.properties`):

```properties
sheaf.google.desktopClientId=1234-def.apps.googleusercontent.com
sheaf.google.desktopClientSecret=...
```

or in the environment, for CI:

```sh
SHEAF_GOOGLE_DESKTOP_CLIENT_ID
SHEAF_GOOGLE_DESKTOP_CLIENT_SECRET
```

Build again. In Sheaf, **Settings > Sync > Google Drive** can now be chosen. Each platform needs only its own id.

## 6. Try it

1. Sign in on two devices with the same account, write a note on one, and see it on the other.
2. At <https://drive.google.com/drive/settings>, **Manage apps** lists Sheaf with its hidden data, and can delete it.

If Google answers "Custom URI scheme is not enabled for your Android client", the switch in step 3 is off or hasn't
taken effect yet. "Error 400: redirect_uri_mismatch" or "invalid_client" means the package name, the fingerprint or the
id is not the one this build has.

## Where sign-ins are kept

- **Android**: the refresh token, like a WebDAV password, is in a file in the app's no-backup storage, encrypted with a
  key that stays in the phone's Keystore. It isn't in backups and doesn't move to a new phone; sign in again there.
- **Desktop**: in `sync/secrets.json` beside the notes, readable by your user only (mode 0600 on Linux and macOS; on
  Windows it has your user folder's own protection). It is not encrypted: any program running as you can read it, as it
  can the notes themselves.

Neither is ever in Sheaf's settings or logs. **Disconnect** deletes it from that device only: Google can take a sign-in
back just for all devices at once. To do that, remove Sheaf at <https://myaccount.google.com/connections>.
