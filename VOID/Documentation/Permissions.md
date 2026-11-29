# Permissions

VOID asks for the minimum Safari will accept for an ad blocker, and nothing is
used for anything beyond the stated purpose.

## Safari extension permissions

| Permission | Why it is needed | What VOID does with it |
| --- | --- | --- |
| `declarativeNetRequest` | Block and redirect ad requests before they are downloaded | Static ruleset + small session ruleset for per-site pauses and your custom rules |
| `declarativeNetRequestFeedback` | Read which rules matched, so statistics reflect real blocks | Polled once a minute; only counts and rule ids are kept |
| `storage` | Keep settings, exceptions and counters across restarts | `browser.storage.local` only; no `sync`, nothing leaves the Mac |
| `tabs` | Know which site the popup is talking about, and attribute blocks | Active tab URL is reduced to a hostname immediately |
| `activeTab` | Act on the current tab when you use the popup | Same as above, scoped to the tab you opened the popup from |
| `alarms` | Poll matched rules and refresh counters | One repeating alarm; no background timer loops |
| `nativeMessaging` | Send aggregates to the VOID app | Only `recordEvents`, `reportIssue` and `siteStatus` payloads |
| `host_permissions: <all_urls>` | An ad blocker cannot know in advance which site will serve ads | Content script injection and cosmetic filtering; the engine reads the DOM only to find ad slots |

### Why `<all_urls>` is unavoidable

Safari does not offer a "run everywhere except where I say no" mode. Filtering
has to be present before the first ad request, which means the extension must be
allowed on the page. What limits the blast radius:

- The content script never reads form values, keystrokes, cookies or storage of
  the page.
- It never sends page content anywhere: events carry a hostname, a kind and a
  count.
- Cross-origin iframes are only processed when Safari grants access to them.
- You can pause VOID for any site from the popup; the pause is stored as a DNR
  allow rule and takes effect immediately.

## App permissions (entitlements)

| Entitlement | Why |
| --- | --- |
| `com.apple.security.app-sandbox` | Standard for a Mac app; the app cannot read anything outside its container |
| `com.apple.security.application-groups` (`group.com.void.adblock`) | The only way the app and the extension can share statistics and rule packs |
| `com.apple.security.files.user-selected.read-only` | Import a filter list file or export diagnostics — only files you pick in the open panel |

No network entitlement is required for a sandboxed app to make outbound
connections, which is why list downloads work without extra permissions. VOID
makes no other outbound request.

## What VOID never asks for

- No access to your Apple account, calendar, contacts, location or microphone.
- No `webRequest`-style interception of page bodies.
- No notification permission: the badge carries the count instead.
